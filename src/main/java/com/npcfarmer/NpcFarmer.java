package com.npcfarmer;

import com.mojang.logging.LogUtils;
import com.npcfarmer.npc.NpcCommand;
import com.npcfarmer.npc.NpcEvents;
import com.npcfarmer.villager.VillagerCaptureEvents;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * Mod solo de servidor:
 *  - NPCs AFK (jugadores falsos) que mantienen chunks, granjas y spawns activos.
 *  - Recoger aldeanos en un huevo con Shift + clic derecho.
 */
@Mod(NpcFarmer.MOD_ID)
public class NpcFarmer {
    public static final String MOD_ID = "npcfarmer";
    public static final Logger LOGGER = LogUtils.getLogger();

    @SuppressWarnings("removal") // ModLoadingContext.get() funciona en todo Forge 47.x; la alternativa no existe en 47.2
    public NpcFarmer() {
        // COMMON (no SERVER) para que Forge no intente sincronizar la config con los clientes
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, NpcFarmerConfig.SPEC);

        MinecraftForge.EVENT_BUS.register(NpcEvents.class);
        MinecraftForge.EVENT_BUS.register(NpcCommand.class);
        MinecraftForge.EVENT_BUS.register(VillagerCaptureEvents.class);
    }
}
