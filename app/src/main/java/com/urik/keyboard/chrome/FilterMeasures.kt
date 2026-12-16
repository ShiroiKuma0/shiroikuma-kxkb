package com.urik.keyboard.chrome

import android.content.Context
import com.urik.keyboard.R

/**
 * The measures of the filter look, settable on the UI page in the section “Filters” beside its colours (the
 * black-yellow rule: “every measure and colour is a role”). Each is stored as a whole number of [unit]s in the
 * chrome preferences, so it travels in the export with the colours; unset = the rule's own value.
 */
enum class FilterMeasure(
    val key: String,
    val labelRes: Int,
    val noteRes: Int,
    /** The rule's value, in units. */
    val default: Int,
    val min: Int,
    val max: Int,
    val unit: Unit
) {
    OFF_FRAME("off_frame", R.string.filter_measure_off_frame, R.string.filter_measure_off_frame_note, 5, 2, 12, Unit.QUARTER_DP),
    ON_FRAME("on_frame", R.string.filter_measure_on_frame, R.string.filter_measure_on_frame_note, 12, 4, 24, Unit.QUARTER_DP),
    GLOW_WIDTH("glow_width", R.string.filter_measure_glow_width, R.string.filter_measure_glow_width_note, 16, 0, 40, Unit.QUARTER_DP),
    GLOW_STRENGTH("glow_strength", R.string.filter_measure_glow_strength, R.string.filter_measure_glow_strength_note, 35, 0, 100, Unit.PERCENT),
    BAR_HEIGHT("bar_height", R.string.filter_measure_bar_height, R.string.filter_measure_bar_height_note, 16, 8, 40, Unit.DP),
    BAR_DIM("bar_dim", R.string.filter_measure_bar_dim, R.string.filter_measure_bar_dim_note, 38, 5, 100, Unit.PERCENT),
    BADGE_SIZE("badge_size", R.string.filter_measure_badge_size, R.string.filter_measure_badge_size_note, 16, 10, 28, Unit.DP),
    PANEL_FRAME("panel_frame", R.string.filter_measure_panel_frame, R.string.filter_measure_panel_frame_note, 5, 2, 12, Unit.QUARTER_DP),
    PANEL_RADIUS("panel_radius", R.string.filter_measure_panel_radius, R.string.filter_measure_panel_radius_note, 14, 0, 28, Unit.DP);

    enum class Unit { DP, QUARTER_DP, PERCENT }

    private val prefKey get() = "fm_$key"

    /** The stored value in units (the default when unset or out of range). */
    fun units(context: Context): Int =
        try {
            ChromeColors.prefs(context)?.getInt(prefKey, default)?.takeIf { it in min..max } ?: default
        } catch (_: Throwable) {
            default
        }

    fun set(context: Context, units: Int?) {
        try {
            val e = ChromeColors.prefs(context)?.edit() ?: return
            if (units == null || units == default) e.remove(prefKey) else e.putInt(prefKey, units.coerceIn(min, max))
            e.apply()
        } catch (_: Throwable) {
        }
    }

    /** In dp, for a [Unit.DP] or [Unit.QUARTER_DP] measure. */
    fun dp(context: Context): Float = units(context) * if (unit == Unit.QUARTER_DP) 0.25f else 1f

    /** As a fraction 0–1, for a [Unit.PERCENT] measure. */
    fun fraction(context: Context): Float = units(context) / 100f

    /** “1.25 dp”, “38 %”. */
    fun format(units: Int): String = when (unit) {
        Unit.DP -> "$units dp"
        Unit.QUARTER_DP -> {
            val v = units * 0.25f
            (if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString().trimEnd('0')) + " dp"
        }
        Unit.PERCENT -> "$units %"
    }
}
