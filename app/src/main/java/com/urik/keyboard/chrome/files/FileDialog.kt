package com.urik.keyboard.chrome.files

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.ChromeTooltips
import com.urik.keyboard.chrome.Pills
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the file dialog is open for. */
enum class FileMode { SAVE, OPEN, DIRECTORY }

/**
 * One use of the file dialog. [what] stands under the title: what the file or directory is for. [start] is where it
 * begins (null: where it was used last), [name] the name proposed when saving. When opening, only files whose name
 * ends in one of [endings] and begins with [prefix] can be taken (empty: all). [extra] is handed back with the answer.
 */
data class FileRequest(
    val mode: FileMode,
    val what: String,
    val start: String? = null,
    val name: String = "",
    val endings: Set<String> = emptySet(),
    val prefix: String = "",
    val several: Boolean = false,
    val extra: String? = null
) {
    fun takes(e: SkFiles.Entry): Boolean =
        mode == FileMode.OPEN && !e.directory && (endings.isEmpty() || SkFiles.ending(e.name) in endings) && e.name.startsWith(prefix)

    internal val use: FileDialogPrefs.Use
        get() = when (mode) {
            FileMode.SAVE -> FileDialogPrefs.Use.SAVE
            FileMode.DIRECTORY -> FileDialogPrefs.Use.DIRECTORY
            FileMode.OPEN ->
                if (endings.isNotEmpty() && endings.all { SkFoundKind.of("x.$it", false).let { k -> k == SkFoundKind.PICTURES || k == SkFoundKind.VIDEOS } }) {
                    FileDialogPrefs.Use.PICTURES
                } else {
                    FileDialogPrefs.Use.OPEN
                }
        }

    fun toBundle() = Bundle().apply {
        putString("mode", mode.name)
        putString("what", what)
        putString("start", start)
        putString("name", name)
        putStringArray("endings", endings.toTypedArray())
        putString("prefix", prefix)
        putBoolean("several", several)
        putString("extra", extra)
    }

    companion object {
        fun of(b: Bundle) = FileRequest(
            FileMode.valueOf(b.getString("mode")!!), b.getString("what").orEmpty(), b.getString("start"), b.getString("name").orEmpty(),
            b.getStringArray("endings").orEmpty().toSet(), b.getString("prefix").orEmpty(), b.getBoolean("several"), b.getString("extra")
        )
    }
}

/**
 * The one file dialog of the house (白い熊, 2026-12-31; the black-yellow skill, “File dialog”), in its three forms: a
 * file saved, a file opened, a directory chosen. Almost the whole screen, the app dimmed around it. From the top: what
 * is done; the list's tools, the path, the storage; the list in a box of its own, in one of five looks; the name, where
 * a file is saved; Cancel and the main pill, which repeats the head's icon. In little room the head and the storage
 * step aside, then the tools and the name's label.
 *
 * It needs the access to all files: [FileChooser] opens it, and Android's picker where the access is missing.
 */
