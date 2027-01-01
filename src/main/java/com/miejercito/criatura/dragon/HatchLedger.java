package com.miejercito.criatura.dragon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Los huevos que ya se han abierto en este mundo. Uno repetido (por una copia o una recarga a destiempo) no da otra cria. */
final class HatchLedger extends SavedData {
    private final Set<UUID> hatched = new HashSet<>();

    static HatchLedger get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(HatchLedger::load, HatchLedger::new, "miejercito_huevos_sombrios");
    }

    private static HatchLedger load(CompoundTag tag) {
        HatchLedger l = new HatchLedger();
        for (Tag t : tag.getList("Hatched", Tag.TAG_INT_ARRAY)) l.hatched.add(NbtUtils.loadUUID(t));
        return l;
    }

    /** Apunta un nacimiento. Falso si ya constaba. */
    boolean claim(UUID egg) {
        if (!hatched.add(egg)) return false;
        setDirty();
        return true;
    }

    boolean has(UUID egg) { return hatched.contains(egg); }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (UUID id : hatched) list.add(NbtUtils.createUUID(id));
        tag.put("Hatched", list);
        return tag;
    }
}
