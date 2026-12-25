package com.example.ui.components

/**
 * Which way is down, and the surface she is on, in the space a fluid is built in (the pose's model space, before
 * the renderer turns it for the camera).
 *
 * On her back gravity is -z and she lies on the mattress. On all fours down is the table's own down, nearly +z,
 * and she kneels on the -z side of the table. Both surfaces are square to their own down, so the height of a point
 * above the surface is its distance to it measured straight up.
 */
internal class FluidGround private constructor(
    /** Straight down (unit, in the y-z plane). */
    val downY: Float,
    val downZ: Float,
    /** Along the surface toward her head (unit, square to down). */
    val alongY: Float,
    val alongZ: Float,
    private val surface: (Float) -> Float
) {
    /** The surface's z under [y]. */
    fun surfaceZ(y: Float): Float = surface(y)

    /** How far (y, z) is above the surface, straight up: negative once it is through it. */
    fun height(y: Float, z: Float): Float = (z - surface(y)) * -downZ

    companion object {
        /** On her back on the mattress: down is -z. */
        val ON_BACK = FluidGround(0f, -1f, 1f, 0f) { y -> BlossomBodyBuilder.mattressSurfaceZ(y) }

        /** On all fours on the table. */
        val ALL_FOURS = FluidGround(
            -BlossomBodyBuilder.ALL_FOURS_UP_Y, -BlossomBodyBuilder.ALL_FOURS_UP_Z,
            BlossomBodyBuilder.ALL_FOURS_FWD_Y, BlossomBodyBuilder.ALL_FOURS_FWD_Z
        ) { y -> BlossomBodyBuilder.allFoursTableSurfaceZ(y) }

        fun forPose(allFours: Boolean): FluidGround = if (allFours) ALL_FOURS else ON_BACK

        /**
         * A free pose's ground ([Ground]): down is its down and the surface its plane, in the y-z plane this model
         * keeps (a ground tipped mostly sideways, as on her side, has little left in it). On all fours, [ALL_FOURS].
         */
        fun forGround(g: Ground): FluidGround {
            if (g.isAllFours) return ALL_FOURS
            val dl = kotlin.math.sqrt(g.upY * g.upY + g.upZ * g.upZ).coerceAtLeast(1e-4f)
            val al = kotlin.math.sqrt(g.fwdY * g.fwdY + g.fwdZ * g.fwdZ).coerceAtLeast(1e-4f)
            val uz = if (kotlin.math.abs(g.upZ) < 1e-3f) (if (g.upZ < 0f) -1e-3f else 1e-3f) else g.upZ
            return FluidGround(-g.upY / dl, -g.upZ / dl, g.fwdY / al, g.fwdZ / al) { y -> -(g.upY * y + g.height) / uz }
        }

        /** The ground fluids fall onto for [s]: a free pose's own, else on her back or on all fours. */
        fun forState(s: VulvaDeformationState, allFours: Boolean): FluidGround {
            val free = if (allFours) FreeLegPose.of(s) else null
            return if (free != null && !free.ground.isAllFours) forGround(free.ground) else forPose(allFours)
        }
    }
}
// AI Studio sync refresh 2026-12-22
