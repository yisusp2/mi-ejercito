package com.miejercito.reino;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.*;

/** Lo que pasa en el mundo y corre de boca en boca: bodas, nacimientos, muertes, guerras, hazanias... */
public class Chronicle extends SavedData {
    /**
     * @param kind clase de noticia, la misma que usan los textos (noticia.boda, noticia.guerra...)
     * @param a    de quien se habla y, si hace falta, b
     */
    public record News(int id, String kind, long day, @Nullable UUID realm, String a, boolean female, String b, @Nullable UUID first, @Nullable UUID second) {}

    private static final int KEPT = 160;
    private final LinkedHashMap<Integer, News> news = new LinkedHashMap<>();
    /** Jugadoras que han dicho que lo son: para hablarles bien. */
    private final Set<UUID> women = new HashSet<>();
    private int next = 1;

    public static Chronicle get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Chronicle::load, Chronicle::new, "miejercito_cronica");
    }

    /** Anota algo que acaba de pasar. Lo saben los protagonistas; el resto se ira enterando. */
    public News happened(Census census, String kind, long day, @Nullable UUID realm, String a, boolean female, String b, @Nullable UUID first, @Nullable UUID second) {
        News n = new News(next++, kind, day, realm, a, female, b, first, second);
        news.put(n.id, n);
        while (news.size() > KEPT) news.remove(news.keySet().iterator().next());
        for (UUID id : new UUID[] {first, second}) {
            Person p = census.find(id);
            if (p != null) p.mind.learn(n.id);
        }
        setDirty();
        return n;
    }

    public News between(Census census, String kind, long day, Person a, Person b) {
        return happened(census, kind, day, a.realm, a.fullName(), a.genome.female(), b.fullName(), a.id, b.id);
    }

    @Nullable
    public News find(int id) { return news.get(id); }

    public Collection<News> all() { return news.values(); }

    /** Algo reciente que el primero sabe y el segundo no. */
    @Nullable
    public News fresh(Person teller, @Nullable Person other, long today) {
        News best = null;
        for (News n : news.values()) {
            if (today - n.day > 12 || !teller.mind.knows(n.id) || other != null && (other.mind.knows(n.id) || other.id.equals(n.first) || other.id.equals(n.second))) continue;
            if (teller.id.equals(n.first) || teller.id.equals(n.second)) continue;
            best = n;
        }
        return best;
    }

    /** Lo que es de todo el reino acaba sabiendose solo. */
    public void spread(Census census, long today, Random random) {
        for (News n : news.values()) {
            boolean loud = Set.of("guerra", "paz", "alianza", "heredero", "hazania").contains(n.kind);
            if (today - n.day > 3) continue;
            for (Person p : census.all()) {
                if (p.alive && (n.realm == null || n.realm.equals(p.realm)) && random.nextInt(100) < (loud ? 45 : 8)) p.mind.learn(n.id);
            }
        }
        census.setDirty();
    }

    public boolean woman(UUID player) { return women.contains(player); }

    public void woman(UUID player, boolean yes) {
        if (yes ? women.add(player) : women.remove(player)) setDirty();
    }

    private static Chronicle load(CompoundTag tag) {
        Chronicle c = new Chronicle();
        c.next = Math.max(1, tag.getInt("Next"));
        for (var e : tag.getList("News", 10)) {
            CompoundTag t = (CompoundTag) e;
            News n = new News(t.getInt("Id"), t.getString("Kind"), t.getLong("Day"), t.hasUUID("Realm") ? t.getUUID("Realm") : null, t.getString("A"), t.getBoolean("F"),
                    t.getString("B"), t.hasUUID("First") ? t.getUUID("First") : null, t.hasUUID("Second") ? t.getUUID("Second") : null);
            c.news.put(n.id, n);
        }
        for (var e : tag.getList("Women", 11)) c.women.add(net.minecraft.nbt.NbtUtils.loadUUID(e));
        return c;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("Next", next);
        ListTag list = new ListTag();
        for (News n : news.values()) {
            CompoundTag t = new CompoundTag();
            t.putInt("Id", n.id);
            t.putString("Kind", n.kind);
            t.putLong("Day", n.day);
            if (n.realm != null) t.putUUID("Realm", n.realm);
            t.putString("A", n.a);
            t.putBoolean("F", n.female);
            t.putString("B", n.b);
            if (n.first != null) t.putUUID("First", n.first);
            if (n.second != null) t.putUUID("Second", n.second);
            list.add(t);
        }
        tag.put("News", list);
        ListTag w = new ListTag();
        women.forEach(id -> w.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
        tag.put("Women", w);
        return tag;
    }
}
