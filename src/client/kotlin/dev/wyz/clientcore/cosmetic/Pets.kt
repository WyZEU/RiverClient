package dev.wyz.clientcore.cosmetic

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import dev.wyz.clientcore.cosmetic.PetCosmetics.Water
import dev.wyz.clientcore.cosmetic.PetMesh.Move
import dev.wyz.clientcore.hud.HudRenderer
//? if >=26.1 {
/*import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
*///?} elif >=1.21.10 {
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents
//?} else {
/*import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
*///?}
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.tags.FluidTags
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.LightLayer
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.UUID
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pets that follow their owner. They are only pictures: nothing in the world can touch them, no
 * entity is made and the server is not told. Every player's game moves them on its own, one step
 * per game tick, so they walk, jump, swim and fall by the same rules as everything else.
 */
object Pets {
    private const val SEE = 48.0
    private const val MOST = 24
    /** Never further from its owner than this when it goes for a swim. */
    private const val LEASH = 3.0
    private const val RAD = (Math.PI / 180.0).toFloat()

    private val pets = HashMap<UUID, Pet>()
    private var registered = false

    fun initialize() {
        if (registered) return
        registered = true
//? if >=26.1 {
/*        // Handed over with the entities: any later and the solid parts are never drawn.
        LevelRenderEvents.COLLECT_SUBMITS.register { context -> render(context) }
*///?} else {
        WorldRenderEvents.AFTER_ENTITIES.register { context -> render(context) }
//?}
    }

    fun tick(client: Minecraft) {
        val level = client.level
        val self = client.player
        if (level == null || self == null || HudRenderer.inReplay()) {
            pets.clear()
            return
        }
        if (client.isPaused) return
        val here = HashSet<UUID>()
        for (owner in level.players().sortedBy { it.distanceToSqr(self) }) {
            if (here.size >= MOST || owner.distanceToSqr(self) > SEE * SEE) break
            val style = PetCosmetics.forPlayer(owner) ?: continue
            here.add(owner.uuid)
            var pet = pets[owner.uuid]
            // A new world, or a player that came back, is a new body: start next to it.
            if (pet == null || pet.style != style || pet.owner !== owner) {
                pet = Pet(style, owner)
                pets[owner.uuid] = pet
            }
            pet.tick(level)
        }
        pets.keys.retainAll(here)
    }

    /** Test pictures: makes your own pet do one thing now. */
    fun play(move: Move) {
        Minecraft.getInstance().player?.let { pets[it.uuid] }?.start(move)
    }

    private fun wrap(degrees: Float): Float = degrees - 360f * (degrees / 360f).roundToInt()
    private fun mix(a: Float, b: Float, part: Float) = a + (b - a) * part
    private fun mix(a: Double, b: Double, part: Float) = a + (b - a) * part

    /** How far something of this size gets before a block stops it. */
    private fun slide(way: Vec3, box: AABB, level: Level): Vec3 =
//? if >=26.2 {
/*        Entity.collideBoundingBox(net.minecraft.world.phys.shapes.CollisionContext.empty(), way, box, level, emptyList())
*///?} else {
        Entity.collideBoundingBox(null, way, box, level, emptyList())
//?}

    private class Pet(val style: PetCosmetics.Style, val owner: Player) {
        val mesh = style.mesh
        private val random = Random(owner.uuid.hashCode())

        var x = owner.x; var y = owner.y; var z = owner.z
        var ox = x; var oy = y; var oz = z
        private var carryX = 0.0; private var carryZ = 0.0
        private var vx = 0.0; private var vy = 0.0; private var vz = 0.0
        private var yaw = owner.yRot; private var oldYaw = yaw
        private var roll = 0f; private var oldRoll = 0f
        private var pitch = 0f; private var oldPitch = 0f
        private var lookYaw = 0f; private var oldLookYaw = 0f
        private var lookPitch = 0f; private var oldLookPitch = 0f
        /** A step up is taken at once and shown over a few ticks. */
        private var step = 0.0; private var oldStep = 0.0
        /** 0 hidden, 1 there. Pets pop out of sight and back when they are left behind. */
        private var shown = 0f; private var oldShown = 0f
        private var away = true

        private var grounded = true
        private var wet = false
        /** Still, open water all around, enough to lie on its back in. */
        private var roomy = false
        private var airTicks = 0
        private var still = 0
        private var ownerStill = 0
        private var stuck = 0
        private var crouched = false
        private var nextTrick = random.nextInt(160, 320)
        private var happyRest = 0
        /** Which side of its owner it runs on. */
        private val beside = if (random.nextBoolean()) 1 else -1
        private var spot: Vec3? = null
        /** What it looks at while it sits, when that is not its owner. */
        private var watch: Vec3? = null

        // Where the owner has been staying, how long for, and the water around that place.
        private var anchor = owner.position(); private var settled = 0
        private var pond = emptyList<Vec3>()
        private var dip: Vec3? = null; private var dipLeft = 0; private var dipTries = 0
        private var nextDive = random.nextInt(60, 160)
        private var surface = 0.0

