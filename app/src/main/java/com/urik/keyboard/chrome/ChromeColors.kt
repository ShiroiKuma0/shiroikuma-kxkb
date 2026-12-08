package com.urik.keyboard.chrome

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

/**
 * The colour ROLES of the app's own pages (settings, Library, editor, dialogs, menus) — never the keyboard,
 * which is themed per combo through the look knobs. Every item has a role of its own ([ChromeRole]), each
 * settable on the kxkb UI page in the section of its item; no page holds a colour constant. A role that was
 * never set follows the roles its default is derived from, so changing the accent still moves everything
 * that has no colour of its own.
 *
 * Stored in DEVICE-PROTECTED preferences, like the lock-screen layout pick: the keyboard process reads the
 * roles too (its dialogs), and before first unlock nothing else is readable. Every accessor is total — an
 * unreadable store answers the defaults.
 */
object ChromeColors {
    const val PREFS_NAME = "kxkb_chrome"
    private const val PREFIX = "role_"

    @Volatile private var values: IntArray = resolve { null }

    /** True once any role is stored — pages skip the recolouring passes while it is false. */
    @Volatile var customised: Boolean = false
        private set

    /** Raised by every change, so a page built on older colours can tell and rebuild. */
    @Volatile var generation: Int = 0
        private set

    fun prefs(context: Context): SharedPreferences? = try {
        (context.applicationContext.createDeviceProtectedStorageContext() ?: context.applicationContext)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    } catch (_: Throwable) {
        null
    }

    /** Every role's value: the stored one where [stored] has it, otherwise its default over the others. */
    private fun resolve(stored: (ChromeRole) -> Int?): IntArray {
        val out = IntArray(ChromeRole.entries.size)
        val read: (ChromeRole) -> Int = { out[it.ordinal] }
        for (role in ChromeRole.RESOLUTION_ORDER) out[role.ordinal] = stored(role) ?: role.default(read)
        return out
    }

    /** Load the stored roles. Called once per process, and again after a role or a restore changed them. */
    fun load(context: Context) {
        val p = prefs(context)
        var any = false
        values = resolve { role ->
            try {
                if (p != null && p.contains(PREFIX + role.key)) p.getInt(PREFIX + role.key, 0).also { any = true } else null
            } catch (_: Throwable) {
                null
            }
        }
        customised = any
        generation++
    }

    operator fun get(role: ChromeRole): Int = values[role.ordinal]

    private val defaults: IntArray by lazy { resolve { null } }

    /** What [role] is on a fresh install — every role at its default. */
    fun defaultOf(role: ChromeRole): Int = defaults[role.ordinal]

    fun isSet(context: Context, role: ChromeRole): Boolean =
        try { prefs(context)?.contains(PREFIX + role.key) == true } catch (_: Throwable) { false }

    /** Store [color] for [role]; null puts its default back. */
    fun set(context: Context, role: ChromeRole, color: Int?) {
        try {
            val e = prefs(context)?.edit() ?: return
            if (color == null) e.remove(PREFIX + role.key) else e.putInt(PREFIX + role.key, color)
            e.commit()
        } catch (_: Throwable) {
        }
        load(context)
    }

    /** Every role back to its default. */
    fun resetAll(context: Context) {
        try {
            val e = prefs(context)?.edit() ?: return
            ChromeRole.entries.forEach { e.remove(PREFIX + it.key) }
            e.commit()
        } catch (_: Throwable) {
        }
        load(context)
    }

    /** Colour resource id → the role's present value, for [ChromePalette]. */
    fun resourceColors(): Map<Int, Int> =
        ChromeRole.entries.filter { it.colorRes != 0 }.associate { it.colorRes to this[it] }

    val accent: Int get() = this[ChromeRole.ACCENT]
    val background: Int get() = this[ChromeRole.BACKGROUND]
    val surface: Int get() = this[ChromeRole.SURFACE]
    val frame: Int get() = this[ChromeRole.FRAME]
    val text: Int get() = this[ChromeRole.TEXT]
    val note: Int get() = this[ChromeRole.NOTE]
    val heading: Int get() = this[ChromeRole.HEADING]
    val headingRule: Int get() = this[ChromeRole.HEADING_RULE]
    val switchOff: Int get() = this[ChromeRole.SWITCH_OFF]
    val delete: Int get() = this[ChromeRole.DELETE]
    val buttonText: Int get() = this[ChromeRole.BUTTON_TEXT]
    val buttonFrame: Int get() = this[ChromeRole.BUTTON_FRAME]
    val listPrimary: Int get() = this[ChromeRole.LIST_PRIMARY]
    val listSecondary: Int get() = this[ChromeRole.LIST_SECONDARY]

    /** The clear line between groups. */
    val divider: Int get() = this[ChromeRole.DIVIDER]

    /** [color] as a disabled control shows it (38 %). */
    fun disabled(color: Int): Int = withAlpha(color, 0.38f)

    fun ripple(color: Int): Int = withAlpha(color, 0.30f)

    fun withAlpha(color: Int, fraction: Float): Int =
        Color.argb((Color.alpha(color) * fraction).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    fun blend(from: Int, to: Int, t: Float): Int = Color.rgb(
        Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
        Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
        Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t)
    )
}
