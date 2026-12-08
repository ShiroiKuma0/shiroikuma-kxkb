package com.urik.keyboard.chrome

import android.content.res.Resources
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import androidx.annotation.Keep
import org.xmlpull.v1.XmlPullParser

/**
 * Shapes a theme or a layout has to name as a drawable RESOURCE, yet which may hold no colour in XML: the
 * resource names the class (`<drawable class="…">`), and the class paints itself from the roles.
 *
 * Two rules these classes exist to keep: `super.inflate` runs first, because it is what tells the shape its
 * density (without it every copy the resources hand out scales stroke and corner up once more); and there
 * is no constant state, so the resources never cache a shape painted with colours that have since changed.
 */
@Keep
open class ChromeShape(
    private val strokeDp: Float,
    private val cornerDp: Float,
    private val paint: (ChromeShape, Int) -> Unit
) : GradientDrawable() {
    override fun inflate(r: Resources, parser: XmlPullParser, attrs: AttributeSet, theme: Resources.Theme?) {
        super.inflate(r, parser, attrs, theme)
        val density = r.displayMetrics.density
        shape = RECTANGLE
        cornerRadius = cornerDp * density
        paint(this, maxOf(1, (strokeDp * density + 0.5f).toInt()))
    }

    override fun getConstantState(): ConstantState? = null
}

/** The frame of every dialog: the dialog ground inside a 2 dp dialog frame. */
@Keep
class ChromeDialogPanel : ChromeShape(2f, 6f, { d, px ->
    d.setColor(ChromeColors[ChromeRole.DIALOG_GROUND])
    d.setStroke(px, ChromeColors[ChromeRole.DIALOG_FRAME])
})

/** The small round outline around a list row's tag. */
@Keep
class ChromeTagOutline : ChromeShape(1f, 999f, { d, px ->
    d.setColor(Color.TRANSPARENT)
    d.setStroke(px, ChromeColors[ChromeRole.LIST_SELECTED])
})
