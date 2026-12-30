package com.urik.keyboard.settings.wordpairs

import android.content.Context
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.urik.keyboard.R
import com.urik.keyboard.service.EnglishPronounCorrection
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.data.database.UserWordBigram
import com.urik.keyboard.utils.KxkbToast

/** The edit dialog of one word pair: the word before, the word after, and how often it was typed. */
object WordPairDialog {
    fun show(context: Context, pair: UserWordBigram, onSubmit: (wordA: String, wordB: String, count: Int) -> Unit) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }

        fun field(labelRes: Int, value: String, type: Int): EditText {
            root.addView(
                TextView(context).apply {
                    setText(labelRes)
                    textSize = 12f
                    setTextColor(ChromeColors.note)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(10) }
                }
            )
            return EditText(context).apply {
                setSingleLine()
                inputType = type
                setText(value)
                root.addView(this)
            }
        }

        val first = field(R.string.word_pairs_field_first, EnglishPronounCorrection.forDisplay(pair.wordANormalized, pair.languageTag), InputType.TYPE_CLASS_TEXT)
        val second = field(R.string.word_pairs_field_second, EnglishPronounCorrection.forDisplay(pair.wordBNormalized, pair.languageTag), InputType.TYPE_CLASS_TEXT)
        val count = field(R.string.word_pairs_field_count, pair.frequency.toString(), InputType.TYPE_CLASS_NUMBER)

        val dialog = AlertDialog.Builder(context, R.style.Theme_Urik_Dialog)
            .setTitle(R.string.word_pairs_edit_title)
            .setView(root)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.show()
        // Wired after show() so an incomplete entry keeps the dialog open.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val a = first.text?.toString()?.trim().orEmpty()
            val b = second.text?.toString()?.trim().orEmpty()
            val n = count.text?.toString()?.trim()?.toIntOrNull()
            if (a.isEmpty() || b.isEmpty() || n == null || n < 1) {
                KxkbToast.show(context, R.string.user_dictionary_incomplete)
                return@setOnClickListener
            }
            onSubmit(a, b, n)
            dialog.dismiss()
        }
    }
}
