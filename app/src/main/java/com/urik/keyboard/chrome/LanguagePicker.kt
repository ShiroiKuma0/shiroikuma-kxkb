package com.urik.keyboard.chrome

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.icu.util.ULocale
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.urik.keyboard.R
import java.util.Locale

/**
 * The App language dialog: 日本語 and English as two full-width pills on top, which never scroll; under
 * them one framed box that scrolls by itself — "System default" first, then every other declared language
 * by its own name. Each line: the selection mark, the flag, the language in its own language with its
 * country beneath in dim gold, and the tag in a column at the right. Inside the box only the current
 * language is a pill.
 */
object LanguagePicker {
    private class Lang(val tag: String, val shown: String, val name: String, val country: String, val flag: Int)

    private fun flagOf(region: String): Int = when (region) {
        "JP" -> R.drawable.sk_flag_jp; "US" -> R.drawable.sk_flag_us; "CZ" -> R.drawable.sk_flag_cz
        "DE" -> R.drawable.sk_flag_de; "ES" -> R.drawable.sk_flag_es; "FR" -> R.drawable.sk_flag_fr
        "SA" -> R.drawable.sk_flag_sa; "BG" -> R.drawable.sk_flag_bg; "GR" -> R.drawable.sk_flag_gr
        "IR" -> R.drawable.sk_flag_ir; "IT" -> R.drawable.sk_flag_it; "NL" -> R.drawable.sk_flag_nl
        "PL" -> R.drawable.sk_flag_pl; "PT" -> R.drawable.sk_flag_pt; "RU" -> R.drawable.sk_flag_ru
        "SK" -> R.drawable.sk_flag_sk; "SE" -> R.drawable.sk_flag_se; "UA" -> R.drawable.sk_flag_ua
        else -> R.drawable.sk_flag_globe
    }

    /**
     * A language declared without a country is shown with its main country — flag, country line and tag
     * alike — taken from the language's likely country. Portuguese is Portugal's, and Arabic stands under
     * Saudi Arabia's flag, against the likely-country table (Brazil, Egypt).
     */
    private fun lang(tag: String): Lang {
        val locale = Locale.forLanguageTag(tag)
        val region = locale.country.ifEmpty {
            when (locale.language) {
                "pt" -> "PT"
                "ar" -> "SA"
                else -> try { ULocale.addLikelySubtags(ULocale.forLanguageTag(tag)).country } catch (_: Throwable) { "" }
            }
        }
        val full = if (region.isEmpty()) locale else Locale(locale.language, region)
        val name = locale.getDisplayLanguage(locale).replaceFirstChar { it.uppercase(locale) }.ifEmpty { tag }
        val shown = if (region.isEmpty()) tag else "${locale.language}-$region"
        return Lang(tag, shown, name, full.getDisplayCountry(locale), flagOf(region))
    }

    /** The name of the language in force, for the row that opens the dialog. */
    fun currentName(context: Context): String {
        val tag = AppLanguage.current(context)
        return if (tag.isEmpty()) context.getString(R.string.keyboard_ui_app_language_system) else lang(tag).name
    }

