package com.urik.keyboard.chrome.share

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.urik.keyboard.R
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeIcons
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.FilterBar
import com.urik.keyboard.chrome.FilterMeasure
import com.urik.keyboard.chrome.Pills
import com.urik.keyboard.chrome.files.SkTags
import java.text.Collator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The installed apps by name, to take the icon of one: with the house's search field (every word, in the name or the
 * app ID) and 族, which leaves the sister apps only. Names and icons are read in the background, each icon when its
 * row comes into view.
 */
internal class AppIconPicker(
    private val activity: ComponentActivity,
    words: String,
    private var sistersOnly: Boolean,
    onClosed: () -> Unit,
    private val onIcon: (Drawable) -> Unit
) {
    internal class App(val info: ApplicationInfo?, val name: String, id: String, val sister: Boolean) {
        val words = SkTags.fold("$name\n$id")
        var icon: Drawable? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pm = activity.packageManager
    private var apps: List<App>? = null
    private var shown = emptyList<App>()
    private val field = EditText(activity)
    private val count = TextView(activity)
    private val clear = TextView(activity)
    private val sister = TextView(activity)
    private val adapter = Adapter()
    private val list = RecyclerView(activity)
    private val dialog: AlertDialog

    private fun dp(v: Float) = Pills.dp(activity, v)

    init {
        // As high as the window lets it be, so that it does not jump while the list grows shorter.
        val content = object : LinearLayout(activity) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) = super.onMeasure(
                widthSpec,
                if (MeasureSpec.getMode(heightSpec) == MeasureSpec.AT_MOST) MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(heightSpec), MeasureSpec.EXACTLY) else heightSpec
            )
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13f), dp(4f), dp(13f), dp(4f))
            // The field is not to open the keyboard by itself.
            isFocusableInTouchMode = true
            addView(searchField(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            val size = dp(34f) + 2 * dp(FilterMeasure.GLOW_WIDTH.dp(activity))
            addView(sister, LinearLayout.LayoutParams(size, size))
            addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        sister.apply {
            text = "族"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            includeFontPadding = false
            gravity = Gravity.CENTER
            setTextColor(ChromeColors[ChromeRole.ACCENT])
            contentDescription = activity.getString(R.string.share_sisters)
            setOnClickListener { sistersOnly = !sistersOnly; refresh() }
            // Held, it says what it does, as every filter.
            setOnLongClickListener {
                AlertDialog.Builder(activity, R.style.Theme_Urik_Dialog).setTitle(R.string.share_sisters).setMessage(R.string.share_sisters_help)
                    .setPositiveButton(android.R.string.ok, null).show()
                true
            }
        }
        list.layoutManager = GridLayoutManager(activity, if (activity.resources.configuration.screenWidthDp >= 600) 2 else 1)
        list.adapter = adapter
        dialog = AlertDialog.Builder(activity, R.style.Theme_Urik_Dialog)
            .setTitle(R.string.share_apps_title)
            .setIcon(ChromeIcons.drawable(activity, ChromeIcons.Icon.LOOK_TILES, ChromeIcons.Does.SHARE, 24f))
            .setView(content)
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { scope.cancel(); onClosed() }
            .show()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        field.setText(words)
        refresh()
        scope.launch {
            apps = withContext(Dispatchers.IO) { installed(activity) }
            refresh()
        }
    }

    fun state(): Pair<String, Boolean> = field.text.toString() to sistersOnly

    fun dismiss() = dialog.dismiss()

    private fun searchField(): View = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14f), dp(2f), dp(12f), dp(2f))
        background = GradientDrawable().apply {
            cornerRadius = dp(24f).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(maxOf(1, dp(FilterMeasure.OFF_FRAME.dp(activity))), ChromeColors[ChromeRole.FILTER_FIELD])
        }
        addView(View(activity).apply { background = ChromeIcons.drawable(activity, ChromeIcons.Icon.SEARCH, ChromeColors[ChromeRole.FILTER_FIELD], 18f) },
            LinearLayout.LayoutParams(dp(18f), dp(18f)))
        field.apply {
            setHint(R.string.share_apps_hint)
            setHintTextColor(ChromeColors[ChromeRole.FIELD_HINT])
            setTextColor(ChromeColors[ChromeRole.FIELD_TEXT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            background = null
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(10f), dp(8f), dp(6f), dp(8f))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) = refresh()
            })
        }
        addView(field, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        clear.apply {
            text = "✕"
            setTextColor(ChromeColors[ChromeRole.FILTER_COUNT])
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(8f), dp(4f), dp(6f), dp(4f))
            contentDescription = activity.getString(R.string.filter_clear_text)
            setOnClickListener { field.setText("") }
        }
        addView(clear)
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        count.setPadding(dp(4f), 0, dp(2f), 0)
        addView(count)
    }

    @Suppress("NotifyDataSetChanged")
    private fun refresh() {
        val all = apps
        shown = found(all.orEmpty(), field.text.toString(), sistersOnly)
        adapter.notifyDataSetChanged()
        list.scrollToPosition(0)
        clear.visibility = if (field.text.isEmpty()) View.GONE else View.VISIBLE
        count.visibility = if (all == null) View.GONE else View.VISIBLE
        count.text = SpannableStringBuilder().apply {
            append(shown.size.toString(), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(ChromeColors[ChromeRole.FILTER_COUNT]), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append(" / ${all.orEmpty().size}", ForegroundColorSpan(ChromeColors[ChromeRole.FILTER_HELP]), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        sister.setTypeface(null, if (sistersOnly) Typeface.BOLD else Typeface.NORMAL)
        sister.isSelected = sistersOnly
        sister.background = FilterBar.frame(activity, ChromeColors[ChromeRole.ACCENT], sistersOnly).let {
            // The frame that is on has room for its glow in itself.
            if (sistersOnly) it else android.graphics.drawable.InsetDrawable(it, dp(FilterMeasure.GLOW_WIDTH.dp(activity)))
        }
    }

    private class Holder(row: View, val icon: ImageView, val name: TextView) : RecyclerView.ViewHolder(row) {
        var app: App? = null
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = shown.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val icon = ImageView(activity)
            val name = TextView(activity).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(ChromeColors[ChromeRole.MENU_LABEL])
            }
            val row = LinearLayout(activity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12f), dp(7f), dp(14f), dp(7f))
                background = Pills.background(activity, ChromeColors[ChromeRole.MENU_FRAME])
                layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(3f), dp(3f), dp(3f), dp(3f)) }
                addView(icon, LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) })
                addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            return Holder(row, icon, name)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val app = shown[position]
            holder.app = app
            holder.name.text = app.name
            holder.icon.setImageDrawable(app.icon)
            holder.itemView.setOnClickListener {
                val icon = app.icon ?: app.info?.loadIcon(pm) ?: return@setOnClickListener
                dialog.dismiss()
                onIcon(icon)
            }
            if (app.icon == null && app.info != null) {
                scope.launch {
                    // Scrolled past in the meantime: not worth reading now.
                    val icon = withContext(Dispatchers.IO) { if (holder.app === app) app.info.loadIcon(pm) else null } ?: return@launch
                    app.icon = icon
                    if (holder.app === app) holder.icon.setImageDrawable(icon)
                }
            }
        }
    }

    companion object {
        fun found(apps: List<App>, words: String, sistersOnly: Boolean): List<App> {
            val all = SkTags.fold(words).split(' ', '\u3000').filter { it.isNotEmpty() }
            return apps.filter { a -> (!sistersOnly || a.sister) && all.all { it in a.words } }
        }

        private fun installed(context: Context): List<App> {
            val pm = context.packageManager
            val collator = Collator.getInstance()
            return runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
                .map { App(it, it.loadLabel(pm).toString(), it.packageName, it.packageName.startsWith("shiroikuma.") || it.metaData?.containsKey("shiroikuma.automation.contract") == true) }
                .sortedWith { a, b -> collator.compare(a.name, b.name) }
        }
    }
}
