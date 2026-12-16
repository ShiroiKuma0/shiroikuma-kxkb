package com.urik.keyboard.data

import android.content.Context
import android.content.SharedPreferences
import com.urik.keyboard.service.FoldState

/**
 * Which layout the keyboard shows BEFORE FIRST UNLOCK (Direct Boot / BFU), stored in DEVICE-PROTECTED
 * storage — the one store readable on the lock screen (DataStore, Room and `filesDir` are all locked there,
 * which is why the BFU layout used to be a hardcoded constant). Read synchronously on the show path, exactly
 * like the cold-start window-height cache in `UrikInputMethodService`.
 *
 * Every accessor is total: a missing store, a garbled value or an id that no longer resolves to a bundled
 * asset all fall back to [DEFAULT_LAYOUT_ID]. A throw here would leave the lock screen without a keyboard,
 * so nothing in this file may propagate one.
 *
 * Only BUNDLED (asset) layouts can be picked — the user's custom copies live in credential-protected
 * `filesDir` and are unreadable while locked (see [CustomLayoutStore]).
 */
object BfuLayoutPrefs {
    /** The hard fallback: the no-prediction GNU QWERTY 10c board, always present in the APK assets. */
    const val DEFAULT_LAYOUT_ID = "gnu_qwerty_5r10c"

    /** The unset pick of the semi-folded and the unfolded screen: GNU 15c (白い熊, 2026-12-16). */
    const val DEFAULT_OPEN_ID = "gnu_5r15c"

    /** The unset pick of the folded screen: the English 10c with one spacebar (白い熊, 2026-12-16). */
    const val DEFAULT_FOLDED_ID = "en_5r10c_closed"

    /**
     * The height of the whole lock-screen keyboard, toolbar included, as a share of the screen height —
     * measured on 白い熊's screenshots of 2026-12-17: 1021 px folded and 1258 px semi-folded, of 2232 px.
     * The unfolded screen has the semi-folded share.
     */
    const val FOLDED_HEIGHT_SHARE = 1021f / 2232f
    const val OPEN_HEIGHT_SHARE = 1258f / 2232f

    private const val PREFS_NAME = "kb_bfu"
    private const val KEY_LAYOUT_ID = "bfu_layout_id"
    private const val KEY_LAYOUT_ID_FOLDED = "bfu_layout_id_folded"
    private const val KEY_LAYOUT_ID_SEMI = "bfu_layout_id_semi"
    private const val KEY_OPEN_15C_DONE = "bfu_open_15c_2026_12_17"

    /** Registry ids are `[a-z0-9_]` — anything else is garbage (or a path escape) and is ignored. */
    private val VALID_ID = Regex("[a-z0-9_]{1,64}")

    /**
     * The picked layout id of the unfolded screen — the one pick there was before the fold states got their
     * own — or [DEFAULT_OPEN_ID] when unset, or [DEFAULT_LAYOUT_ID] when unreadable/malformed.
     */
    fun layoutId(context: Context): String = read(context, KEY_LAYOUT_ID, DEFAULT_OPEN_ID)

    /** The picked layout id of the semi-folded screen; unset, it is the unfolded pick. */
    fun semiLayoutId(context: Context): String = read(context, KEY_LAYOUT_ID_SEMI, layoutId(context))

    /** The picked layout id of the folded screen, or [DEFAULT_FOLDED_ID] when unset. */
    fun foldedLayoutId(context: Context): String = read(context, KEY_LAYOUT_ID_FOLDED, DEFAULT_FOLDED_ID)

    /** The pick for the fold state the keyboard is shown in. */
    fun layoutId(context: Context, fold: FoldState): String = when (fold) {
        FoldState.FOLDED -> foldedLayoutId(context)
        FoldState.SEMI_FOLDED -> semiLayoutId(context)
        FoldState.UNFOLDED -> layoutId(context)
    }

    private fun read(context: Context, key: String, unset: String): String = try {
        val p = prefs(context)
        if (p == null) {
            DEFAULT_LAYOUT_ID
        } else {
            val v = p.getString(key, null)
            when {
                v == null -> unset
                VALID_ID.matches(v) -> v
                else -> DEFAULT_LAYOUT_ID
            }
        }
    } catch (_: Throwable) {
        DEFAULT_LAYOUT_ID
    }

    /**
     * Store the pick (written from the settings UI, and from a backup restore). A blank/invalid id clears it.
     *
     * **`commit()`, not `apply()` — deliberately.** This is the one lazily-flushed write on the restore path:
     * every other store a restore touches is durable by the time its call returns (DataStore commits through a
     * temp file and rename, Room commits its transaction, the layout stores write real files). `apply()` only
     * schedules the disk write, and 応用管理 **force-stops this app with a SIGKILL the instant an import
     * reports success** — which is correct on its side, because a process shutting down orderly would write
     * its cached preferences back out and silently undo the import. A SIGKILL bypasses the `QueuedWork` flush
     * that would otherwise save us, so an `apply()` in flight is simply lost and the restore reports success
     * over a lock-screen keyboard that quietly fell back to the default. It is one short string; the
     * synchronous write costs nothing worth having.
     */
    fun setLayoutId(context: Context, id: String) = write(context, KEY_LAYOUT_ID, id)

    /** Store the pick of the folded screen — written the same way as [setLayoutId]. */
    fun setFoldedLayoutId(context: Context, id: String) = write(context, KEY_LAYOUT_ID_FOLDED, id)

    /** Store the pick of the semi-folded screen — written the same way as [setLayoutId]. */
    fun setSemiLayoutId(context: Context, id: String) = write(context, KEY_LAYOUT_ID_SEMI, id)

    /**
     * Once: the semi-folded and the unfolded lock screen are set to GNU 15c — the stock 15c that became 白い熊's
     * own on 2026-12-17 (“use it in the BFU”). Picks made after that are kept; the folded pick is not touched.
     */
    fun migrateOpenTo15c(context: Context) {
        try {
            val p = prefs(context) ?: return
            if (p.getBoolean(KEY_OPEN_15C_DONE, false)) return
            p.edit()
                .putString(KEY_LAYOUT_ID, DEFAULT_OPEN_ID)
                .remove(KEY_LAYOUT_ID_SEMI)
                .putBoolean(KEY_OPEN_15C_DONE, true)
                .commit()
        } catch (_: Throwable) {
        }
    }

    private fun write(context: Context, key: String, id: String) {
        try {
            val editor = prefs(context)?.edit() ?: return
            if (VALID_ID.matches(id)) editor.putString(key, id) else editor.remove(key)
            editor.commit()
        } catch (_: Throwable) {
            // A failed write just leaves the previous (or default) layout in place — never fatal.
        }
    }

    private fun prefs(context: Context): SharedPreferences? = try {
        (context.createDeviceProtectedStorageContext() ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    } catch (_: Throwable) {
        null
    }
}
