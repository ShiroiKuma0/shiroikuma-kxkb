package com.urik.keyboard.chrome

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.urik.keyboard.R
import org.xmlpull.v1.XmlPullParser

/**
 * The language of the app's own pages, chosen on the kxkb UI page — for this app only, independent of the
 * phone's language and of the keyboard's layout language.
 *
 * The chosen tag is kept in the chrome preferences as well as handed to the system, and re-asserted at
 * every start: EMUI does not keep the system's per-app locale across a sideload update. Kept there it also
 * travels in the export with the rest of the page.
 */
object AppLanguage {
    private const val KEY = "app_language"

    /** The stored BCP-47 tag; empty = follow the phone. Null when nothing was ever chosen here. */
    fun stored(context: Context): String? =
        try { ChromeColors.prefs(context)?.getString(KEY, null) } catch (_: Throwable) { null }

    /**
     * The tag in force now ("" = the phone's language). From Android 13 the system keeps it and is asked
     * directly: AppCompat can answer only while an activity exists, which is not so at process start.
     */
    fun current(context: Context): String = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java)?.applicationLocales?.toLanguageTags().orEmpty()
        } else {
            AppCompatDelegate.getApplicationLocales().toLanguageTags()
        }.substringBefore(',')
    } catch (_: Throwable) {
        ""
    }

    fun set(context: Context, tag: String) {
        try { ChromeColors.prefs(context)?.edit()?.putString(KEY, tag)?.commit() } catch (_: Throwable) {}
        apply(context, tag)
    }

    private fun apply(context: Context, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            AppCompatDelegate.setApplicationLocales(
                if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
            )
        }
    }

    /** Put the stored choice back in force if the system lost it. Call at start, only once unlocked. */
    fun reassert(context: Context) {
        try {
            val tag = stored(context) ?: return
            if (current(context) != tag) apply(context, tag)
        } catch (_: Throwable) {
        }
    }

    /**
     * Put the chosen language in force on the KEYBOARD's own resources. The system's per-app language
     * reaches activities only: an input method's context takes its configuration from the window manager,
     * which hands it the phone's locale — so the space menu, the dialogs and the toasts of the keyboard
     * stayed in the phone's language whatever was chosen here. Reads the stored tag (device-protected), so
     * it is safe before the first unlock; call it at create, on every configuration change (each one
     * brings the phone's locale back) and when the keyboard is shown.
     */
    fun applyToKeyboard(context: Context) {
        try {
            val tag = stored(context) ?: return
            val res = context.resources
            val wanted =
                if (tag.isEmpty()) Resources.getSystem().configuration.locales else LocaleList.forLanguageTags(tag)
            if (wanted.isEmpty || res.configuration.locales == wanted) return
            val config = Configuration(res.configuration)
            config.setLocales(wanted)
            @Suppress("DEPRECATION")
            res.updateConfiguration(config, res.displayMetrics)
        } catch (_: Throwable) {
        }
    }

    /** The languages the app declares (`res/xml/locales_config.xml`), in file order. */
    fun declared(context: Context): List<String> {
        val tags = ArrayList<String>()
        try {
            val parser = context.resources.getXml(R.xml.locales_config)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "locale") {
                    parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
                        ?.takeIf { it.isNotEmpty() }?.let { tags.add(it) }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
        }
        return tags
    }
}
