package com.npcfarmer.npc;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.npcfarmer.NpcFarmer;
import com.npcfarmer.NpcFarmerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * /npc spawn <nombre> [skin]   crea un NPC AFK en tu posición (skin: preset, nombre de jugador o la tuya por defecto)
 * /npc remove <nombre>         elimina un NPC
 * /npc tphere <nombre>         trae un NPC a tu posición
 * /npc list                    lista los NPCs
 */
public final class NpcCommand {
    private static final Pattern VALID_NAME = Pattern.compile("^[A-Za-z0-9_]{3,16}$");

    private static final SuggestionProvider<CommandSourceStack> NPC_NAMES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(
                    NpcData.get(ctx.getSource().getServer()).all().stream().map(NpcData.Entry::name), builder);

    private static final SuggestionProvider<CommandSourceStack> SKINS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(SkinPresets.PRESETS.keySet(), builder);

    private NpcCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("npc")
                .then(Commands.literal("spawn")
                        .requires(NpcCommand::canSpawn)
                        .then(Commands.argument("nombre", StringArgumentType.word())
                                .executes(c -> spawn(c, null))
                                .then(Commands.argument("skin", StringArgumentType.word())
                                        .suggests(SKINS)
                                        .executes(c -> spawn(c, StringArgumentType.getString(c, "skin"))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("nombre", StringArgumentType.word())
                                .suggests(NPC_NAMES)
                                .executes(NpcCommand::remove)))
                .then(Commands.literal("tphere")
                        .then(Commands.argument("nombre", StringArgumentType.word())
                                .suggests(NPC_NAMES)
                                .executes(NpcCommand::tpHere)))
                .then(Commands.literal("list")
                        .executes(NpcCommand::list)));
    }

    private static boolean isAdmin(CommandSourceStack src) {
        return src.hasPermission(2);
    }

    private static boolean canSpawn(CommandSourceStack src) {
        return isAdmin(src) || NpcFarmerConfig.PLAYERS_CAN_SPAWN.get();
    }

    private static boolean canManage(CommandSourceStack src, NpcData.Entry entry) {
        if (isAdmin(src)) return true;
        ServerPlayer player = src.getPlayer();
        return player != null && player.getUUID().equals(entry.owner());
    }

    // ---------------------------------------------------------------- spawn

    private static int spawn(CommandContext<CommandSourceStack> ctx, @Nullable String skin) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayer(); // null si se ejecuta desde la consola
        MinecraftServer server = src.getServer();
        String name = StringArgumentType.getString(ctx, "nombre");

        String error = validateNewName(server, name);
        if (error != null) {
            src.sendFailure(Component.literal(error));
            return 0;
        }
        if (!isAdmin(src)) {
            if (player == null) {
                src.sendFailure(Component.literal("Solo un jugador o un admin puede crear NPCs."));
                return 0;
            }
            int max = NpcFarmerConfig.MAX_NPCS_PER_PLAYER.get();
            if (NpcData.get(server).countOwnedBy(player.getUUID()) >= max) {
                src.sendFailure(Component.literal("Ya tienes el máximo de NPCs permitidos (" + max + ")."));
                return 0;
            }
        }

        // Posición de quien ejecuta el comando (funciona con /execute positioned ... run npc spawn)
        ServerLevel level = src.getLevel();
        Vec3 pos = src.getPosition();
        float yRot = src.getRotation().y;
        float xRot = src.getRotation().x;
        UUID owner = player != null ? player.getUUID() : null;

        if (skin == null) {
            // Por defecto, la skin del jugador que lo crea
            finishSpawn(src, name, owner, player != null ? firstTextures(player.getGameProfile()) : null, level, pos, yRot, xRot);
            return 1;
        }
        SkinPresets.Skin preset = SkinPresets.PRESETS.get(skin.toLowerCase());
        if (preset != null) {
            finishSpawn(src, name, owner, new Property("textures", preset.value(), preset.signature()), level, pos, yRot, xRot);
            return 1;
        }

