package com.urik.keyboard.ui.keyboard.components

import android.view.MotionEvent
import com.urik.keyboard.model.KeyboardKey
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

class FlickGestureDetector {
    enum class FlickDirection {
        NONE, UP, DOWN, LEFT, RIGHT,
        UP_LEFT, UP_RIGHT, DOWN_LEFT, DOWN_RIGHT
    }

    interface FlickListener {
        fun onFlickStart(key: KeyboardKey.FlickKey, anchorX: Float, anchorY: Float)
        fun onFlickDirectionChanged(key: KeyboardKey.FlickKey, direction: FlickDirection)
        fun onFlickCommit(key: KeyboardKey.FlickKey, direction: FlickDirection)
        fun onFlickCancel()
        fun onActionTap(key: KeyboardKey.Action)
    }

    private var listener: FlickListener? = null
    private var density = 1f

    /**
     * Which compass positions the key under the finger actually carries. The host supplies this — it alone
     * resolves the shifted face and the non-text bindings. Default: all eight, i.e. the plain 45° sectors.
     */
    private var populatedDirections: (KeyboardKey.FlickKey) -> Set<FlickDirection> = { ALL_DIRECTIONS }

    /**
     * Whether the key asks for a CLEAR swipe in this direction right now — see [directionAt]. The host decides:
     * it knows whether a word is being typed and what the position holds.
     */
    private var needsClearSwipe: (KeyboardKey.FlickKey, FlickDirection) -> Boolean = { _, _ -> false }

    /** How long a clear swipe is, in dp; never shorter than an ordinary one. */
    var clearSwipeDp = DEFAULT_CLEAR_SWIPE_DP

    private var activeKey: KeyboardKey.FlickKey? = null
    private var originX = 0f
    private var originY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downTime = 0L
    private var currentDirection = FlickDirection.NONE

    private val flickCommitPx get() = FLICK_COMMIT_DP * density

    fun setFlickListener(listener: FlickListener?) {
        this.listener = listener
    }

    /** Teach the detector which directions a given key carries — see [populatedDirections]. */
    fun setPopulatedDirectionsProvider(provider: (KeyboardKey.FlickKey) -> Set<FlickDirection>) {
        populatedDirections = provider
    }

    /** Teach the detector where a short slide must stay a tap — see [needsClearSwipe]. */
    fun setClearSwipeProvider(provider: (KeyboardKey.FlickKey, FlickDirection) -> Boolean) {
        needsClearSwipe = provider
    }

    /**
     * Commit the in-progress gesture where the finger was last seen, without waiting for its release: in fast
     * typing the next key goes down before this one is lifted. Does nothing when no key is pressed.
     */
    fun finish() {
        val key = activeKey ?: return
        val direction = directionAt(key, lastX - originX, lastY - originY)
        reset()
        listener?.onFlickCommit(key, direction)
    }

    /**
     * Abandon the in-progress gesture WITHOUT committing — used when a long-press hands the touch off to the
     * extra-key strip, so the subsequent UP doesn't also fire a flick commit. No listener callback.
     */
    fun cancel() {
        reset()
    }

    fun updateDisplayMetrics(density: Float) {
        this.density = density
    }

    fun handleTouchEvent(event: MotionEvent, keyAt: (Float, Float) -> KeyboardKey?): Boolean = when (event.action) {
        MotionEvent.ACTION_DOWN -> onDown(event, keyAt)
        MotionEvent.ACTION_MOVE -> onMove(event)
        MotionEvent.ACTION_UP -> onUp(event, keyAt)
        MotionEvent.ACTION_CANCEL -> {
            reset()
            listener?.onFlickCancel()
            true
        }
        else -> false
    }

    private fun onDown(event: MotionEvent, keyAt: (Float, Float) -> KeyboardKey?): Boolean {
        reset()
        val key = keyAt(event.x, event.y) ?: return false
        return when (key) {
            is KeyboardKey.FlickKey -> {
                activeKey = key
                originX = event.x
                originY = event.y
                lastX = event.x
                lastY = event.y
                downTime = System.currentTimeMillis()
                listener?.onFlickStart(key, event.x, event.y)
                true
            }
            is KeyboardKey.Action -> {
                activeKey = null
                downTime = System.currentTimeMillis()
                true
            }
            else -> false
        }
    }

    private fun onMove(event: MotionEvent): Boolean {
        val key = activeKey ?: return false
        lastX = event.x
        lastY = event.y
        val newDir = directionAt(key, event.x - originX, event.y - originY)
        if (newDir != currentDirection) {
            currentDirection = newDir
            listener?.onFlickDirectionChanged(key, currentDirection)
        }
        return true
    }

    private fun onUp(event: MotionEvent, keyAt: (Float, Float) -> KeyboardKey?): Boolean {
        val key = activeKey
        if (key == null) {
            val duration = System.currentTimeMillis() - downTime
            if (duration <= TAP_TIMEOUT_MS) {
                val tapped = keyAt(event.x, event.y)
                if (tapped is KeyboardKey.Action) listener?.onActionTap(tapped)
            }
            reset()
            return true
        }

        // Commit where the finger actually ENDED, never a direction frozen early in the gesture: the first
        // millimetres of a swipe are its noisiest part, and freezing there turned a left flick that set off
        // with a little upward drift into UP_LEFT however straight the rest of it ran. What the compass
        // guide highlights is now always what the release commits.
        val direction = directionAt(key, event.x - originX, event.y - originY)

        listener?.onFlickCommit(key, direction)
        reset()
        return true
    }

