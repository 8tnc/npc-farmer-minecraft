package com.npcfarmer;

import net.minecraftforge.common.ForgeConfigSpec;

public final class NpcFarmerConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue PLAYERS_CAN_SPAWN;
    public static final ForgeConfigSpec.IntValue MAX_NPCS_PER_PLAYER;
    public static final ForgeConfigSpec.BooleanValue NPC_INVULNERABLE;
    public static final ForgeConfigSpec.BooleanValue MOBS_IGNORE_NPCS;
    public static final ForgeConfigSpec.BooleanValue NPC_PICKUP_ITEMS;
    public static final ForgeConfigSpec.BooleanValue TAB_PREFIX;

    public static final ForgeConfigSpec.BooleanValue VILLAGER_CAPTURE;
    public static final ForgeConfigSpec.BooleanValue VILLAGER_CAPTURE_EMPTY_HAND;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.push("npc");
        PLAYERS_CAN_SPAWN = b.comment("Si es true, los jugadores sin OP pueden crear sus propios NPCs (con el límite de abajo).")
                .define("playersCanSpawn", true);
        MAX_NPCS_PER_PLAYER = b.comment("Máximo de NPCs por jugador sin OP. Los OP no tienen límite.")
                .defineInRange("maxNpcsPerPlayer", 1, 0, 100);
        NPC_INVULNERABLE = b.comment("Los NPCs no reciben daño (salvo /kill y el vacío).")
                .define("invulnerable", true);
        MOBS_IGNORE_NPCS = b.comment("Los mobs hostiles no eligen a los NPCs como objetivo (evita creepers explotando en las granjas).")
                .define("mobsIgnoreNpcs", true);
        NPC_PICKUP_ITEMS = b.comment("Si es false, los NPCs no recogen ítems ni experiencia del suelo.")
                .define("pickupItems", false);
        TAB_PREFIX = b.comment("Mostrar el prefijo [AFK] en la lista de jugadores (tab).")
                .define("tabPrefix", true);
        b.pop();

        b.push("villagers");
        VILLAGER_CAPTURE = b.comment("Permitir recoger aldeanos con Shift + clic derecho.")
                .define("captureEnabled", true);
        VILLAGER_CAPTURE_EMPTY_HAND = b.comment("Exigir la mano principal vacía para recoger un aldeano.")
                .define("requireEmptyHand", true);
        b.pop();

        SPEC = b.build();
    }

    private NpcFarmerConfig() {}
}
