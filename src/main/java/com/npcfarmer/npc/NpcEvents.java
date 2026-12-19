package com.npcfarmer.npc;

import com.npcfarmer.NpcFarmerConfig;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class NpcEvents {
    private NpcEvents() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        NpcManager.restoreAll(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        // Al apagar, los NPCs se desconectan pero deben seguir guardados para el próximo arranque
        NpcManager.serverStopping = true;
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof FakeServerPlayer npc && npc.getServer() != null) {
            NpcManager.onLoggedOut(npc.getServer(), npc);
        }
    }

    @SubscribeEvent
    public static void onItemPickup(EntityItemPickupEvent event) {
        if (event.getEntity() instanceof FakeServerPlayer && !NpcFarmerConfig.NPC_PICKUP_ITEMS.get()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onXpPickup(PlayerXpEvent.PickupXp event) {
        if (event.getEntity() instanceof FakeServerPlayer && !NpcFarmerConfig.NPC_PICKUP_ITEMS.get()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof FakeServerPlayer && NpcFarmerConfig.MOBS_IGNORE_NPCS.get()) {
            event.setCanceled(true);
        }
    }
}