        /** On its owner's head: where the ones that walk go while the owner flies, glides or rides. */
        var riding = false
        private var airborne = 0
        private var closest = 99.0
        private val path = ArrayDeque<Vec3>()

        private var move = Move.IDLE
        private var time = 0f; private var oldTime = 0f
        private var before: FloatArray? = null
        private var blend = 1f; private var oldBlend = 1f

        // The last second of turning, newest first: tails follow it late.
        private val yaws = FloatArray(20) { yaw }
        private val pitches = FloatArray(20)

        private fun ownerIsAround() = !owner.isSpectator && !owner.isInvisible && !owner.isSleeping && !owner.isRemoved

        fun tick(level: Level) {
            ox = x; oy = y; oz = z
            oldYaw = yaw; oldRoll = roll; oldPitch = pitch
            oldLookYaw = lookYaw; oldLookPitch = lookPitch
            oldStep = step; oldShown = shown; oldTime = time; oldBlend = blend
            step *= 0.55
            blend = (blend + if (move == Move.TRICK || move == Move.SIT) 0.12f else 0.22f).coerceAtMost(1f)
            if (blend >= 1f) before = null

            val far = hypot(owner.x - x, owner.z - z)
            val ownerSpeed = hypot(owner.x - owner.xo, owner.z - owner.zo)
            ownerStill = if (ownerSpeed > 0.01 || abs(owner.y - owner.yo) > 0.01) 0 else ownerStill + 1
            airborne = if (owner.onGround() || owner.isInWater || owner.onClimbable()) 0 else airborne + 1
            if (anchor.distanceToSqr(owner.position()) > 4) { anchor = owner.position(); settled = 0; pond = emptyList(); dip = null; dipTries = 0 }
            else if (++settled % 40 == 25 && style.water == Water.SWIMS) pond = findPond(level)

            if (away) {
                shown = (shown - 0.2f).coerceAtLeast(0f)
                if (shown == 0f && ownerIsAround()) comeBack(level)
            } else {
                shown = (shown + 0.12f).coerceAtMost(1f)
                if (!ownerIsAround() || lost(level, far, ownerSpeed) || (!riding && rideable())) away = true
                when {
                    riding -> ride()
                    mesh.flies -> fly(level, ownerSpeed)
                    else -> walk(level, far, ownerSpeed)
                }
            }
            turnHead(far)
            react(far)
            animate()
            findFloor(level)
            for (i in yaws.size - 1 downTo 1) { yaws[i] = yaws[i - 1]; pitches[i] = pitches[i - 1] }
            yaws[0] = yaw
            pitches[0] = pitch - (if (mesh.flies) 0.0 else vy * 45).toFloat()
        }

        // ------------------------------------------------------------ coming along

        private fun box(x: Double, y: Double, z: Double) = AABB(x - 0.2, y + 0.02, z - 0.2, x + 0.2, y + 0.5, z + 0.2)

        /** Too far behind, on another floor, not getting any closer, or inside a block: back to the owner. */
        private fun lost(level: Level, far: Double, ownerSpeed: Double): Boolean {
            if (riding) return false
            if (far > (if (mesh.flies) 12 else 9) || abs(owner.y - y) > 6) return true
            if (mesh.flies) return false
            val speed = hypot(x - ox, z - oz)
            val behind = far > LEASH && far > closest - 0.05 && (speed < 0.03 || ownerSpeed < 0.05)
            val below = owner.onGround() && abs(owner.y - y) > 1.7 && !(wet && dip != null)
            stuck = when {
                !level.noCollision(box(x, y, z)) -> stuck + 4
                behind || below -> stuck + 1
                else -> 0
            }
            closest = if (behind) closest else far
            return stuck > 30
        }

        private fun rideable() = !mesh.flies && !owner.isVisuallySwimming && airborne > if (owner.isPassenger) 8 else 30

        private fun ride() {
            if (airborne == 0) {
                // Back on the ground: it hops off.
                riding = false; vy = 0.24; grounded = false; pitch = 0f; roll = 0f
                vx = -sin(owner.yRot * RAD + 1.2f * beside) * 0.12; vz = cos(owner.yRot * RAD + 1.2f * beside) * 0.12
                return
            }
            val tip = owner.xRot * RAD
            // The top of the head swings around the neck.
            val head = owner.yHeadRot * RAD
            var ahead = 0.47 * sin(tip)
            x = owner.x - sin(head) * ahead; y = owner.y + owner.bbHeight - 0.4 + 0.47 * cos(tip); z = owner.z + cos(head) * ahead
            var turn = owner.yHeadRot; var lean = 0f
            if (owner.isFallFlying) {
                // On its owner's back, between the wings. A gliding body points where it goes and not where it
                // looks, and rolls by how far apart the two are, just like the game draws it.
                val go = owner.deltaMovement; val see = owner.getViewVector(1f)
                val both = hypot(go.x, go.z) * hypot(see.x, see.z)
                if (both > 1e-6) lean = acos(((go.x * see.x + go.z * see.z) / both).coerceIn(-1.0, 1.0)).toFloat() * sign(go.x * see.z - go.z * see.x).toFloat()
                turn = owner.yBodyRot
                // In a dive the elytra folds over the back, so it sits higher.
                val dive = (-go.y / go.length().coerceAtLeast(1e-6)).coerceAtLeast(0.0).pow(1.5)
                val high = 0.18 + 0.35 * (dive * 2).coerceAtMost(1.0)
                val a = turn * RAD
                val over = high * cos(lean); val aside = high * sin(lean)
                ahead = 0.7 * cos(tip) + over * sin(tip)
                // The body tips over within half a second.
                val part = (owner.fallFlyingTicks * owner.fallFlyingTicks / 100.0).coerceAtMost(1.0)
                x += (owner.x - sin(a) * ahead - cos(a) * aside - x) * part
                y += (owner.y + over * cos(tip) - 0.7 * sin(tip) - y) * part
                z += (owner.z + cos(a) * ahead - sin(a) * aside - z) * part
            }
            yaw += wrap(turn - yaw); roll += wrap(lean / RAD - roll); pitch = -owner.xRot
            wet = false; airTicks = 0; still = 0; stuck = 0; step = 0.0; spot = null; path.clear()
        }

