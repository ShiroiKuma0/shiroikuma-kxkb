package com.urik.keyboard.chrome

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import com.urik.keyboard.R
import com.urik.keyboard.utils.KxkbToast

/**
 * What this app is: the table of versions, times, author and licence with the pill to the source code. The
 * one block behind both the kxkb UI page and the About page, so the two always say the same.
 */
object AboutBlock {
    /** [indentDp] is where the text starts: under the heading's label. */
    fun contents(c: Context, indentDp: Float): View {
        fun dp(v: Float) = Pills.dp(c, v)
        val info = try { c.packageManager.getPackageInfo(c.packageName, 0) } catch (_: Throwable) { null }
        val column = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT)
        val versionName = info?.versionName.orEmpty()
        val started = System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime())
        val ran = (System.currentTimeMillis() - started) / 60000
        val rows = listOfNotNull(
            R.string.chrome_about_package to c.packageName,
            versionName.takeIf { it.isNotEmpty() }?.let { R.string.chrome_about_version to it },
            info?.let { R.string.chrome_about_version_code to androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it).toString() },
            R.string.chrome_about_build to if (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) "debug" else "release",
            info?.let { R.string.chrome_about_first_installed to stamp.format(java.util.Date(it.firstInstallTime)) },
            info?.let { R.string.chrome_about_this_installed to stamp.format(java.util.Date(it.lastUpdateTime)) },
            R.string.chrome_about_running_since to stamp.format(java.util.Date(started)) + " (" +
                c.getString(R.string.chrome_about_running_for, (ran / 1440).toInt(), ((ran / 60) % 24).toInt(), (ran % 60).toInt()) + ")",
            R.string.chrome_about_author to "白い熊",
            R.string.chrome_about_licence to "GPL-3.0-or-later"
        )
        val table = TableLayout(c).apply {
            setPadding(dp(indentDp), dp(4f), dp(16f), dp(6f))
            setColumnShrinkable(1, true)
        }
        rows.forEach { (label, value) ->
            table.addView(TableRow(c).apply {
                addView(TextView(c).apply {
                    setText(label)
                    setTextColor(ChromeColors.note)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, dp(2f), dp(14f), dp(2f))
                })
                addView(TextView(c).apply {
                    text = value
                    setTextColor(ChromeColors.text)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextIsSelectable(true)
                    setPadding(0, dp(2f), 0, dp(2f))
                })
            })
        }
        column.addView(table)
        val address = c.getString(R.string.chrome_about_repo)
        column.addView(LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(indentDp), dp(2f), dp(16f), dp(8f))
            addView(Pills.iconPill(c, c.getString(R.string.chrome_about_source), ChromeIcons.Icon.EXPORT,
                ChromeIcons.color(ChromeIcons.Does.SHARE), opens = true) {
                try {
                    c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(address))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Throwable) {
                    KxkbToast.show(c, c.getString(R.string.chrome_about_no_browser))
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(TextView(c).apply {
                text = address
                setTextColor(ChromeColors.note)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(4f), dp(3f), 0, 0)
            })
        })
        return column
    }
}
