package com.npcfarmer.npc;

import com.mojang.authlib.GameProfile;
import com.npcfarmer.NpcFarmerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;

/**
 * Jugador falso que el servidor trata como un jugador real: carga chunks,
 * permite el spawn natural de mobs y los random ticks (cultivos, etc.).
 */
public class FakeServerPlayer extends ServerPlayer {

    public FakeServerPlayer(MinecraftServer server, ServerLevel level, GameProfile profile) {
        super(server, level, profile);
    }

    @Override
    public void tick() {
        // Sin cliente, nadie llama a ServerGamePacketListenerImpl.tick(): hacemos su trabajo aquí
        if (this.tickCount % 10 == 0) {
            syncChunkPosition();
        }
        // Evita que aparezcan phantoms por "no dormir"
        if (this.tickCount % 20 == 0) {
            this.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
        }
        super.tick();
        this.doTick();
    }

    /**
     * Avisa al ChunkMap de la posición actual. Un jugador real lo hace al confirmar un teletransporte;
     * sin esto, tras teletransportar al NPC su chunk nuevo no se carga y el NPC deja de actualizarse.
     */
    public void syncChunkPosition() {
        this.connection.resetPosition();
        this.serverLevel().getChunkSource().move(this);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (NpcFarmerConfig.NPC_INVULNERABLE.get() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        // No se puede reaparecer como FakeServerPlayer sin mixins: el NPC se elimina en el siguiente tick
        MinecraftServer server = this.server;
        server.tell(new TickTask(server.getTickCount(), () -> NpcManager.onNpcDied(server, this)));
    }

    @Override
    public Component getTabListDisplayName() {
        if (!NpcFarmerConfig.TAB_PREFIX.get()) {
            return super.getTabListDisplayName();
        }
        return Component.literal("[AFK] ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(this.getGameProfile().getName()).withStyle(ChatFormatting.WHITE));
    }
}