        /** Appears next to the owner, once there is a place to stand (or to float). */
        private fun comeBack(level: Level) {
            riding = rideable()
            if (riding) {
                ride(); ox = x; oy = y; oz = z; oldYaw = yaw; yaws.fill(yaw); oldPitch = pitch; oldRoll = roll
                away = false
                return
            }
            pitch = 0f; oldPitch = 0f; roll = 0f; oldRoll = 0f; closest = 99.0
            if (!mesh.flies && !owner.onGround() && !owner.isInWater) return
            val back = (owner.yRot + 180f) * RAD
            for (turn in floatArrayOf(0f, 0.8f, -0.8f, 1.6f, -1.6f, 3.1f, 9f)) {
                val reach = if (turn == 9f) 0.0 else 1.5
                val px = owner.x - sin(back + turn) * reach
                val pz = owner.z + cos(back + turn) * reach
                val py = owner.y + if (mesh.flies) 1.2 else 0.0
                if (reach > 0 && !level.noCollision(box(px, py, pz))) continue
                val drop = if (mesh.flies) 0.0 else slide(Vec3(0.0, -2.0, 0.0), box(px, py, pz), level).y
                if (drop <= -2.0 && !owner.isInWater && reach > 0) continue
                x = px; y = py + drop.coerceAtLeast(-1.9); z = pz
                ox = x; oy = y; oz = z
                vx = 0.0; vy = 0.0; vz = 0.0
                yaw = owner.yRot; oldYaw = yaw; yaws.fill(yaw)
                stuck = 0; still = 0; spot = null; path.clear()
                away = false
                return
            }
        }

