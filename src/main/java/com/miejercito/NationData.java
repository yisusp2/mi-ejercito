package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.*;

/** Los reinos del mundo que ya se han descubierto. */
public class NationData extends SavedData {
    public static final class City {
        String name = "", lordName = "";
        BlockPos center = BlockPos.ZERO;
        int size;
        @Nullable UUID lord;
    }

    public static final class Nation {
        UUID id;
        String name = "", house = "", rulerName = "";
        /** -1 si es un reino mixto. */
        int race = -1;
        @Nullable BlockPos capital;
        @Nullable UUID king, queen, ruler;
        final List<UUID> heirs = new ArrayList<>();
        final Map<Long, City> cities = new LinkedHashMap<>();
    }

    private final Map<UUID, Nation> nations = new LinkedHashMap<>();

    static NationData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(NationData::load, NationData::new, "miejercito_naciones");
    }

    /** En el orden en que se descubrieron. */
    List<Nation> list() { return new ArrayList<>(nations.values()); }

    @Nullable
    Nation byId(@Nullable UUID id) { return id == null ? null : nations.get(id); }

    Nation discover(CompoundTag info) {
        setDirty();
        return nations.computeIfAbsent(info.getUUID("Nation"), id -> {
            Nation nation = new Nation();
            nation.id = id;
            nation.name = info.getString("NationName");
            nation.house = info.getString("House");
            nation.race = info.getInt("Race");
            return nation;
        });
    }

    /** El reino que gobierna esa persona, como rey o reina. */
    @Nullable
    Nation ruledBy(UUID person) {
        return nations.values().stream()
                .filter(n -> person.equals(n.ruler) || person.equals(n.queen) || person.equals(n.king))
                .findFirst().orElse(null);
    }

    /** El reino de la ciudad en la que esa persona es cacique. */
    @Nullable
    Nation lordedBy(UUID person) {
        return nations.values().stream()
                .filter(n -> n.cities.values().stream().anyMatch(c -> person.equals(c.lord)))
                .findFirst().orElse(null);
    }

    private static NationData load(CompoundTag tag) {
        NationData data = new NationData();
        for (Tag entry : tag.getList("Nations", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) entry;
            Nation n = new Nation();
            n.id = t.getUUID("Id");
            n.name = t.getString("Name");
            n.house = t.getString("House");
            n.rulerName = t.getString("RulerName");
            n.race = t.getInt("Race");
            if (t.contains("Capital")) n.capital = BlockPos.of(t.getLong("Capital"));
            if (t.hasUUID("King")) n.king = t.getUUID("King");
            if (t.hasUUID("Queen")) n.queen = t.getUUID("Queen");
            if (t.hasUUID("Ruler")) n.ruler = t.getUUID("Ruler");
            for (Tag heir : t.getList("Heirs", Tag.TAG_INT_ARRAY)) n.heirs.add(NbtUtils.loadUUID(heir));
            for (Tag other : t.getList("Cities", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) other;
                City city = new City();
                city.name = c.getString("Name");
                city.lordName = c.getString("LordName");
                city.center = BlockPos.of(c.getLong("Center"));
                city.size = c.getInt("Size");
                if (c.hasUUID("Lord")) city.lord = c.getUUID("Lord");
                n.cities.put(city.center.asLong(), city);
            }
            data.nations.put(n.id, n);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Nation n : nations.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", n.id);
            t.putString("Name", n.name);
            t.putString("House", n.house);
            t.putString("RulerName", n.rulerName);
            t.putInt("Race", n.race);
            if (n.capital != null) t.putLong("Capital", n.capital.asLong());
            if (n.king != null) t.putUUID("King", n.king);
            if (n.queen != null) t.putUUID("Queen", n.queen);
            if (n.ruler != null) t.putUUID("Ruler", n.ruler);
            ListTag heirs = new ListTag();
            n.heirs.forEach(id -> heirs.add(NbtUtils.createUUID(id)));
            t.put("Heirs", heirs);
            ListTag cities = new ListTag();
            for (City city : n.cities.values()) {
                CompoundTag c = new CompoundTag();
                c.putString("Name", city.name);
                c.putString("LordName", city.lordName);
                c.putLong("Center", city.center.asLong());
                c.putInt("Size", city.size);
                if (city.lord != null) c.putUUID("Lord", city.lord);
                cities.add(c);
            }
            t.put("Cities", cities);
            list.add(t);
        }
        tag.put("Nations", list);
        return tag;
    }
}
