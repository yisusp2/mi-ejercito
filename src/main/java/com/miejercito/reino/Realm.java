package com.miejercito.reino;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.*;

/** Reinos fundados por los jugadores (uno por jugador). */
public class Realm extends SavedData {
    private final Map<UUID, Kingdom> byMonarch = new LinkedHashMap<>();

    public static Realm get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Realm::load, Realm::new, "miejercito_reinos");
    }

    private static Realm load(CompoundTag tag) {
        Realm realm = new Realm();
        ListTag list = tag.getList("Kingdoms", 10);
        for (int i = 0; i < list.size(); i++) {
            Kingdom k = Kingdom.load(list.getCompound(i));
            realm.byMonarch.put(k.monarch, k);
        }
        return realm;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        byMonarch.values().forEach(k -> list.add(k.save()));
        tag.put("Kingdoms", list);
        return tag;
    }

    @Nullable
    public Kingdom of(@Nullable UUID monarch) { return monarch == null ? null : byMonarch.get(monarch); }

    @Nullable
    public Kingdom byId(@Nullable UUID id) {
        return byMonarch.values().stream().filter(k -> k.id.equals(id)).findFirst().orElse(null);
    }

    public Collection<Kingdom> all() { return byMonarch.values(); }

    public void add(Kingdom kingdom) {
        byMonarch.put(kingdom.monarch, kingdom);
        setDirty();
    }
}