        private fun walk(level: Level, far: Double, ownerSpeed: Double) {
            remember()
            // Where to go: along the way the owner went, or to a good place to sit once they stand still.
            val sitting = spot
            if (ownerStill < 10) spot = null
            else if (sitting == null && ownerStill == 18 && far < 7) spot = findSpot(level)
            var goalX = owner.x; var goalZ = owner.z
            var keep = 1.9
            val water = swimTo(level)
            val place = if (water == null) spot else null
            if (water != null) { goalX = water.x; goalZ = water.z; keep = 0.25 }
            else if (place != null) { goalX = place.x; goalZ = place.z; keep = 0.25 }
            else if (ownerSpeed > 0.05 && far < 5 && stuck < 6) {
                // On the way it runs next to them, a little behind, where the camera sees it.
                val a = (atan2(-(owner.x - owner.xo), owner.z - owner.zo).toFloat() / RAD + 112f * beside) * RAD
                goalX = owner.x - sin(a) * 1.35; goalZ = owner.z + cos(a) * 1.35; keep = 0.0
            } else if (far > 2.6 && path.isNotEmpty()) { goalX = path.first().x; goalZ = path.first().z; keep = 0.0 }
            val dx = goalX - x; val dz = goalZ - z
            val left = hypot(dx, dz)
            val busy = move == Move.TRICK || move == Move.HAPPY || move == Move.DIVE
            val go = when {
                busy && far < 4 -> 0.0
                water != null -> if (left <= keep) 0.0 else if (wet) 0.075 else minOf(0.15, 0.07 + left * 0.06)
                place != null -> if (left > keep) minOf(0.13, 0.05 + left * 0.08) else 0.0
                keep == 0.0 && ownerSpeed > 0.05 && far < 5 -> (ownerSpeed + (left - 0.25) * 0.12).coerceIn(0.0, maxOf(0.42, ownerSpeed * 1.35))
                far > 2.1 || (far > 1.7 && still == 0) -> ((far - 1.6) * 0.14 + 0.07).coerceIn(0.09, maxOf(0.42, ownerSpeed * 1.25))
                else -> 0.0
            }
            // Room for the owner: step aside when they walk into it.
            val push = if (far < 0.7 && far > 0.01 && ownerSpeed > 0.05) 0.12 else 0.0
            val wantX = (if (left > 0.01) dx / left * go else 0.0) + (x - owner.x) / far.coerceAtLeast(0.01) * push
            val wantZ = (if (left > 0.01) dz / left * go else 0.0) + (z - owner.z) / far.coerceAtLeast(0.01) * push
            val grip = if (wet) 0.14 else if (grounded) 0.34 else 0.16
            vx += (wantX - vx) * grip
            vz += (wantZ - vz) * grip

            val top = waterAbove(level)
            touchWater(level, top)
            if (top != null) {
                // It floats, and swims down to an owner whose head is under water.
                val depth = if (owner.isUnderWater) minOf(top, owner.y + 0.6) else top
                vy += (depth - y).coerceIn(-0.8, 0.8) * 0.12 - vy * 0.25
            } else vy = (vy - 0.08) * 0.98

            val full = Vec3(vx, vy, vz)
            var moved = slide(full, box(x, y, z), level)
            val blocked = abs(moved.x - vx) > 1e-4 || abs(moved.z - vz) > 1e-4
            var climbed = 0.0
            if (blocked && (grounded || wet) && go > 0) {
                // A slab, a stair or the edge of the water: walk up. A whole block: jump.
                val up = slide(Vec3(0.0, 0.62, 0.0), box(x, y, z), level).y
                val over = slide(Vec3(vx, 0.0, vz), box(x, y + up, z), level)
                if (hypot(over.x, over.z) > hypot(moved.x, moved.z) + 1e-4) {
                    val down = slide(Vec3(0.0, -up, 0.0), box(x + over.x, y + up, z + over.z), level).y
                    climbed = up + down
                    moved = Vec3(over.x, climbed, over.z)
                } else {
                    vy = if (wet) 0.34 else 0.43
                    moved = slide(Vec3(vx, vy, vz), box(x, y, z), level)
                }
            }
            x += moved.x; y += moved.y; z += moved.z
            if (climbed > 0.01) step += climbed
            grounded = (vy < 0 && moved.y > vy + 1e-5) || climbed != 0.0
            if (grounded && vy < 0) vy = 0.0
            if (abs(moved.x - vx) > 1e-4) vx = moved.x
            if (abs(moved.z - vz) > 1e-4) vz = moved.z
            airTicks = if (grounded || wet) 0 else airTicks + 1

            val speed = hypot(moved.x, moved.z)
            still = if (speed > 0.012 || go > 0 || airTicks > 0) 0 else still + 1
            if (speed > 0.02) face(atan2(-moved.x, moved.z).toFloat() / RAD, 0.3f, 22f)
            else if (still > 4 && far > 0.4) {
                // Standing around, it turns to whoever it belongs to when they are behind it.
                val at = watch?.takeIf { place != null } ?: owner.position()
                val to = atan2(-(at.x - x), at.z - z).toFloat() / RAD
                if (abs(wrap(to - yaw)) > (if (place != null) 25f else 60f)) face(to, 0.16f, 9f)
            }
        }

        /** The owner's way, a point about every half block, and forgets what is already behind the pet. */
        private fun remember() {
            val last = path.lastOrNull()
            if ((owner.onGround() || owner.isInWater || owner.isPassenger) &&
                (last == null || hypot(owner.x - last.x, owner.z - last.z) > 0.5)) path.addLast(owner.position())
            if (path.size > 80) path.removeFirst()
            val near = path.indexOfLast { hypot(it.x - x, it.z - z) < 0.8 && abs(it.y - y) < 1.6 }
            repeat(near + 1) { path.removeFirst() }
        }

        /** Somewhere in front of the owner and off to a side, on the same floor, where they can see it. */
        private fun findSpot(level: Level): Vec3? {
            watch = null
            if (style.water == Water.WATCHES) findBank(level)?.let { return it }
            val side = if (wrap(atan2(-(x - owner.x), z - owner.z).toFloat() / RAD - owner.yRot) >= 0) 1 else -1
            for (turn in floatArrayOf(42f * side, -42f * side, 75f * side, -75f * side)) {
                val a = (owner.yRot + turn) * RAD
                val px = owner.x - sin(a) * 2.2; val pz = owner.z + cos(a) * 2.2
                val start = box(px, owner.y + 0.6, pz)
                if (!level.noCollision(start)) continue
                if (owner.isInWater) return Vec3(px, owner.y, pz)
                if (isWater(level, px, owner.y - 0.2, pz)) continue
                val drop = slide(Vec3(0.0, -1.7, 0.0), start, level).y
                if (drop > -1.7) return Vec3(px, owner.y + 0.6 + drop, pz)
            }
            return null
        }

        private fun isWater(level: Level, x: Double, y: Double, z: Double) = level.getFluidState(BlockPos.containing(x, y, z)).`is`(FluidTags.WATER)

