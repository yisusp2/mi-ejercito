package com.miejercito.criatura.voragine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Un ejemplar: lo que perdura de el. Vive en los datos del mundo y no en los chunks, porque su cuerpo ocupa quince de ellos y los que
 * tiene debajo casi nunca estan cargados. La entidad solo existe mientras hay alguien cerca; este objeto, siempre.
 */
public final class Individual {
    final UUID id;
    final int rings;
    final Track track = new Track();
    final Motion motion = new Motion(this);
    Vec3 dir = new Vec3(0, 0, 1), home = Vec3.ZERO, goal = Vec3.ZERO;
    Mood mood = Mood.RESTING;
    float health = -1;
    /** Ticks que le quedan de este estado, de calma tras un encuentro y hasta dejarse ver. */
    int left = 1200, calm, show = 4000;
    /** Region del mundo de la que es dueno; 0 si lo ha invocado alguien. */
    long region;
    final RandomSource random = RandomSource.create();
    /** La entidad que lo representa ahora, si hay alguien para verla. */
    transient GranVoragine body;
    transient int alone;

    Individual(UUID id, int rings) {
        this.id = id;
        this.rings = rings;
    }

    static Individual fresh(RandomSource random) { return new Individual(Mth.createInsecureUUID(random), Mth.nextInt(random, Anatomy.FEWEST, Anatomy.MOST)); }

    /** Lo coloca entero bajo tierra, mirando hacia ahi. */
    void place(Vec3 head, double yaw) {
        dir = new Vec3(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw)));
        track.lay(head, dir, length() + 16);
        goal = head;
    }

    double length() { return Anatomy.body(rings); }

    Vec3 tip() { return track.point(track.head); }

    /** La cabeza avanza esa distancia hacia donde mira, y el cuerpo entero detras de ella. */
    void advance(double by) {
        if (by <= 0) return;
        track.push(tip().add(dir.scale(by)));
        track.trim(length() + 12);
    }

    /** Distancia en planta de un punto al cuerpo. */
    double near(double x, double z) {
        double best = 1e18;
        for (double b = -Anatomy.SKULL; b < length(); b += 12) {
            Vec3 p = track.point(track.head - b);
            best = Math.min(best, (p.x - x) * (p.x - x) + (p.z - z) * (p.z - z));
        }
        return Math.sqrt(best);
    }

    // ---------- Lejos de todos ----------

    /** Nadie lo ve: sigue su vida a grandes rasgos, sin mirar bloques. El camino es el mismo, asi que al volver a verlo esta donde toca. */
    void far(ServerLevel level, int ticks) {
        calm = Math.max(0, calm - ticks);
        show = Math.max(0, show - ticks);
        left -= ticks;
        if (mood != Mood.RESTING && mood != Mood.TRAVELLING && mood != Mood.EXPLORING) {
            mood = Mood.TRAVELLING;
            goal = Mind.range(level, this, 200);
            left = 2400;
        }
        if (mood == Mood.RESTING) {
            if (left <= 0) roam(level);
            return;
        }
        if (left <= 0 || tip().subtract(goal).horizontalDistance() < 40) {
            if (random.nextInt(3) == 0) {
                mood = Mood.RESTING;
                left = 2400 + random.nextInt(4800);
            } else roam(level);
            return;
        }
        for (int i = 0; i < ticks; i += 4) motion.blind(level, goal, Math.max(20, mood.cover), mood.pace, 4);
    }

    void roam(ServerLevel level) {
        mood = Mood.TRAVELLING;
        goal = Mind.range(level, this, 240 + random.nextInt(360));
        left = 2600;
    }

    // ---------- Disco ----------

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putInt("anillos", rings);
        t.put("camino", track.save());
        put(t, "rumbo", dir);
        put(t, "casa", home);
        put(t, "destino", goal);
        t.putString("estado", mood.name());
        t.putFloat("vida", health);
        t.putInt("queda", left);
        t.putInt("calma", calm);
        t.putInt("mostrarse", show);
        t.putLong("region", region);
        return t;
    }

    static Individual load(CompoundTag t) {
        Individual me = new Individual(t.getUUID("id"), Mth.clamp(t.getInt("anillos"), Anatomy.FEWEST, Anatomy.MOST));
        me.track.load(t.getCompound("camino"));
        me.dir = get(t, "rumbo");
        if (Math.abs(me.dir.lengthSqr() - 1) > 1e-6) me.dir = me.dir.normalize();
        me.home = get(t, "casa");
        me.goal = get(t, "destino");
        try {
            me.mood = Mood.valueOf(t.getString("estado"));
        } catch (IllegalArgumentException e) {
            me.mood = Mood.RESTING;
        }
        me.health = t.getFloat("vida");
        me.left = t.getInt("queda");
        me.calm = t.getInt("calma");
        me.show = t.getInt("mostrarse");
        me.region = t.getLong("region");
        return me;
    }

    private static void put(CompoundTag t, String name, Vec3 v) {
        t.putDouble(name + "X", v.x);
        t.putDouble(name + "Y", v.y);
        t.putDouble(name + "Z", v.z);
    }

    private static Vec3 get(CompoundTag t, String name) { return new Vec3(t.getDouble(name + "X"), t.getDouble(name + "Y"), t.getDouble(name + "Z")); }
}
