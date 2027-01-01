package com.urik.keyboard.chrome.share

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import android.content.SharedPreferences
import com.urik.keyboard.chrome.ChromeColors
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the share dialog remembers — the order of its pills, the hidden apps, the direct targets — and how it
 * speaks with the apps that offer places of their own (one paired device of 魔法絨毯, for instance). The contract
 * is written down in 書類管理's skui/SkShareDestination.kt: an app that answers [ACTION_PICK] lets one of its
 * destinations be chosen and gives back an opaque text, which goes with every later share.
 *
 * Kept with the colours, so it all travels in the export.
 */
internal object ShareTargets {
    // Both named in the manifest's queries.
    const val ACTION_PICK = "shiroikuma.action.PICK_SHARE_DESTINATION"
    private const val ACTION_SEND_TO = "shiroikuma.action.SEND_TO_DESTINATION"
    const val EXTRA_DESTINATION = "shiroikuma.extra.SHARE_DESTINATION"
    const val EXTRA_LABEL = "shiroikuma.extra.SHARE_DESTINATION_LABEL"

    const val EXTRA_ICON = "shiroikuma.extra.SHARE_DESTINATION_ICON"
    const val EXTRA_PROTECTED = "shiroikuma.extra.SHARE_DESTINATION_PROTECTED"
    private const val META_TEXT = "shiroikuma.share.TEXT"

    private const val EDITS = "share_edits"
    private const val ORDER = "share_order"
    private const val HIDDEN = "share_hidden"
    private const val LINKS = "share_links"
    private const val DAY = 24 * 3600 * 1000L

    /** A direct target. [name] and [picture], a small PNG in Base64, are what its app gave when it was chosen. */
    data class Link(val app: String, val destination: String, val name: String, val picture: String? = null) {
        val key: String get() = "link:$app:$destination"
    }

    /**
     * What was changed on a pill in its editor: only what differs from the pill as it is by itself. [icon] is a key of
     * [SharePill.GLYPHS]; [picture] stands in its place: a PNG in Base64, of an app's icon or of any picture.
     */
    data class Edit(
        val name: String? = null,
        val icon: String? = null,
        val color: Int? = null,
        val colorsFrame: Boolean = false,
        val colorsText: Boolean = false,
        val picture: String? = null,
        val isAppIcon: Boolean = false
    ) {
        val changes: Boolean get() = name != null || icon != null || color != null || picture != null
    }

    private fun read(context: Context, key: String): JSONArray =
        runCatching { JSONArray(ChromeColors.prefs(context)?.getString(key, null) ?: "[]") }.getOrDefault(JSONArray())

    private fun write(context: Context, key: String, value: JSONArray?) {
        ChromeColors.prefs(context)?.edit()?.putString(key, value?.toString())?.apply()
    }

    private fun words(a: JSONArray): List<String> = (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }

    fun order(context: Context): List<String> = words(read(context, ORDER))

    fun setOrder(context: Context, order: List<String>) = write(context, ORDER, if (order.isEmpty()) null else JSONArray(order))

    fun hidden(context: Context): List<String> = words(read(context, HIDDEN))

    fun setHidden(context: Context, key: String, hide: Boolean) =
        write(context, HIDDEN, JSONArray(hidden(context) - key + if (hide) listOf(key) else emptyList()))

    fun links(context: Context): List<Link> {
        val a = read(context, LINKS)
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .map { Link(it.optString("app"), it.optString("destination"), it.optString("name"), it.optString("picture").ifEmpty { null }) }
            .filter { it.app.isNotEmpty() && it.destination.isNotEmpty() }
    }

    /** The edits by the key of their pill. Those of an app that is gone stay: it may come back. */
    fun edits(context: Context): Map<String, Edit> = runCatching {
        val all = JSONObject(ChromeColors.prefs(context)?.getString(EDITS, null) ?: "{}")
        all.keys().asSequence().mapNotNull { key ->
            val e = all.optJSONObject(key) ?: return@mapNotNull null
            key to Edit(
                e.optString("name").ifEmpty { null }, e.optString("icon").ifEmpty { null }, if (e.has("color")) e.optInt("color") else null,
                e.optBoolean("frame"), e.optBoolean("text"), e.optString("picture").ifEmpty { null }, e.optBoolean("appIcon")
            )
        }.toMap()
    }.getOrDefault(emptyMap())

    private fun SharedPreferences.Editor.putEdits(edits: Map<String, Edit>) {
        val all = JSONObject()
        for ((key, e) in edits) {
            all.put(key, JSONObject().apply {
                e.name?.let { put("name", it) }
                e.icon?.let { put("icon", it) }
                e.color?.let { put("color", it) }
                if (e.colorsFrame) put("frame", true)
                if (e.colorsText) put("text", true)
                e.picture?.let { put("picture", it) }
                if (e.picture != null && e.isAppIcon) put("appIcon", true)
            })
        }
        putString(EDITS, all.toString())
    }