        /** Every open piece of still water within the leash, as the middle of its surface. Not a hole of one block. */
        private fun findPond(level: Level): List<Vec3> {
            val out = ArrayList<Vec3>()
            val middle = owner.blockPosition()
            for (pos in BlockPos.betweenClosed(middle.offset(-3, -2, -3), middle.offset(3, 1, 3))) {
                val fluid = level.getFluidState(pos)
                if (!fluid.`is`(FluidTags.WATER) || !fluid.isSource) continue
                if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty) continue
                val above = pos.above()
                if (!level.getFluidState(above).isEmpty || !level.getBlockState(above).getCollisionShape(level, above).isEmpty) continue
                val at = Vec3(pos.x + 0.5, pos.y + fluid.getHeight(level, pos).toDouble(), pos.z + 0.5)
                out.add(at)
            }
            return out.filter { a -> hypot(a.x - owner.x, a.z - owner.z) <= LEASH && out.count { b -> hypot(a.x - b.x, a.z - b.z) < 1.1 && abs(a.y - b.y) < 0.2 } > 2 }
        }

        /** The piece of water it is on its way to: another one every few seconds, reached without leaving the water. */
        private fun swimTo(level: Level): Vec3? {
            if (pond.isEmpty() || dipTries > 140 || owner.isUnderWater) { dip = null; return null }
            if (!wet) dipTries++ else dipTries = 0
            var to = dip
            if (to == null || --dipLeft <= 0 || hypot(to.x - owner.x, to.z - owner.z) > LEASH) {
                val open = pond.filter { p -> hypot(p.x - owner.x, p.z - owner.z) <= LEASH && (!wet || (1..8).all { i -> isWater(level, x + (p.x - x) * i / 8, p.y - 0.2, z + (p.z - z) * i / 8) }) }
                to = if (open.isEmpty()) null else open[random.nextInt(open.size)]
                dipLeft = random.nextInt(50, 130)
                dip = to
            }
            return to
        }

        /** Splashes when it goes in or comes out, small rings while it swims, and now and then a dive. */
        private fun touchWater(level: Level, top: Double?) {
            if (top != null) surface = top
            val now = top != null
            if (now != wet && shown > 0.9f) {
                splash(level, if (now) 14 else 5)
                if (!now) nextTrick = minOf(nextTrick, 40) // a good shake once it is out
            }
            wet = now
            roomy = now && surface - y < 0.5 && (0..7).all {
                val fluid = level.getFluidState(BlockPos.containing(x + 0.85 * cos(it * 0.785), surface - 0.2, z + 0.85 * sin(it * 0.785)))
                fluid.`is`(FluidTags.WATER) && fluid.isSource
            }
            if (!now) return
            if (hypot(x - ox, z - oz) > 0.03 && surface - y < 0.8 && owner.tickCount % 5 == 0)
                level.addParticle(ParticleTypes.FISHING, x + random.nextDouble(-0.2, 0.2), surface + 0.02, z + random.nextDouble(-0.2, 0.2), -vx * 0.4, 0.01, -vz * 0.4)
            if (dip != null && --nextDive <= 0 && mesh.clip(Move.DIVE) != null) { nextDive = random.nextInt(140, 320); start(Move.DIVE) }
        }

        private fun splash(level: Level, count: Int) = repeat(count) {
            level.addParticle(ParticleTypes.SPLASH, x + random.nextDouble(-0.25, 0.25), surface + 0.05, z + random.nextDouble(-0.25, 0.25), random.nextDouble(-0.1, 0.1), 0.1, random.nextDouble(-0.1, 0.1))
        }

        /** A dry place at the edge of the water, to sit and look at it from. */
        private fun findBank(level: Level): Vec3? {
            val ahead = owner.yRot * RAD
            val banks = findPond(level).flatMap { water ->
                Direction.Plane.HORIZONTAL.mapNotNull { side ->
                    val bx = water.x + side.stepX * 0.85; val bz = water.z + side.stepZ * 0.85
                    val start = box(bx, water.y + 0.7, bz)
                    if (hypot(bx - owner.x, bz - owner.z) !in 1.0..LEASH || isWater(level, bx, water.y - 0.2, bz) || !level.noCollision(start)) return@mapNotNull null
                    val drop = slide(Vec3(0.0, -1.0, 0.0), start, level).y
                    if (drop <= -1.0) null else Vec3(bx, water.y + 0.7 + drop, bz) to water
                }
            }
            // The one its owner can see best.
            val (bank, water) = banks.maxByOrNull { (at, _) -> -(at.x - owner.x) * sin(ahead) + (at.z - owner.z) * cos(ahead) } ?: return null
            watch = water
            return bank
        }

        /** The height of the water the pet is in, or null on dry land. It walks through a stream, unless its owner swims there too. */
        private fun waterAbove(level: Level): Double? {
            var pos = BlockPos.containing(x, y + 0.12, z)
            val here = level.getFluidState(pos)
            if (!here.`is`(FluidTags.WATER) || (!here.isSource && !(owner.isInWater && !owner.onGround()))) return null
            repeat(12) {
                val fluid = level.getFluidState(pos)
                if (!level.getFluidState(pos.above()).`is`(FluidTags.WATER)) return pos.y + fluid.getHeight(level, pos).toDouble()
                pos = pos.above()
            }
            return pos.y + 1.0
        }

