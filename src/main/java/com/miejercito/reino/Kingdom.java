package com.miejercito.reino;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Kingdom {
    public enum Good {
        FOOD("comida", 2), WOOD("madera", 1), STONE("piedra", 1), IRON("hierro", 5), WEAPONS("armas", 20);

        public final String label;
        public final int price;

        Good(String label, int price) {
            this.label = label;
            this.price = price;
        }
    }

    public enum Stance { PEACE, TRADE, ALLIANCE, WAR }

    public static class Relation {
        public int score;
        public Stance stance = Stance.PEACE;
    }

    public UUID id = UUID.randomUUID();
    public UUID monarch;
    public String name = "";
    public BlockPos capital = BlockPos.ZERO;
    public int treasury = 100;
    public int taxes = 10;
    public int happiness = 70;
    public long lastDay;
    public final Map<Good, Integer> stores = new EnumMap<>(Good.class);
    public final Relation[] relations = {new Relation(), new Relation(), new Relation()};

    /** Centro del pueblo que construyen los vecinos; null si no se ha activado. */
    @Nullable public BlockPos town;
    public int plot;
    public String project = "";
    public BlockPos projectPos = BlockPos.ZERO;
    public int projectStep;
    public final Map<String, Integer> built = new HashMap<>();
    public final List<BlockPos> houses = new ArrayList<>();

    public int stock(Good good) { return stores.getOrDefault(good, 0); }

    public void add(Good good, int amount) { stores.put(good, Math.max(0, stock(good) + amount)); }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putUUID("Monarch", monarch);
        tag.putString("Name", name);
        tag.putLong("Capital", capital.asLong());
        tag.putInt("Treasury", treasury);
        tag.putInt("Taxes", taxes);
        tag.putInt("Happiness", happiness);
        tag.putLong("LastDay", lastDay);
        stores.forEach((good, amount) -> tag.putInt("Good" + good.name(), amount));
        for (int i = 0; i < relations.length; i++) {
            tag.putInt("Score" + i, relations[i].score);
            tag.putString("Stance" + i, relations[i].stance.name());
        }
        if (town != null) tag.putLong("Town", town.asLong());
        tag.putInt("Plot", plot);
        tag.putString("Project", project);
        tag.putLong("ProjectPos", projectPos.asLong());
        tag.putInt("ProjectStep", projectStep);
        CompoundTag builtTag = new CompoundTag();
        built.forEach(builtTag::putInt);
        tag.put("Built", builtTag);
        tag.putLongArray("Houses", houses.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    public static Kingdom load(CompoundTag tag) {
        Kingdom k = new Kingdom();
        k.id = tag.getUUID("Id");
        k.monarch = tag.getUUID("Monarch");
        k.name = tag.getString("Name");
        k.capital = BlockPos.of(tag.getLong("Capital"));
        k.treasury = tag.getInt("Treasury");
        k.taxes = tag.getInt("Taxes");
        k.happiness = tag.getInt("Happiness");
        k.lastDay = tag.getLong("LastDay");
        for (Good good : Good.values()) k.stores.put(good, tag.getInt("Good" + good.name()));
        for (int i = 0; i < k.relations.length; i++) {
            k.relations[i].score = tag.getInt("Score" + i);
            k.relations[i].stance = Stance.valueOf(tag.getString("Stance" + i));
        }
        if (tag.contains("Town")) k.town = BlockPos.of(tag.getLong("Town"));
        k.plot = tag.getInt("Plot");
        k.project = tag.getString("Project");
        k.projectPos = BlockPos.of(tag.getLong("ProjectPos"));
        k.projectStep = tag.getInt("ProjectStep");
        CompoundTag builtTag = tag.getCompound("Built");
        for (String key : builtTag.getAllKeys()) k.built.put(key, builtTag.getInt(key));
        for (long pos : tag.getLongArray("Houses")) k.houses.add(BlockPos.of(pos));
        return k;
    }
}
