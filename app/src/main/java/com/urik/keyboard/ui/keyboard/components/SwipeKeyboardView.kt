package com.urik.keyboard.ui.keyboard.components

import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import androidx.emoji2.emojipicker.EmojiPickerView
import com.urik.keyboard.R
import com.urik.keyboard.model.KeyboardKey
import com.urik.keyboard.model.KeyboardLayout
import com.urik.keyboard.model.KeyboardState
import com.urik.keyboard.service.AdaptiveDimensions
import com.urik.keyboard.service.EmojiSearchManager
import com.urik.keyboard.service.InlineChipSizing
import com.urik.keyboard.service.LanguageManager
import com.urik.keyboard.service.SpellCheckManager
import com.urik.keyboard.service.WordLearningEngine
import com.urik.keyboard.settings.CursorSpeed
import com.urik.keyboard.theme.ThemeManager
import com.urik.keyboard.utils.ErrorLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SwipeKeyboardView
@JvmOverloads
constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr),
    SwipeDetector.SwipeListener {
    private val touchCoordinateTransformer = TouchCoordinateTransformer(this)
    private val suggestionViewPool = mutableListOf<TextView>()
    private val activeSuggestionViews = mutableListOf<TextView>()

    /** For each chip of [activeSuggestionViews], the place of its candidate in the list the bar was given. */
    private val activeSuggestionIndices = mutableListOf<Int>()
    // Cluster typing: highlight the candidate that Space will commit (Tab advances it). Off for plain layouts.
    private var selectedSuggestionIndex = 0
    private var suggestionSelectionEnabled = false
    // How many candidates actually fit in the bar this render — Tab cycles over exactly these.
    private var visibleSuggestionCount = 0
    // Expandable "many candidates" pane (tens of cluster candidates), opened from the bar's ▾ button.
    private var candidatesPaneContainer: LinearLayout? = null
    private var isShowingCandidatesPane = false
    private var onExpandRequestedListener: (() -> Unit)? = null
    private var expandButton: TextView? = null
    private val dividerViewPool = mutableListOf<View>()
    private val activeDividerViews = mutableListOf<View>()
    private val suggestionMeasurePaint = android.text.TextPaint()
    private var suggestionTextSizeSp = 0f
    private var suggestionDividerMargin = 0
    private var suggestionDividerWidth = 0
    private var suggestionMaxPadding = 0
    private var suggestionMinPadding = 0
    private var suggestionVerticalPadding = 0
    private var spellCheckManager: SpellCheckManager? = null
    private var keyboardLayoutManager: KeyboardLayoutManager? = null

    // Space-slide menu (1D): an up-slide on the space bar opens a Languages | Layouts grid; the cell under
    // the finger highlights; release switches. Drawn as an overlay in dispatchDraw.
    private var spaceMenuColumns: List<SpaceMenuColumn>? = null
    private var spaceMenuOverflow: SpaceMenuColumn? = null
    private var spaceMenuOverflowTrigger: Runnable? = null
    private var spaceMenuHighlight: Pair<Int, Int>? = null
    private var touchDownKey: KeyboardKey? = null
    private val spaceMenuTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val spaceMenuFillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val spaceMenuLinePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var swipeDetector: SwipeDetector? = null
    private var themeManager: ThemeManager? = null
    private var languageManager: LanguageManager? = null
    private var emojiSearchManager: EmojiSearchManager? = null
    private var recentEmojiProvider: com.urik.keyboard.service.RecentEmojiProvider? = null

    private var onKeyClickListener: ((KeyboardKey) -> Unit)? = null
    private var onSwipeWordListener: ((List<String>) -> Unit)? = null
    private var onSuggestionClickListener: ((String) -> Unit)? = null
    private var onSuggestionLongPressListener: ((String) -> Unit)? = null
    private var onEmojiSelected: ((String) -> Unit)? = null
    private var onBackspacePressed: (() -> Unit)? = null
    private var onSpacebarCursorMove: ((Int) -> Unit)? = null
    private var onBackspaceSwipeDelete: (() -> Unit)? = null
    private val layoutEngine = KeyboardLayoutEngine(
        touchCoordinateTransformer = touchCoordinateTransformer,
        onPositionsUpdated = { keyCharPositions, charToPosition ->
            swipeDetector?.updateKeyPositions(keyCharPositions)
            languageManager?.updateKeyPositions(charToPosition)
        }
    )

    private var popupActive = false

    internal var currentLayout: KeyboardLayout? = null
    internal var currentState: KeyboardState? = null

    private var wordLearningEngine: WordLearningEngine? = null

    private val swipeOverlay = SwipeOverlayView(context)

    private val resizeOverlay = ResizeOverlayView(context)

    /** The seamless on-keyboard resize overlay (top of stack, aligned to the keyboard); wired by the service. */
    val keyboardResizeOverlay: ResizeOverlayView get() = resizeOverlay

    private var suggestionBar: LinearLayout? = null

    /** The row above the suggestion bar: the last words and their same-tap rivals. Cluster boards only. */
    private val correctionStrip = CorrectionStripView(context).apply {
        onPick = { id, rival ->
            if (!isDestroyed) {
                keyboardLayoutManager?.triggerHapticFeedback()
                onCorrectionPicked?.invoke(id, rival)
            }
        }
    }
    private var correctionStripEnabled = false
    private var onCorrectionPicked: ((Long, String?) -> Unit)? = null

    private var emojiButton: TextView? = null

    /** The 😊 button is a setting (default off) — [setEmojiButtonEnabled]. */
    private var emojiButtonEnabled = false

    private var isSwipeActive = false
    private var hasTouchStart = false
    private val touchStartPoint = PointF()
    private var touchStartTime = 0L

    private var adaptiveDimensions: AdaptiveDimensions? = null
    private var currentCursorSpeed: CursorSpeed = CursorSpeed.MEDIUM
    private val gestureHandler = ActionKeyGestureHandler(
        onSpacebarCursorMove = { delta -> onSpacebarCursorMove?.invoke(delta) },
        onBackspaceSwipeDelete = {
            keyboardLayoutManager?.triggerBackspaceHaptic()
            onBackspaceSwipeDelete?.invoke()
        },
        getAdaptiveDimensions = { adaptiveDimensions },
        getDensity = { resources.displayMetrics.density },
        getCurrentCursorSpeed = { currentCursorSpeed }
    )

    // The edit-word overlay: a strip over the suggestion bar holding an editable buffer the KEYS type
    // into (an EditText can't work here — the IME window never takes input focus from itself), plus
    // cancel / remove-from-prediction / commit buttons. Opened from the bar's ✎ chip or a candidate
    // long-press; keys stay live below it and are routed into the buffer by the service.
    private var editWordOverlay: LinearLayout? = null
    private var editWordTextView: TextView? = null
    private val editWordBuffer = StringBuilder()
    private var editWordCursor = 0
    private var editWordOriginal: String? = null
    private var editChipView: TextView? = null
    private var editChipWord: String? = null
    private var editChipWordProvider: (() -> String?)? = null
    private var onEditWordCommitListener: ((String) -> Unit)? = null

    /** The word the overlay was opened on, and whether its ✓ asked to remember the correction — both as of
     *  the last commit, read by the commit listener. A long-press on ✓ commits without remembering. */
    var editWordCommittedOriginal: String? = null
        private set
    var editWordCommitLearns: Boolean = true
        private set

    /** The dictation review strip's content; null = no review (the bar behaves as always). */
    private var voiceReview: VoiceReview? = null
    private var onVoiceReviewActionListener: ((VoiceReviewAction) -> Unit)? = null

    /** ◂ / ▸ in the edit-word overlay: pull the neighbouring dictated word in (-1 / +1). */
    private var onEditWordExtendListener: ((Int) -> Unit)? = null

    private var emojiPickerContainer: LinearLayout? = null
    private var isShowingEmojiPicker = false
    private var emojiSearchInputContainer: LinearLayout? = null
    private var emojiSearchInput: EditText? = null
    private var emojiSearchResultsContainer: View? = null
    private var emojiSearchContainer: LinearLayout? = null
    private var isEmojiSearchActive = false
    private var searchDebounceJob: kotlinx.coroutines.Job? = null
    private val emojiViewPool = mutableListOf<TextView>()
    private val activeEmojiViews = mutableListOf<TextView>()

    private var emojiPickerView: EmojiPickerView? = null
    private var searchCloseButton: TextView? = null
    private var closeButtonBar: LinearLayout? = null
    private var searchButton: ImageView? = null
    private var backspaceButton: TextView? = null
    private var closeButton: TextView? = null
    private var searchResultsGrid: GridLayout? = null
    private var searchScopeJob: kotlinx.coroutines.Job? = null
    private var searchScope: CoroutineScope? = null

    private var suggestionBarHeightPx = -1
    private var searchOverlapOffsetPx = -1

    private var autofillIndicatorIcon: TextView? = null
    private var degradedIndicatorView: TextView? = null
    private var voiceIndicatorView: TextView? = null
    private var isShowingAutofillSuggestions = false
    private var autofillScrollContainer: android.widget.HorizontalScrollView? = null
    private var autofillScrollContent: LinearLayout? = null

    private var cachedLocationArray = IntArray(2)
    private var cachedParentLocationArray = IntArray(2)
    private val cachedKeyRect = Rect()

    private var cachedCursorDrawable: android.graphics.drawable.GradientDrawable? = null
    private var cachedCursorColor: Int = 0

    private var isDestroyed = false
    private var isInitialized = false

    private var lastMappedWidth = 0
    private var lastMappedHeight = 0

    private var viewScopeJob = SupervisorJob()
    private var viewScope = CoroutineScope(Dispatchers.Main + viewScopeJob)

    private val suggestionClickListener =
        OnClickListener { view ->
            if (isDestroyed) return@OnClickListener
            val suggestion = view.getTag(R.id.suggestion_text) as? String ?: return@OnClickListener
            keyboardLayoutManager?.triggerHapticFeedback()
            onSuggestionClickListener?.invoke(suggestion)
        }

    private val suggestionLongClickListener =
        OnLongClickListener { view ->
            if (isDestroyed) return@OnLongClickListener false
            val suggestion = view.getTag(R.id.suggestion_text) as? String ?: return@OnLongClickListener false
            showEditWordOverlay(suggestion)
            true
        }

    private val emojiButtonClickListener =
        OnClickListener {
            if (isDestroyed) return@OnClickListener
            showEmojiPicker()
        }

    private val emojiPickedListener =
        androidx.core.util.Consumer<androidx.emoji2.emojipicker.EmojiViewItem> { emojiViewItem ->
            if (isDestroyed) return@Consumer
            onEmojiSelected?.invoke(emojiViewItem.emoji)
        }

    private val backspaceClickListener =
        OnClickListener {
            if (isDestroyed) return@OnClickListener
            onBackspacePressed?.invoke()
        }

    private val searchActivateClickListener =
        OnClickListener {
            if (isDestroyed) return@OnClickListener
            emojiPickerContainer?.visibility = GONE
            isEmojiSearchActive = true

            emojiSearchContainer?.let { searchContainer ->
                addView(
                    searchContainer,
                    LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.WRAP_CONTENT
                    ).apply {
                        gravity = Gravity.TOP
                    }
                )
            }

            emojiSearchInputContainer?.visibility = VISIBLE

            findKeyboardView()?.let { keyboardView ->
                keyboardView.visibility = VISIBLE
                (keyboardView.layoutParams as? LayoutParams)?.let { params ->
                    params.gravity = Gravity.BOTTOM
                    keyboardView.requestLayout()
                }
            }

            requestLayout()

            emojiSearchInput?.post {
                emojiSearchInput?.requestFocus()
                emojiSearchInput?.text?.length?.let { emojiSearchInput?.setSelection(it) }
            }
        }

    private val searchCloseClickListener =
        OnClickListener {
            if (isDestroyed) return@OnClickListener
            emojiSearchContainer?.let { removeView(it) }
            emojiSearchResultsContainer?.visibility = GONE
            searchResultsGrid?.removeAllViews()
            emojiPickerContainer?.visibility = VISIBLE
            isEmojiSearchActive = false
            emojiSearchInput?.text?.clear()

            findKeyboardView()?.let { keyboardView ->
                keyboardView.visibility = GONE
                (keyboardView.layoutParams as? LayoutParams)?.let { params ->
                    params.gravity = Gravity.NO_GRAVITY
                    keyboardView.requestLayout()
                }
            }
        }

    private val emojiPickerCloseClickListener =
        OnClickListener {
            if (isDestroyed) return@OnClickListener
            hideEmojiPicker()
        }

    private val searchResultEmojiClickListener =
        OnClickListener { view ->
            if (isDestroyed) return@OnClickListener
            val emoji = view.getTag(R.id.suggestion_text) as? String ?: return@OnClickListener
            recentEmojiProvider?.recordSelection(emoji)
            onEmojiSelected?.invoke(emoji)
        }

    private val globalLayoutListener =
        object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                viewTreeObserver.removeOnGlobalLayoutListener(this)
                if (!isDestroyed && isAttachedToWindow) {
                    mapKeyPositions()
                }
            }
        }

    init {
        addView(
            swipeOverlay,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )
        // Topmost child so its top-left grip owns the primary finger before any key sees the DOWN.
        addView(
            resizeOverlay,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )
        // The grip keeps owning the corner (long-press there = resize), but a quick TAP is forwarded to
        // whatever tappable thing of the suggestion bar lies beneath it — the ✎ chip, the dictation
        // review's ✕ or first word, a candidate. (Forwarding only to ✎ swallowed every other leftmost
        // control.) While the edit overlay is open the grip yields entirely — its ✕/🗑 live under it.
        resizeOverlay.gripExclusion = { _, _ -> isEditWordOverlayVisible }
        resizeOverlay.onGripTap = { x, y ->
            if (!isDestroyed) {
                val target = correctionStrip.takeIf { it.parent != null }?.let { clickableUnder(it, x, y) }
                    ?: suggestionBar?.let { bar -> clickableUnder(bar, x, y) }
                target?.performClick()
            }
        }
    }

    /** The deepest shown, clickable view of [root] containing ([x], [y]) in this view's coordinates. */
    private fun clickableUnder(root: View, x: Float, y: Float): View? {
        if (!root.isShown) return null
        root.getLocationInWindow(cachedLocationArray)
        getLocationInWindow(cachedParentLocationArray)
        val left = cachedLocationArray[0] - cachedParentLocationArray[0]
        val top = cachedLocationArray[1] - cachedParentLocationArray[1]
        if (x < left || x >= left + root.width || y < top || y >= top + root.height) return null
        if (root is ViewGroup) {
            for (i in root.childCount - 1 downTo 0) {
                clickableUnder(root.getChildAt(i), x, y)?.let { return it }
            }
        }
        return root.takeIf { it.hasOnClickListeners() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
    }

    private fun setupSwipeOverlay() {
        themeManager?.let { manager ->
            swipeOverlay.setThemeManager(manager)

            viewScope.launch {
                manager.currentTheme.collect {
                    swipeOverlay.resetColors()
                    updateEmojiPickerColors()
                }
            }
        }
    }

    private fun isTouchInEmojiPicker(x: Float, y: Float): Boolean {
        if (!isShowingEmojiPicker || emojiPickerContainer == null) return false

        emojiPickerContainer!!.getLocationInWindow(cachedLocationArray)
        this.getLocationInWindow(cachedParentLocationArray)

        val left = cachedLocationArray[0] - cachedParentLocationArray[0]
        val top = cachedLocationArray[1] - cachedParentLocationArray[1]
        val right = left + emojiPickerContainer!!.width
        val bottom = top + emojiPickerContainer!!.height

        return x >= left && x < right && y >= top && y < bottom
    }

    /** On the suggestion bar or the correction strip above it: both take their own touches. */
    private fun isTouchInSuggestionBar(x: Float, y: Float): Boolean =
        isTouchInRow(suggestionBar, x, y) || isTouchInRow(correctionStrip.takeIf { it.parent != null }, x, y)

    private fun isTouchInRow(bar: View?, x: Float, y: Float): Boolean {
        if (bar == null || !bar.isVisible) return false

        bar.getLocationInWindow(cachedLocationArray)
        this.getLocationInWindow(cachedParentLocationArray)

        val left = cachedLocationArray[0] - cachedParentLocationArray[0]
        val top = cachedLocationArray[1] - cachedParentLocationArray[1]

        cachedKeyRect.set(left, top, left + bar.width, top + bar.height)

        return cachedKeyRect.contains(x.toInt(), y.toInt())
    }

    private fun setupEmojiPickerViews() {
        if (searchButton != null) return

        val baseContext = context

        val emojiTextSize = calculateResponsiveSuggestionTextSize()
        val minTouchTarget = baseContext.resources.getDimensionPixelSize(R.dimen.minimum_touch_target)
        val basePadding = baseContext.resources.getDimensionPixelSize(R.dimen.key_margin_horizontal)

        searchScopeJob = SupervisorJob()
        searchScope = CoroutineScope(Dispatchers.Main + searchScopeJob!!)

        val searchResultsGrid =
            GridLayout(baseContext).apply {
                rowCount = 2
                columnCount = GridLayout.UNDEFINED
                orientation = GridLayout.HORIZONTAL
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                val gridPadding = (basePadding * 0.5f).toInt()
                setPadding(0, gridPadding, 0, gridPadding)
            }
        this.searchResultsGrid = searchResultsGrid

        val searchInput =
            EditText(baseContext).apply {
                hint = baseContext.getString(R.string.emoji_search_hint)
                background = null
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                isFocusable = true
                isFocusableInTouchMode = true
                isCursorVisible = true
                showSoftInputOnFocus = false
                layoutParams =
                    LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    )

                addTextChangedListener(
                    object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

                        override fun afterTextChanged(s: Editable?) {
                            searchDebounceJob?.cancel()

                            val query = s?.toString() ?: ""
                            if (query.isBlank()) {
                                emojiSearchResultsContainer?.visibility = GONE
                                searchResultsGrid?.removeAllViews()
                                return
                            }

                            searchDebounceJob =
                                searchScope?.launch {
                                    kotlinx.coroutines.delay(SEARCH_DEBOUNCE_MS)

                                    val results = emojiSearchManager?.search(query) ?: emptyList()
                                    withContext(Dispatchers.Main) {
                                        returnEmojiViewsToPool()
                                        searchResultsGrid?.removeAllViews()

                                        if (results.isEmpty()) {
                                            emojiSearchResultsContainer?.visibility = GONE
                                        } else {
                                            emojiSearchResultsContainer?.visibility = VISIBLE
                                            results.forEach { emoji ->
                                                val emojiView = getOrCreateEmojiView(emoji)
                                                searchResultsGrid?.addView(emojiView)
                                                activeEmojiViews.add(emojiView)
                                            }
                                        }
                                    }
                                }
                        }
                    }
                )
            }
        emojiSearchInput = searchInput

        val searchCloseBtn =
            TextView(baseContext).apply {
                text = "✕"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, emojiTextSize)
                gravity = Gravity.CENTER
                contentDescription = baseContext.getString(R.string.emoji_search_close)
                layoutParams =
                    LinearLayout.LayoutParams(
                        minTouchTarget,
                        minTouchTarget
                    )
            }
        this.searchCloseButton = searchCloseBtn

        val searchInputContainer =
            LinearLayout(baseContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                val horizontalPadding = (basePadding * 0.8f).toInt()
                val verticalPadding = (basePadding * 0.3f).toInt()
                setPadding(horizontalPadding, verticalPadding, 0, verticalPadding)
                minimumHeight = minTouchTarget
                visibility = GONE
                addView(searchInput)
                addView(searchCloseBtn)
            }
        emojiSearchInputContainer = searchInputContainer

        val searchResultsContainer =
            android.widget.HorizontalScrollView(baseContext).apply {
                visibility = GONE
                isFillViewport = true
                clipChildren = true
                clipToPadding = true
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                ViewCompat.setAccessibilityDelegate(
                    this,
                    object : AccessibilityDelegateCompat() {
                        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                            super.onInitializeAccessibilityNodeInfo(host, info)
                            info.removeAction(
                                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_TEXT
                            )
                            info.isEditable = false
                        }
                    }
                )
                val horizontalPadding = (basePadding * 0.8f).toInt()
                setPadding(horizontalPadding, 0, 0, 0)
                addView(searchResultsGrid)
            }
        emojiSearchResultsContainer = searchResultsContainer

        val searchBtn =
            ImageView(baseContext).apply {
                setImageResource(R.drawable.search_48px)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                val buttonPadding = (12f * baseContext.resources.displayMetrics.density).toInt()
                setPadding(buttonPadding, buttonPadding, buttonPadding, buttonPadding)
                contentDescription = baseContext.getString(R.string.emoji_search_button)
                isClickable = true
                isFocusable = true
                layoutParams =
                    LinearLayout.LayoutParams(
                        minTouchTarget,
                        minTouchTarget
                    )
            }
        this.searchButton = searchBtn

        val backspaceBtn =
            TextView(baseContext).apply {
                text = "⌫"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
                val buttonPadding = (18f * baseContext.resources.displayMetrics.density).toInt()
                setPadding(buttonPadding, 0, buttonPadding, 0)
                contentDescription = baseContext.getString(R.string.emoji_backspace)
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        minTouchTarget
                    )
            }
        this.backspaceButton = backspaceBtn

        val closeBtn =
            TextView(baseContext).apply {
                text = "✕"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, emojiTextSize)
                gravity = Gravity.CENTER
                contentDescription = baseContext.getString(R.string.emoji_picker_close)
                layoutParams =
                    LinearLayout.LayoutParams(
                        minTouchTarget,
                        minTouchTarget
                    )
            }
        this.closeButton = closeBtn

        val btnBar =
            LinearLayout(baseContext).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                val verticalPadding = (basePadding * 0.3f).toInt()
                setPadding(basePadding, verticalPadding, 0, verticalPadding)
                minimumHeight = minTouchTarget

                val spacer =
                    View(baseContext).apply {
                        layoutParams =
                            LinearLayout.LayoutParams(
                                0,
                                0,
                                1f
                            )
                    }
                addView(spacer)
                addView(searchBtn)
                addView(backspaceBtn)
                addView(closeBtn)
            }
        this.closeButtonBar = btnBar

        val searchContainer =
            LinearLayout(baseContext).apply {
                orientation = LinearLayout.VERTICAL
                val horizontalPadding = baseContext.resources.getDimensionPixelSize(R.dimen.keyboard_padding)
                val verticalPadding = baseContext.resources.getDimensionPixelSize(R.dimen.keyboard_padding_vertical)
                setPadding(horizontalPadding, verticalPadding, horizontalPadding, 0)
                addView(
                    searchResultsContainer,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
                addView(
                    searchInputContainer,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        minTouchTarget
                    )
                )
            }
        emojiSearchContainer = searchContainer

        searchCloseBtn.setOnClickListener(searchCloseClickListener)
        searchBtn.setOnClickListener(searchActivateClickListener)
        backspaceBtn.setOnClickListener(backspaceClickListener)
        closeBtn.setOnClickListener(emojiPickerCloseClickListener)
    }

    private fun updateEmojiPickerColors() {
        val theme = themeManager?.currentTheme?.value ?: return

        emojiPickerContainer?.setBackgroundColor(theme.colors.keyboardBackground)
        emojiSearchContainer?.setBackgroundColor(theme.colors.keyboardBackground)
        emojiSearchInputContainer?.setBackgroundColor(theme.colors.suggestionBarBackground)
        emojiSearchResultsContainer?.setBackgroundColor(theme.colors.suggestionBarBackground)
        closeButtonBar?.setBackgroundColor(theme.colors.suggestionBarBackground)

        emojiSearchInput?.setTextColor(theme.colors.suggestionText)
        emojiSearchInput?.setHintTextColor(theme.colors.suggestionText and 0x60FFFFFF)

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val cursorColor = theme.colors.keyTextCharacter
            if (cachedCursorDrawable == null || cachedCursorColor != cursorColor) {
                cachedCursorColor = cursorColor
                cachedCursorDrawable =
                    android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                        setSize(
                            (2 * context.resources.displayMetrics.density).toInt(),
                            ((emojiSearchInput?.textSize ?: 16f) * 1.2f).toInt()
                        )
                        setColor(cursorColor)
                    }
            }
            emojiSearchInput?.textCursorDrawable = cachedCursorDrawable
        }

        searchCloseButton?.setTextColor(theme.colors.keyTextAction)
        searchCloseButton?.setBackgroundColor(theme.colors.keyBackgroundAction)

        searchButton?.setColorFilter(theme.colors.keyTextAction)
        searchButton?.setBackgroundColor(theme.colors.keyBackgroundAction)

        backspaceButton?.setTextColor(theme.colors.keyTextAction)
        backspaceButton?.setBackgroundColor(theme.colors.keyBackgroundAction)

        closeButton?.setTextColor(theme.colors.keyTextAction)
        closeButton?.setBackgroundColor(theme.colors.keyBackgroundAction)
    }

    fun updateAdaptiveDimensions(dimensions: AdaptiveDimensions) {
        adaptiveDimensions = dimensions
        suggestionBarHeightPx = -1
        cacheSuggestionMetrics()
        suggestionBar?.let { bar ->
            val barHeight = effectiveSuggestionBarHeight()
            bar.minimumHeight = barHeight
            (bar.layoutParams as? LinearLayout.LayoutParams)?.let { params ->
                params.height = barHeight
                bar.layoutParams = params
            }
        }
        updateCorrectionStrip()
    }

    /** Height of the correction strip, or 0 where there is none — switched off, or not a cluster board. */
    fun correctionStripHeight(): Int {
        if (!correctionStripEnabled || spellCheckManager?.clusterActive != true) return 0
        val density = context.resources.displayMetrics.density
        return currentLayout?.correctionStripHeightDp?.let { (it * density).toInt() }
            ?: adaptiveDimensions?.correctionStripHeightPx
            ?: (CorrectionStripView.DEFAULT_HEIGHT_DP * density).toInt()
    }

    /** Switch the correction strip on or off; true when the keyboard's height changed with it. */
    fun setCorrectionStripEnabled(enabled: Boolean): Boolean {
        if (isDestroyed || correctionStripEnabled == enabled) return false
        correctionStripEnabled = enabled
        updateCorrectionStrip()
        return true
    }

    fun setCorrectionItems(items: List<com.urik.keyboard.service.CorrectionItem>) {
        if (!isDestroyed) correctionStrip.setItems(items)
    }

    fun setOnCorrectionPickedListener(listener: (id: Long, rival: String?) -> Unit) {
        onCorrectionPicked = listener
    }

    /** Put the strip above the suggestion bar (or take it away) at its present height and look. */
    private fun updateCorrectionStrip() {
        val bar = suggestionBar ?: return
        val column = bar.parent as? LinearLayout ?: return
        val height = correctionStripHeight()
        if (height <= 0) {
            if (correctionStrip.parent != null) {
                (correctionStrip.parent as ViewGroup).removeView(correctionStrip)
                safeMappingPost()
            }
            return
        }
        correctionStrip.setLook(
            CorrectionStripView.Look(
                accent = suggestionAccentColor(),
                background = adaptiveDimensions?.suggestionBgColor
                    ?: themeManager?.currentTheme?.value?.colors?.suggestionBarBackground
                    ?: android.graphics.Color.BLACK,
                typeface = suggestionTypeface(),
                textScale = adaptiveDimensions?.suggestionTextScale ?: 1f
            ),
            height
        )
        val params = correctionStrip.layoutParams
        if (correctionStrip.parent === column && params?.height == height) return
        (correctionStrip.parent as? ViewGroup)?.removeView(correctionStrip)
        column.addView(
            correctionStrip,
            column.indexOfChild(bar),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height)
        )
        safeMappingPost()
    }

    private fun effectiveSuggestionBarHeight(): Int = adaptiveDimensions?.suggestionBarHeightPx
        ?: context.resources.getDimensionPixelSize(R.dimen.minimum_touch_target)

    /**
     * Shows full-screen emoji picker overlay.
     *
     * Hides keyboard view, shows emoji grid with backspace and close buttons.
     * Auto-hidden on keyboard layout change.
     */
    fun showEmojiPicker() {
        if (isDestroyed || isShowingEmojiPicker) return

        hideCandidatesPane()
        setupEmojiPickerViews()

        val baseContext = context
        val themedContext =
            androidx.appcompat.view.ContextThemeWrapper(
                baseContext,
                R.style.Theme_Urik
            )
        val minTouchTarget = baseContext.resources.getDimensionPixelSize(R.dimen.minimum_touch_target)

        val pickerView =
            EmojiPickerView(themedContext).apply {
                layoutParams =
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    )
                setOnEmojiPickedListener(emojiPickedListener)
                recentEmojiProvider?.let { provider ->
                    setRecentEmojiProvider(provider)
                }
            }
        emojiPickerView = pickerView

        val horizontalPadding = baseContext.resources.getDimensionPixelSize(R.dimen.keyboard_padding)
        val verticalPadding = baseContext.resources.getDimensionPixelSize(R.dimen.keyboard_padding_vertical)

        (closeButtonBar?.parent as? ViewGroup)?.removeView(closeButtonBar)

        val container =
            LinearLayout(baseContext).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
                clipChildren = false
                clipToPadding = false
                addView(
                    closeButtonBar,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        minTouchTarget
                    )
                )
                addView(pickerView)
            }
        emojiPickerContainer = container

        isShowingEmojiPicker = true
        findKeyboardView()?.visibility = GONE

        searchScope?.launch {
            emojiSearchManager?.ensureLoaded()
        }

        updateEmojiPickerColors()

        addView(
            container,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )
    }

    fun hideEmojiPicker() {
        if (isDestroyed || !isShowingEmojiPicker) return

        isShowingEmojiPicker = false
        isEmojiSearchActive = false

        emojiPickerContainer?.let { container ->
            removeView(container)
        }

        emojiSearchContainer?.let { searchContainer ->
            removeView(searchContainer)
        }

        emojiPickerView = null
        emojiPickerContainer = null

        emojiSearchInput?.text?.clear()
        emojiSearchResultsContainer?.visibility = GONE
        searchResultsGrid?.removeAllViews()
        emojiSearchInputContainer?.visibility = GONE

        findKeyboardView()?.let { keyboardView ->
            keyboardView.visibility = VISIBLE
            (keyboardView.layoutParams as? LayoutParams)?.let { params ->
                params.gravity = Gravity.NO_GRAVITY
                keyboardView.requestLayout()
            }
            suggestionBar?.let { bar ->
                val barHeight = effectiveSuggestionBarHeight()
                bar.minimumHeight = barHeight
                bar.requestLayout()
            }
            keyboardView.requestLayout()
        }
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val keyboardView = findKeyboardView()

        if (keyboardView != null) {
            keyboardView.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            val keyboardHeight = keyboardView.measuredHeight

            val totalHeight =
                if (isEmojiSearchActive && emojiSearchContainer != null) {
                    emojiSearchContainer!!.measure(
                        widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                    )
                    val searchHeight = emojiSearchContainer!!.measuredHeight

                    if (suggestionBarHeightPx == -1) {
                        suggestionBarHeightPx = effectiveSuggestionBarHeight() + correctionStripHeight()
                    }
                    if (searchOverlapOffsetPx == -1) {
                        searchOverlapOffsetPx = (4 * context.resources.displayMetrics.density).toInt()
                    }

                    val calculatedHeight =
                        searchHeight + keyboardHeight - suggestionBarHeightPx - searchOverlapOffsetPx
                    maxOf(calculatedHeight, keyboardHeight)
                } else {
                    keyboardHeight
                }

            val constrainedHeight = MeasureSpec.makeMeasureSpec(totalHeight, MeasureSpec.EXACTLY)
            super.onMeasure(widthMeasureSpec, constrainedHeight)
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    /**
     * Initializes view with dependencies.
     *
     * Call once after view creation with managed components.
     * Strong references explicitly cleared on cleanup.
     */
    fun initialize(
        layoutManager: KeyboardLayoutManager,
        detector: SwipeDetector,
        spellCheckManager: SpellCheckManager,
        wordLearningEngine: WordLearningEngine,
        themeManager: ThemeManager,
        languageManager: LanguageManager,
        emojiSearchManager: EmojiSearchManager,
        recentEmojiProvider: com.urik.keyboard.service.RecentEmojiProvider
    ) {
        if (isDestroyed) return

        this.keyboardLayoutManager = layoutManager
        this.swipeDetector = detector
        this.spellCheckManager = spellCheckManager
        this.wordLearningEngine = wordLearningEngine
        this.themeManager = themeManager
        this.languageManager = languageManager
        this.emojiSearchManager = emojiSearchManager
        this.recentEmojiProvider = recentEmojiProvider

        detector.setSwipeListener(this)
        setupSwipeOverlay()
        isInitialized = true
    }

    private fun requireInitialized() {
        check(isInitialized) { "SwipeKeyboardView.initialize() must be called before use" }
    }

    fun setOnKeyClickListener(listener: (KeyboardKey) -> Unit) {
        if (!isDestroyed) {
            this.onKeyClickListener = listener
        }
    }

    fun setOnSwipeWordListener(listener: (List<String>) -> Unit) {
        if (!isDestroyed) {
            this.onSwipeWordListener = listener
        }
    }

    fun setOnSuggestionClickListener(listener: (String) -> Unit) {
        if (!isDestroyed) {
            this.onSuggestionClickListener = listener
        }
    }

    fun setOnSuggestionLongPressListener(listener: (String) -> Unit) {
        if (!isDestroyed) {
            this.onSuggestionLongPressListener = listener
        }
    }

    fun setOnEmojiSelectedListener(listener: (String) -> Unit) {
        if (!isDestroyed) {
            this.onEmojiSelected = listener
        }
    }

    fun setOnBackspacePressedListener(listener: () -> Unit) {
        if (!isDestroyed) {
            this.onBackspacePressed = listener
        }
    }

    fun setOnSpacebarCursorMoveListener(listener: (Int) -> Unit) {
        if (!isDestroyed) {
            this.onSpacebarCursorMove = listener
        }
    }

    fun handleSearchInput(key: KeyboardKey): Boolean {
        if (!isEmojiSearchActive) return false

        val searchInput = emojiSearchInput ?: return false
        val editable = searchInput.text ?: return false

        when (key) {
            is KeyboardKey.Character -> {
                editable.append(key.value)
                searchInput.setSelection(editable.length)
                return true
            }

            is KeyboardKey.Action -> {
                when (key.action) {
                    KeyboardKey.ActionType.BACKSPACE -> {
                        if (editable.isNotEmpty()) {
                            editable.delete(editable.length - 1, editable.length)
                            searchInput.setSelection(editable.length)
                        }
                        return true
                    }

                    else -> {
                        return false
                    }
                }
            }

            KeyboardKey.Spacer -> {
                return false
            }

            is KeyboardKey.FlickKey -> {
                return false
            }
        }
    }

    fun setOnBackspaceSwipeDeleteListener(listener: () -> Unit) {
        if (!isDestroyed) {
            this.onBackspaceSwipeDelete = listener
        }
    }

    fun setPopupActive(active: Boolean) {
        popupActive = active
    }

    fun setCursorSpeed(speed: CursorSpeed) {
        if (!isDestroyed) {
            currentCursorSpeed = speed
        }
    }

    private fun insertSuggestionBar() {
        if (isDestroyed) return

        val keyboardView = findKeyboardView() as? LinearLayout ?: return

        suggestionBar?.let { bar ->
            (bar.parent as? ViewGroup)?.removeView(bar)
        }

        val suggestionBarHeight = effectiveSuggestionBarHeight()
        keyboardView.addView(
            suggestionBar,
            0,
            LinearLayout
                .LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    suggestionBarHeight
                ).apply {
                    setMargins(0, 0, 0, 8)
                }
        )

        updateCorrectionStrip()
        keyboardView.requestLayout()
        safeMappingPost()
    }

    fun updateSuggestions(suggestions: List<String>) {
        requireInitialized()
        if (isDestroyed) return
        // A new suggestion set re-selects the best (top) candidate.
        selectedSuggestionIndex = 0
        updateSuggestionBarContent(suggestions)
    }

    /** Move the cluster-candidate highlight (Tab) without rebuilding the bar. */
    fun setSelectedSuggestion(index: Int) {
        selectedSuggestionIndex = index
        applySuggestionHighlights()
    }

    /** Tab: advance the highlight to the next visible candidate (wrapping). Returns the new index, or -1. */
    fun advanceSelection(): Int {
        val n = visibleSuggestionCount
        if (!suggestionSelectionEnabled || n <= 0) return -1
        // The highlight walks the chips as they stand on the line; what it returns is the candidate's
        // place in the LIST, which is what Space and Enter commit by — the two differ once the pinned
        // pairs stand at the end of the line ahead of candidates that did not fit.
        val at = activeSuggestionIndices.indexOf(selectedSuggestionIndex)
        selectedSuggestionIndex = activeSuggestionIndices.getOrNull((at + 1) % n) ?: return -1
        applySuggestionHighlights()
        return selectedSuggestionIndex
    }

    /** Enable/disable the Space-commits-candidate highlight (on for cluster layouts, off otherwise). */
    fun setSuggestionSelectionEnabled(enabled: Boolean) {
        if (suggestionSelectionEnabled == enabled) return
        suggestionSelectionEnabled = enabled
        applySuggestionHighlights()
    }

    private fun applySuggestionHighlights() {
        if (isDestroyed) return
        activeSuggestionViews.forEachIndexed { i, view ->
            view.background =
                if (suggestionSelectionEnabled && activeSuggestionIndices.getOrNull(i) == selectedSuggestionIndex) {
                    suggestionHighlightDrawable()
                } else {
                    null
                }
        }
    }

    private fun suggestionHighlightDrawable(): android.graphics.drawable.Drawable {
        val accent = adaptiveDimensions?.suggestionColor
            ?: themeManager?.currentTheme?.value?.colors?.suggestionText
            ?: android.graphics.Color.YELLOW
        val density = context.resources.displayMetrics.density
        return android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 6f * density
            setStroke((2f * density).toInt(), accent)
            setColor(android.graphics.Color.TRANSPARENT)
        }
    }

    /** Set by the host: opening the expandable pane asks it for the full (tens-of) candidate list. */
    fun setOnExpandRequestedListener(listener: () -> Unit) {
        onExpandRequestedListener = listener
    }

    private fun suggestionAccentColor(): Int = adaptiveDimensions?.suggestionColor
        ?: themeManager?.currentTheme?.value?.colors?.suggestionText
        ?: android.graphics.Color.YELLOW

    private fun chipBorderDrawable(accent: Int, density: Float): android.graphics.drawable.Drawable =
        android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 6f * density
            setStroke((1.5f * density).toInt(), accent)
            setColor(android.graphics.Color.TRANSPARENT)
        }

    private fun suggestionTypeface(): android.graphics.Typeface {
        val family = adaptiveDimensions?.suggestionFont ?: ""
        val weight = adaptiveDimensions?.suggestionWeight
        return if (weight != null && weight > 0) {
            com.urik.keyboard.service.KeyboardFonts.weightedTypeface(context, family, weight)
        } else {
            com.urik.keyboard.service.KeyboardFonts.typeface(context, family)
        }
    }

    /** The bar's ▾ button: detached + restyled each rebuild, re-added before the emoji button when relevant. */
    private fun getOrCreateExpandButton(): TextView {
        val btn = expandButton ?: TextView(context).apply {
            text = "▾"
            gravity = Gravity.CENTER
            contentDescription = "More candidates"
            setOnClickListener { onExpandRequestedListener?.invoke() }
        }
        (btn.parent as? ViewGroup)?.removeView(btn)
        val density = context.resources.displayMetrics.density
        btn.setTextColor(suggestionAccentColor())
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, (suggestionTextSizeSp.takeIf { it > 0 } ?: 18f) * 1.1f)
        val pad = (8 * density).toInt()
        btn.setPadding(pad, 0, pad, 0)
        btn.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.MATCH_PARENT,
            0f
        )
        expandButton = btn
        return btn
    }

    /** The bar's leftmost ✎ chip: opens the edit-word overlay for the composing word. */
    private fun getOrCreateEditChip(): TextView {
        val chip = editChipView ?: TextView(context).apply {
            text = "✎"
            gravity = Gravity.CENTER
            contentDescription = context.getString(R.string.edit_word_chip_description)
            setOnClickListener {
                if (isDestroyed) return@setOnClickListener
                keyboardLayoutManager?.triggerHapticFeedback()
                editChipWord?.let { word -> showEditWordOverlay(word) }
            }
        }
        (chip.parent as? ViewGroup)?.removeView(chip)
        val density = context.resources.displayMetrics.density
        chip.setTextColor(suggestionAccentColor())
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, (suggestionTextSizeSp.takeIf { it > 0 } ?: 18f) * 1.05f)
        val pad = (8 * density).toInt()
        chip.setPadding(pad, 0, pad, 0)
        chip.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.MATCH_PARENT,
            0f
        )
        editChipView = chip
        return chip
    }

    /** Overlay the keyboard with a scrollable flow of every candidate; tap commits, ▴ collapses. */
    fun showCandidatesPane(candidates: List<String>) {
        if (isDestroyed || candidates.isEmpty()) return
        hideCandidatesPane()

        val density = context.resources.displayMetrics.density
        val accent = suggestionAccentColor()
        val bg = adaptiveDimensions?.keyboardBgColor
            ?: themeManager?.currentTheme?.value?.colors?.keyboardBackground
            ?: android.graphics.Color.BLACK
        val textSize = suggestionTextSizeSp.takeIf { it > 0 } ?: 18f
        val typeface = suggestionTypeface()

        val flow = FlowLayout(context).apply {
            horizontalSpacing = (8 * density).toInt()
            verticalSpacing = (8 * density).toInt()
            val p = (10 * density).toInt()
            setPadding(p, p, p, p)
        }
        candidates.forEach { word ->
            val chip = TextView(context).apply {
                text = word
                setTextColor(accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
                setTypeface(typeface)
                maxLines = 1
                val hp = (12 * density).toInt()
                val vp = (8 * density).toInt()
                setPadding(hp, vp, hp, vp)
                background = chipBorderDrawable(accent, density)
                setOnClickListener {
                    hideCandidatesPane()
                    onSuggestionClickListener?.invoke(word)
                }
            }
            flow.addView(chip)
        }

        val scroll = android.widget.ScrollView(context).apply {
            isFillViewport = true
            addView(
                flow,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val collapse = TextView(context).apply {
            text = "▴"
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize * 1.2f)
            gravity = Gravity.CENTER
            contentDescription = "Close candidates"
            val p = (8 * density).toInt()
            setPadding(p, p, p, p)
            setOnClickListener { hideCandidatesPane() }
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(collapse)
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            addView(
                header,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
            addView(
                scroll,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            )
        }
        candidatesPaneContainer = container
        isShowingCandidatesPane = true
        findKeyboardView()?.visibility = GONE
        addView(container, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun hideCandidatesPane() {
        if (!isShowingCandidatesPane && candidatesPaneContainer == null) return
        isShowingCandidatesPane = false
        candidatesPaneContainer?.let { removeView(it) }
        candidatesPaneContainer = null
        if (!isDestroyed) {
            findKeyboardView()?.visibility = VISIBLE
            requestLayout()
        }
    }

    fun showDegradedIndicator(degraded: Boolean) {
        if (!isInitialized || isDestroyed) return
        val indicator = getOrCreateDegradedIndicator()
        if (degraded) {
            // Detach-first: after a keyboard rebuild the cached indicator is still a child of the
            // OLD bar — a bare parent==null guard then skips the add (invisible indicator), and a
            // bare addView throws "child already has a parent" (the Fold 5 dictation crash).
            if (indicator.parent !== suggestionBar) {
                (indicator.parent as? ViewGroup)?.removeView(indicator)
                suggestionBar?.addView(indicator, 0)
            }
            indicator.visibility = VISIBLE
        } else {
            indicator.visibility = GONE
        }
    }

    /** Voice-input state in the suggestion strip ("Listening…", "Transcribing…"); null hides it. */
    fun showVoiceIndicator(text: String?) {
        if (!isInitialized || isDestroyed) return
        val indicator = getOrCreateVoiceIndicator()
        if (text != null) {
            indicator.text = text
            if (indicator.parent !== suggestionBar) {
                (indicator.parent as? ViewGroup)?.removeView(indicator)
                suggestionBar?.addView(indicator, 0)
            }
            indicator.visibility = VISIBLE
        } else {
            indicator.visibility = GONE
        }
    }

    private fun updateSuggestionBarContent(suggestions: List<String> = emptyList()) {
        if (isDestroyed) return

        if (isShowingAutofillSuggestions) return

        suggestionBar?.let { bar ->
            val emojiBtn = emojiButton

            returnSuggestionViewsToPool()

            bar.removeAllViews()

            // Detach-first: after a keyboard rebuild these cached indicators can still be children
            // of the PREVIOUS bar — adding them bare crashed the IME ("child already has a parent")
            // on every Samsung dictation sentence (Samsung restarts input after each commit, which
            // rebuilds the keyboard while the voice indicator is visible).
            degradedIndicatorView?.let { indicator ->
                if (indicator.visibility == VISIBLE) {
                    (indicator.parent as? ViewGroup)?.removeView(indicator)
                    bar.addView(indicator, 0)
                }
            }

            voiceIndicatorView?.let { indicator ->
                if (indicator.visibility == VISIBLE) {
                    (indicator.parent as? ViewGroup)?.removeView(indicator)
                    bar.addView(indicator, 0)
                }
            }

            // The ✎ chip opens the edit-word overlay for the composing (underlined) word. It shows whenever
            // a word is composing — even with zero candidates, which is exactly when manual editing is the
            // only correction path. The word is CAPTURED AT RENDER TIME and carried by the chip: resolving
            // it at tap time from the live composing state raced with state invalidation and made the tap
            // a silent no-op.
            val chipWord = editChipWordProvider?.invoke()?.takeIf { it.isNotEmpty() }
            editChipWord = chipWord
            if (chipWord != null) {
                bar.addView(getOrCreateEditChip())
            }

            // After a dictation the bar is the review strip — until a word starts composing (typing, or a
            // tap into ordinary text), which brings the candidates back.
            val review = voiceReview
            if (chipWord == null && review != null) {
                populateVoiceReview(bar, review)
                expandButton?.let { (it.parent as? ViewGroup)?.removeView(it) }
                emojiBtn?.let { btn ->
                    (btn.parent as? ViewGroup)?.removeView(btn)
                    bar.addView(btn)
                }
                return@let
            }

            // The ▾ is created HERE, before the candidates are laid out, so populateSuggestions can
            // reserve its REAL width instead of a guess. It stays unattached until the addView below.
            //
            // It is no longer gated on suggestionSelectionEnabled. That flag is published to the view
            // asynchronously (onClusterBands at keyboard build, the layout-language collector) and
            // setSuggestionSelectionEnabled only re-applies the HIGHLIGHT — it never re-renders the bar —
            // so a render that preceded the flag would carry no arrow until the next rebuild. The pane is
            // board-agnostic anyway (expandedClusterCandidates re-queries for a typed word and falls back
            // to the pending row), so the arrow belongs wherever there are candidates at all.
            val expandBtn = if (suggestions.isNotEmpty()) getOrCreateExpandButton() else null

            if (suggestions.isNotEmpty()) {
                populateSuggestions(bar, suggestions, expandBtn)
            } else {
                val spacer =
                    View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    }
                bar.addView(spacer)
            }

            // The ▾ expand button (open the many-candidates pane) sits just left of the emoji button,
            // whenever there are candidates to expand to.
            if (expandBtn != null) {
                bar.addView(expandBtn)
            } else {
                expandButton?.let { (it.parent as? ViewGroup)?.removeView(it) }
            }

            emojiBtn?.let { btn ->
                if (btn.parent != null) {
                    (btn.parent as? ViewGroup)?.removeView(btn)
                }
                bar.addView(btn)
            }
        }
    }

    /**
     * A size in sp as the px a TextView will actually render it at — i.e. through the user's system font
     * scale, exactly as `setTextSize(COMPLEX_UNIT_SP, …)` does it.
     *
     * The candidate fit loop used to measure with `sp * density`, which silently ignores that scale. At a
     * 150 % system font size every candidate measured a third narrower than it drew, so the bar admitted
     * more chips than fit: the row overflowed, the weighted spacer collapsed to zero, and the ▾ expand
     * button — the last child — was laid out just past the bar's right edge and clipped away (observed on
     * device: bar 2010 px wide, ▾ at 2010..2074). The long-tail pane was then unreachable.
     */
    private fun spToPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics)

    private fun cacheSuggestionMetrics() {
        val density = context.resources.displayMetrics.density
        suggestionTextSizeSp = calculateResponsiveSuggestionTextSize()
        suggestionDividerMargin = context.resources.getDimensionPixelSize(R.dimen.key_margin_horizontal) / 2
        suggestionDividerWidth = density.toInt() + suggestionDividerMargin * 2
        suggestionMaxPadding = (suggestionTextSizeSp * density * 1.2f).toInt()
        suggestionMinPadding = (4 * density).toInt()
        suggestionVerticalPadding = (suggestionTextSizeSp * density * 0.65f).toInt()
        suggestionMeasurePaint.textSize = spToPx(suggestionTextSizeSp)
        suggestionMeasurePaint.typeface = android.graphics.Typeface.DEFAULT
        suggestionMeasurePaint.letterSpacing = 0f
    }

    private fun populateSuggestions(bar: LinearLayout, suggestions: List<String>, expandBtn: View?) {
        // FUTO-style candidate line: lay candidates out at their natural width, left to right, showing as
        // many as fit in the bar (reserving room for the ✎ chip and the ▾ + emoji buttons). Tab cycles these.
        val density = context.resources.displayMetrics.density
        val emojiWidth = if (!emojiButtonEnabled) 0 else reservedBarButtonWidth(emojiButton)
        val expandWidth = reservedBarButtonWidth(expandBtn)
        // What already stands at the left of the line: the dictation and warning signs, the ✎ chip.
        val leadingWidth = listOf(degradedIndicatorView, voiceIndicatorView, editChipView)
            .filter { it?.parent === bar }
            .sumOf { reservedBarButtonWidth(it) }
        val barWidth = (bar.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels) -
            bar.paddingLeft - bar.paddingRight
        val available = (barWidth - emojiWidth - expandWidth - leadingWidth)
            .coerceAtLeast((100 * density).toInt())

        val suggestionTextColor =
            adaptiveDimensions?.suggestionColor ?: themeManager!!.currentTheme.value.colors.suggestionText
        val suggestionScale = adaptiveDimensions?.suggestionTextScale ?: 1f
        val tf = suggestionTypeface()
        val chipHPad = (12 * density).toInt()
        val chipGap = (6 * density).toInt()
        val isRtl = currentLayout?.isRTL == true

        suggestionMeasurePaint.letterSpacing = 0f
        suggestionMeasurePaint.textSize = spToPx(suggestionTextSizeSp * suggestionScale)
        suggestionMeasurePaint.typeface = tf

        // Which candidates the line shows: all of them in order while they fit; otherwise the bracket and
        // quotation pairs of the custom row keep the end of the line (CustomSuggestionRow.layOut).
        val widths = suggestions.map {
            // Rounded up, as the TextView does it: nothing else is kept free for a rounding error.
            (kotlin.math.ceil(suggestionMeasurePaint.measureText(it)).toInt() + chipHPad * 2).coerceAtMost(available)
        }
        val order = com.urik.keyboard.service.CustomSuggestionRow.layOut(suggestions, widths, available, chipGap)
        activeSuggestionIndices.clear()
        var shown = 0
        for (listIndex in order) {
            if (isDestroyed) break
            val suggestion = suggestions[listIndex]
            activeSuggestionIndices.add(listIndex)

            val btn = getOrCreateSuggestionView()
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, suggestionTextSizeSp * suggestionScale)
            btn.setTextColor(suggestionTextColor)
            btn.textDirection = if (isRtl) TEXT_DIRECTION_RTL else TEXT_DIRECTION_LTR
            btn.maxLines = 1
            btn.isSingleLine = true
            btn.letterSpacing = 0f
            btn.ellipsize = android.text.TextUtils.TruncateAt.END
            btn.maxWidth = available
            btn.typeface = tf
            btn.gravity = Gravity.CENTER
            btn.setPadding(chipHPad, suggestionVerticalPadding, chipHPad, suggestionVerticalPadding)
            btn.text = suggestion
            btn.contentDescription = context.getString(R.string.ime_prediction_description, suggestion)
            ViewCompat.setAccessibilityDelegate(
                btn,
                object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.roleDescription = context.getString(R.string.suggestion_role)
                    }
                }
            )
            btn.setTag(R.id.suggestion_text, suggestion)
            btn.setOnClickListener(suggestionClickListener)
            btn.setOnLongClickListener(suggestionLongClickListener)
            activeSuggestionViews.add(btn)

            val lp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, 0f)
            if (shown > 0) lp.marginStart = chipGap
            bar.addView(btn, lp)
            shown++
        }
        visibleSuggestionCount = shown
        if (selectedSuggestionIndex >= 0 && selectedSuggestionIndex !in activeSuggestionIndices) {
            selectedSuggestionIndex = 0
        }
        // Left-align the chips; the weighted spacer pushes the ▾ + emoji buttons to the right edge.
        bar.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        })
        applySuggestionHighlights()
    }

    /**
     * The width a fixed item of the bar (✎ / ▾ / emoji / the signs) will REALLY take. They are WRAP_CONTENT
     * TextViews whose glyph and padding scale with the suggestion-text-size knob, so the old flat 40 dp
     * reserve under-counted them on a large-text look and the row was budgeted too generously. Measure,
     * never guess — and no floor either: 40 dp for a ▾ of 21 dp, with 16 dp kept free beside it, left out
     * candidates that had room (白い熊, 2027-01-01).
     *
     * (This alone did not cause the vanishing ▾ — see [spToPx] for that — but an under-counted reserve
     * is the same class of defect and makes the row overflow that much easier.)
     */
    private fun reservedBarButtonWidth(view: View?): Int {
        if (view == null || view.visibility == GONE) return 0
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        view.measure(unspecified, unspecified)
        val lp = view.layoutParams as? ViewGroup.MarginLayoutParams
        val margins = (lp?.marginStart ?: 0) + (lp?.marginEnd ?: 0)
        return view.measuredWidth + margins
    }

    private data class SuggestionFit(
        val horizontalPadding: Int,
        val letterSpacing: Float,
        val ellipsize: android.text.TextUtils.TruncateAt?
    )

    private fun fitSuggestionText(
        paint: android.text.TextPaint,
        text: String,
        cellWidth: Int,
        maxPadding: Int,
        minPadding: Int,
        isCenterCandidate: Boolean = false
    ): SuggestionFit {
        if (text.isEmpty() || cellWidth <= 0) return SuggestionFit(maxPadding, 0f, null)

        paint.letterSpacing = 0f
        val textWidth = paint.measureText(text)

        if (textWidth <= cellWidth - maxPadding * 2) {
            return SuggestionFit(maxPadding, 0f, null)
        }

        if (textWidth <= cellWidth - minPadding * 2) {
            val neededPadding = ((cellWidth - textWidth) / 2).toInt()
            return SuggestionFit(neededPadding, 0f, null)
        }

        val availableAtMinPad = cellWidth - minPadding * 2
        val minSpacing = if (isCenterCandidate) MIN_LETTER_SPACING_CENTER else MIN_LETTER_SPACING_PERIPHERAL
        val gaps = (text.length - 1).coerceAtLeast(1)
        val neededSpacing = (availableAtMinPad - textWidth) / (paint.textSize * gaps)
        val clamped = neededSpacing.coerceIn(minSpacing, 0f)

        paint.letterSpacing = clamped
        val verifiedWidth = paint.measureText(text)
        paint.letterSpacing = 0f

        if (verifiedWidth <= availableAtMinPad) return SuggestionFit(minPadding, clamped, null)

        return SuggestionFit(minPadding, minSpacing, android.text.TextUtils.TruncateAt.MIDDLE)
    }

    private fun getOrCreateSuggestionView(): TextView = if (suggestionViewPool.isNotEmpty()) {
        suggestionViewPool.removeAt(suggestionViewPool.size - 1)
    } else {
        TextView(context)
    }

    private fun getOrCreateDividerView(): View = if (dividerViewPool.isNotEmpty()) {
        dividerViewPool.removeAt(dividerViewPool.size - 1)
    } else {
        View(context)
    }

    private fun returnSuggestionViewsToPool() {
        suggestionBar?.let { bar ->
            activeSuggestionViews.forEach { view ->
                view.setOnClickListener(null)
                view.setOnLongClickListener(null)
                view.letterSpacing = 0f
                view.ellipsize = null
                view.background = null
                if (suggestionViewPool.size < 10) {
                    suggestionViewPool.add(view)
                }
            }
            activeSuggestionViews.clear()
            activeSuggestionIndices.clear()

            activeDividerViews.forEach { view ->
                if (dividerViewPool.size < 10) {
                    dividerViewPool.add(view)
                }
            }
            activeDividerViews.clear()
        }
    }

    private fun flushInFlightGestureState() {
        gestureHandler.cancel()
        isSwipeActive = false
        hasTouchStart = false
        swipeOverlay.endSwipe()

        val now = System.currentTimeMillis()
        val cancelEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        try {
            swipeDetector?.handleTouchEvent(cancelEvent) { x, y -> layoutEngine.findKeyAt(x, y) }
        } finally {
            cancelEvent.recycle()
        }
    }

    /**
     * The unified edit-word overlay: ✕ cancel | 🗑 remove-from-prediction | the editable word with a
     * drawn caret | ✓ commit. It replaces both the old full-screen removal confirmation and the missing
     * word-edit affordance. The buffer is rendered manually (no EditText — the IME window can't take
     * input focus from itself); the service routes key presses into it via [editWordInsert] /
     * [editWordBackspace], and a tap on the text moves the caret.
     */
    /**
     * [original] (a dictated word replaced automatically by an earlier correction) shows as a fixed
     * "original →" before the editable word, with ↺ to put it back.
     */
    fun showEditWordOverlay(
        word: String,
        canExtendLeft: Boolean = false,
        canExtendRight: Boolean = false,
        original: String? = null
    ) {
        if (isDestroyed || word.isEmpty()) return
        hideEditWordOverlay()
        flushInFlightGestureState()

        editWordOriginal = word
        editWordBuffer.setLength(0)
        editWordBuffer.append(word)
        editWordCursor = word.length

        val density = context.resources.displayMetrics.density
        val accent = suggestionAccentColor()
        val textColor = adaptiveDimensions?.suggestionColor
            ?: themeManager?.currentTheme?.value?.colors?.suggestionText
            ?: android.graphics.Color.WHITE
        val bg = adaptiveDimensions?.suggestionBgColor
            ?: themeManager?.currentTheme?.value?.colors?.suggestionBarBackground
            ?: android.graphics.Color.BLACK
        val textSize = suggestionTextSizeSp.takeIf { it > 0 } ?: 18f
        val minTouchTarget = context.resources.getDimensionPixelSize(R.dimen.minimum_touch_target)
        val overlayHeight = (suggestionBar?.height?.takeIf { it > 0 } ?: minTouchTarget)
            .coerceAtLeast(minTouchTarget)
        val pad = (10 * density).toInt()

        fun overlayButton(glyph: String, descRes: Int, color: Int, onTap: () -> Unit) =
            TextView(context).apply {
                text = glyph
                gravity = Gravity.CENTER
                contentDescription = context.getString(descRes)
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize * 1.05f)
                setPadding(pad, 0, pad, 0)
                setOnClickListener {
                    if (isDestroyed) return@setOnClickListener
                    keyboardLayoutManager?.triggerHapticFeedback()
                    onTap()
                }
            }

        val overlay = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bg)
            elevation = 8f * density
            isClickable = true

            addView(
                overlayButton("✕", R.string.edit_word_cancel_description, textColor) { hideEditWordOverlay() },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
            )
            addView(
                overlayButton("", R.string.edit_word_remove_description, textColor) {
                    val target = editWordOriginal
                    hideEditWordOverlay()
                    if (target != null && !isDestroyed) onSuggestionLongPressListener?.invoke(target)
                }.apply {
                    val trash = ContextCompat.getDrawable(context, R.drawable.ic_trash_outline)
                    trash?.setTint(accent)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(trash, null, null, null)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
            )

            if (canExtendLeft) {
                addView(
                    overlayButton("◂", R.string.edit_word_extend_left, accent) { onEditWordExtendListener?.invoke(-1) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
                )
            }

            if (original != null) {
                addView(
                    TextView(context).apply {
                        text = "$original →"
                        gravity = Gravity.CENTER_VERTICAL
                        maxLines = 1
                        setTextColor(textColor)
                        alpha = 0.6f
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
                        typeface = suggestionTypeface()
                        setPadding(pad, 0, 0, 0)
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
                )
            }

            val textView = TextView(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
                typeface = suggestionTypeface()
                maxLines = 1
                setPadding(pad, 0, pad, 0)
                setOnTouchListener { v, ev ->
                    if (ev.actionMasked == MotionEvent.ACTION_UP) {
                        // Held on a character: show what it is (the character card), and leave the caret alone.
                        val held = ev.eventTime - ev.downTime >= android.view.ViewConfiguration.getLongPressTimeout()
                        if (!held || !inspectEditWordCharacterAt(ev.x)) moveEditWordCursorTo(ev.x)
                        v.performClick()
                    }
                    true
                }
            }
            editWordTextView = textView
            addView(
                textView,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            )

            if (canExtendRight) {
                addView(
                    overlayButton("▸", R.string.edit_word_extend_right, accent) { onEditWordExtendListener?.invoke(+1) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
                )
            }

            if (original != null) {
                addView(
                    overlayButton("↺", R.string.edit_word_revert_description, accent) {
                        // Put the recognised word back: committed like any correction, so the review records
                        // that this recognition was right and stops replacing it.
                        editWordBuffer.setLength(0)
                        editWordBuffer.append(original)
                        editWordCursor = original.length
                        editWordCommit()
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
                )
            }

            addView(
                overlayButton("✓", R.string.edit_word_commit_description, accent) { editWordCommit() }.apply {
                    setOnLongClickListener {
                        if (isDestroyed) return@setOnLongClickListener false
                        keyboardLayoutManager?.triggerHapticFeedback()
                        editWordCommit(learn = false)
                        true
                    }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
            )
        }

        editWordOverlay = overlay
        addView(
            overlay,
            // Over the suggestion bar: the correction strip above it stays in reach.
            LayoutParams(LayoutParams.MATCH_PARENT, overlayHeight, Gravity.TOP).apply {
                topMargin = correctionStripHeight()
            }
        )
        renderEditWordText()
    }

    fun hideEditWordOverlay() {
        editWordOverlay?.let { removeView(it) }
        editWordOverlay = null
        editWordTextView = null
        editWordOriginal = null
        editWordBuffer.setLength(0)
        editWordCursor = 0
    }

    val isEditWordOverlayVisible: Boolean get() = editWordOverlay != null

    /** Insert key input at the caret (the service routes letters/space here while the overlay is open). */
    fun editWordInsert(text: String) {
        if (editWordOverlay == null || text.isEmpty()) return
        editWordBuffer.insert(editWordCursor, text)
        editWordCursor += text.length
        renderEditWordText()
    }

    fun editWordBackspace() {
        if (editWordOverlay == null || editWordCursor == 0) return
        editWordBuffer.deleteCharAt(editWordCursor - 1)
        editWordCursor--
        renderEditWordText()
    }

    fun editWordCommit(learn: Boolean = true) {
        if (editWordOverlay == null) return
        val edited = editWordBuffer.toString()
        editWordCommittedOriginal = editWordOriginal
        editWordCommitLearns = learn
        hideEditWordOverlay()
        if (edited.isNotEmpty() && !isDestroyed) {
            onEditWordCommitListener?.invoke(edited)
        }
    }

    /**
     * Draws the overlay caret as a thin 2 dp bar. A caret GLYPH ("│") has a full character advance in
     * the font, which rendered as a phantom space between the word and a thin line — this span replaces
     * the placeholder character with a fixed-width drawn bar instead.
     */
    private class CaretSpan(private val color: Int, private val widthPx: Int) :
        android.text.style.ReplacementSpan() {
        override fun getSize(
            paint: android.graphics.Paint,
            text: CharSequence?,
            start: Int,
            end: Int,
            fm: android.graphics.Paint.FontMetricsInt?
        ): Int {
            fm?.let {
                val pfm = paint.fontMetricsInt
                it.ascent = pfm.ascent
                it.descent = pfm.descent
                it.top = pfm.top
                it.bottom = pfm.bottom
            }
            return widthPx
        }

        override fun draw(
            canvas: android.graphics.Canvas,
            text: CharSequence?,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: android.graphics.Paint
        ) {
            val oldColor = paint.color
            paint.color = color
            val ascent = paint.fontMetrics.ascent
            val descent = paint.fontMetrics.descent
            canvas.drawRect(x, y + ascent, x + widthPx, y + descent, paint)
            paint.color = oldColor
        }
    }

    private fun renderEditWordText() {
        val tv = editWordTextView ?: return
        val density = context.resources.displayMetrics.density
        val sb = android.text.SpannableStringBuilder()
        sb.append(editWordBuffer, 0, editWordCursor)
        val caretStart = sb.length
        sb.append("│")
        sb.setSpan(
            CaretSpan(suggestionAccentColor(), (2 * density).toInt().coerceAtLeast(2)),
            caretStart,
            caretStart + 1,
            android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        sb.append(editWordBuffer, editWordCursor, editWordBuffer.length)
        tv.text = sb
    }

    private fun moveEditWordCursorTo(x: Float) {
        val tv = editWordTextView ?: return
        val layout = tv.layout ?: return
        val offset = layout.getOffsetForHorizontal(0, x - tv.totalPaddingLeft + tv.scrollX)
        // The rendered string contains the caret glyph at [editWordCursor]; offsets past it are shifted by 1.
        editWordCursor = (if (offset > editWordCursor) offset - 1 else offset)
            .coerceIn(0, editWordBuffer.length)
        renderEditWordText()
    }

    /** Raise the held character card for the character of the edited word under [x]. False = none there. */
    private fun inspectEditWordCharacterAt(x: Float): Boolean {
        val tv = editWordTextView ?: return false
        val layout = tv.layout ?: return false
        val manager = keyboardLayoutManager ?: return false
        if (editWordBuffer.isEmpty()) return false
        val offset = layout.getOffsetForHorizontal(0, x - tv.totalPaddingLeft + tv.scrollX)
        // The rendered string contains the caret glyph at [editWordCursor]; offsets past it are shifted by 1.
        val index = (if (offset > editWordCursor) offset - 1 else offset).coerceIn(0, editWordBuffer.length - 1)
        val word = editWordBuffer.toString()
        val start = if (Character.isLowSurrogate(word[index]) && index > 0) index - 1 else index
        val text = word.substring(start, word.offsetByCodePoints(start, 1))
        manager.triggerHapticFeedback()
        manager.inspectCharacter(text, this)
        return true
    }

    private fun isTouchInEditWordOverlay(x: Float, y: Float): Boolean {
        val overlay = editWordOverlay ?: return false
        return y >= overlay.top && y < overlay.bottom && x >= overlay.left && x < overlay.right
    }

    /** The word the ✎ chip edits, or null to hide the chip; evaluated on each bar render. */
    /**
     * Show (or with null, remove) the dictation review strip: ✕ (close without learning) | every dictated
     * word, the marked ones coloured | ✓ (accept — the words left standing are right).
     */
    fun setVoiceReview(review: VoiceReview?) {
        if (isDestroyed) return
        if (review == null && voiceReview == null) return
        voiceReview = review
        if (!isInitialized || isShowingAutofillSuggestions) return
        updateSuggestionBarContent(emptyList())
    }

    /** Show or hide the 😊 emoji button at the right end of the suggestion bar. */
    fun setEmojiButtonEnabled(enabled: Boolean) {
        if (emojiButtonEnabled == enabled) return
        emojiButtonEnabled = enabled
        if (!isShowingAutofillSuggestions) emojiButton?.visibility = if (enabled) VISIBLE else GONE
    }

    fun setOnVoiceReviewActionListener(listener: (VoiceReviewAction) -> Unit) {
        onVoiceReviewActionListener = listener
    }

    fun setOnEditWordExtendListener(listener: (Int) -> Unit) {
        onEditWordExtendListener = listener
    }

    private fun populateVoiceReview(bar: LinearLayout, review: VoiceReview) {
        val density = context.resources.displayMetrics.density
        val textColor = adaptiveDimensions?.suggestionColor
            ?: themeManager?.currentTheme?.value?.colors?.suggestionText
            ?: android.graphics.Color.WHITE
        val textSize = (suggestionTextSizeSp.takeIf { it > 0 } ?: 18f) * (adaptiveDimensions?.suggestionTextScale ?: 1f)
        val tf = suggestionTypeface()
        val pad = (10 * density).toInt()

        fun chip(label: String, color: Int, description: String, action: VoiceReviewAction): TextView =
            TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                isSingleLine = true
                typeface = tf
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
                setPadding(pad, 0, pad, 0)
                contentDescription = description
                setOnClickListener {
                    if (isDestroyed) return@setOnClickListener
                    keyboardLayoutManager?.triggerHapticFeedback()
                    onVoiceReviewActionListener?.invoke(action)
                }
            }

        val fixed = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
        bar.addView(
            chip("✕", textColor, context.getString(R.string.voice_review_discard), VoiceReviewAction.Discard),
            LinearLayout.LayoutParams(fixed)
        )

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for (word in review.words) {
            val color = when (word.mark) {
                // Settable per keyboard in the kxkb UI page (Rows → Suggestion bar); null = the default.
                VoiceReviewMark.LOW_CONFIDENCE ->
                    adaptiveDimensions?.voiceMarkUnsureColor ?: VoiceReviewColors.UNSURE
                VoiceReviewMark.UNKNOWN_WORD ->
                    adaptiveDimensions?.voiceMarkUnknownColor ?: VoiceReviewColors.UNKNOWN
                VoiceReviewMark.KNOWN_MISRECOGNITION ->
                    adaptiveDimensions?.voiceMarkReplacedColor ?: VoiceReviewColors.REPLACED
                VoiceReviewMark.NONE -> textColor
            }
            val label = word.alternative?.let { "${word.label} → $it" } ?: word.label
            row.addView(
                chip(label, color, label, VoiceReviewAction.Word(word.fieldPosition)),
                LinearLayout.LayoutParams(fixed)
            )
        }
        val scroller = android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        }
        bar.addView(scroller, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        bar.addView(
            chip("✓", suggestionAccentColor(), context.getString(R.string.voice_review_accept), VoiceReviewAction.Accept),
            LinearLayout.LayoutParams(fixed)
        )
    }

    fun setEditChipWordProvider(provider: () -> String?) {
        editChipWordProvider = provider
    }

    fun setOnEditWordCommitListener(listener: (String) -> Unit) {
        onEditWordCommitListener = listener
    }

    private fun calculateResponsiveSuggestionTextSize(): Float {
        val dims = adaptiveDimensions
        val keyHeight = dims?.keyHeightPx
            ?: context.resources.getDimensionPixelSize(R.dimen.key_height)
        val baseTextSize = keyHeight * 0.40f / context.resources.displayMetrics.density
        val minSize = dims?.suggestionTextMinSp ?: 15f
        val maxSize = dims?.suggestionTextMaxSp ?: 19f

        return baseTextSize.coerceIn(minSize, maxSize)
    }

    fun clearSuggestions() {
        if (isDestroyed) return
        if (isShowingAutofillSuggestions) return
        updateSuggestionBarContent(emptyList())
        safeMappingPost()
    }

    fun clearAutofillIfShowing(): Boolean {
        if (isDestroyed || !isShowingAutofillSuggestions) return false
        forceClearAllSuggestions()
        return true
    }

    fun forceClearAllSuggestions() {
        if (isDestroyed) return
        isShowingAutofillSuggestions = false
        autofillIndicatorIcon?.visibility = GONE
        emojiButton?.visibility = if (emojiButtonEnabled) VISIBLE else GONE
        hideCandidatesPane()
        updateSuggestionBarContent(emptyList())
        safeMappingPost()
    }

    fun updateInlineAutofillSuggestions(views: List<View>, showIndicator: Boolean) {
        if (isDestroyed) return

        suggestionBar?.let { bar ->
            returnSuggestionViewsToPool()
            bar.removeAllViews()

            if (views.isEmpty()) {
                isShowingAutofillSuggestions = false
                autofillIndicatorIcon?.visibility = GONE
                emojiButton?.visibility = if (emojiButtonEnabled) VISIBLE else GONE
                updateSuggestionBarContent(emptyList())
                return
            }

            isShowingAutofillSuggestions = true

            emojiButton?.visibility = GONE

            val indicator = getOrCreateAutofillIndicator()
            indicator.visibility = if (showIndicator) VISIBLE else GONE
            (indicator.parent as? ViewGroup)?.removeView(indicator)
            bar.addView(indicator)

            val scrollContent = getOrCreateAutofillScrollContent()
            scrollContent.removeAllViews()

            for (i in views.indices) {
                val view = views[i]
                // An autofill chip is an InlineContentView: a SurfaceView filled by the autofill
                // service's own process, and it does NOT override onMeasure. Inside a
                // HorizontalScrollView children are measured UNSPECIFIED, where View.onMeasure resolves
                // WRAP_CONTENT to the suggested minimum — ZERO — so the chip drew nothing at all while
                // the rest of the bar rendered fine. The framework sets the view's layout params to the
                // actual pixel size of the remote content at inflate time: carry exactly that over.
                val remoteParams = view.layoutParams
                val layoutParams =
                    LinearLayout
                        .LayoutParams(
                            InlineChipSizing.layoutExtent(
                                remoteParams?.width,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ),
                            InlineChipSizing.layoutExtent(
                                remoteParams?.height,
                                LinearLayout.LayoutParams.MATCH_PARENT
                            )
                        ).apply { gravity = Gravity.CENTER_VERTICAL }

                (view.parent as? ViewGroup)?.removeView(view)
                scrollContent.addView(view, layoutParams)

                if (i < views.size - 1) {
                    val divider = getOrCreateDividerView()
                    divider.setBackgroundColor(
                        themeManager!!
                            .currentTheme.value.colors.keyBorder
                    )

                    val dividerParams =
                        LinearLayout
                            .LayoutParams(
                                (1 * context.resources.displayMetrics.density).toInt(),
                                LinearLayout.LayoutParams.MATCH_PARENT
                            ).apply {
                                val margin =
                                    context.resources.getDimensionPixelSize(R.dimen.key_margin_horizontal) / 2
                                marginStart = margin
                                marginEnd = margin
                            }

                    activeDividerViews.add(divider)
                    (divider.parent as? ViewGroup)?.removeView(divider)
                    scrollContent.addView(divider, dividerParams)
                }
            }

            val scrollContainer = getOrCreateAutofillScrollContainer()
            (scrollContainer.parent as? ViewGroup)?.removeView(scrollContainer)
            bar.addView(
                scrollContainer,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            )

            emojiButton?.let { btn ->
                if (btn.parent != null) {
                    (btn.parent as? ViewGroup)?.removeView(btn)
                }
                bar.addView(btn)
            }

            bar.alpha = 0f
            bar
                .animate()
                .alpha(1f)
                .setDuration(150)
                .start()
        }
    }

    private fun getOrCreateAutofillScrollContent(): LinearLayout {
        autofillScrollContent?.let { return it }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            autofillScrollContent = this
        }
    }

    private fun getOrCreateAutofillScrollContainer(): android.widget.HorizontalScrollView {
        autofillScrollContainer?.let { return it }
        return android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            isFillViewport = false
            addView(getOrCreateAutofillScrollContent())
            autofillScrollContainer = this
        }
    }

    private fun getOrCreateAutofillIndicator(): TextView {
        autofillIndicatorIcon?.let { return it }

        return TextView(context).apply {
            val keyDrawable = ContextCompat.getDrawable(context, R.drawable.ic_key)
            keyDrawable?.setTint(
                themeManager!!
                    .currentTheme.value.colors.keyTextAction
            )

            setCompoundDrawablesRelativeWithIntrinsicBounds(keyDrawable, null, null, null)

            val suggestionTextSize = calculateResponsiveSuggestionTextSize()
            val padding = (suggestionTextSize * context.resources.displayMetrics.density * 0.6f).toInt()
            setPadding(padding, padding, padding, padding)

            contentDescription = context.getString(R.string.autofill_indicator_description)

            layoutParams =
                LinearLayout
                    .LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        0f
                    ).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        marginEnd = (4 * context.resources.displayMetrics.density).toInt()
                    }

            autofillIndicatorIcon = this
        }
    }

    private fun getOrCreateVoiceIndicator(): TextView {
        voiceIndicatorView?.let { return it }

        return TextView(context).apply {
            val suggestionTextSize = calculateResponsiveSuggestionTextSize()
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, suggestionTextSize)
            setTextColor(themeManager?.currentTheme?.value?.colors?.suggestionText ?: 0xFFFFFF00.toInt())
            val padding = (suggestionTextSize * context.resources.displayMetrics.density * 0.6f).toInt()
            setPadding(padding, padding, padding, padding)

            layoutParams =
                LinearLayout
                    .LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        0f
                    ).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        marginEnd = (4 * context.resources.displayMetrics.density).toInt()
                    }

            voiceIndicatorView = this
        }
    }

    private fun getOrCreateDegradedIndicator(): TextView {
        degradedIndicatorView?.let { return it }

        return TextView(context).apply {
            val suggestionTextSize = calculateResponsiveSuggestionTextSize()
            val padding = (suggestionTextSize * context.resources.displayMetrics.density * 0.6f).toInt()
            setPadding(padding, padding, padding, padding)

            layoutParams =
                LinearLayout
                    .LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        0f
                    ).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        marginEnd = (4 * context.resources.displayMetrics.density).toInt()
                    }

            degradedIndicatorView = this
        }
    }

    private fun findKeyboardView(): ViewGroup? {
        if (isDestroyed) return null

        val overlayViews =
            setOf(
                swipeOverlay, suggestionBar, emojiPickerContainer, emojiSearchContainer,
                editWordOverlay, candidatesPaneContainer
            )
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child !in overlayViews && child is ViewGroup) {
                return child
            }
        }
        return null
    }

    /**
     * Rebuilds keyboard layout for new mode/state.
     *
     * Auto-hides emoji picker if showing.
     * Preserves existing suggestions if present.
     * Remaps key positions for swipe detection.
     */
    fun updateKeyboard(layout: KeyboardLayout, state: KeyboardState) {
        requireInitialized()
        if (isDestroyed) return

        this.currentLayout = layout
        this.currentState = state
        updateSwipeStateForLayout(layout)

        touchCoordinateTransformer.updateRtlState(layout.isRTL)

        createKeyboardLayout(layout, state)
        safeMappingPost()
    }

    private fun createKeyboardLayout(layout: KeyboardLayout, state: KeyboardState) {
        if (isDestroyed) return

        // The edit-word overlay survives keyboard rebuilds (a shift or mode change rebuilds the layout
        // mid-edit). The purge below keeps only the two topmost persistent overlays, so detach it here
        // and re-attach it after the fresh keyboard child is in.
        val editOverlayToRestore = editWordOverlay?.also { removeView(it) }

        if (isShowingEmojiPicker) {
            hideEmojiPicker()
        }

        clearCollections()

        val existingSuggestions = mutableListOf<String>()
        suggestionBar?.let { bar ->
            for (i in 0 until bar.childCount) {
                val child = bar.getChildAt(i) as? TextView ?: continue
                // ONLY real suggestion chips carry this tag — never the ▾ expand button or the emoji button.
                // Without this filter the rebuild preserved the ▾ as a "suggestion", re-spawning it each time.
                (child.getTag(R.id.suggestion_text) as? String)?.takeIf { it.isNotBlank() }
                    ?.let { existingSuggestions.add(it) }
            }
            (bar.parent as? ViewGroup)?.removeView(bar)
        }
        suggestionBar = null
        // Kept across rebuilds with what it shows: a rebuild happens at every shift.
        (correctionStrip.parent as? ViewGroup)?.removeView(correctionStrip)

        // Keep the two persistent top overlays (swipe trail + resize), rebuild everything below them.
        if (childCount > 2) {
            for (i in childCount - 3 downTo 0) {
                removeViewAt(i)
            }
        }

        val keyboardView = keyboardLayoutManager?.createKeyboardView(layout, state)

        if (keyboardView is ViewGroup) {
            keyboardLayoutManager?.effectiveLayout?.let { effective ->
                currentLayout = effective
                updateSwipeStateForLayout(effective)
            }

            addView(
                keyboardView,
                childCount - 2,
                LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                )
            )

            layoutEngine.buildFromViewGroup(keyboardView, currentLayout!!)

            suggestionBar =
                LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE

                    val basePadding = context.resources.getDimensionPixelSize(R.dimen.key_margin_horizontal)
                    val verticalPadding = (basePadding * 0.3f).toInt()
                    setPadding(basePadding, verticalPadding, 0, verticalPadding)

                    val minTouchTarget = context.resources.getDimensionPixelSize(R.dimen.minimum_touch_target)
                    minimumHeight = minTouchTarget
                    setBackgroundColor(
                        adaptiveDimensions?.suggestionBgColor
                            ?: themeManager!!.currentTheme.value.colors.suggestionBarBackground
                    )

                    emojiButton =
                        TextView(context).apply {
                            val emojiDrawable = ContextCompat.getDrawable(context, R.drawable.ic_emoji)
                            emojiDrawable?.setTint(
                                themeManager!!
                                    .currentTheme.value.colors.keyTextAction
                            )

                            setCompoundDrawablesRelativeWithIntrinsicBounds(emojiDrawable, null, null, null)

                            val emojiTextSize = calculateResponsiveSuggestionTextSize()

                            val padding = (emojiTextSize * context.resources.displayMetrics.density * 0.8f).toInt()
                            setPadding(padding, padding, padding, padding)
                            setBackgroundColor(
                                themeManager!!
                                    .currentTheme.value.colors.keyBackgroundAction
                            )

                            contentDescription = context.getString(R.string.action_emoji)

                            setOnClickListener(emojiButtonClickListener)
                            visibility = if (emojiButtonEnabled) VISIBLE else GONE

                            layoutParams =
                                LinearLayout
                                    .LayoutParams(
                                        LinearLayout.LayoutParams.WRAP_CONTENT,
                                        LinearLayout.LayoutParams.WRAP_CONTENT,
                                        0f
                                    ).apply {
                                        gravity = Gravity.END
                                        marginStart =
                                            context.resources.getDimensionPixelSize(R.dimen.key_margin_horizontal)
                                    }
                        }

                    addView(emojiButton)
                }

            cacheSuggestionMetrics()
            insertSuggestionBar()

            if (existingSuggestions.isNotEmpty()) {
                updateSuggestions(existingSuggestions)
            } else {
                updateSuggestionBarContent()
            }

            // Back under the swipe-trail/resize overlays, above everything rebuilt.
            editOverlayToRestore?.let { addView(it, childCount - 2, it.layoutParams) }

            post {
                requestLayout()
                post {
                    if (!isDestroyed) {
                        mapKeyPositions()
                    }
                }
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (w != lastMappedWidth || h != lastMappedHeight)) {
            lastMappedWidth = w
            lastMappedHeight = h
            post {
                if (!isDestroyed && isAttachedToWindow) {
                    mapKeyPositions()
                }
            }
        }
    }

    private fun safeMappingPost() {
        if (!isDestroyed && isAttachedToWindow && viewTreeObserver.isAlive) {
            viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
        }
    }

    private fun mapKeyPositions() {
        if (isDestroyed || layoutEngine.keyViews.isEmpty()) return

        val rawPositions = mutableMapOf<Button, Rect>()
        layoutEngine.keyViews.forEach { button ->
            if (isDestroyed) return@forEach
            button.getLocationInWindow(cachedLocationArray)
            this.getLocationInWindow(cachedParentLocationArray)
            val localX = cachedLocationArray[0] - cachedParentLocationArray[0]
            val localY = cachedLocationArray[1] - cachedParentLocationArray[1]
            rawPositions[button] = Rect(localX, localY, localX + button.width, localY + button.height)
        }
        layoutEngine.applyPositions(rawPositions, width, height)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!isDestroyed && !isTouchInEditWordOverlay(ev.x, ev.y) &&
            (gestureHandler.isActive || isSwipeActive || spaceMenuColumns != null)
        ) {
            return onTouchEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (isDestroyed) return false

        if (isTouchInEditWordOverlay(ev.x, ev.y)) {
            return false
        }

        if (isTouchInEmojiPicker(ev.x, ev.y)) {
            return false
        }

        if (isTouchInSuggestionBar(ev.x, ev.y)) {
            return false
        }

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                touchStartPoint.set(ev.x, ev.y)
                hasTouchStart = true
                touchStartTime = System.currentTimeMillis()
                isSwipeActive = false
                gestureHandler.cancel()

                val key = layoutEngine.findKeyAt(ev.x, ev.y)
                touchDownKey = key
                gestureHandler.handleDown(key as? KeyboardKey.Action, ev.x, ev.y)

                swipeDetector?.handleTouchEvent(ev) { x, y -> layoutEngine.findKeyAt(x, y) }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                // Any slide that starts on the space bar opens the layout/language menu (handled from here on
                // in onTouchEvent). A plain tap on space (no slide) still types a space.
                if (spaceMenuColumns == null && !gestureHandler.isActive && !popupActive &&
                    (touchDownKey as? KeyboardKey.Action)?.action == KeyboardKey.ActionType.SPACE
                ) {
                    val dx = ev.x - touchStartPoint.x
                    val dy = ev.y - touchStartPoint.y
                    val threshold =
                        (adaptiveDimensions?.gestureThresholdDp ?: 20f) * resources.displayMetrics.density
                    if (kotlin.math.sqrt(dx * dx + dy * dy) > threshold) {
                        if (openSpaceMenu(ev.x, ev.y)) {
                            parent?.requestDisallowInterceptTouchEvent(true)
                            keyboardLayoutManager?.cancelAllPendingCallbacks()
                            keyboardLayoutManager?.triggerHapticFeedback()
                            return true
                        }
                    }
                }
                if (!gestureHandler.isActive && !popupActive) {
                    val justActivated = gestureHandler.handleMove(ev.x, ev.y)
                    if (justActivated) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        keyboardLayoutManager?.cancelAllPendingCallbacks()
                        keyboardLayoutManager?.stopAcceleratedBackspace()
                        keyboardLayoutManager?.dismissVariationPopup()
                        keyboardLayoutManager?.triggerHapticFeedback()
                        return true
                    }
                }

                if (gestureHandler.isActive) {
                    gestureHandler.handleMove(ev.x, ev.y)
                    return true
                }

                if (popupActive) {
                    return false
                }

                val isSwipe = swipeDetector?.handleTouchEvent(ev) { x, y -> layoutEngine.findKeyAt(x, y) } ?: false

                if (isSwipe && !isSwipeActive) {
                    isSwipeActive = true
                    keyboardLayoutManager?.stopAcceleratedBackspace()
                    return true
                }

                return isSwipeActive
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasGesture = gestureHandler.isActive
                val wasSwipe = isSwipeActive

                if (wasGesture || wasSwipe) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }

                gestureHandler.cancel()
                isSwipeActive = false
                hasTouchStart = false
                return wasGesture || wasSwipe
            }
        }

        return false
    }

    // ---- Space-slide menu (1D) ----

    private fun openSpaceMenu(x: Float, y: Float): Boolean {
        val cols = keyboardLayoutManager?.buildSpaceMenu()?.takeIf { it.isNotEmpty() } ?: return false
        spaceMenuColumns = cols
        spaceMenuOverflow = null
        spaceMenuHighlight = null
        updateSpaceMenuHighlight(x, y)
        invalidate()
        return true
    }

    /**
     * The columns as currently shown: sliding onto a "…" spill item swaps the middle column for the
     * overflow layouts (they stay until the menu closes, so the finger can travel there and release).
     */
    private fun effectiveSpaceMenuColumns(): List<SpaceMenuColumn>? {
        val base = spaceMenuColumns ?: return null
        val overflow = spaceMenuOverflow ?: return base
        if (base.size < 2) return base + overflow
        return base.toMutableList().also { it[base.size - 2] = overflow }
    }

    private fun spaceMenuRowHeight(cols: List<SpaceMenuColumn>): Float {
        val rows = (cols.maxOfOrNull { it.items.size } ?: 0).coerceAtLeast(1)
        return height.toFloat() / rows
    }

    private fun updateSpaceMenuHighlight(x: Float, y: Float) {
        val cols = effectiveSpaceMenuColumns() ?: return
        val colW = width.toFloat() / cols.size
        val c = (x / colW).toInt().coerceIn(0, cols.size - 1)
        val r = (y / spaceMenuRowHeight(cols)).toInt()
        val next = if (r in cols[c].items.indices) c to r else null
        if (next != spaceMenuHighlight) {
            spaceMenuHighlight = next
            if (next != null) keyboardLayoutManager?.triggerHapticFeedback()
            // A "…" spill item reveals the extra layouts only after the finger DWELLS on it — the
            // menu often OPENS with the touch already in the bottom-right cell (a rightward space
            // slide), and a drive-by pass must not hijack the middle column.
            spaceMenuOverflowTrigger?.let { removeCallbacks(it) }
            spaceMenuOverflowTrigger = null
            if (next != null && spaceMenuOverflow == null &&
                cols[next.first].items[next.second].overflow != null
            ) {
                val trigger = Runnable {
                    if (spaceMenuHighlight == next && spaceMenuColumns != null && spaceMenuOverflow == null) {
                        val item = effectiveSpaceMenuColumns()
                            ?.getOrNull(next.first)?.items?.getOrNull(next.second)
                        item?.overflow?.let { extra ->
                            spaceMenuOverflow = SpaceMenuColumn(cols[next.first].header, extra)
                            keyboardLayoutManager?.triggerHapticFeedback()
                            invalidate()
                        }
                    }
                    spaceMenuOverflowTrigger = null
                }
                spaceMenuOverflowTrigger = trigger
                postDelayed(trigger, SPACE_MENU_OVERFLOW_DWELL_MS)
            }
            invalidate()
        }
    }

    private fun commitSpaceMenu() {
        val cols = effectiveSpaceMenuColumns() ?: return
        val (c, r) = spaceMenuHighlight ?: return
        cols.getOrNull(c)?.items?.getOrNull(r)?.onSelect?.invoke()
    }

    private fun closeSpaceMenu() {
        spaceMenuColumns = null
        spaceMenuOverflow = null
        spaceMenuOverflowTrigger?.let { removeCallbacks(it) }
        spaceMenuOverflowTrigger = null
        spaceMenuHighlight = null
        invalidate()
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        super.dispatchDraw(canvas)
        if (spaceMenuColumns != null) effectiveSpaceMenuColumns()?.let { drawSpaceMenu(canvas, it) }
    }

    private fun drawSpaceMenu(canvas: android.graphics.Canvas, cols: List<SpaceMenuColumn>) {
        val theme = themeManager?.currentTheme?.value ?: return
        val bg = theme.colors.keyboardBackground
        val fg = theme.colors.keyTextCharacter
        val density = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()

        // Near-opaque backdrop over the keyboard.
        spaceMenuFillPaint.color = (bg and 0x00FFFFFF.toInt()) or 0xF2000000.toInt()
        canvas.drawRect(0f, 0f, w, h, spaceMenuFillPaint)

        val colW = w / cols.size
        val rowH = spaceMenuRowHeight(cols)
        spaceMenuTextPaint.textAlign = android.graphics.Paint.Align.CENTER
        spaceMenuLinePaint.style = android.graphics.Paint.Style.STROKE
        spaceMenuLinePaint.color = fg
        spaceMenuLinePaint.strokeWidth = 2f * density
        val inset = 2f * density

        for (c in cols.indices) {
            val col = cols[c]
            val cx = c * colW + colW / 2f

            // Items: each in a yellow-bordered cell; the one under the finger is filled. No header row.
            spaceMenuTextPaint.textSize = 32f * density
            for (i in col.items.indices) {
                val top = i * rowH
                val highlighted = spaceMenuHighlight == (c to i)
                if (highlighted) {
                    spaceMenuFillPaint.color = fg
                    canvas.drawRect(c * colW + inset, top + inset, (c + 1) * colW - inset, top + rowH - inset, spaceMenuFillPaint)
                    spaceMenuTextPaint.color = bg
                } else {
                    spaceMenuTextPaint.color = fg
                }
                canvas.drawRect(c * colW + inset, top + inset, (c + 1) * colW - inset, top + rowH - inset, spaceMenuLinePaint)
                drawFittedText(canvas, col.items[i].label, cx, top + rowH / 2f, colW, spaceMenuTextPaint)
            }
        }
    }

    private fun drawFittedText(
        canvas: android.graphics.Canvas,
        text: String,
        cx: Float,
        cy: Float,
        colW: Float,
        paint: android.graphics.Paint
    ) {
        val base = paint.textSize
        val maxW = colW * 0.9f
        val textW = paint.measureText(text)
        if (textW > maxW) paint.textSize = base * (maxW / textW)
        val fm = paint.fontMetrics
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint)
        paint.textSize = base
    }

    @Suppress("ReturnCount")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        requireInitialized()
        if (isDestroyed) return false

        // Space-slide menu owns the whole gesture once open: slide highlights, release applies (or closes
        // with no action if released outside any item / back on the space bar).
        if (spaceMenuColumns != null) {
            when (event.action) {
                MotionEvent.ACTION_MOVE -> updateSpaceMenuHighlight(event.x, event.y)
                MotionEvent.ACTION_UP -> {
                    commitSpaceMenu()
                    closeSpaceMenu()
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
                MotionEvent.ACTION_CANCEL -> {
                    closeSpaceMenu()
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            return true
        }

        if (isTouchInEditWordOverlay(event.x, event.y)) {
            return false
        }

        if (isTouchInEmojiPicker(event.x, event.y)) {
            return false
        }

        if (isTouchInSuggestionBar(event.x, event.y)) {
            return false
        }

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                touchStartPoint.set(event.x, event.y)
                hasTouchStart = true
                touchStartTime = System.currentTimeMillis()

                val key = layoutEngine.findKeyAt(event.x, event.y)
                if (key != null) {
                    // Keys stay tappable under the edit-word overlay, but a swipe there would compose a
                    // word into the target field — suppress swipe recognition, keep taps.
                    if (editWordOverlay == null) {
                        swipeDetector?.handleTouchEvent(event) { x, y -> layoutEngine.findKeyAt(x, y) }
                    }
                    return true
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (gestureHandler.isActive) {
                    gestureHandler.handleMove(event.x, event.y)
                    return true
                }

                if (isSwipeActive) {
                    swipeDetector?.handleTouchEvent(event) { x, y -> layoutEngine.findKeyAt(x, y) }
                    return true
                }

                val isSwipe = editWordOverlay == null &&
                    (swipeDetector?.handleTouchEvent(event) { x, y -> layoutEngine.findKeyAt(x, y) } ?: false)
                if (isSwipe) {
                    isSwipeActive = true
                    return true
                }

                return false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val hadTouchStart = hasTouchStart
                val wasGesture = gestureHandler.isActive

                if (wasGesture || isSwipeActive) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }

                hasTouchStart = false

                if (wasGesture) {
                    gestureHandler.handleUp(event.x, event.y)
                    performClick()
                    return true
                }

                gestureHandler.cancel()

                if (isSwipeActive) {
                    isSwipeActive = false
                    swipeDetector?.handleTouchEvent(event) { x, y -> layoutEngine.findKeyAt(x, y) }
                    performClick()
                    return true
                }

                if (hadTouchStart) {
                    layoutEngine.findKeyAt(touchStartPoint.x, touchStartPoint.y)?.let { key ->
                        onTap(key)
                        performClick()
                        return true
                    }
                }

                return false
            }
        }

        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onSwipeStart(startPoint: PointF) {
        if (isDestroyed) return
        swipeOverlay.startSwipe(startPoint)
    }

    override fun onSwipeUpdate(currentPoint: PointF) {
        if (isDestroyed) return
        swipeOverlay.updateSwipe(currentPoint)
    }

    override fun onSwipeEnd() {
        if (isDestroyed) return
        keyboardLayoutManager?.triggerHapticFeedback()
        swipeOverlay.endSwipe()
    }

    override fun onSwipeResults(candidates: List<WordCandidate>) {
        if (isDestroyed) return

        if (candidates.isNotEmpty()) {
            viewScope.launch(Dispatchers.Default) {
                try {
                    val bestCandidate = selectBestCandidate(candidates)
                    // The full ranked list travels with the winner — the bar shows the swipe's own
                    // candidates (winner first, cluster-style), not the spell-checker's neighbours.
                    val ranked = listOf(bestCandidate) +
                        candidates.map { it.word }.filterNot { it == bestCandidate }

                    withContext(Dispatchers.Main) {
                        if (!isDestroyed) {
                            onSwipeWordListener?.invoke(ranked)
                        }
                    }
                } catch (e: Exception) {
                    ErrorLogger.logException(
                        component = "SwipeKeyboardView",
                        severity = ErrorLogger.Severity.HIGH,
                        exception = e,
                        context = mapOf("operation" to "onSwipeResults")
                    )
                    val fallback =
                        candidates
                            .maxByOrNull {
                                it.spatialScore * 0.9f + it.frequencyScore * 0.1f
                            }?.word ?: candidates.first().word

                    withContext(Dispatchers.Main) {
                        if (!isDestroyed) {
                            onSwipeWordListener?.invoke(listOf(fallback))
                        }
                    }
                }
            }
        }
    }

    private suspend fun selectBestCandidate(candidates: List<WordCandidate>): String {
        if (candidates.isEmpty()) return ""

        val candidateWords = candidates.take(10).map { it.word }
        val learnedStatus =
            try {
                wordLearningEngine?.areWordsLearned(candidateWords) ?: emptyMap()
            } catch (e: Exception) {
                ErrorLogger.logException(
                    component = "SwipeKeyboardView",
                    severity = ErrorLogger.Severity.HIGH,
                    exception = e,
                    context = mapOf("operation" to "selectBestCandidate")
                )
                emptyMap()
            }

        val candidateScores =
            candidates.take(10).map { candidate ->
                val isLearned = learnedStatus[candidate.word] ?: false
                val adjustedScore =
                    if (isLearned) {
                        candidate.combinedScore * 1.8f
                    } else {
                        candidate.combinedScore
                    }
                candidate to adjustedScore
            }

        val bestCandidate = candidateScores.maxByOrNull { it.second }
        return bestCandidate?.first?.word ?: candidates.first().word
    }

    override fun onTap(key: KeyboardKey) {
        if (isDestroyed) return
        keyboardLayoutManager?.triggerHapticFeedback()

        onKeyClickListener?.invoke(key)
    }

    private fun clearCollections() {
        layoutEngine.clear()

        activeSuggestionViews.clear()
        suggestionViewPool.clear()
        activeDividerViews.clear()
        dividerViewPool.clear()
    }

    /** Called automatically on detach. */
    fun cleanup() {
        if (isDestroyed) return
        isDestroyed = true

        viewScopeJob.cancel()

        clearCollections()

        returnSuggestionViewsToPool()
        suggestionViewPool.clear()
        dividerViewPool.clear()

        returnEmojiViewsToPool()
        emojiViewPool.clear()

        candidatesPaneContainer?.let { (it.parent as? ViewGroup)?.removeView(it) }
        candidatesPaneContainer = null
        isShowingCandidatesPane = false
        onExpandRequestedListener = null
        expandButton = null

        suggestionBar?.let { bar ->
            bar.removeAllViews()
            (bar.parent as? ViewGroup)?.removeView(bar)
        }
        suggestionBar = null
        (correctionStrip.parent as? ViewGroup)?.removeView(correctionStrip)
        onCorrectionPicked = null
        emojiButton = null
        emojiSearchInput = null
        cachedCursorDrawable = null
        degradedIndicatorView = null
        voiceIndicatorView = null
        autofillIndicatorIcon = null
        autofillScrollContainer = null
        autofillScrollContent = null

        searchScopeJob?.cancel()
        searchScopeJob = null
        searchScope = null
        emojiPickerView = null
        searchCloseButton = null
        closeButtonBar = null
        searchButton = null
        backspaceButton = null
        closeButton = null
        searchResultsGrid = null
        emojiSearchInputContainer = null
        emojiSearchResultsContainer = null
        emojiSearchContainer = null
        emojiPickerContainer = null

        swipeOverlay.visibility = GONE

        onKeyClickListener = null
        onSwipeWordListener = null
        onSuggestionClickListener = null
        onSuggestionLongPressListener = null
        onEmojiSelected = null
        onBackspacePressed = null
        onSpacebarCursorMove = null
        onBackspaceSwipeDelete = null

        spellCheckManager = null
        keyboardLayoutManager = null
        swipeDetector?.removeSwipeListener(this)
        swipeDetector = null
        themeManager = null
        wordLearningEngine = null

        currentLayout = null
        currentState = null
        hasTouchStart = false
        isSwipeActive = false

        hideEditWordOverlay()
        editChipView = null
        editChipWord = null
        editChipWordProvider = null
        onEditWordCommitListener = null
        hideEmojiPicker()

        removeAllViews()
    }

    override fun onDetachedFromWindow() {
        cleanup()
        super.onDetachedFromWindow()
    }

    private fun getOrCreateEmojiView(emoji: String): TextView {
        val view =
            if (emojiViewPool.isNotEmpty()) {
                emojiViewPool.removeAt(emojiViewPool.lastIndex)
            } else {
                val minTouchTarget = context.resources.getDimensionPixelSize(R.dimen.minimum_touch_target)
                val basePadding = context.resources.getDimensionPixelSize(R.dimen.keyboard_padding)

                TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
                    gravity = Gravity.CENTER
                    val emojiPadding = (basePadding * 0.3f).toInt()
                    setPadding(0, emojiPadding, emojiPadding, emojiPadding)
                    minWidth = minTouchTarget
                    minHeight = (minTouchTarget * 0.8f).toInt()
                    setOnClickListener(searchResultEmojiClickListener)
                }
            }

        view.text = emoji
        view.setTag(R.id.suggestion_text, emoji)

        return view
    }

    private fun returnEmojiViewsToPool() {
        emojiViewPool.addAll(activeEmojiViews)
        activeEmojiViews.clear()
    }

    private fun updateSwipeStateForLayout(layout: KeyboardLayout?) {
        // Swipe glides over plain letter keys. "Any flick key present" used to mean a compass/cluster
        // board with no such letters — but the flat 10c boards mix Character letters WITH auxiliary
        // compass keys (number row, punctuation, ⇥/⏎/mic), so gate on what actually matters. This is
        // a layout-capability gate only — the user's swipe setting and split mode are the service's
        // separate gate on the detector.
        val hasFlatLetters = layout?.rows?.flatten()?.any {
            it is KeyboardKey.Character && it.type == KeyboardKey.KeyType.LETTER
        } == true
        swipeDetector?.setLayoutSwipeCapable(hasFlatLetters)
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val SPACE_MENU_OVERFLOW_DWELL_MS = 180L
        private const val MIN_LETTER_SPACING_CENTER = -0.02f
        private const val MIN_LETTER_SPACING_PERIPHERAL = -0.03f
    }
}