        private fun fly(level: Level, ownerSpeed: Double) {
            // Behind the shoulder on the way, and where you can see it once you stop.
            val waiting = ownerStill > 30
            val t = owner.tickCount
            val a = if (waiting) (owner.yRot + 33f + 8f * sin(t * 0.021f)) * RAD else (owner.yBodyRot + 118f) * RAD
            val reach = if (waiting) 2.9 else 1.1
            val high = (if (waiting) 0.95 else 1.45) + 0.12 * sin(t * 0.06)
            var goalX = owner.x; var goalY = owner.y + 2.1; var goalZ = owner.z
            touchWater(level, waterAbove(level))
            // It moves along with its owner, and the pull below only has to do the rest.
            carryX += ((owner.x - owner.xo) - carryX) * 0.3; carryZ += ((owner.z - owner.zo) - carryZ) * 0.3
            val water = swimTo(level)
            if (water != null) {
                // Over the water first, then down into it.
                goalX = water.x; goalZ = water.z
                goalY = water.y + if (wet || hypot(goalX - x, goalZ - z) < 0.4) -0.34 else 0.45
                if (wet) { val left = hypot(goalX - x, goalZ - z); val most = if (move == Move.DIVE) 0.0 else 0.5; if (left > most) { goalX = x + (goalX - x) / left * most; goalZ = z + (goalZ - z) / left * most } }
            } else
            for (part in doubleArrayOf(1.0, 0.7, 0.4)) {
                val px = owner.x - sin(a) * reach * part; val pz = owner.z + cos(a) * reach * part
                if (!level.noCollision(box(px, owner.y + high, pz))) continue
                goalX = px; goalY = owner.y + high; goalZ = pz
                break
            }
            val pull = if (waiting) 0.045 else 0.1
            vx = (vx + (goalX - x) * pull) * 0.7
            vy = (vy + (goalY - y) * pull) * 0.7
            vz = (vz + (goalZ - z) * pull) * 0.7
            x += vx + carryX; y += vy; z += vz + carryZ
            val speed = hypot(vx + carryX, vz + carryZ)
            still = if (speed > 0.05 || ownerSpeed > 0.05) 0 else still + 1
            when {
                speed > (if (wet) 0.02 else 0.09) -> face(atan2(-(vx + carryX), vz + carryZ).toFloat() / RAD, 0.24f, 16f)
                wet -> {}
                waiting -> face(atan2(-(owner.x - x), owner.z - z).toFloat() / RAD - 25f, 0.1f, 6f)
                else -> face(owner.yRot, 0.1f, 6f)
            }
            // Leans into turns, and points up or down where it is going.
            roll += ((wrap(yaw - oldYaw) * 3f).coerceIn(-32f, 32f) - roll) * 0.2f
            val climb = if (speed + abs(vy) > 0.06) atan2(vy, speed + 0.08).toFloat() / RAD else 0f
            pitch += (climb.coerceIn(-28f, 28f) * 0.7f - pitch) * 0.2f
        }

        private fun face(to: Float, part: Float, most: Float) {
            yaw += (wrap(to - yaw) * part).coerceIn(-most, most)
        }

        /** Looks at its owner's face, as far as its neck goes. */
        private fun turnHead(far: Double) {
            var side = 0f; var up = 0f
            // By the water it looks down into it, and up at its owner every now and then.
            val at = watch?.takeIf { spot != null && move == Move.SIT && owner.tickCount / 80 % 3 != 0 }
            if (move != Move.TRICK && move != Move.RUN && move != Move.HAPPY && move != Move.DIVE && !riding && (at != null || (far < 9 && far > 0.3))) {
                val to = atan2(-((at?.x ?: owner.x) - x), (at?.z ?: owner.z) - z).toFloat() / RAD
                val off = wrap(to - yaw)
                if (abs(off) < 115f) {
                    side = -off.coerceIn(-62f, 62f) // the models turn the other way round than the game does
                    up = if (at != null) -28f else (atan2(owner.eyeY - y - 0.4, far).toFloat() / RAD).coerceIn(-30f, 42f)
                }
            }
            lookYaw += (side - lookYaw) * 0.18f
            lookPitch += (up - lookPitch) * 0.18f
        }

        // ------------------------------------------------------------ what it is doing

        /** Crouch next to it and it is happy. Left alone for a while, it does its trick. */
        private fun react(far: Double) {
            if (happyRest > 0) happyRest--
            val crouching = owner.isCrouching
            if (crouching && !crouched && happyRest == 0 && far < 3.2 && calm()) {
                start(Move.HAPPY)
                happyRest = 50
            }
            crouched = crouching
            if (still > 30 && calm() && far < 10 && --nextTrick <= 0) {
                nextTrick = random.nextInt(260, 520)
                start(Move.TRICK)
            }
        }

        private fun calm() = !away && !wet && !riding && airTicks == 0 && (move == Move.IDLE || move == Move.SIT)

        fun start(next: Move) {
            if (next == move) return
            val walking = (move == Move.WALK || move == Move.RUN) && (next == Move.WALK || next == Move.RUN)
            val old = mesh.clip(move); val new = mesh.clip(next)
            before = bones(1f)
            blend = 0f; oldBlend = 0f
            // From a walk into a run the feet keep their place in the step.
            time = if (walking && old != null && new != null) time / old.seconds * new.seconds else 0f
            oldTime = time
            move = next
        }

