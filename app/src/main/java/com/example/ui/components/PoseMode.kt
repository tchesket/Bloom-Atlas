package com.example.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

/** A finger on the viewport (pixels). */
internal data class PoseFinger(val id: Long, val x: Float, val y: Float)

/** What Pose mode is seen through: [state] as she is drawn, the camera and the viewport's size (pixels). */
internal class PoseView(val state: VulvaDeformationState, val cam: VulvaCamera3D, val width: Float, val height: Float,
                        val reachPx: Float, val slopPx: Float, val alpha: Boolean)

/**
 * Her pose as its settings: on all fours [adjusted] or not, with [free]; the rest on her back ([OnBackLegs]). There an
 * arm posed by dragging is [leftArm] or [rightArm]; without one [leftPose] or [rightPose] is the ready-made pose to go
 * back to (null: whatever it is in).
 */
internal data class PoseSettings(val adjusted: Boolean, val free: FreeLegPose, val leftApart: Float, val rightApart: Float,
                                 val leftStraight: Float, val rightStraight: Float, val kneesOut: Float,
                                 val leftArm: BackArm? = null, val rightArm: BackArm? = null,
                                 val leftPose: BlossomArmPose? = null, val rightPose: BlossomArmPose? = null,
                                 /** Her lower back on her back; null: straight. */
                                 val lyingBack: LyingBack? = null,
                                 /** How far each leg is raised off the bed on her back ([LegRaise]), degrees. */
                                 val leftRaise: Float = 0f, val rightRaise: Float = 0f)

/**
 * Posing her by dragging the dots on her ([PoseHandles]): what each finger holds, the limbs following it, Undo and
 * Mirror. A gesture whose first finger is on a dot poses her and the others wait for one; any other is the camera's.
 * It changes nothing itself: [step], [undo] and [mirror] answer the settings she should have next.
 */
@Stable
internal class PoseMode {
    private var posingOn by mutableStateOf(false)
    var on: Boolean
        get() = posingOn
        set(value) {
            posingOn = value
            if (!value) letGo()
        }

    /** The dots under a finger. */
    var held: Set<PoseHandle> by mutableStateOf(emptySet())
        private set

    private var past: List<PoseSettings> by mutableStateOf(emptyList())
    private var last: PoseHandle? by mutableStateOf(null)
    val canUndo: Boolean get() = past.isNotEmpty()
    /** Whether a limb was dragged that has another side. */
    val canMirror: Boolean get() = last.let { it != null && it.part != PosePart.BACK }

    /** A dot under a finger ([finger] null once lifted: its limb finishes its swing). */
    private class Hold(var finger: Long?, val handle: PoseHandle, val fromX: Float, val fromY: Float) {
        /** Where the finger and the dot were when the finger had moved enough to mean it. */
        var startX = 0f; var startY = 0f
        var dot = Offset.Zero
        var grab: PoseGrab? = null
        var target = Offset.Zero
        var aimed: Offset? = null
        val limb: Any get() = limbOf(handle)
    }

    private val holds = ArrayList<Hold>()
    /** The fingers of this gesture, on a dot or not; whether it poses her (null before its first finger). */
    private val seen = HashSet<Long>()
    private var posing: Boolean? = null
    /** Her pose with the ground last measured ([PoseHandles.grounded]). */
    private var measured: FreeLegPose? = null

    /** The dots and where they are on screen; none while her ground is still being measured. */
    fun dots(v: PoseView): List<Pair<PoseHandle, ProjectedScreenPoint>> {
        val s = grounded(v.state) ?: return emptyList()
        val projector = BlossomTouchHitResolver.posedProjector(v.cam, v.width / v.height, s)
        return PoseHandles.available(s, v.alpha).mapNotNull { h -> PoseHandles.seen(h, s, projector)?.let { h to it } }
    }

    /** The fingers now down. True: they pose her; false: the camera's. */
    fun touch(fingers: List<PoseFinger>, v: PoseView): Boolean {
        if (!on) return false
        val poses = posing
        if (poses == false) return false
        for (hold in holds) if (hold.finger != null && fingers.none { it.id == hold.finger }) hold.finger = null
        val new = fingers.filter { seen.add(it.id) }
        if (new.isNotEmpty()) {
            val dots = dots(v)
            for (f in new) {
                val handle = PoseHandles.hit(dots, f.x, f.y, v.width, v.height, v.reachPx) ?: continue
                val hold = Hold(f.id, handle, f.x, f.y)
                if (holds.any { it.finger != null && it.limb == hold.limb }) continue
                holds.removeAll { it.limb == hold.limb }
                holds.add(hold)
            }
            if (poses == null) posing = holds.any { it.finger != null }
        }
        for (hold in holds) {
            val f = fingers.firstOrNull { it.id == hold.finger } ?: continue
            if (hold.grab == null) {
                if (hypot(f.x - hold.fromX, f.y - hold.fromY) < v.slopPx) continue
                val s = posed(v.state) ?: continue
                val grab = PoseGrab(hold.handle, s, v.alpha)
                val at = grab.dot(v.cam, v.width / v.height) ?: continue
                if (holds.none { it.grab != null && it.finger != null }) remember(v)
                hold.grab = grab
                hold.startX = f.x; hold.startY = f.y
                hold.dot = at
                last = hold.handle
            }
            hold.target = Offset(hold.dot.x + (f.x - hold.startX) / v.width, hold.dot.y + (f.y - hold.startY) / v.height)
        }
        updateHeld()
        return posing == true
    }

