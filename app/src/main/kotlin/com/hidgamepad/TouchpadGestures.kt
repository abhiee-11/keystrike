package com.hidgamepad

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** One pressed pointer in pad-local pixels. */
data class PadPoint(val id: Long, val x: Float, val y: Float)

/** All currently pressed pointers for one frame. An empty list means every finger lifted. */
data class PadFrame(val timeMs: Long, val points: List<PadPoint>)

enum class PadDirection { UP, DOWN, LEFT, RIGHT }

/** Pointer semantics from the recognizer; the bridge turns these into HID reports. */
sealed interface PadAction {
    data class Move(val dx: Int, val dy: Int) : PadAction
    data class Scroll(val wheel: Int, val hPan: Int) : PadAction
    data class Click(val button: Int) : PadAction
    data class Button(val button: Int, val down: Boolean) : PadAction
    data object ZoomStart : PadAction
    data class Zoom(val steps: Int) : PadAction
    data object ZoomEnd : PadAction
    data class Host(val direction: PadDirection) : PadAction
}

const val TAP_TIMEOUT_MS = 220L
const val TAP_SLOP_DP = 8f
const val DOUBLE_TAP_WINDOW_MS = 300L
const val DRAG_ARM_MS = 250L
const val SCROLL_START_DP = 10f

/**
 * Finger travel per wheel notch at ×1.00 sensitivity.
 *
 * The scroll step is divided by the sensitivity, so the same slider that sets the pointer
 * speed also sets the scroll speed: twice the sensitivity is twice the notches per dp of
 * travel.
 */
const val SCROLL_STEP_DP = 10f

const val PINCH_START_DP = 12f
const val PINCH_STEP_DP = 15f
const val SWIPE_DISTANCE_DP = 40f

/**
 * Pure trackpad gesture state machine: pointer frames in, [PadAction]s out. No Android
 * imports, so every rule is unit-testable.
 *
 * Only three gestures produce pointer actions: double-tap right click, two-finger tap left
 * click, and two-finger scroll. One-finger movement is the basic pointer and stays; pinch and
 * three-finger gestures are deliberately inert.
 */
