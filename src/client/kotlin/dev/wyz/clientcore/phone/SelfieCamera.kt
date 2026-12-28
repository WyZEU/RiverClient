package dev.wyz.clientcore.phone

import dev.globalphone.client.Camera
import dev.wyz.clientcore.mixin.CameraInvoker
import dev.wyz.clientcore.ui.pause.PauseCamera
import net.minecraft.client.CameraType
import net.minecraft.client.Minecraft
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?}

/**
 * The phone's selfie: the game's camera moves to the end of your character's raised arm and
 * looks back, so the picture is you in the real world, holding the phone. Turning your view
 * turns the whole thing round; looking up or down lowers or raises the arm.
 *
 * Like PauseCamera it borrows the perspective and the hidden HUD while it is up and puts both
 * back. The arm and head are posed by HumanoidModelMixin with the same numbers as used here.
 */
object SelfieCamera {
    @JvmStatic
    var active = false
        private set

    /** The arm: how far above level and how far out to the side, in radians. */
    private const val LIFT = 0.38
    /**
     * The lens, from the shoulder: past the hand, a little higher and less far to the side than
     * the arm, so the arm runs out of the corner of the picture as it does in a real selfie.
     */
    private const val SHOULDER = 0.293
    private const val REACH = 1.17
    private const val LENS_OUT = 0.44
    private const val LENS_HIGHER = 0.15
    /** The upright field of view of a selfie at 1x. */
    private const val FOV = 70.0

    private var savedType: CameraType? = null
    private var savedHideGui = false

    private fun begin(client: Minecraft) {
        if (active) return
        savedType = client.options.cameraType
        savedHideGui = PauseCamera.hudHidden(client)
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK)
        PauseCamera.setHudHidden(client, true)
        active = true
    }

    /** Puts the perspective and HUD back once the selfie is over. Safe to call every tick. */
    @JvmStatic
    fun check(client: Minecraft) {
        if (!active || (Camera.liveSelfie() && client.player != null && client.level != null)) return
        active = false
        savedType?.let { client.options.setCameraType(it) }
        savedType = null
        PauseCamera.setHudHidden(client, savedHideGui)
    }

    /** The view's upright field of view while the camera app zooms; [base] when it is closed. */
    @JvmStatic
    fun fov(base: Double): Double {
        if (!Camera.live()) return base
        val zoom = Camera.zoom().toDouble()
        val from = if (Camera.liveSelfie()) FOV else base
        return Math.toDegrees(2.0 * atan(tan(Math.toRadians(from) / 2.0) / zoom))
    }

    /** Sets this frame's camera. False (and nothing touched) when no selfie is being taken. */
    @JvmStatic
    fun place(camera: CameraInvoker, entity: Entity?, partialTick: Float): Boolean {
        val client = Minecraft.getInstance()
        check(client)
        val player = client.player
        if (!Camera.liveSelfie() || player == null || entity !== player) return false
        begin(client)

        // The arm belongs to the body, so the body has to face where you look.
        val yaw = player.getViewYRot(partialTick)
        player.yBodyRot = player.yRot
        player.yBodyRotO = player.yRot
        player.yHeadRot = player.yRot
        player.yHeadRotO = player.yRot

        val side = if (dev.globalphone.client.PhoneHand.arm(player.mainArm) == net.minecraft.world.entity.HumanoidArm.RIGHT) 1.0 else -1.0
        val lift = LIFT + Camera.tilt(player.getViewXRot(partialTick))
        val radians = Math.toRadians(yaw.toDouble())
        val forwardX = -sin(radians)
        val forwardZ = cos(radians)
        val rightX = -cos(radians)
        val rightZ = -sin(radians)

        val x = Mth.lerp(partialTick.toDouble(), player.xo, player.x)
        val y = Mth.lerp(partialTick.toDouble(), player.yo, player.y)
        val z = Mth.lerp(partialTick.toDouble(), player.zo, player.z)
        val eye = player.eyeHeight.toDouble()

        val high = lift + LENS_HIGHER
        val forward = REACH * cos(high) * cos(LENS_OUT)
        val right = side * (SHOULDER + REACH * cos(high) * sin(LENS_OUT))
        val up = eye - 0.33 + REACH * sin(high)
        var lens = Vec3(x + forwardX * forward + rightX * right, y + up, z + forwardZ * forward + rightZ * right)

        // A wall between your head and the phone pulls the lens in front of it.
        val head = Vec3(x, y + eye, z)
        val hit = client.level?.clip(ClipContext(head, lens, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
        if (hit != null && hit.type != HitResult.Type.MISS) lens = head.add(hit.location.subtract(head).scale(0.85))

        val at = Vec3(x + rightX * side * 0.05, y + eye - 0.12, z + rightZ * side * 0.05)
        val dx = at.x - lens.x
        val dy = at.y - lens.y
        val dz = at.z - lens.z
        camera.`river$setRotation`(
            Math.toDegrees(atan2(-dx, dz)).toFloat(),
            -Math.toDegrees(atan2(dy, sqrt(dx * dx + dz * dz))).toFloat()
        )
        camera.`river$setPosition`(lens.x, lens.y, lens.z)
        return true
    }
}