        private fun animate() {
            val clip = mesh.clip(move)
            val once = move == Move.TRICK || move == Move.HAPPY
            val speed = hypot(x - ox, z - oz).toFloat()
            val moving = if (mesh.flies) speed > (if (move == Move.RUN) 0.06f else 0.11f) else speed > 0.025f
            val next = when {
                riding -> Move.SIT
                move == Move.DIVE && wet && (clip == null || time < clip.seconds) -> move
                once && !moving && !wet && airTicks < 3 && (clip == null || time < clip.seconds) -> move
                mesh.flies -> if (moving) Move.RUN else Move.IDLE
                wet -> if (moving || !roomy) Move.SWIM else Move.FLOAT
                airTicks > 2 -> Move.AIR
                moving -> if (speed > (if (move == Move.RUN) 0.14f else 0.185f)) Move.RUN else Move.WALK
                still > 70 -> Move.SIT
                else -> Move.IDLE
            }
            start(if (mesh.clip(next) != null) next else if (next == Move.FLOAT) Move.SWIM else Move.IDLE)
            val now = mesh.clip(move) ?: return
            // Feet move as fast as the ground goes by, up to what still looks like steps.
            val pace = if (now.stride > 0f && !mesh.flies) (speed / now.stride * now.seconds / 0.05f).coerceIn(0.4f, 2.6f) else 1f
            time += 0.05f * pace
            // Every dive breaks the surface at the same two points of its clip.
            if (move == Move.DIVE) for (part in floatArrayOf(0.22f, 0.78f)) if (oldTime < part * now.seconds && time >= part * now.seconds) splash(owner.level(), 12)
        }

        private fun bones(part: Float): FloatArray {
            val v = mesh.sample(move, mix(oldTime, time, part))
            val from = before ?: return v
            val t = mix(oldBlend, blend, part)
            return mesh.mix(from, v, t * t * (3 - 2 * t))
        }

        // ------------------------------------------------------------ drawing

        val visible get() = shown > 0f || oldShown > 0f
        fun at(part: Float) = Vec3(mix(ox, x, part), mix(oy, y, part) - mix(oldStep, step, part), mix(oz, z, part))

        /** How high above the floor it is, or null when the floor is too far down for a shadow. */
        var floor: Double? = null
        private fun findFloor(level: Level) {
            val drop = slide(Vec3(0.0, -4.0, 0.0), AABB(x - 0.05, y + 0.05, z - 0.05, x + 0.05, y + 0.1, z + 0.05), level).y
            floor = if (wet || riding || drop <= -4.0) null else y + 0.05 + drop
        }
        val shade get() = shown * if (mesh.flies) 0.35f else 0.45f