    /** All fingers lifted. */
    fun release() {
        for (hold in holds) hold.finger = null
        holds.removeAll { it.grab == null }
        seen.clear()
        posing = null
        updateHeld()
    }

    private fun updateHeld() {
        val now = holds.mapNotNullTo(LinkedHashSet()) { h -> h.handle.takeIf { h.finger != null } }
        if (now != held) held = now
    }

    /** The limbs held turned toward their fingers for a frame of [seconds]: her settings then, or null if nothing moves. */
    fun step(v: PoseView, seconds: Float): PoseSettings? {
        if (holds.none { it.grab != null }) return null
        var s = posed(v.state) ?: return null
        var moved = false
        for (hold in holds) {
            val grab = hold.grab ?: continue
            if (hold.target != hold.aimed) {
                grab.aim(s, v.cam, v.width / v.height, hold.target)
                hold.aimed = hold.target
            }
            if (grab.arrived) continue
            s = grab.approach(s, PoseGrab.SWING * seconds.coerceIn(0f, LONGEST_FRAME))
            moved = true
        }
        holds.removeAll { it.finger == null && it.grab?.arrived != false }
        return if (moved) settings(s) else null
    }

    /** Her pose as it is, to come back to with [undo]. */
    fun remember(v: PoseView) {
        // On her back an arm half way over to its dragged pose counts as there; one on its way back to a ready-made pose, as that.
        fun arm(side: Float) = v.state.backArm(side)?.takeIf { it.share == 1f || holds.any { h -> h.limb == ("arm" to side) && h.grab != null } }?.copy(share = 1f)
        val left = arm(-1f); val right = arm(1f)
        val back = !v.state.allFoursMode
        past = (past + settings(v.state).copy(leftArm = left, rightArm = right,
            leftPose = if (back && left == null) v.state.leftArmPose else null,
            rightPose = if (back && right == null) v.state.rightArmPose else null)).takeLast(MOST_UNDO)
    }

    /** Her settings before the last change. */
    fun undo(v: PoseView): PoseSettings? {
        letGo()
        val before = past.lastOrNull() ?: return null
        past = past.dropLast(1)
        // An arm that is not posed by dragging now: whatever ready-made pose it is in by now stays.
        return before.copy(leftPose = before.leftPose.takeIf { v.state.backArm(-1f) != null }, rightPose = before.rightPose.takeIf { v.state.backArm(1f) != null })
    }

    /** Her settings with the limb moved last copied onto her other side. */
    fun mirror(v: PoseView): PoseSettings? {
        val from = last?.takeIf { canMirror } ?: return null
        val s = posed(v.state) ?: return null
        letGo()
        remember(v)
        return settings(PoseHandles.mirrored(from, s))
    }

    private var place: Any? = null

    /** She is in [now]: from another position there is nothing to undo or mirror. */
    fun inPlace(now: Any) {
        if (place != null && place != now) startAfresh()
        place = now
    }

    /** What was done so far is gone. */
    fun startAfresh() {
        letGo()
        past = emptyList()
        last = null
    }

    /** Lets go of every limb where it is; fingers still down wait for the next gesture. */
    fun letGo() {
        holds.clear()
        updateHeld()
    }

    /** [s] with her ground as last measured, or null before it is. */
    private fun grounded(s: VulvaDeformationState): VulvaDeformationState? {
        val g = PoseHandles.grounded(s, measured)
        val p = FreeLegPose.of(g) ?: return g
        if (!PoseHandles.isMeasured(p)) return null
        measured = p
        return g
    }

    /** [s] as the leg settings take it over: on all fours her legs by joint angles, from where they are. */
    private fun posed(s: VulvaDeformationState): VulvaDeformationState? =
        if (!s.allFoursMode || adjusted(s)) grounded(s)
        else s.copy(vulvaRealism = LegControls.adjusting(s.vulvaRealism), freeLegPose = LegControls.start(s.leftLegSpread, s.rightLegSpread),
            leftLegSpread = 0f, rightLegSpread = 0f, toesTucked = false)

    private fun adjusted(s: VulvaDeformationState) = s.allFoursMode && s.vulvaRealism.pelvisJoint && s.vulvaRealism.freePose

    private fun settings(s: VulvaDeformationState) = PoseSettings(adjusted(s), s.freeLegPose.copy(groundHeight = Float.NaN, balance = null),
        s.leftLegSpread, s.rightLegSpread, s.leftLegExtend, s.rightLegExtend, s.frogLegs, s.backArm(-1f), s.backArm(1f),
        lyingBack = if (s.allFoursMode) null else s.lyingBack, leftRaise = LegRaise.of(s, -1f), rightRaise = LegRaise.of(s, 1f))

    private companion object {
        /** Two dots on one limb: one finger holds it. */
        fun limbOf(h: PoseHandle): Pair<String, Float> = when (h.part) {
            PosePart.KNEE, PosePart.FOOT -> "leg" to h.side
            PosePart.HAND, PosePart.ELBOW -> "arm" to h.side
            PosePart.BACK -> "back" to h.side
        }
        const val MOST_UNDO = 50
        /** A late frame turns her no further than this many seconds would. */
        const val LONGEST_FRAME = 0.05f
    }
}
