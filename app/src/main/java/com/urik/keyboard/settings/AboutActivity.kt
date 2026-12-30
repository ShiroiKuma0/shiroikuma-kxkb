package com.urik.keyboard.settings

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.urik.keyboard.R
import com.urik.keyboard.chrome.AboutBlock
import com.urik.keyboard.chrome.ChromeColors
import com.urik.keyboard.chrome.ChromeRole
import com.urik.keyboard.chrome.Pills

/** The About page: the kxkb UI page's own block ([AboutBlock]) under the app's icon and name. */
class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val toolbar = MaterialToolbar(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(heading())
            addView(AboutBlock.contents(context, 48f))
        }
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            addView(column)
        }
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ChromeColors.background)
            addView(toolbar, LinearLayout.LayoutParams(match, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(scroll, LinearLayout.LayoutParams(match, 0, 1f))
        }
        setContentView(root)
        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = getString(R.string.about_title)
        }
        toolbar.setBackgroundColor(ChromeColors[ChromeRole.BAR_GROUND])
        toolbar.setTitleTextColor(ChromeColors[ChromeRole.BAR_TEXT])
        toolbar.navigationIcon?.setTint(ChromeColors[ChromeRole.BAR_ICON])

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(insets.left, insets.top, insets.right, 0)
            scroll.setPadding(0, dp(4f), 0, dp(16f) + insets.bottom)
            windowInsets
        }
    }

    /** The app's icon in its own colours and its name, in the look of a section heading. */
    private fun heading(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14f), dp(8f), dp(16f), dp(4f))
        addView(
            ImageView(context).apply { setImageDrawable(applicationInfo.loadIcon(packageManager)) },
            LinearLayout.LayoutParams(dp(25f), dp(25f)).apply { marginEnd = dp(9f) }
        )
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = applicationInfo.loadLabel(packageManager)
                setTextColor(ChromeColors.heading)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                setTypeface(null, Typeface.BOLD)
            })
            addView(
                View(context).apply { setBackgroundColor(ChromeColors.headingRule) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2.5f)).apply { topMargin = dp(2f) }
            )
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun dp(v: Float): Int = Pills.dp(this, v)
}
