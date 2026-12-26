package com.example.ui.components

/**
 * A free pose's position (Beta Lab): only a [Ground] direction and the sliders it starts from. Her body is posed by
 * the same free pose everywhere (all-fours mode stays on underneath); what changes is what she rests on, and so how
 * she is seen (the camera's up follows the ground) and what the ground rules keep above it.
 *
 * Off all fours the ground's height is not chosen: it is set so the lowest skin of what carries her ([support])
 * touches it ([FreeGroundHeights]), recomputed only when the pose changes.
 */
enum class FreePosition(
    val label: String,
    val upX: Float,
    val upY: Float,
    val upZ: Float,
    val hipDeg: Float,
    val outwardDeg: Float,
    val kneeDeg: Float,
    /** Both arms start free with this arm, mirrored (null: hands on the table). */
    val arm: FreeArm?,
    val support: Support,
    /** Her lower back's arch to start from (degrees). */
    val archDeg: Float = 0f,
) {
    ALL_FOURS("All fours", 0f, -0.23337296f, -0.9723873f, 82f, 7f, 69f, null, Support.TABLE),
    KNEELING_UP("Kneeling up", 0f, 0.91f, -0.42f, 20f, 8f, 90f, FreeArm(0f, 20f, 10f, 0f), Support.KNEES_SHINS_FEET),
    STANDING("Standing", 0f, 1f, 0f, 12f, 5f, 3f, FreeArm(0f, 20f, 10f, 0f), Support.FEET, 12f),
    SITTING("Sitting, legs out", 0f, 0.967f, -0.256f, 90f, 10f, 0f, FreeArm(0f, 20f, 10f, 0f), Support.SEAT_AND_THIGHS),
    ON_BACK("On her back, knees up", 0f, 0.11f, 0.994f, 35f, 12f, 90f, FreeArm(0f, 20f, 10f, 0f), Support.TRUNK),
    LYING_FLAT("Lying flat", 0f, -0.06f, 1.00f, 12f, 5f, 11f, FreeArm(0f, 20f, 10f, 0f), Support.TRUNK, 20f),
    ON_SIDE("On her side", 0.989f, -0.055f, -0.136f, 45f, 5f, 60f, FreeArm(60f, 20f, 60f, 0f), Support.TRUNK);

    /** What carries her: the skin whose lowest point the ground touches. */
    enum class Support { TABLE, KNEES_SHINS_FEET, SEAT_AND_THIGHS, TRUNK, FEET }

    /** Whether her balance places the ground ([FreeBalance]): kneeling and standing. */
    val balanced: Boolean get() = support == Support.KNEES_SHINS_FEET || support == Support.FEET

    /** Whether her ground's up is rolled until she balances ([FreeRoll]): lying. Sitting she holds herself up. */
    val rolled: Boolean get() = support == Support.TRUNK

    /**
     * The hip bends (degrees) its leg sliders run between, straight to fully bent. Sitting, her thighs already lie on
     * the floor in front of her at 90: from there a knee only comes up, its foot staying on the floor.
     */
    val hipMin: Float get() = if (this == SITTING) 90f else FreeLegPose.HIP_MIN
    val hipMax: Float get() = if (this == SITTING) 120f else FreeLegPose.HIP_MAX

    /** The pose this position starts from: its sliders, its arms, her back straight. All fours: the default pose. */
    fun start(): FreeLegPose = if (this == ALL_FOURS) FreeLegPose() else
        FreeLegPose(hipDeg, hipDeg, outwardDeg, kneeDeg, archDeg, 0f, 0f, startArm(-1f), startArm(1f), position = this)

    /** [side]'s starting arm: [arm], a hanging one with its palm turned to face her thigh ([HANG_PALM]). */
    private fun startArm(side: Float): FreeArm? {
        val a = arm ?: return null
        return if (a.raiseDeg != 0f) a else a.copy(palmDeg = -side * HANG_PALM)
    }

    companion object {
        /**
         * A hanging starting arm's hand turned about its forearm so the palm faces her thigh (the left hand turns in
         * with a positive angle, the right with a negative one).
         */
        const val HANG_PALM = 70f
    }

    /** This position's ground at [height] (its up normalized by [Ground]). */
    fun groundAt(height: Float): Ground =
        if (this == ALL_FOURS && height == Ground.ALL_FOURS.height) Ground.ALL_FOURS else Ground(upX, upY, upZ, height)
}

/**
 * The ground heights of free poses off all fours ([FreePosition]): for each pose (its sliders and position, not its
 * arms) the height at which the lowest skin of what carries her touches the ground. The geometry builder measures it
 * after posing her ([VulvaAnatomySceneMesh.update]) and stores it here; [FreeLegPose.of] reads it, so every user of the
 * pose sees the same ground. A pose not yet measured has its ground [FAR] below her, where no ground rule acts.
 */
internal object FreeGroundHeights {
    const val FAR = 100f
    private val heights = object : LinkedHashMap<FreeLegPose, Float>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<FreeLegPose, Float>?) = size > 64
    }
    private var version = 0
    private var lastIn: FreeLegPose? = null
    private var lastVersion = -1
    private var lastOut: FreeLegPose? = null

    /** The key a pose's height is stored under: no arms, no height, no balance (that follows from the rest). */
    private fun key(p: FreeLegPose) = p.copy(leftArm = null, rightArm = null, groundHeight = Float.NaN, balance = null)

    /** Each pose's balance ([FreeBalance.solve]), by [key] and the hip pivot in use. */
    private val balances = object : LinkedHashMap<Pair<FreeLegPose, Int>, FreeBalance.Solution>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<FreeLegPose, Int>, FreeBalance.Solution>?) = size > 64
    }
    private var lastFlags = 0

    /** Lying: each pose's rolled up ([FreeRoll]), by [key]. */
    private val rolls = object : LinkedHashMap<FreeLegPose, FloatArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<FreeLegPose, FloatArray>?) = size > 64
    }

    /** Whether [p]'s rolled up is known. */
    @Synchronized
    fun hasRoll(p: FreeLegPose): Boolean = rolls.containsKey(key(p))

    /** [p]'s rolled up: its height, measured along the old up, no longer holds. */
    @Synchronized
    fun putRoll(p: FreeLegPose, upX: Float, upY: Float, upZ: Float) {
        val k = key(p)
        rolls[k] = floatArrayOf(upX, upY, upZ)
        heights.remove(k)
        version++
    }

    @Synchronized
    fun put(p: FreeLegPose, height: Float) {
        heights[key(p)] = height
        version++
    }

    @Synchronized
    fun get(p: FreeLegPose): Float? = heights[key(p)]

    /**
     * [p] with its ground's height filled in, and kneeling or standing its balance (the same instance while nothing
     * changes). [fullFront]: the leg rig's full front thigh setting, whose hip pivot the balance's skeleton follows.
     */
    @Synchronized
    fun resolve(p: FreeLegPose, fullFront: Boolean = false): FreeLegPose {
        val flags = if (fullFront) 2 else 0
        if (p === lastIn && version == lastVersion && flags == lastFlags) return lastOut!!
        val k = key(p)
        val balance = if (p.position.balanced) balances.getOrPut(k to flags) { FreeBalance.solve(k, fullFront)!! }
            else rolls[k]?.let { FreeBalance.Solution(it[0], it[1], it[2], Float.NaN, Float.NaN, Float.NaN, 0f, 0f) }
        val out = p.copy(groundHeight = heights[k] ?: FAR, balance = balance)
        lastIn = p; lastVersion = version; lastOut = out; lastFlags = flags
        return out
    }
}