    /**
     * The direction of a slide, or NONE while it is still a tap. Where [needsClearSwipe] says so, a slide
     * that is short or slanted is a tap too: a finger typing fast slips a few millimetres before it lifts,
     * and that put numbers into the middle of words.
     */
    private fun directionAt(key: KeyboardKey.FlickKey, dx: Float, dy: Float): FlickDirection {
        val dist = sqrt(dx * dx + dy * dy)
        if (dist < flickCommitPx) return FlickDirection.NONE
        val direction = computeDirection(key, dx, dy)
        if (needsClearSwipe(key, direction)) {
            val axis = DIRECTION_ANGLES.first { it.first == direction }.second
            val slant = angularDistance(Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())), axis)
            if (dist < clearSwipeDp * density || slant > MAX_CLEAR_SWIPE_SLANT_DEGREES) return FlickDirection.NONE
        }
        return direction
    }

    /**
     * Resolve the swipe angle against the directions the key REALLY carries, rather than eight fixed
     * 45°-wide sectors.
     *
     * A cluster key holds its band on left/right (letters) and typically a number on up with the diagonals
     * empty. Under fixed sectors a left flick had to stay within 22.5° of horizontal, and anything beyond
     * that landed in UP_LEFT — whose empty diagonal then fell back to `up`, so the key typed its number
     * instead of the band letter. Snapping to the nearest POPULATED direction gives each of the four
     * cardinals a full 90° sector on such a key: the boundary between "left" and "up" sits where it
     * belongs, on the diagonal.
     *
     * With all eight positions populated (a full compass key) this is exactly the old 45° split.
     */
    private fun computeDirection(key: KeyboardKey.FlickKey, dx: Float, dy: Float): FlickDirection {
        // atan2(dy, dx) in screen coords: 0° = right, 90° = down, -90° = up, ±180° = left.
        val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
        val populated = populatedDirections(key)
        if (populated.isEmpty() || populated.size == ALL_DIRECTIONS.size) return sectorDirection(angle)
        val nearest = DIRECTION_ANGLES
            .filter { it.first in populated }
            .minByOrNull { angularDistance(angle, it.second) }
            ?: return sectorDirection(angle)
        // Cap the snap: a direction the key does not carry must not swallow a gesture aimed elsewhere
        // entirely — a straight-down flick on a key with nothing below it stays DOWN (and so commits the
        // centre character), instead of being dragged sideways into the band.
        return if (angularDistance(angle, nearest.second) <= MAX_SNAP_DEGREES) nearest.first
        else sectorDirection(angle)
    }

    /** The plain eight 45°-wide sectors, centred on each direction. */
    private fun sectorDirection(angle: Double): FlickDirection = when {
        angle < -157.5 || angle >= 157.5 -> FlickDirection.LEFT
        angle < -112.5 -> FlickDirection.UP_LEFT
        angle < -67.5 -> FlickDirection.UP
        angle < -22.5 -> FlickDirection.UP_RIGHT
        angle < 22.5 -> FlickDirection.RIGHT
        angle < 67.5 -> FlickDirection.DOWN_RIGHT
        angle < 112.5 -> FlickDirection.DOWN
        else -> FlickDirection.DOWN_LEFT
    }

    private fun angularDistance(a: Double, b: Double): Double {
        val d = abs(a - b) % 360.0
        return if (d > 180.0) 360.0 - d else d
    }

    private fun reset() {
        activeKey = null
        originX = 0f
        originY = 0f
        lastX = 0f
        lastY = 0f
        downTime = 0L
        currentDirection = FlickDirection.NONE
    }

    companion object {
        const val DEFAULT_CLEAR_SWIPE_DP = 40

        /** How far off its direction a clear swipe may lean. */
        private const val MAX_CLEAR_SWIPE_SLANT_DEGREES = 30.0

        private const val FLICK_COMMIT_DP = 20f
        private const val TAP_TIMEOUT_MS = 300L

        /** How far a gesture may sit off a populated direction and still snap to it. */
        private const val MAX_SNAP_DEGREES = 67.5

        /** Cardinals first, so an exact tie between a cardinal and a diagonal resolves to the cardinal. */
        private val DIRECTION_ANGLES = listOf(
            FlickDirection.RIGHT to 0.0,
            FlickDirection.DOWN to 90.0,
            FlickDirection.LEFT to 180.0,
            FlickDirection.UP to -90.0,
            FlickDirection.DOWN_RIGHT to 45.0,
            FlickDirection.DOWN_LEFT to 135.0,
            FlickDirection.UP_LEFT to -135.0,
            FlickDirection.UP_RIGHT to -45.0
        )

        private val ALL_DIRECTIONS: Set<FlickDirection> = DIRECTION_ANGLES.map { it.first }.toSet()
    }
}