    fun show(context: Context, onChosen: () -> Unit = {}) {
        fun dp(v: Float) = Pills.dp(context, v)
        val langs = AppLanguage.declared(context).map { lang(it) }.toMutableList()
        val currentTag = AppLanguage.current(context)
        // A language chosen earlier that is no longer declared stays in force until another is picked, so
        // it is shown, as the current row, and not passed off as "System default".
        if (currentTag.isNotEmpty() && langs.none { it.tag == currentTag }) langs.add(lang(currentTag))
        val pinned = listOf("ja", "en").mapNotNull { t -> langs.firstOrNull { it.tag == t } }
        val boxed = listOf(Lang("", "", context.getString(R.string.keyboard_ui_app_language_system), "", R.drawable.sk_flag_globe)) +
            langs.filter { it !in pinned }.sortedWith(compareBy({ it.name }, { it.tag }))
        val current = (pinned + boxed).firstOrNull { it.tag == currentTag } ?: boxed.first()

        val ink = ChromeColors[ChromeRole.DIALOG_TEXT]
        val note = ChromeColors.note
        fun mark(on: Boolean): Drawable {
            val c = ChromeColors[if (on) ChromeRole.MARK_ON else ChromeRole.MARK_OFF]
            val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT); setStroke(dp(2f), c) }
            if (!on) return ring
            val dot = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }
            return LayerDrawable(arrayOf(ring, dot)).apply { setLayerInset(1, dp(6f), dp(6f), dp(6f), dp(6f)) }
        }
        var dialog: AlertDialog? = null

        /** One line; [pill] = one of the pinned pair, which is a pill whether chosen or not. */
        fun line(lang: Lang, pill: Boolean): View {
            val on = lang === current
            return LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                // The tag column stays at the right for right-to-left languages too.
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                setPadding(dp(14f), dp(7f), dp(16f), dp(7f))
                background = when {
                    on -> Pills.background(context, ChromeColors[ChromeRole.LIST_SELECTED], main = true)
                    pill -> Pills.background(context, ChromeColors.buttonFrame, main = false)
                    else -> null
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    AppLanguage.set(context, lang.tag)
                    dialog?.dismiss()
                    onChosen()
                }
                addView(View(context).apply { background = mark(on) },
                    LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(12f) })
                addView(ImageView(context).apply {
                    setImageResource(lang.flag)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, LinearLayout.LayoutParams(dp(28f), dp(26f)).apply { marginEnd = dp(12f) })
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(context).apply {
                        text = lang.name
                        setTextColor(ink)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        textDirection = View.TEXT_DIRECTION_LTR
                        setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                    })
                    if (lang.country.isNotEmpty()) addView(TextView(context).apply {
                        text = lang.country
                        setTextColor(note)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        textDirection = View.TEXT_DIRECTION_LTR
                    })
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (lang.shown.isNotEmpty()) addView(TextView(context).apply {
                    text = lang.shown
                    setTextColor(note)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.MONOSPACE
                    setPadding(dp(10f), 0, 0, 0)
                })
            }
        }

        val match = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(8f), dp(14f), dp(4f))
        }
        // The pinned pair: always visible, never scrolled away.
        pinned.forEach { content.addView(line(it, true), match().apply { bottomMargin = dp(6f) }) }
        // The box with everything else.
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var currentRow: View? = null
        boxed.forEachIndexed { index, lang ->
            val on = lang === current
            // A hairline between rows, but none right above or below the pill of the current row.
            if (index > 0 && !on && boxed[index - 1] !== current) {
                list.addView(View(context).apply { setBackgroundColor(ChromeColors[ChromeRole.LIST_DIVIDER]) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                        marginStart = dp(14f)
                        marginEnd = dp(14f)
                    })
            }
            val row = line(lang, false)
            if (on) currentRow = row
            list.addView(row, match())
        }
        val scroller = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            addView(list)
        }
        content.addView(FrameLayout(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(10f).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(maxOf(1, dp(1.25f)), ChromeColors[ChromeRole.DIALOG_FRAME])
            }
            setPadding(dp(5f), dp(5f), dp(5f), dp(5f))
            addView(scroller)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(4f) })
        dialog = AlertDialog.Builder(context, R.style.Theme_Urik_Dialog)
            .setCustomTitle(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(22f), dp(18f), dp(22f), dp(6f))
                addView(View(context).apply {
                    background = ChromeIcons.drawable(context, ChromeIcons.Icon.GLOBE, ChromeColors[ChromeRole.SEC_WORDS], 24f)
                }, LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(10f) })
                addView(TextView(context).apply {
                    text = context.getString(R.string.keyboard_ui_app_language)
                    setTextColor(ChromeColors[ChromeRole.DIALOG_TITLE])
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    setTypeface(null, Typeface.BOLD)
                })
            })
            .setView(content)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        // Open with the current language in view.
        currentRow?.let { r -> scroller.post { scroller.scrollTo(0, (r.top - dp(60f)).coerceAtLeast(0)) } }
    }
}