class TouchpadGestureRecognizer(
    private val density: Float,
    sensitivity: Float,
) {
    /** Live cursor gain; mutable so a sensitivity slider change never rebuilds the state machine. */
    var sensitivity: Float = sensitivity
    private enum class Family { ONE, TWO, THREE }

    private var active = false
    private var startMs = 0L
    private var family: Family? = null
    private var familyLocked = false
    private var maxPoints = 0
    private var lastCount = 0
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var travel = 0f
    private var peakTravel = 0f
    private val startXById = mutableMapOf<Long, Float>()
    private val startYById = mutableMapOf<Long, Float>()
    private var bufferedDx = 0f
    private var bufferedDy = 0f
    private var scrollAccumX = 0f
    private var scrollAccumY = 0f
    private var scrollClassified = false
    private var pendingTapMs: Long? = null
    private var pendingTapX = 0f
    private var pendingTapY = 0f

    fun frame(frame: PadFrame): List<PadAction> {
        val out = mutableListOf<PadAction>()
        val points = frame.points
        if (points.isEmpty()) {
            if (active) end(frame.timeMs, out)
            return out
        }
        if (!active) start(frame.timeMs, points) else update(frame.timeMs, points, out)
        return out
    }

    /** Time-only advance. No surviving gesture is timer-driven, so this is always inert. */
    fun tick(nowMs: Long): List<PadAction> = emptyList()

    /** Releases whatever a live gesture is holding. Call on teardown. */
    fun reset(): List<PadAction> {
        resetGesture()
        pendingTapMs = null
        return emptyList()
    }

    private fun start(nowMs: Long, points: List<PadPoint>) {
        active = true
        startMs = nowMs
        maxPoints = points.size
        lastCount = points.size
        family = familyFor(points.size)
        familyLocked = false
        startX = centroidX(points)
        startY = centroidY(points)
        lastX = startX
        lastY = startY
        travel = 0f
        peakTravel = 0f
        startXById.clear()
        startYById.clear()
        for (p in points) {
            startXById[p.id] = p.x
            startYById[p.id] = p.y
        }
        bufferedDx = 0f
        bufferedDy = 0f
    }

    private fun update(nowMs: Long, points: List<PadPoint>, out: MutableList<PadAction>) {
        maxPoints = maxOf(maxPoints, points.size)
        if (!familyLocked) {
            // The family follows the fingers that are actually down, and may still be
            // upgraded while the gesture is a tap candidate. It is committed by the first
            // classified gesture (move or scroll), or once the tap window has passed.
            family = familyFor(maxPoints)
            if (nowMs - startMs > TAP_TIMEOUT_MS) familyLocked = true
        }
        val cx = centroidX(points)
        val cy = centroidY(points)
        // Android reuses pointer ids. Drop starts for fingers that lifted, or a new finger
        // inheriting an old id would be measured from where that id last landed.
        val liveIds = points.mapTo(HashSet(points.size)) { it.id }
        startXById.keys.removeAll { it !in liveIds }
        startYById.keys.removeAll { it !in liveIds }
        for (p in points) {
            if (!startXById.containsKey(p.id)) {
                startXById[p.id] = p.x
                startYById[p.id] = p.y
            }
        }
        // Travel is the worst displacement of any finger from where that finger landed.
        var worst = 0f
        for (p in points) {
            val sx = startXById[p.id] ?: continue
            val sy = startYById[p.id] ?: continue
            val d = hypot(p.x - sx, p.y - sy)
            if (d > worst) worst = d
        }
        travel = worst
        if (worst > peakTravel) peakTravel = worst
        if (points.size != lastCount) {
            lastCount = points.size
            lastX = cx
            lastY = cy
            return
        }
        val dx = cx - lastX
        val dy = cy - lastY
        lastX = cx
        lastY = cy
        when (family) {
            Family.ONE -> {
                bufferedDx += dx
                bufferedDy += dy
                if (travel > TAP_SLOP_DP * density) {
                    familyLocked = true
                    pendingTapMs = null
                    emitBuffered(out)
                }
            }
            Family.TWO -> {
                if (points.size < 2) return
                scrollAccumX += dx
                scrollAccumY += dy
                if (!scrollClassified && travel > SCROLL_START_DP * density) {
                    scrollClassified = true
                    familyLocked = true
                }
                if (scrollClassified) emitScroll(out)
            }
            Family.THREE -> {
                // No three-finger gesture survives; moving three fingers is inert.
                pendingTapMs = null
            }
            null -> Unit
        }
    }

    private fun emitScroll(out: MutableList<PadAction>) {
        val step = (SCROLL_STEP_DP * density / sensitivity.coerceAtLeast(0.01f))
            .coerceAtLeast(1f)
        val wheel = (scrollAccumY / step).toInt()
        val hPan = (scrollAccumX / step).toInt()
        if (wheel == 0 && hPan == 0) return
        out += PadAction.Scroll(wheel, hPan)
        if (wheel != 0) scrollAccumY -= wheel * step
        if (hPan != 0) scrollAccumX -= hPan * step
    }

    private fun end(nowMs: Long, out: MutableList<PadAction>) {
        if (nowMs - startMs <= TAP_TIMEOUT_MS && peakTravel <= TAP_SLOP_DP * density) {
            when (family) {
                Family.ONE -> {
                    val previous = pendingTapMs
                    if (
                        previous != null && nowMs - previous <= DOUBLE_TAP_WINDOW_MS &&
                        hypot(startX - pendingTapX, startY - pendingTapY) <= TAP_SLOP_DP * density
                    ) {
                        out += PadAction.Click(2)
                        pendingTapMs = null
                    } else {
                        pendingTapMs = nowMs
                        pendingTapX = startX
                        pendingTapY = startY
                    }
                }
                Family.TWO -> {
                    out += PadAction.Click(1)
                    pendingTapMs = null
                }
                Family.THREE -> pendingTapMs = null
                null -> Unit
            }
        }
        resetGesture()
    }

    private fun emitBuffered(out: MutableList<PadAction>) {
        val dx = (bufferedDx * sensitivity).roundToInt()
        val dy = (bufferedDy * sensitivity).roundToInt()
        if (dx == 0 && dy == 0) return
        out += PadAction.Move(dx, dy)
        if (dx != 0) bufferedDx = 0f
        if (dy != 0) bufferedDy = 0f
    }

    private fun resetGesture() {
        active = false
        family = null
        familyLocked = false
        maxPoints = 0
        lastCount = 0
        travel = 0f
        peakTravel = 0f
        startXById.clear()
        startYById.clear()
        bufferedDx = 0f
        bufferedDy = 0f
        scrollAccumX = 0f
        scrollAccumY = 0f
        scrollClassified = false
    }

    private fun familyFor(count: Int): Family = when {
        count <= 1 -> Family.ONE
        count == 2 -> Family.TWO
        else -> Family.THREE
    }

    private fun centroidX(points: List<PadPoint>): Float = points.sumOf { it.x.toDouble() }.toFloat() / points.size

    private fun centroidY(points: List<PadPoint>): Float = points.sumOf { it.y.toDouble() }.toFloat() / points.size
}