        /** Every corner in blocks from where the pet stands, turned the way it faces. */
        fun corners(part: Float): FloatArray {
            fun late(values: FloatArray, now: Float, seconds: Float): Float {
                val at = (seconds * 20f + (1f - part)).coerceIn(0f, values.size - 2f)
                val i = at.toInt()
                return (now - mix(values[i], values[i + 1], at - i)).coerceIn(-55f, 55f)
            }
            val yawNow = mix(oldYaw, yaw, part)
            val pitchNow = mix(oldPitch, pitch, part)
            val calmBody = move != Move.TRICK && move != Move.HAPPY
            val points = mesh.pose(
                bones(part), mix(oldLookYaw, lookYaw, part), mix(oldLookPitch, lookPitch, part),
                if (calmBody) { seconds -> late(yaws, yawNow, seconds) } else null,
                if (calmBody) { seconds -> -late(pitches, pitches[0], seconds) } else null
            )
            val s = mix(oldShown, shown, part).let { it * it * (3 - 2 * it) }
            val a = (180f - yawNow) * RAD
            val cy = cos(a); val sy = sin(a)
            val cp = cos(pitchNow * RAD); val sp = sin(pitchNow * RAD)
            val r = -mix(oldRoll, roll, part) * RAD
            val cr = cos(r); val sr = sin(r)
            val middle = if (mesh.flies) 0.28f else 0f
            var i = 0
            while (i < points.size) {
                var px = points[i]; var py = points[i + 1] - middle; var pz = points[i + 2]
                val rx = px * cr - py * sr; py = px * sr + py * cr; px = rx
                val ry = py * cp - pz * sp; pz = py * sp + pz * cp; py = ry
                points[i] = (px * cy + pz * sy) * s
                points[i + 1] = (py + middle) * s
                points[i + 2] = (pz * cy - px * sy) * s
                i += 3
            }
            return points
        }
    }

    private fun light(level: Level, at: Vec3): Int {
        val pos = BlockPos.containing(at.x, at.y + 0.3, at.z)
        return (level.getBrightness(LightLayer.BLOCK, pos) shl 4) or (level.getBrightness(LightLayer.SKY, pos) shl 20)
    }

    /** A round shadow on the floor, cut off where the floor ends, like the game's own. */
    private fun shadow(level: Level, pet: Pet, at: Vec3): FloatArray? {
        val floor = pet.floor ?: return null
        val high = at.y - floor
        val dark = pet.shade * (1f - (high / 3.5).toFloat().coerceIn(0f, 1f))
        if (dark < 0.03f) return null
        val r = 0.32
        val out = ArrayList<Float>()
        for (bx in Mth.floor(at.x - r)..Mth.floor(at.x + r)) for (bz in Mth.floor(at.z - r)..Mth.floor(at.z + r)) {
            val pos = BlockPos(bx, Mth.floor(floor - 0.01), bz)
            val shape = level.getBlockState(pos).getCollisionShape(level, pos)
            if (shape.isEmpty || abs(pos.y + shape.max(Direction.Axis.Y) - floor) > 0.03) continue
            val x0 = maxOf(at.x - r, bx.toDouble()); val x1 = minOf(at.x + r, bx + 1.0)
            val z0 = maxOf(at.z - r, bz.toDouble()); val z1 = minOf(at.z + r, bz + 1.0)
            for ((px, pz) in arrayOf(x0 to z0, x0 to z1, x1 to z1, x1 to z0)) {
                out.add((px - at.x).toFloat()); out.add((floor - at.y + 0.012).toFloat()); out.add((pz - at.z).toFloat())
                out.add(((px - at.x) / r / 2 + 0.5).toFloat()); out.add(((pz - at.z) / r / 2 + 0.5).toFloat())
            }
        }
        return if (out.isEmpty()) null else (out + dark).toFloatArray()
    }

    private fun drawShadow(pose: PoseStack.Pose, out: VertexConsumer, quads: FloatArray) {
        val colour = (quads.last() * 255f).toInt() shl 24
        for (i in 0 until quads.size - 1 step 5) {
            out.addVertex(pose, quads[i], quads[i + 1], quads[i + 2]).setColor(colour or 0xFFFFFF).setUv(quads[i + 3], quads[i + 4])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(PetMesh.FULL_BRIGHT).setNormal(pose, 0f, 1f, 0f)
        }
    }

    private inline fun eachPet(client: Minecraft, camera: Vec3, draw: (PetCosmetics.Style, Vec3, Int, FloatArray, FloatArray?) -> Unit) {
        val level = client.level ?: return
        if (pets.isEmpty() || HudRenderer.inReplay()) return
//? if >=1.21.2 {
        val part = client.deltaTracker.getGameTimeDeltaPartialTick(false)
//?} else {
/*        val part = client.timer.getGameTimeDeltaPartialTick(false)
*///?}
        for (pet in pets.values) {
            if (!pet.visible) continue
            // The one on your own head is out of sight for you.
            if (pet.riding && pet.owner == client.player && client.options.cameraType.isFirstPerson) continue
            val at = pet.at(part)
            // Never inside the camera, where one would fill the whole screen.
            if (at.add(0.0, 0.3, 0.0).distanceToSqr(camera) < 0.35) continue
            draw(pet.style, at.subtract(camera), light(level, at), pet.corners(part), shadow(level, pet, at))
        }
    }

//? if >=26.1 {
/*    private fun render(context: LevelRenderContext) {
        val client = Minecraft.getInstance()
//? if >=26.2 {
        val camera = client.gameRenderer.mainCamera().position()
//?} else {
        val camera = client.gameRenderer.mainCamera.position()
//?}
        val pose = context.poseStack()
        val output = context.submitNodeCollector()
        eachPet(client, camera) { style, at, light, points, shadow ->
            pose.pushPose()
            pose.translate(at.x, at.y, at.z)
            output.submitCustomGeometry(pose, PetCosmetics.solid(style)) { entry, vertices -> style.mesh.drawSolid(entry, vertices, light, points) }
            if (shadow != null) output.submitCustomGeometry(pose, PetCosmetics.shadow) { entry, vertices -> drawShadow(entry, vertices, shadow) }
            output.order(1).submitCustomGeometry(pose, PetCosmetics.shine(style)) { entry, vertices -> style.mesh.drawGlow(entry, vertices, points) }
            pose.popPose()
        }
    }
*///?} else {
    private fun render(context: WorldRenderContext) {
        val client = Minecraft.getInstance()
//? if >=1.21.10 {
        val camera = client.gameRenderer.mainCamera.position()
        val pose = context.matrices()
        val output = context.consumers()
//?} else {
/*        val camera = client.gameRenderer.mainCamera.getPosition()
        val pose = context.matrixStack()!!
        val output = context.consumers()!!
*///?}
        eachPet(client, camera) { style, at, light, points, shadow ->
            pose.pushPose()
            pose.translate(at.x, at.y, at.z)
            style.mesh.drawSolid(pose.last(), output.getBuffer(PetCosmetics.solid(style)), light, points)
            if (shadow != null) drawShadow(pose.last(), output.getBuffer(PetCosmetics.shadow), shadow)
            style.mesh.drawGlow(pose.last(), output.getBuffer(PetCosmetics.shine(style)), points)
            pose.popPose()
        }
    }
//?}
}
