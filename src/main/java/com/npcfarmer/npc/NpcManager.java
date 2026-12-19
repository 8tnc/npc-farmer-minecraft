package com.npcfarmer.npc;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.npcfarmer.NpcFarmer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

/** Crea, elimina y restaura los NPCs AFK. Todo debe llamarse desde el hilo del servidor. */
public final class NpcManager {
    /** true mientras el propio mod está quitando un NPC o el servidor se está apagando */
    private static boolean internalRemoval = false;
    static boolean serverStopping = false;

    private NpcManager() {}

    /** UUID estable por nombre, distinto de cualquier jugador real (online u offline). */
    public static UUID uuidFor(String name) {
        return UUIDUtil.createOfflinePlayerUUID("npcfarmer:" + name.toLowerCase(Locale.ROOT));
    }

    @Nullable
    public static FakeServerPlayer getOnline(MinecraftServer server, UUID uuid) {
        ServerPlayer p = server.getPlayerList().getPlayer(uuid);
        return p instanceof FakeServerPlayer fake ? fake : null;
    }

    /**
     * Crea un NPC nuevo (o vuelve a conectar uno guardado).
     * @param level/pos si no son null, el NPC se teletransporta allí; si son null usa la posición guardada en playerdata
     */
    public static FakeServerPlayer spawn(MinecraftServer server, NpcData.Entry entry,
                                         @Nullable ServerLevel level, @Nullable Vec3 pos, float yRot, float xRot) {
        GameProfile profile = new GameProfile(entry.uuid(), entry.name());
        if (entry.skinValue() != null) {
            profile.getProperties().put("textures", new Property("textures", entry.skinValue(), entry.skinSignature()));
        }

        FakeServerPlayer npc = new FakeServerPlayer(server, server.overworld(), profile);
        server.getPlayerList().placeNewPlayer(new FakeConnection(), npc);

        if (npc.isDeadOrDying()) {
            npc.setHealth(npc.getMaxHealth());
        }
        if (level != null && pos != null) {
            npc.teleportTo(level, pos.x, pos.y, pos.z, yRot, xRot);
        }
        npc.syncChunkPosition();
        NpcData.get(server).put(entry);
        return npc;
    }

    /** Quita un NPC del servidor y de la lista guardada. */
    public static void remove(MinecraftServer server, NpcData.Entry entry) {
        NpcData.get(server).remove(entry.name());
        FakeServerPlayer npc = getOnline(server, entry.uuid());
        if (npc != null) {
            internalRemoval = true;
            try {
                npc.connection.disconnect(Component.literal("NPC eliminado"));
            } finally {
                internalRemoval = false;
            }
        }
    }

    static void onNpcDied(MinecraftServer server, FakeServerPlayer npc) {
        NpcData.Entry entry = NpcData.get(server).getByUuid(npc.getUUID());
        if (entry != null) {
            remove(server, entry);
        } else if (getOnline(server, npc.getUUID()) == npc) {
            npc.connection.disconnect(Component.literal("NPC muerto"));
        }
        // Borra sus datos para que, si se vuelve a crear con el mismo nombre, no aparezca muerto
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        for (String suffix : new String[]{".dat", ".dat_old"}) {
            Path file = dir.resolve(npc.getStringUUID() + suffix);
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                NpcFarmer.LOGGER.warn("No se pudo borrar {}", file, e);
            }
        }
        NpcFarmer.LOGGER.info("El NPC {} murió y fue eliminado", npc.getGameProfile().getName());
    }

    /** Si alguien expulsa al NPC con /kick, también se elimina de la lista. */
    static void onLoggedOut(MinecraftServer server, FakeServerPlayer npc) {
        if (internalRemoval || serverStopping || !server.isRunning()) return;
        NpcData data = NpcData.get(server);
        NpcData.Entry entry = data.getByUuid(npc.getUUID());
        if (entry != null) data.remove(entry.name());
    }

    /** Vuelve a conectar todos los NPCs guardados al arrancar el servidor. */
    static void restoreAll(MinecraftServer server) {
        serverStopping = false;
        for (NpcData.Entry entry : NpcData.get(server).all().toArray(NpcData.Entry[]::new)) {
            if (server.getPlayerList().getPlayer(entry.uuid()) != null) continue;
            try {
                spawn(server, entry, null, null, 0, 0);
                NpcFarmer.LOGGER.info("NPC {} restaurado", entry.name());
            } catch (Exception e) {
                NpcFarmer.LOGGER.error("No se pudo restaurar el NPC {}", entry.name(), e);
            }
        }
    }
}