        // Skin de un jugador por nombre: consulta a Mojang fuera del hilo principal
        src.sendSuccess(() -> Component.literal("Buscando la skin de " + skin + "...").withStyle(ChatFormatting.GRAY), false);
        CompletableFuture.supplyAsync(() -> lookupSkin(server, skin), Util.backgroundExecutor())
                .thenAcceptAsync(textures -> {
                    if (textures == null) {
                        src.sendFailure(Component.literal("No se encontró la skin de " + skin + ", se usará la skin por defecto."));
                    }
                    finishSpawn(src, name, owner, textures, level, pos, yRot, xRot);
                }, server);
        return 1;
    }

    private static void finishSpawn(CommandSourceStack src, String name, @Nullable UUID owner, @Nullable Property textures,
                                    ServerLevel level, Vec3 pos, float yRot, float xRot) {
        MinecraftServer server = src.getServer();
        String error = validateNewName(server, name); // de nuevo, por si cambió mientras se buscaba la skin
        if (error != null) {
            src.sendFailure(Component.literal(error));
            return;
        }
        NpcData.Entry entry = new NpcData.Entry(name, NpcManager.uuidFor(name), owner,
                textures != null ? textures.getValue() : null,
                textures != null ? textures.getSignature() : null);
        try {
            NpcManager.spawn(server, entry, level, pos, yRot, xRot);
            src.sendSuccess(() -> Component.literal("NPC '" + name + "' creado. Mantendrá esta zona cargada.")
                    .withStyle(ChatFormatting.GREEN), true);
        } catch (Exception e) {
            NpcFarmer.LOGGER.error("Error creando el NPC {}", name, e);
            NpcData.get(server).remove(name);
            src.sendFailure(Component.literal("Error creando el NPC: " + e.getMessage()));
        }
    }

    @Nullable
    private static String validateNewName(MinecraftServer server, String name) {
        if (!VALID_NAME.matcher(name).matches()) {
            return "Nombre inválido: 3-16 caracteres, solo letras, números y _.";
        }
        if (NpcData.get(server).get(name) != null) {
            return "Ya existe un NPC llamado " + name + ".";
        }
        if (server.getPlayerList().getPlayerByName(name) != null) {
            return "Hay un jugador conectado con ese nombre.";
        }
        return null;
    }

    @Nullable
    private static Property firstTextures(GameProfile profile) {
        return profile.getProperties().get("textures").stream().findFirst().orElse(null);
    }

    @Nullable
    private static Property lookupSkin(MinecraftServer server, String playerName) {
        try {
            if (server.getProfileCache() == null) return null;
            Optional<GameProfile> found = server.getProfileCache().get(playerName);
            if (found.isEmpty()) return null;
            GameProfile filled = server.getSessionService()
                    .fillProfileProperties(new GameProfile(found.get().getId(), found.get().getName()), true);
            return firstTextures(filled);
        } catch (Exception e) {
            NpcFarmer.LOGGER.warn("No se pudo obtener la skin de {}", playerName, e);
            return null;
        }
    }

    // ---------------------------------------------------------------- remove / tphere / list

    @Nullable
    private static NpcData.Entry findManageable(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        String name = StringArgumentType.getString(ctx, "nombre");
        NpcData.Entry entry = NpcData.get(src.getServer()).get(name);
        if (entry == null) {
            src.sendFailure(Component.literal("No existe ningún NPC llamado " + name + "."));
            return null;
        }
        if (!canManage(src, entry)) {
            src.sendFailure(Component.literal("Ese NPC no es tuyo."));
            return null;
        }
        return entry;
    }

    private static int remove(CommandContext<CommandSourceStack> ctx) {
        NpcData.Entry entry = findManageable(ctx);
        if (entry == null) return 0;
        NpcManager.remove(ctx.getSource().getServer(), entry);
        ctx.getSource().sendSuccess(() -> Component.literal("NPC '" + entry.name() + "' eliminado.")
                .withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int tpHere(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        NpcData.Entry entry = findManageable(ctx);
        if (entry == null) return 0;
        FakeServerPlayer npc = NpcManager.getOnline(ctx.getSource().getServer(), entry.uuid());
        if (npc == null) {
            ctx.getSource().sendFailure(Component.literal("El NPC no está conectado."));
            return 0;
        }
        npc.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        npc.syncChunkPosition();
        ctx.getSource().sendSuccess(() -> Component.literal("NPC '" + entry.name() + "' movido a tu posición.")
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        MinecraftServer server = src.getServer();
        var all = NpcData.get(server).all();
        if (all.isEmpty()) {
            src.sendSuccess(() -> Component.literal("No hay NPCs."), false);
            return 0;
        }
        src.sendSuccess(() -> Component.literal("NPCs (" + all.size() + "):").withStyle(ChatFormatting.GOLD), false);
        for (NpcData.Entry e : all) {
            FakeServerPlayer npc = NpcManager.getOnline(server, e.uuid());
            String owner = e.owner() == null ? "consola" : "?";
            if (e.owner() != null && server.getProfileCache() != null) {
                owner = server.getProfileCache().get(e.owner()).map(GameProfile::getName).orElse("?");
            }
            String where = npc == null ? "desconectado"
                    : npc.serverLevel().dimension().location() + " " + npc.blockPosition().toShortString();
            String line = " - " + e.name() + " (dueño: " + owner + ") " + where;
            src.sendSuccess(() -> Component.literal(line), false);
        }
        return all.size();
    }
}
