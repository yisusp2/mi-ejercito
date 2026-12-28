package com.miejercito.reino;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;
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
    /** Cofres y barriles donde los vecinos guardan las mercancias. */
    public final Set<BlockPos> storage = new LinkedHashSet<>();
    /** Relaciones con los reinos del mundo. */
    public final Map<UUID, Relation> relations = new HashMap<>();

    public Relation relation(UUID nation) { return relations.computeIfAbsent(nation, id -> new Relation()); }

    /** Centro del pueblo que construyen los vecinos; null si no se ha activado. */
    @Nullable public BlockPos town;
    public int plot;
    /** Si los constructores deciden solos que levantar. */
    public boolean auto;
    public net.minecraft.world.level.block.Rotation projectRotation = net.minecraft.world.level.block.Rotation.NONE;
    public final List<Site> queue = new ArrayList<>();
    /** Materiales que faltan para la siguiente obra (no se guarda). */
    public int lackWood, lackStone;
    public long warnedAt = -100000L;
    public final List<Site> sites = new ArrayList<>();
    public String project = "";
    public BlockPos projectPos = BlockPos.ZERO;
    public int projectStep;
    public final Map<String, Integer> built = new HashMap<>();
    public final List<BlockPos> houses = new ArrayList<>();

    /** Un edificio encargado o terminado. */
    public record Site(String type, BlockPos pos, int rotation) {}

    private static ListTag saveSites(List<Site> list) {
        ListTag tags = new ListTag();
        for (Site site : list) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Type", site.type());
            entry.putLong("Pos", site.pos().asLong());
            entry.putInt("Rot", site.rotation());
            tags.add(entry);
        }
        return tags;
    }

    private static void loadSites(ListTag tags, List<Site> list) {
        for (int i = 0; i < tags.size(); i++) {
            CompoundTag entry = tags.getCompound(i);
            list.add(new Site(entry.getString("Type"), BlockPos.of(entry.getLong("Pos")), entry.getInt("Rot")));
        }
    }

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
        tag.putLongArray("Storage", storage.stream().mapToLong(BlockPos::asLong).toArray());
        CompoundTag diplomacy = new CompoundTag();
        relations.forEach((nation, relation) -> {
            CompoundTag entry = new CompoundTag();
            entry.putInt("Score", relation.score);
            entry.putString("Stance", relation.stance.name());
            diplomacy.put(nation.toString(), entry);
        });
        tag.put("Diplomacy", diplomacy);
        if (town != null) tag.putLong("Town", town.asLong());
        tag.putInt("Plot", plot);
        tag.putBoolean("Auto", auto);
        tag.putInt("ProjectRot", projectRotation.ordinal());
        tag.put("Queue", saveSites(queue));
        tag.put("Sites", saveSites(sites));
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
        for (long pos : tag.getLongArray("Storage")) k.storage.add(BlockPos.of(pos));
        CompoundTag diplomacy = tag.getCompound("Diplomacy");
        for (String key : diplomacy.getAllKeys()) {
            Relation relation = k.relation(UUID.fromString(key));
            relation.score = diplomacy.getCompound(key).getInt("Score");
            relation.stance = Stance.valueOf(diplomacy.getCompound(key).getString("Stance"));
        }
        if (tag.contains("Town")) k.town = BlockPos.of(tag.getLong("Town"));
        k.plot = tag.getInt("Plot");
        k.project = tag.getString("Project");
        k.projectPos = BlockPos.of(tag.getLong("ProjectPos"));
        k.projectStep = tag.getInt("ProjectStep");
        CompoundTag builtTag = tag.getCompound("Built");
        for (String key : builtTag.getAllKeys()) k.built.put(key, builtTag.getInt(key));
        for (long pos : tag.getLongArray("Houses")) k.houses.add(BlockPos.of(pos));
        // Partidas de la version anterior: seguian construyendo solas
        k.auto = tag.contains("Auto") ? tag.getBoolean("Auto") : k.town != null;
        if (tag.contains("ProjectRot")) {
            k.projectRotation = net.minecraft.world.level.block.Rotation.values()[tag.getInt("ProjectRot")];
        } else {
            // Los planos han cambiado: se abandona la obra a medias
            k.project = "";
        }
        loadSites(tag.getList("Queue", 10), k.queue);
        loadSites(tag.getList("Sites", 10), k.sites);
        return k;
    }
}