class FileDialog(
    context: Context,
    private val request: FileRequest,
    private val onPick: (List<File>) -> Unit
) : ComponentDialog(context, R.style.Theme_Urik_FileDialog) {
    private enum class Menu { ORDER, LOOK, PLACES }

    /** Told when the dialog is gone, whichever way. */
    var onClosed: () -> Unit = {}

    private val mode = request.mode
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val volumes = SkFiles.volumes(context)
    private var at: File = SkFiles.nearest((request.start ?: FileDialogPrefs.used(context).firstOrNull())?.let { File(it) }, volumes)
    private var order = FileDialogPrefs.order(context)
    private var hidden = FileDialogPrefs.hidden(context)
    private var look = FileDialogPrefs.look(context, request.use)

    /** What lies in the open directory: null while it is read, and where it cannot be. */
    private var lying: List<SkFiles.Entry>? = null
    private var reading = true
    private var shown: List<SkFiles.Entry> = emptyList()

    /** By the path from the open directory, since a search finds what lies further down. */
    private var marked: Set<String> = emptySet()
    private var search: FileDialogSearch? = null
    private var tree: SkFileTree? = null
    private var found: SkFound? = null
    private var tagList: List<SkTag> = emptyList()
    private var listJob: Job? = null
    private var walkJob: Job? = null
    private var findJob: Job? = null
    private var low = false
    private var veryLow = false

    private val modeIcon = when (mode) {
        FileMode.SAVE -> ChromeIcons.Icon.SAVE
        FileMode.OPEN -> ChromeIcons.Icon.FILE
        FileMode.DIRECTORY -> ChromeIcons.Icon.DIRECTORY
    }
    private val modeColor = ChromeColors[when (mode) {
        FileMode.SAVE -> ChromeRole.FILE_SAVE
        FileMode.OPEN -> ChromeRole.FILE_OPEN
        FileMode.DIRECTORY -> ChromeRole.FILE_DIRECTORY
    }]
    private val note = ChromeColors.note
    private val directoryColor = ChromeColors[ChromeRole.FILE_DIRECTORY]

    private val root = FrameLayout(context)
    private val panel = FrameLayout(context)
    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val head = LinearLayout(context)
    private val headLine = line()
    private val tools = LinearLayout(context)
    private val searchTool = tool { if (search == null) beginSearch() else endSearch() }
    private val orderTool = tool { openMenu(Menu.ORDER) }
    private val lookTool = tool { openMenu(Menu.LOOK) }
    private val hiddenTool = tool {
        hidden = !hidden
        FileDialogPrefs.setHidden(context, hidden)
        refreshTools()
        if (search != null) walk()
        showList(fromTop = true)
    }
    private val searchBox = FrameLayout(context)
    private val panelPlace = FrameLayout(context)
    private val pathBox = LinearLayout(context)
    private val roomBox = LinearLayout(context)
    private val roomUsed = small(12f)
    private val roomFree = small(12f)
    private val roomBar = Bar(context)
    private val filterPlace = FrameLayout(context)
    private val listBox = LinearLayout(context)
    private val countText = small(14f).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
    private val headPill = TextView(context)
    private val list = RecyclerView(context)
    private val message = small(15f)
    private val adapter = FileDialogAdapter(scope, { File(at, it.path) }, ::stand, { enter(if (it.isEmpty()) at else File(at, it), endSearch = true) })
    private val nameLabel = small(14f)
    private val nameBox = LinearLayout(context)
    private val nameIcon = ImageView(context)
    private val nameField = EditText(context)
    private val mainPill = TextView(context)
    private val menuLayer = FrameLayout(context)

    private fun dp(v: Float) = Pills.dp(context, v)

    init {
        setCanceledOnTouchOutside(false)
        build()
        setContentView(root)
        window?.apply {
            setLayout(MATCH_PARENT, MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            if (Build.VERSION.SDK_INT >= 28) {
                attributes = attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
            ChromeTooltips.watch(decorView)
        }
        // Back closes an open menu, then the help of the search, else the dialog.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    menuLayer.visibility == View.VISIBLE -> closeMenu()
                    search?.panel != null -> search?.setPanel(null)
                    else -> cancel()
                }
            }
        })
        setOnDismissListener {
            scope.cancel()
            onClosed()
        }
        refreshTools()
        refreshMain()
        enter(at, first = true)
    }

    /** Where it stands, to open it again after the screen was folded: the directory and the name written. */
    fun present(): FileRequest = request.copy(start = at.path, name = if (mode == FileMode.SAVE) nameField.text.toString() else request.name)

    // ---- building ------------------------------------------------------------------------------------------

    private fun line() = View(context).apply { setBackgroundColor(ChromeColors[ChromeRole.DIVIDER]) }

    // The icons of the pills are set by side, not by start and end: a label measured before its direction is known
    // leaves no room for the latter, and the word is cut.

    private fun small(sp: Float) = TextView(context).apply {
        setTextColor(note)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    private fun tool(onClick: () -> Unit) = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER
        setOnClickListener { onClick() }
    }

    private fun build() {
        root.setBackgroundColor(ChromeColors[ChromeRole.FILE_SURROUND])
        root.isClickable = true // a tap beside the panel does nothing
        root.isFocusableInTouchMode = true // the keyboard comes with a tap on the field, not by itself
        val frame = dp(3f)
        panel.background = frame(context, ChromeColors[ChromeRole.DIALOG_FRAME], 3f, 24f, ChromeColors[ChromeRole.DIALOG_GROUND])
        panel.clipToOutline = true
        panel.setPadding(frame, frame, frame, frame)
        root.addView(panel, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        panel.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        menuLayer.visibility = View.GONE
        menuLayer.setOnClickListener { closeMenu() }
        panel.addView(menuLayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            val m = dp(10f)
            v.setPadding(b.left + m, b.top + m, b.right + m, b.bottom + m)
            WindowInsetsCompat.CONSUMED
        }
        val m = dp(10f)
        root.setPadding(m, m, m, m)
        panel.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) panel.post { updateRoom() } }

        buildHead()
        column.addView(headLine, LinearLayout.LayoutParams(MATCH_PARENT, dp(1f)))
        buildTools()
        column.addView(searchBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(panelPlace, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { setMargins(dp(14f), 0, dp(14f), dp(4f)) })
        panelPlace.visibility = View.GONE
        pathBox.gravity = Gravity.CENTER_VERTICAL
        pathBox.background = frame(context, ChromeColors[ChromeRole.FILE_BOX_FRAME], 1.25f, 14f)
        pathBox.clipToOutline = true
        pathBox.setOnLongClickListener { typePath(); true }
        column.addView(pathBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(14f), 0, dp(14f), 0) })
        buildRoom()
        column.addView(filterPlace, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        buildList()
        buildFoot()
    }

    private fun buildHead() {
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        head.addView(iconView(context, modeIcon, modeColor, 28f).apply {
            scaleType = ImageView.ScaleType.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2.5f), modeColor)
            }
        }, LinearLayout.LayoutParams(dp(50f), dp(50f)))
        head.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                setText(when (mode) {
                    FileMode.SAVE -> R.string.files_save_title
                    FileMode.OPEN -> R.string.files_open_title
                    FileMode.DIRECTORY -> R.string.files_directory_title
                })
                setTextColor(ChromeColors[ChromeRole.DIALOG_TITLE])
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTypeface(null, Typeface.BOLD)
                ViewCompat.setAccessibilityHeading(this, true)
            })
            addView(small(14f).apply {
                text = request.what
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                visibility = if (request.what.isEmpty()) View.GONE else View.VISIBLE
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(2f) })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(14f) })
        column.addView(head, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun buildTools() {
        tools.gravity = Gravity.CENTER_VERTICAL
        tools.setPadding(dp(18f), 0, dp(10f), 0)
        tools.addView(TextView(context).apply {
            setText(if (mode == FileMode.SAVE) R.string.files_save_in else R.string.files_location)
            setTextColor(ChromeColors[ChromeRole.DIALOG_TITLE])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        for (t in listOf(searchTool, orderTool, lookTool, hiddenTool)) tools.addView(t, LinearLayout.LayoutParams(dp(44f), dp(44f)))
        column.addView(tools, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun buildRoom() {
        roomBox.orientation = LinearLayout.VERTICAL
        roomBox.setPadding(dp(18f), dp(8f), dp(18f), 0)
        roomBox.addView(LinearLayout(context).apply {
            addView(roomUsed, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(roomFree, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        })
        roomBox.addView(roomBar, LinearLayout.LayoutParams(MATCH_PARENT, dp(4f)).apply { topMargin = dp(2f) })
        column.addView(roomBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun buildList() {
        listBox.orientation = LinearLayout.VERTICAL
        val box = ChromeColors[ChromeRole.FILE_BOX_FRAME]
        listBox.background = frame(context, box, 1.25f, 16f)
        // Drawn again over the rows, which would otherwise cover it at the sides.
        listBox.foreground = frame(context, box, 1.25f, 16f)
        listBox.clipToOutline = true
        listBox.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48f)
            setPadding(dp(16f), 0, dp(8f), 0)
            addView(countText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
            Pills.style(headPill)
            headPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            headPill.setPadding(dp(12f), dp(6f), dp(14f), dp(6f))
            headPill.maxLines = 1
            headPill.compoundDrawablePadding = dp(6f)
            addView(headPill, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        listBox.addView(line(), LinearLayout.LayoutParams(MATCH_PARENT, dp(1f)))
        if (mode != FileMode.OPEN) {
            headPill.setText(R.string.files_new_directory)
            headPill.setCompoundDrawablesWithIntrinsicBounds(ChromeIcons.drawable(context, ChromeIcons.Icon.DIRECTORY_NEW, directoryColor, 18f), null, null, null)
            headPill.setOnClickListener { newDirectory() }
        } else {
            headPill.visibility = View.GONE
            headPill.setOnClickListener {
                val can = takable()
                marks(if (marked.containsAll(can)) emptySet() else marked + can)
            }
        }
        message.setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
        val manager = GridLayoutManager(context, 1)
        manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int) = if (adapter.isHeading(position)) manager.spanCount else 1
        }
        adapter.look = look
        list.layoutManager = manager
        list.itemAnimator = null
        list.clipToPadding = false
        list.adapter = adapter
        list.addItemDecoration(FileDialogLines())
        list.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) list.post { updateColumns() } }
        listBox.addView(FrameLayout(context).apply {
            addView(list, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(FileDialogGrip(context, list), FrameLayout.LayoutParams(dp(20f), MATCH_PARENT, Gravity.END))
            addView(message, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        column.addView(listBox, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { setMargins(dp(14f), dp(10f), dp(14f), dp(4f)) })
    }

    private fun buildFoot() {
        val foot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(6f), dp(14f), dp(14f))
        }
        if (mode == FileMode.SAVE) buildName(foot)
        val cancel = TextView(context)
        Pills.style(cancel)
        cancel.setText(android.R.string.cancel)
        cancel.setCompoundDrawablesWithIntrinsicBounds(ChromeIcons.drawable(context, ChromeIcons.Icon.CLOSE, ChromeColors.buttonText, 20f), null, null, null)
        cancel.setOnClickListener { cancel() }
        Pills.style(mainPill, main = true)
        mainPill.setOnClickListener { confirm() }
        val pills = PillRow(context)
        for (p in listOf(cancel, mainPill)) {
            p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            p.compoundDrawablePadding = dp(8f)
            pills.addView(p, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        foot.addView(pills, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12f) })
        column.addView(foot, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun buildName(foot: LinearLayout) {
        val blue = ChromeColors[ChromeRole.FILE_NAME]
        nameLabel.setText(R.string.files_name)
        nameLabel.setTextColor(ChromeColors[ChromeRole.DIALOG_TEXT])
        nameLabel.setTypeface(null, Typeface.BOLD)
        nameLabel.setPadding(dp(4f), 0, 0, dp(4f))
        nameLabel.setCompoundDrawablesWithIntrinsicBounds(ChromeIcons.drawable(context, ChromeIcons.Icon.EDIT, blue, 18f), null, null, null)
        nameLabel.compoundDrawablePadding = dp(6f)
        foot.addView(nameLabel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        nameBox.gravity = Gravity.CENTER_VERTICAL
        nameBox.setPadding(dp(12f), dp(2f), dp(12f), dp(2f))
        nameBox.addView(nameIcon, LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(10f) })
        nameField.apply {
            id = View.generateViewId()
            background = null
            setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            minimumHeight = dp(46f)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 0)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 3
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setText(request.name)
            setOnFocusChangeListener { _, _ -> nameFrame() }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable) {
                    nameIconNow()
                    refreshMain()
                }
            })
        }
        nameLabel.labelFor = nameField.id
        nameBox.addView(nameField, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        foot.addView(nameBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        nameFrame()
        nameIconNow()
    }

    private fun nameIconNow() = nameIcon.setImageDrawable(ChromeIcons.drawable(context, fileIcon(written()), ChromeColors[ChromeRole.FILE_NAME], 24f))

    /** The field is heavier while it is written in. */
    private fun nameFrame() {
        nameBox.background = frame(context, ChromeColors[ChromeRole.FIELD_LINE], if (nameField.isFocused) 2f else 1.25f, 14f)
    }

    private fun written(): String = nameField.text.toString().replace('\n', ' ').trim()

    // ---- the room ------------------------------------------------------------------------------------------

    private fun updateRoom() {
        if (panel.height == 0) return
        val room = panel.height / context.resources.displayMetrics.density
        low = room < if (search == null) 560 else 700
        veryLow = room < 330
        val helping = search?.panel != null
        head.visibility = if (low) View.GONE else View.VISIBLE
        headLine.visibility = head.visibility
        tools.visibility = if (veryLow) View.GONE else View.VISIBLE
        nameLabel.visibility = if (veryLow) View.GONE else View.VISIBLE
        (searchBox.layoutParams as LinearLayout.LayoutParams).topMargin = if (veryLow) dp(10f) else 0
        (pathBox.layoutParams as LinearLayout.LayoutParams).topMargin = if (veryLow && search == null) dp(10f) else 0
        panelPlace.visibility = if (helping) View.VISIBLE else View.GONE
        pathBox.visibility = if (helping) View.GONE else View.VISIBLE
        listBox.visibility = pathBox.visibility
        roomBox.visibility = if (low || helping) View.GONE else View.VISIBLE
        filterPlace.visibility = if (!veryLow && !helping && search?.spec != null && found?.error == null) View.VISIBLE else View.GONE
        search?.setRoom(low, veryLow, (panel.height * 0.3f).toInt())
        adapter.wide = panel.width >= dp(560f)
        column.requestLayout()
    }

    private fun updateColumns() {
        val w = list.width
        if (w == 0) return
        val spans = when (look) {
            SkFiles.Look.COLUMNS -> w / dp(300f)
            SkFiles.Look.LIST, SkFiles.Look.COMPACT -> 1
            SkFiles.Look.TILES -> w / dp(104f)
            SkFiles.Look.LARGE -> w / dp(168f)
        }.coerceAtLeast(1)
        val manager = list.layoutManager as GridLayoutManager
        if (manager.spanCount != spans) manager.spanCount = spans
        val tiles = look == SkFiles.Look.TILES || look == SkFiles.Look.LARGE
        list.setPadding(0, if (tiles) dp(2f) else 0, 0, dp(8f))
        list.invalidateItemDecorations()
    }

    private fun refreshTools() {
        val color = ChromeColors[ChromeRole.FILE_TOOL]
        fun set(v: ImageView, icon: ChromeIcons.Icon, label: Int) {
            v.setImageDrawable(ChromeIcons.drawable(context, icon, color, 24f))
            v.contentDescription = context.getString(label)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) v.tooltipText = v.contentDescription
        }
        set(searchTool, if (search == null) ChromeIcons.Icon.SEARCH else ChromeIcons.Icon.SEARCH_OFF, if (search == null) R.string.files_search_tool else R.string.files_search_end)
        set(orderTool, orderLook(order).first, R.string.files_sort)
        set(lookTool, lookLook(look).first, R.string.files_look)
        set(hiddenTool, if (hidden) ChromeIcons.Icon.EYE else ChromeIcons.Icon.EYE_OFF, if (hidden) R.string.files_hidden else R.string.files_hidden_off)
    }

    private fun orderLook(o: SkFiles.Order) = when (o) {
        SkFiles.Order.NAME -> ChromeIcons.Icon.ALPHABET to R.string.files_sort_name
        SkFiles.Order.DATE -> ChromeIcons.Icon.HISTORY to R.string.files_sort_date
        SkFiles.Order.SIZE -> ChromeIcons.Icon.WEIGHT to R.string.files_sort_size
        SkFiles.Order.KIND -> ChromeIcons.Icon.SHAPES to R.string.files_sort_kind
    }

    private fun lookLook(l: SkFiles.Look) = when (l) {
        SkFiles.Look.COLUMNS -> ChromeIcons.Icon.LOOK_COLUMNS to R.string.files_look_columns
        SkFiles.Look.LIST -> ChromeIcons.Icon.LOOK_LIST to R.string.files_look_list
        SkFiles.Look.COMPACT -> ChromeIcons.Icon.LOOK_COMPACT to R.string.files_look_compact
        SkFiles.Look.TILES -> ChromeIcons.Icon.LOOK_TILES to R.string.files_look_tiles
        SkFiles.Look.LARGE -> ChromeIcons.Icon.LOOK_LARGE to R.string.files_look_large
    }

    // ---- directories ---------------------------------------------------------------------------------------

    /** The storage that holds the open directory; null above all of them, where a typed path may lead. */
    private fun volume(): SkFiles.Volume? =
        volumes.filter { at == it.root || at.path.startsWith(it.root.path + "/") }.maxByOrNull { it.root.path.length }

    /** Marks are dropped, and a search ends, where another directory is entered. */
    private fun enter(dir: File, first: Boolean = false, endSearch: Boolean = false) {
        closeMenu()
        if (!first && dir == at && !endSearch) return
        if (search != null) endSearch(show = false)
        at = dir
        marked = emptySet()
        refreshPath()
        refreshRoomBar()
        read()
    }

    private fun read() {
        listJob?.cancel()
        reading = true
        lying = null
        showList(fromTop = true)
        val dir = at
        listJob = scope.launch {
            val there = withContext(Dispatchers.IO) { runCatching { SkFiles.list(dir) }.getOrNull() }
            reading = false
            lying = there
            showList(fromTop = true)
        }
    }

    private fun refreshPath() {
        pathBox.removeAllViews()
        val v = volume()
        val parts = generateSequence(at) { if (it == v?.root) null else it.parentFile }.toList().reversed()
        val ink = ChromeColors[ChromeRole.DIALOG_TEXT]
        fun step(text: String, last: Boolean) = TextView(context).apply {
            this.text = text
            setTextColor(if (last) ink else note)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, if (last) Typeface.BOLD else Typeface.NORMAL)
            isSingleLine = true
            setOnLongClickListener { typePath(); true }
        }
        // The first step, the storage's name, opens the places.
        pathBox.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), 0, 0, 0)
            contentDescription = context.getString(R.string.files_places)
            addView(iconView(context, ChromeIcons.Icon.DIRECTORY, directoryColor, 22f), LinearLayout.LayoutParams(dp(22f), dp(22f)))
            addView(step(v?.label ?: "/", parts.size == 1).apply {
                isLongClickable = false
                isClickable = false
                maxWidth = dp(180f)
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(8f), dp(10f), 0, dp(10f))
            })
            addView(iconView(context, ChromeIcons.Icon.DROP, note, 20f), LinearLayout.LayoutParams(dp(20f), dp(20f)))
            setOnClickListener { openMenu(Menu.PLACES) }
            setOnLongClickListener { typePath(); true }
        })
        val steps = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, dp(8f), 0) }
        parts.drop(1).forEach { dir ->
            val last = dir == at
            steps.addView(TextView(context).apply { text = "›"; setTextColor(note); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); setPadding(dp(4f), 0, dp(4f), 0) })
            steps.addView(step(dir.name, last).apply {
                setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
                if (!last) setOnClickListener { enter(dir) }
            })
        }
        val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(steps) }
        pathBox.addView(scroll, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        // The open directory is the end of the path, and the end is what is in sight.
        scroll.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> scroll.scrollTo(steps.width, 0) }
    }

    /** How full the storage is; in the warning's colour where less than a tenth is free. */
    private fun refreshRoomBar() {
        val dir = volume()?.root ?: at
        scope.launch {
            val (all, free) = withContext(Dispatchers.IO) { dir.totalSpace to dir.usableSpace }
            if (all <= 0) {
                roomUsed.text = " "
                roomFree.text = ""
                roomBar.set(0f, note)
                return@launch
            }
            val nearlyFull = free < all / 10
            val warn = ChromeColors[ChromeRole.FILE_BAR_LOW]
            roomUsed.text = context.getString(R.string.files_used, SkFiles.size(all - free), SkFiles.size(all))
            roomFree.text = context.getString(R.string.files_free, SkFiles.size(free))
            roomFree.setTextColor(if (nearlyFull) warn else note)
            roomBar.set((all - free).toFloat() / all, if (nearlyFull) warn else ChromeColors[ChromeRole.FILE_BAR])
        }
    }

    // ---- the list ------------------------------------------------------------------------------------------

    private fun stand(e: SkFiles.Entry): Stand = when {
        e.directory -> Stand({ enter(File(at, e.path)) }, marked = false, bright = true)
        request.takes(e) -> Stand({
            marks(if (!request.several) setOf(e.path) else if (e.path in marked) marked - e.path else marked + e.path)
        }, e.path in marked, bright = true)
        // When saving, a file that is there lends its name.
        mode == FileMode.SAVE -> Stand({ nameField.setText(e.name); nameField.setSelection(nameField.text.length) }, marked = false, bright = false)
        else -> Stand(null, marked = false, bright = false)
    }

    private fun marks(new: Set<String>) {
        marked = new
        adapter.marksChanged()
        refreshHeadPill()
        refreshMain()
    }

    private fun takable(): Set<String> = shown.filter { request.takes(it) }.map { it.path }.toSet()

    /** What is out of sight is not taken along. */
    private fun taken(): List<String> = if (marked.isEmpty()) emptyList() else shown.map { it.path }.filter { it in marked }

    private fun showList(fromTop: Boolean) {
        val s = search
        val f = found
        if (s?.spec != null) {
            val items = f?.groups.orEmpty().flatMap { (dir, of) ->
                val label = if (dir.isEmpty()) volumes.firstOrNull { it.root == at }?.label ?: at.name else "/ " + dir.replace("/", " / ")
                listOf(ListItem(null, label, of.size, dir)) + of.map { ListItem(it) }
            }
            shown = items.mapNotNull { it.entry }
            adapter.submit(items)
            countText.setText(if (f?.done == true) R.string.files_search_results else R.string.files_search_running)
            val error = f?.error
            say(
                when {
                    error != null -> context.getString(R.string.files_search_regex_error, error)
                    shown.isEmpty() && f?.done == true -> context.getString(R.string.files_none)
                    else -> null
                },
                warns = error != null
            )
        } else {
            val there = lying
            shown = SkFiles.sorted(there.orEmpty().filter { hidden || !it.name.startsWith(".") }, order)
            adapter.submit(shown.map { ListItem(it) })
            countText.text = when {
                reading -> context.getString(R.string.files_reading)
                there == null -> ""
                else -> context.getString(R.string.files_count, shown.count { it.directory }, shown.count { !it.directory })
            }
            say(
                when {
                    reading || shown.isNotEmpty() -> null
                    there == null -> context.getString(R.string.files_unreadable)
                    there.isEmpty() -> context.getString(R.string.files_empty)
                    else -> context.getString(R.string.files_none)
                },
                warns = there == null
            )
        }
        // Another list begins at its top; one that grows while it is searched stays where it is.
        if (fromTop) list.scrollToPosition(0)
        refreshHeadPill()
        refreshMain()
    }

    private fun say(text: String?, warns: Boolean) {
        message.text = text
        message.setTextColor(if (warns) ChromeColors[ChromeRole.FILE_BAR_LOW] else note)
        message.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    /** Where several files may be opened: marks every file that can be taken, or none. */
    private fun refreshHeadPill() {
        if (mode != FileMode.OPEN || !request.several) return
        val can = takable()
        headPill.visibility = if (can.isEmpty()) View.GONE else View.VISIBLE
        val all = can.isNotEmpty() && marked.containsAll(can)
        headPill.setText(if (all) R.string.files_mark_none else R.string.files_mark_all)
        headPill.setCompoundDrawablesWithIntrinsicBounds(
            ChromeIcons.drawable(context, if (all) ChromeIcons.Icon.CLOSE else ChromeIcons.Icon.CHECK_ALL, ChromeColors.buttonText, 18f), null, null, null
        )
    }

    private fun refreshMain() {
        val count = taken().size
        mainPill.text = when (mode) {
            FileMode.SAVE -> context.getString(R.string.files_save)
            FileMode.DIRECTORY -> context.getString(R.string.files_use)
            FileMode.OPEN -> if (request.several && count > 0) context.getString(R.string.files_open_several, count) else context.getString(R.string.files_open)
        }
        // Nothing is saved into, or chosen as, a directory that cannot be read.
        val can = when (mode) {
            FileMode.SAVE -> lying != null && written().let { it.isNotEmpty() && it != "." && it != ".." && '/' !in it }
            FileMode.DIRECTORY -> lying != null
            FileMode.OPEN -> count > 0
        }
        mainPill.isEnabled = can
        mainPill.setCompoundDrawablesWithIntrinsicBounds(
            ChromeIcons.drawable(context, modeIcon, if (can) modeColor else ChromeColors.disabled(modeColor), 20f), null, null, null
        )
    }

    // ---- the search ----------------------------------------------------------------------------------------

    private fun beginSearch() {
        val s = FileDialogSearch(context, onChange = ::find, onPanel = { panelChanged() }, onEnd = { endSearch() })
        search = s
        searchBox.addView(s.head)
        panelPlace.addView(s.panelBox, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        filterPlace.addView(s.filterBox)
        refreshTools()
        updateRoom()
        walk()
        s.focus()
    }

    private fun panelChanged() = updateRoom()

    private fun endSearch(show: Boolean = true) {
        search?.hideKeyboard()
        search = null
        walkJob?.cancel()
        findJob?.cancel()
        tree = null
        found = null
        searchBox.removeAllViews()
        panelPlace.removeAllViews()
        filterPlace.removeAllViews()
        refreshTools()
        updateRoom()
        if (show) showList(fromTop = true)
    }

    /** Walked from the opening of the search on, so that the names are there when something is typed. */
    private fun walk() {
        walkJob?.cancel()
        val t = SkFileTree(at, hidden)
        tree = t
        walkJob = scope.launch {
            tagList = withContext(Dispatchers.IO) { FileDialogPrefs.tags(context) }
            withContext(Dispatchers.IO) { t.walk { isActive } }
        }
        find()
    }

    private fun find() {
        findJob?.cancel()
        val s = search ?: return
        val t = tree ?: return
        val spec = s.spec
        if (spec == null) {
            found = null
            updateRoom()
            showList(fromTop = true)
            return
        }
        // What was found stays in sight until there is something newer: no flicker with every key.
        val sorted = order
        findJob = scope.launch {
            val tags = withContext(Dispatchers.IO) { FileDialogPrefs.tags(context) }
            tagList = tags
            val finder = t.Finder(spec, tags, sorted)
            var wait = 100L
            var first = true
            while (isActive) {
                val now = withContext(Dispatchers.Default) { finder.more { isActive } } ?: break
                found = now
                s.setTags(now.all, tags)
                if (now.error == null) s.show(now)
                updateRoom()
                showList(fromTop = first)
                first = false
                if (now.done) break
                delay(wait)
                wait = (wait * 2).coerceAtMost(1000)
            }
        }
    }

    // ---- the menus -----------------------------------------------------------------------------------------

    private fun closeMenu() {
        menuLayer.visibility = View.GONE
        menuLayer.removeAllViews()
    }

    /** Drawn inside the panel, not as a popup, so that it stays within it in every size. */
    private fun openMenu(which: Menu) {
        search?.hideKeyboard()
        menuLayer.removeAllViews()
        val rows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
        }
        val places = which == Menu.PLACES
        val tool = ChromeColors[ChromeRole.FILE_TOOL]
        fun put(v: View) = rows.addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { if (rows.childCount > 0) topMargin = dp(8f) })
        fun word(id: Int) = put(small(13f).apply { setText(id); setPadding(dp(6f), dp(2f), 0, 0) })
        when (which) {
            Menu.ORDER -> SkFiles.Order.entries.forEach { o ->
                val (icon, label) = orderLook(o)
                put(menuRow(icon, tool, context.getString(label), o == order) {
                    order = o
                    FileDialogPrefs.setOrder(context, o)
                    refreshTools()
                    if (search?.spec != null) find() else showList(fromTop = true)
                })
            }
            Menu.LOOK -> SkFiles.Look.entries.forEach { l ->
                val (icon, label) = lookLook(l)
                put(menuRow(icon, tool, context.getString(label), l == look) {
                    look = l
                    FileDialogPrefs.setLook(context, request.use, l)
                    adapter.look = l
                    refreshTools()
                    updateColumns()
                    list.scrollToPosition(0)
                })
            }
            Menu.PLACES -> {
                word(R.string.files_storages)
                val here = volume()
                volumes.forEach { v -> put(menuRow(ChromeIcons.Icon.STORAGE, directoryColor, v.label, v === here) { enter(v.root) }) }
                val lately = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                rows.addView(lately, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                put(menuRow(ChromeIcons.Icon.KEYBOARD, tool, context.getString(R.string.files_type_path), false) { typePath() })
                scope.launch {
                    val open = at
                    val dirs = withContext(Dispatchers.IO) { FileDialogPrefs.used(context).map { File(it) }.filter { it != open && it.isDirectory }.take(6) }
                    if (dirs.isEmpty()) return@launch
                    fun add(v: View) = lately.addView(v, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8f) })
                    add(small(13f).apply { setText(R.string.files_used_last); setPadding(dp(6f), dp(2f), 0, 0) })
                    dirs.forEach { dir ->
                        add(menuRow(ChromeIcons.Icon.HISTORY, directoryColor, volumes.firstOrNull { it.root == dir }?.label ?: dir.name, false, dir.path) { enter(dir) })
                    }
                }
            }
        }
        val top = if (places) pathBox.bottom else tools.bottom
        val width = minOf(dp(if (places) 360f else 250f), panel.width - panel.paddingLeft - panel.paddingRight - dp(28f))
        val box = MaxScroll(context).apply {
            background = frame(context, ChromeColors[ChromeRole.MENU_FRAME], 1.5f, 18f, ChromeColors[ChromeRole.MENU_GROUND])
            clipToOutline = true
            isClickable = true
            most = maxOf(dp(80f), panel.height - panel.paddingTop - panel.paddingBottom - top - dp(14f))
            addView(rows)
        }
        menuLayer.addView(box, FrameLayout.LayoutParams(width, WRAP_CONTENT, if (places) Gravity.TOP or Gravity.START else Gravity.TOP or Gravity.END).apply {
            topMargin = top
            marginStart = dp(14f)
            marginEnd = dp(14f)
        })
        menuLayer.visibility = View.VISIBLE
    }

    /** A row of a menu: a pill as wide as the menu; the one in use has the thick frame, bold words and a tick. */
    private fun menuRow(icon: ChromeIcons.Icon, tint: Int, label: String, chosen: Boolean, below: String = "", onClick: () -> Unit): View = LinearLayout(context).apply {
        val ink = ChromeColors[ChromeRole.MENU_LABEL]
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(42f)
        setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
        background = Pills.background(context, ChromeColors.buttonFrame, main = chosen)
        isSelected = chosen
        addView(iconView(context, icon, tint, 22f), LinearLayout.LayoutParams(dp(22f), dp(22f)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = label
                setTextColor(ink)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTypeface(null, if (chosen) Typeface.BOLD else Typeface.NORMAL)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.MIDDLE
            })
            if (below.isNotEmpty()) {
                addView(small(12f).apply {
                    text = below
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.START
                })
            }
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(12f) })
        if (chosen) addView(iconView(context, ChromeIcons.Icon.CHECK, ink, 20f), LinearLayout.LayoutParams(dp(20f), dp(20f)).apply { marginStart = dp(8f) })
        setOnClickListener {
            closeMenu()
            onClick()
        }
    }

    // ---- what is asked on top ------------------------------------------------------------------------------

    /** Asks for one line of text; [accept] says what is wrong with it, or null when it was taken. */
    private fun ask(title: Int, text: String, hint: Int, yes: Int, accept: (String) -> Int?) {
        closeMenu()
        val field = EditText(context).apply {
            setText(text)
            setSelection(text.length)
            this.hint = context.getString(hint)
            setHintTextColor(ChromeColors[ChromeRole.FIELD_HINT])
            setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val wrong = small(14f).apply { setTextColor(ChromeColors[ChromeRole.FILE_BAR_LOW]); visibility = View.GONE }
        val dialog = AlertDialog.Builder(context, R.style.Theme_Urik_Dialog)
            .setTitle(title)
            .setView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20f), dp(8f), dp(20f), 0)
                addView(field)
                addView(wrong)
            })
            .setPositiveButton(yes, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        asked = dialog
        dialog.show()
        field.requestFocus()
        fun go() {
            val refused = accept(field.text.toString().trim())
            if (refused == null) {
                dialog.dismiss()
            } else {
                wrong.setText(refused)
                wrong.visibility = View.VISIBLE
            }
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { go() }
        field.setOnEditorActionListener { _, _, _ -> go(); true }
    }

    private var asked: AlertDialog? = null

    override fun dismiss() {
        asked?.dismiss()
        asked = null
        super.dismiss()
    }

    private fun newDirectory() = ask(R.string.files_new_directory, "", R.string.files_directory_name, R.string.files_make) { name ->
        val dir = File(at, name)
        if (name.isNotEmpty() && name != "." && name != ".." && '/' !in name && runCatching { dir.mkdir() }.getOrDefault(false)) {
            enter(dir)
            null
        } else {
            R.string.files_make_failed
        }
    }

    /** A path typed or pasted: to a directory, or to where a file lies. */
    private fun typePath() = ask(R.string.files_go_path, at.path, R.string.files_path, R.string.files_go) { text ->
        val there = SkFiles.typed(text)
        val dir = there?.takeIf { it.isDirectory } ?: there?.takeIf { it.isFile }?.parentFile
        if (dir != null) {
            enter(dir)
            null
        } else {
            R.string.files_no_path
        }
    }

    // ---- the end -------------------------------------------------------------------------------------------

    private fun confirm() {
        when (mode) {
            FileMode.DIRECTORY -> finish(at, listOf(at))
            FileMode.OPEN -> {
                val files = taken().map { File(at, it) }
                if (files.isNotEmpty()) finish(files.singleOrNull()?.parentFile ?: at, files)
            }
            FileMode.SAVE -> {
                val file = File(at, written())
                when {
                    file.isDirectory -> say(context.getString(R.string.files_make_failed), warns = true)
                    // A file that is there is replaced only on a second word.
                    file.exists() -> asked = AlertDialog.Builder(context, R.style.Theme_Urik_Dialog)
                        .setTitle(R.string.files_replace_title)
                        .setMessage(context.getString(R.string.files_replace_one, file.name))
                        .setPositiveButton(R.string.files_replace) { _, _ -> finish(at, listOf(file)) }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                        .also { Pills.destructive(it) }
                    else -> finish(at, listOf(file))
                }
            }
        }
    }

    private fun finish(directory: File, files: List<File>) {
        FileDialogPrefs.addUsed(context, directory)
        dismiss()
        onPick(files)
    }

    /** The bar of the storage. */
    private class Bar(context: Context) : View(context) {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private var part = 0f
        private var color = 0

        fun set(part: Float, color: Int) {
            this.part = part.coerceIn(0f, 1f)
            this.color = color
            invalidate()
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            val r = height / 2f
            paint.color = ChromeColors.withAlpha(ChromeColors.switchOff, 0.5f)
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, paint)
            if (part <= 0f) return
            paint.color = color
            canvas.drawRoundRect(0f, 0f, width * part, height.toFloat(), r, r, paint)
        }
    }

    /**
     * The pills of the foot in one line at the right. Where they are too wide for one — 「このディレクトリを使う」 on
     * the folded screen — they stand under each other, the main one last. Neither is squeezed.
     */
    private inner class PillRow(context: Context) : LinearLayout(context) {
        init {
            gravity = Gravity.END
            isBaselineAligned = false
        }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val gap = dp(12f)
            var needed = gap * (childCount - 1)
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                child.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
                needed += child.measuredWidth
            }
            val stacked = needed > MeasureSpec.getSize(widthSpec)
            val wanted = if (stacked) VERTICAL else HORIZONTAL
            if (orientation != wanted) orientation = wanted
            for (i in 0 until childCount) {
                (getChildAt(i).layoutParams as LayoutParams).apply {
                    height = if (stacked) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT
                    marginStart = if (stacked || i == 0) 0 else gap
                    topMargin = if (stacked && i > 0) dp(8f) else 0
                    // Else a start margin set here is without effect.
                    resolveLayoutDirection(this@PillRow.layoutDirection)
                }
            }
            super.onMeasure(widthSpec, heightSpec)
        }
    }
}