    private fun SharedPreferences.Editor.putLinks(links: List<Link>) {
        putString(LINKS, JSONArray(links.map {
            JSONObject().put("app", it.app).put("destination", it.destination).put("name", it.name).apply { it.picture?.let { p -> put("picture", p) } }
        }).toString())
    }

    fun setEdit(context: Context, key: String, edit: Edit?) {
        val edits = edits(context)
        ChromeColors.prefs(context)?.edit()?.apply { putEdits(if (edit == null) edits - key else edits + (key to edit)) }?.apply()
    }

    /**
     * Puts [link] in the place of the one with [oldKey], or before all others when that is null. Another destination
     * means another key: the place in the order and the edits move along, all in one write. False, and nothing
     * written, when another pill has this destination already.
     */
    fun saveLink(context: Context, oldKey: String?, link: Link, edit: Edit?): Boolean {
        val key = link.key
        val links = links(context).toMutableList()
        if (key != oldKey && links.any { it.key == key }) return false
        val at = links.indexOfFirst { it.key == oldKey }
        if (at >= 0) links[at] = link else links += link
        val order = order(context)
        val newOrder = when (oldKey) {
            null -> listOf(key) + (order - key)
            key -> order
            else -> (order - key).map { if (it == oldKey) key else it }
        }
        val edits = edits(context).filterKeys { it != key && it != oldKey } + if (edit == null) emptyMap() else mapOf(key to edit)
        ChromeColors.prefs(context)?.edit()?.apply {
            putLinks(links)
            putString(ORDER, JSONArray(newOrder).toString())
            putEdits(edits)
        }?.apply()
        return true
    }

    fun remove(context: Context, link: Link) {
        val links = links(context).filter { it.key != link.key }
        val order = order(context) - link.key
        val edits = edits(context) - link.key
        ChromeColors.prefs(context)?.edit()?.apply {
            putLinks(links)
            putString(ORDER, JSONArray(order).toString())
            putEdits(edits)
        }?.apply()
    }

    /**
     * The order to keep, once [shown] stand as they do. The dialog shows only the apps for the kind of thing that
     * is shared; those not on it stay behind the one they used to follow.
     */
    fun merged(before: List<String>, shown: List<String>): List<String> {
        val first = mutableListOf<String>()
        val behind = mutableMapOf<String, MutableList<String>>()
        var last: String? = null
        for (key in before) {
            val l = last
            when {
                key in shown -> last = key
                l == null -> first += key
                else -> behind.getOrPut(l) { mutableListOf() } += key
            }
        }
        return first + shown.flatMap { listOf(it) + behind[it].orEmpty() }
    }

    /** The apps that have places of their own to offer: package and name. */
    fun offering(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(ACTION_PICK), PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(pm).toString() }
    }

    /** The intent that sends [text] as it is; null where the app does not say that it takes one without a file. */
    fun sendingText(context: Context, link: Link, text: String): Intent? {
        val intent = Intent(ACTION_SEND_TO).setPackage(link.app).setType("text/plain")
        val to = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.GET_META_DATA)
            .firstOrNull { it.activityInfo.exported && it.activityInfo.metaData?.getBoolean(META_TEXT) == true } ?: return null
        return intent.setComponent(ComponentName(to.activityInfo.packageName, to.activityInfo.name))
            .putExtra(EXTRA_DESTINATION, link.destination).putExtra(Intent.EXTRA_TEXT, text)
    }

    /** The intent that sends [file] to the target at once; null when the app is gone. */
    fun sending(context: Context, link: Link, file: Uri, type: String): Intent? {
        // First the app's own small dialog over our screen, else its ordinary share.
        for (action in listOf(ACTION_SEND_TO, Intent.ACTION_SEND)) {
            val intent = Intent(action).setPackage(link.app).setType(type)
            val to = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).firstOrNull { it.activityInfo.exported } ?: continue
            intent.component = ComponentName(to.activityInfo.packageName, to.activityInfo.name)
            intent.putExtra(EXTRA_DESTINATION, link.destination)
            intent.putExtra(Intent.EXTRA_STREAM, file)
            // The right to read goes by the clip data, which the system fills for its own actions only.
            intent.clipData = ClipData.newRawUri("", file)
            return intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return null
    }

    /** A text on its way to a target that takes only files becomes one; those of earlier days are cleared away. */
    fun textFile(context: Context, name: String, text: String): Uri {
        val root = File(context.cacheDir, "export/share")
        val now = System.currentTimeMillis()
        root.listFiles()?.filter { now - it.lastModified() > DAY }?.forEach { it.deleteRecursively() }
        val file = File(File(root, now.toString()).apply { mkdirs() }, "$name.txt")
        file.writeText(text)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
