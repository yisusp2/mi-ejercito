package com.miejercito;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** Las relaciones de cada jugador con los reinos del mundo. */
public class Embassy extends SavedData {
    public enum Stance { PEACE, TRADE, ALLIANCE, WAR }

    public static final class Relation {
        int score;
        Stance stance = Stance.PEACE;
    }

    public static final class Envoy {
        long lastDay = -1;
        final Map<UUID, Relation> relations = new LinkedHashMap<>();

        Relation relation(UUID nation) { return relations.computeIfAbsent(nation, id -> new Relation()); }
    }

    private final Map<UUID, Envoy> envoys = new HashMap<>();

    static Embassy get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Embassy::load, Embassy::new, "miejercito_embajadas");
    }

    Envoy of(UUID player) {
        setDirty();
        return envoys.computeIfAbsent(player, id -> new Envoy());
    }

    /** Sin crear nada: paz si nunca se han tratado. */
    Stance stance(UUID player, UUID nation) {
        Envoy envoy = player == null ? null : envoys.get(player);
        Relation r = envoy == null || nation == null ? null : envoy.relations.get(nation);
        return r == null ? Stance.PEACE : r.stance;
    }

    private static Embassy load(CompoundTag tag) {
        Embassy data = new Embassy();
        for (String player : tag.getAllKeys()) {
            CompoundTag entry = tag.getCompound(player);
            Envoy envoy = new Envoy();
            envoy.lastDay = entry.getLong("LastDay");
            CompoundTag relations = entry.getCompound("Relations");
            for (String nation : relations.getAllKeys()) {
                Relation r = envoy.relation(UUID.fromString(nation));
                r.score = relations.getCompound(nation).getInt("Score");
                r.stance = Stance.valueOf(relations.getCompound(nation).getString("Stance"));
            }
            data.envoys.put(UUID.fromString(player), envoy);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        envoys.forEach((player, envoy) -> {
            CompoundTag relations = new CompoundTag();
            envoy.relations.forEach((nation, r) -> {
                CompoundTag entry = new CompoundTag();
                entry.putInt("Score", r.score);
                entry.putString("Stance", r.stance.name());
                relations.put(nation.toString(), entry);
            });
            CompoundTag entry = new CompoundTag();
            entry.putLong("LastDay", envoy.lastDay);
            entry.put("Relations", relations);
            tag.put(player.toString(), entry);
        });
        return tag;
    }
}
