package dev.wyz.clientcore.pvp

import net.fabricmc.fabric.api.event.player.AttackEntityCallback
import net.minecraft.client.Minecraft
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket
import net.minecraft.world.InteractionResult
import net.minecraft.world.damagesource.DamageTypes
import kotlin.math.sqrt

/**
 * Your melee hits, for Reach Display and the combo counter. Reach comes from the real attack
 * call, so a click shorter than a tick still counts. The combo counts hits the server says did
 * damage, so clicking fast on a target that cannot be hurt yet does not raise it.
 */
object HitTracker {
    /** A server's answer to an attack arrives within this, even on a slow connection. */
    private const val ANSWER_MS = 1000L
    private const val COMBO_MS = 2500L

    private var targetId = -1
    private var attackedAt = 0L
    private var landedAt = 0L
    private var hits = 0

    /** Distance of the last hit in blocks, and when it was. */
    var reach = -1.0
        private set
    var reachAt = 0L
        private set

    fun initialize() {
        AttackEntityCallback.EVENT.register { player, _, _, entity, _ ->
            // In singleplayer the game's own server fires this too, with its copy of the player.
            if (player === Minecraft.getInstance().player && entity.isAlive) {
                val now = System.currentTimeMillis()
                reach = sqrt(entity.boundingBox.distanceToSqr(player.eyePosition))
                reachAt = now
                if (entity.id != targetId) hits = 0
                targetId = entity.id
                attackedAt = now
            }
            InteractionResult.PASS
        }
    }

    /** Something took damage. Servers reached through a version converter do not say who dealt it (-1). */
    @JvmStatic
    fun onDamage(packet: ClientboundDamageEventPacket) {
        val me = Minecraft.getInstance().player?.id ?: return
        val by = packet.sourceCauseId()
        if (packet.entityId() == me) {
            // Being hit ends a combo; falling or burning does not.
            if (by >= 0 && by != me || by < 0 && packet.sourceType().`is`(DamageTypes.GENERIC)) hits = 0
            return
        }
        val now = System.currentTimeMillis()
        if (packet.entityId() != targetId || (by >= 0 && by != me) || now - attackedAt > ANSWER_MS) return
        hits = combo() + 1
        landedAt = now
    }

    fun combo(): Int = if (System.currentTimeMillis() - landedAt > COMBO_MS) 0 else hits
}
