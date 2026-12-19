package com.npcfarmer.npc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Lista persistente de NPCs, guardada en world/data/npcfarmer_npcs.dat */
public class NpcData extends SavedData {
    private static final String ID = "npcfarmer_npcs";

    public record Entry(String name, UUID uuid, @Nullable UUID owner,
                        @Nullable String skinValue, @Nullable String skinSignature) {
        CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Name", name);
            tag.putUUID("UUID", uuid);
            if (owner != null) tag.putUUID("Owner", owner);
            if (skinValue != null) tag.putString("SkinValue", skinValue);
            if (skinSignature != null) tag.putString("SkinSignature", skinSignature);
            return tag;
        }

        static Entry fromTag(CompoundTag tag) {
            return new Entry(
                    tag.getString("Name"),
                    tag.getUUID("UUID"),
                    tag.hasUUID("Owner") ? tag.getUUID("Owner") : null,
                    tag.contains("SkinValue") ? tag.getString("SkinValue") : null,
                    tag.contains("SkinSignature") ? tag.getString("SkinSignature") : null);
        }
    }

    private final Map<String, Entry> npcs = new LinkedHashMap<>();

    public static NpcData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(NpcData::load, NpcData::new, ID);
    }

    private static NpcData load(CompoundTag tag) {
        NpcData data = new NpcData();
        ListTag list = tag.getList("Npcs", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Entry e = Entry.fromTag(list.getCompound(i));
            data.npcs.put(key(e.name()), e);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Entry e : npcs.values()) list.add(e.toTag());
        tag.put("Npcs", list);
        return tag;
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    @Nullable
    public Entry get(String name) {
        return npcs.get(key(name));
    }

    @Nullable
    public Entry getByUuid(UUID uuid) {
        for (Entry e : npcs.values()) if (e.uuid().equals(uuid)) return e;
        return null;
    }

    public Collection<Entry> all() {
        return npcs.values();
    }

    public long countOwnedBy(UUID owner) {
        return npcs.values().stream().filter(e -> owner.equals(e.owner())).count();
    }

    public void put(Entry e) {
        npcs.put(key(e.name()), e);
        setDirty();
    }

    public void remove(String name) {
        if (npcs.remove(key(name)) != null) setDirty();
    }
}
