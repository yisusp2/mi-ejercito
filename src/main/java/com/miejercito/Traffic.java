package com.miejercito;

import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.via.*;
import com.miejercito.reino.Genome;
import com.miejercito.reino.Race;
import com.miejercito.reino.Stories;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Quien anda por los caminos. Cada viaje tiene de donde sale, adonde va y a que; avanza por su ruta real aunque nadie lo vea, y
 * solo toma cuerpo cuando pasa cerca de un jugador.
 */
final class Traffic {
    private Traffic() {}

    enum Motive {
        WORK("va a trabajar a %s"), TRADE("lleva %g para vender en %s"), BUY("va a comprar género a %s"), HAUL("transporta %g a %s"), FAMILY("va a visitar a su familia en %s"),
        PILGRIM("va en peregrinación a %s"), MILITARY("marcha de servicio a %s"), SUPPLY("lleva %g a la guarnición de %s"), MESSAGE("lleva un mensaje urgente a %s"), VISIT("va a conocer %s"),
        HOME("vuelve a su casa, en %s"), COURT("viaja por asuntos de la corte a %s"), PASSENGERS("lleva pasajeros a %s");

        final String text;

        Motive(String text) { this.text = text; }
    }

    enum Goods {
        FOOD("trigo y hortalizas", "hay_block"), FISH("pescado en salazón", "barrel[facing=up]"), WOOD("madera", "spruce_log[axis=z]"), ORE("mineral de hierro", "raw_iron_block"), COAL("carbón", "coal_block"),
        STONE("piedra labrada", "stone_bricks"), TOOLS("herramientas", "barrel[facing=up]"), CRAFT("artesanía y paños", "red_wool"), WOOL("lana y cueros", "white_wool"), ARMS("equipamiento militar", "barrel[facing=up]"), BOOKS("libros", "bookshelf");

        final String label, block;

        Goods(String label, String block) {
            this.label = label;
            this.block = block;
        }
    }

    /** Un trecho del viaje sin cambiar de medio. */
    record Stage(Link.Mode mode, Settlement from, Settlement to, List<Link> links) {}

    static List<Stage> stages(Settlement from, List<Link> legs) {
        List<Stage> out = new ArrayList<>();
        Settlement at = from;
        for (int i = 0; i < legs.size(); ) {
            Settlement start = at;
            List<Link> same = new ArrayList<>();
            Link.Mode mode = legs.get(i).mode;
            while (i < legs.size() && legs.get(i).mode == mode) {
                same.add(legs.get(i));
                at = legs.get(i++).other(at);
            }
            out.add(new Stage(mode, start, at, same));
        }
        return out;
    }

    static final class Trip {
        int id, race, style, seed, rank, stage, tries;
        Motive motive = Motive.VISIT;
        @Nullable Goods goods;
        String from = "", to = "";
        List<String> legs = new ArrayList<>();
        /** Lo avanzado en este trecho y cuando se pone en marcha. */
        double s;
        long rest;
        boolean back;

        // Lo que no se guarda
        @Nullable Settlement a, b;
        List<Stage> stages = List.of();
        @Nullable Path path;
        @Nullable CompletableFuture<Path> tracing;
        final List<VehicleEntity> cars = new ArrayList<>();
        final List<CitizenEntity> walkers = new ArrayList<>();
        Rig.Kind[] convoy = {};
        double length, pace;
        boolean foot, ambushed, failed;
        long looked;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("Id", id);
            t.putInt("Race", race);
            t.putInt("Style", style);
            t.putInt("Seed", seed);
            t.putInt("Rank", rank);
            t.putInt("Stage", stage);
            t.putString("Motive", motive.name());
            if (goods != null) t.putString("Goods", goods.name());
            t.putString("From", from);
            t.putString("To", to);
            ListTag all = new ListTag();
            for (String k : legs) all.add(StringTag.valueOf(k));
            t.put("Legs", all);
            t.putDouble("S", s);
            t.putLong("Rest", rest);
            t.putBoolean("Back", back);
            return t;
        }

        static Trip load(CompoundTag t) {
            Trip q = new Trip();
            q.id = t.getInt("Id");
            q.race = t.getInt("Race");
            q.style = t.getInt("Style");
            q.seed = t.getInt("Seed");
            q.rank = t.getInt("Rank");
            q.stage = t.getInt("Stage");
            q.motive = Motive.valueOf(t.getString("Motive"));
            if (t.contains("Goods")) q.goods = Goods.valueOf(t.getString("Goods"));
            q.from = t.getString("From");
            q.to = t.getString("To");
            for (Tag k : t.getList("Legs", Tag.TAG_STRING)) q.legs.add(k.getAsString());
            q.s = t.getDouble("S");
            q.rest = t.getLong("Rest");
            q.back = t.getBoolean("Back");
            return q;
        }

        boolean seen() { return !cars.isEmpty() || !walkers.isEmpty(); }

        Stage now() { return stages.get(stage); }

        String text() {
            String place = b == null ? "" : b.name;
            return motive.text.replace("%g", goods == null ? "mercancías" : goods.label).replace("%s", place);
        }
    }

    private static final Map<UUID, Long> NEXT = new HashMap<>();
    /** Contadores para las pruebas: viajes acabados, perdidos y vistos. */
    static int arrived, lost, shown;

    static void forget() {
        NEXT.clear();
        arrived = lost = shown = 0;
    }

    /** Viajes vivos alrededor de cada jugador, y cuantos pueden verse a la vez. */
    private static final int AROUND = 16, MOST = 7;

    static void tick(ServerLevel level, WorldAtlas atlas, Transit.Store st) {
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            if (NEXT.getOrDefault(player.getUUID(), 0L) > now) continue;
            NEXT.put(player.getUUID(), now + 60 + level.random.nextInt(60));
            if (near(st, player) < AROUND) depart(level, atlas, st, player);
        }
        for (Iterator<Trip> it = st.trips.iterator(); it.hasNext(); ) {
            Trip t = it.next();
            try {
                if (!step(level, atlas, st, t, now)) {
                    vanish(t);
                    it.remove();
                    st.setDirty();
                }
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("Viaje {} de {} a {} suspendido", t.id, t.from, t.to, e);
                vanish(t);
                it.remove();
            }
        }
        if (now % 200 == 3) st.setDirty();
    }

    private static int near(Transit.Store st, ServerPlayer player) {
        int n = 0;
        for (Trip t : st.trips) {
            if (t.a == null || t.b == null) n++;
            else if (Math.min(Math.hypot(t.a.x - player.getX(), t.a.z - player.getZ()), Math.hypot(t.b.x - player.getX(), t.b.z - player.getZ())) < 2600) n++;
        }
        return n;
    }

    // ---------- Un viaje nuevo ----------

    private static boolean city(Settlement s) { return s.extent >= 900; }

    private static Goods makes(Settlement s, Random r) {
        return switch (s.kind) {
            case MINING -> r.nextInt(3) == 0 ? Goods.COAL : Goods.ORE;
            case MOUNTAIN -> r.nextBoolean() ? Goods.STONE : Goods.COAL;
            case FISHING -> Goods.FISH;
            case FOREST -> Goods.WOOD;
            case RANCH -> Goods.WOOL;
            case INDUSTRIAL -> r.nextBoolean() ? Goods.TOOLS : Goods.ARMS;
            case UNIVERSITY -> Goods.BOOKS;
            case FARMING, TOWN, RIVER, BORDER -> Goods.FOOD;
            default -> r.nextInt(4) == 0 ? Goods.TOOLS : Goods.CRAFT;
        };
    }

    private static void depart(ServerLevel level, WorldAtlas atlas, Transit.Store st, ServerPlayer player) {
        int x = player.getBlockX(), z = player.getBlockZ();
        if (!atlas.atlas.ready(x, z)) return;
        boolean high = Realms.aloft(atlas, player.blockPosition());
        Continent here = high ? atlas.atlas.sky(x, z) : atlas.atlas.continentAt(x, z);
        if (here == null || !atlas.ways().open(here)) return;
        Random r = new Random(level.random.nextLong());
        List<Settlement> close = new ArrayList<>();
        for (Settlement s : here.settlements) if (s.parent < 0 && s.realm >= 0 && Math.hypot(s.x - x, s.z - z) < 2400) close.add(s);
        if (close.isEmpty()) return;
        // Las grandes y las mas cercanas mueven mas gente
        close.sort(Comparator.comparingDouble(s -> (Math.hypot(s.x - x, s.z - z) + 250) / Math.sqrt(s.extent)));
        Settlement a = close.get((int) (close.size() * Math.pow(r.nextDouble(), 2.2)));
        Trip t = plan(level, atlas, st, a, null, r);
        // Al llegar a una comarca ya hay gente a medio camino
        if (t != null && r.nextInt(3) != 0) t.s = t.length * r.nextDouble() * 0.9;
    }

    /** Decide quien sale de ahi, a que y por donde; null si no hay adonde ir. */
    @Nullable
    static Trip plan(ServerLevel level, WorldAtlas atlas, Transit.Store st, Settlement a, @Nullable Motive wanted, Random r) {
        Transit.Law law = new Transit.Law(level, atlas, null);
        Planner.Reach reach = Planner.explore(atlas.ways()::net, a, null, law, Planner.Wish.FAST);
        if (reach.places().size() < 2) return null;
        Trip t = new Trip();
        int race = Peoples.draw(a.percent, r.nextDouble());
        t.race = race;
        t.style = a.style;
        t.seed = r.nextInt(4096);
        // De 0, pobre, a 3, noble
        double w = a.wealth / 10.0 + r.nextDouble() * 0.9 - 0.45;
        t.rank = w < 0.28 ? 0 : w < 0.66 ? 1 : w < 0.9 ? 2 : 3;
        boolean war = law.strife(a) > 0;
        Motive m = wanted != null ? wanted : t.rank == 3 ? r.nextInt(3) == 0 ? Motive.VISIT : Motive.COURT : switch (r.nextInt(war ? 17 : 14)) {
            case 0, 1, 2 -> Motive.TRADE;
            case 3, 4 -> Motive.HAUL;
            case 5 -> Motive.BUY;
            case 6 -> Motive.FAMILY;
            case 7 -> Motive.WORK;
            case 8, 9 -> Motive.PASSENGERS;
            case 10 -> Motive.PILGRIM;
            case 11 -> Motive.MESSAGE;
            case 12 -> Motive.VISIT;
            case 14, 15 -> Motive.SUPPLY;
            default -> Motive.MILITARY;
        };
        t.motive = m;
        if (m == Motive.TRADE || m == Motive.HAUL) t.goods = makes(a, r);
        if (m == Motive.SUPPLY) t.goods = r.nextBoolean() ? Goods.ARMS : Goods.FOOD;
        String home = law.ruler(a);
        Settlement best = null;
        List<Link> legs = null;
        double top = 0;
        for (Settlement b : reach.places()) {
            if (b == a || b.parent >= 0) continue;
            List<Link> way = reach.way(b);
            if (way.isEmpty() || way.size() > 7) continue;
            double sec = 0;
            for (Link l : way) sec += Planner.seconds(l, law, Planner.Service.ECONOMY);
            double fit = switch (m) {
                case TRADE -> city(b) ? 4 : b.extent >= 420 ? 1 : 0.05;
                case HAUL -> city(b) || b.kind == Settlement.Kind.INDUSTRIAL || b.kind == Settlement.Kind.PORT ? 3 : 0.3;
                case BUY -> b.kind == Settlement.Kind.TRADE || b.kind == Settlement.Kind.PORT || city(b) ? 3 : 0.4;
                case WORK -> city(b) || b.kind == Settlement.Kind.MINING || b.kind == Settlement.Kind.INDUSTRIAL ? 2 : 0.5;
                case FAMILY -> 1;
                case PILGRIM -> b.kind == Settlement.Kind.RELIGIOUS ? 12 : b.sky ? 3 : city(b) ? 0.6 : 0.02;
                case MILITARY, SUPPLY -> (b.kind == Settlement.Kind.MILITARY || b.kind == Settlement.Kind.BORDER || b.walled ? 3 : 0.3) * (law.ruler(b).equals(home) ? 1 : 0);
                case COURT -> b.kind.ordinal() <= Settlement.Kind.DUCAL.ordinal() || b.sky ? 5 : 0.1;
                case PASSENGERS, VISIT -> b.extent / 900.0 + 0.1;
                case MESSAGE -> city(b) ? 2 : 0.6;
                case HOME -> 1;
            };
            fit *= r.nextDouble() * 900 / (sec + 120);
            if (fit > top) {
                top = fit;
                best = b;
                legs = way;
            }
        }
        if (best == null) return null;
        return enroll(atlas, st, t, a, best, legs, law, level.getGameTime());
    }

    static Trip enroll(WorldAtlas atlas, Transit.Store st, Trip t, Settlement a, Settlement b, List<Link> legs, Transit.Law law, long now) {
        t.id = st.next++;
        t.a = a;
        t.b = b;
        t.from = Ways.key(a, atlas);
        t.to = Ways.key(b, atlas);
        for (Link l : legs) t.legs.add(l.key);
        t.stages = stages(a, legs);
        t.rest = now;
        begin(t, law);
        st.trips.add(t);
        st.setDirty();
        return t;
    }

    /** Con que se hace este trecho, segun quien es, a que va y de donde. */
    private static void begin(Trip t, Transit.Law law) {
        Random r = new Random(t.seed * 31L + t.stage);
        Stage g = t.now();
        t.length = g.links.stream().mapToDouble(law::length).sum();
        t.path = null;
        t.tracing = null;
        t.foot = false;
        t.ambushed = false;
        boolean load = t.goods != null, war = t.motive == Motive.MILITARY || t.motive == Motive.SUPPLY;
        t.convoy = switch (g.mode) {
            case ROAD -> {
                if (t.motive == Motive.MILITARY) yield new Rig.Kind[] {Rig.Kind.TROOP};
                if (t.motive == Motive.SUPPLY) yield new Rig.Kind[] {Rig.Kind.RIDER, Rig.Kind.WAR, Rig.Kind.WAR};
                if (t.motive == Motive.MESSAGE) yield new Rig.Kind[] {Rig.Kind.RIDER};
                if (t.motive == Motive.PASSENGERS) yield new Rig.Kind[] {Rig.Kind.COACH};
                if (load) {
                    Rig.Kind one = t.goods == Goods.ORE || t.goods == Goods.COAL || t.goods == Goods.STONE ? Rig.Kind.ORE : t.motive == Motive.TRADE ? Rig.Kind.WAGON : Rig.Kind.CART;
                    Rig.Kind[] all = new Rig.Kind[t.rank == 0 ? 1 : 1 + r.nextInt(3)];
                    Arrays.fill(all, one);
                    yield all;
                }
                if (t.rank == 3) yield new Rig.Kind[] {Rig.Kind.RIDER, Rig.Kind.ROYAL, Rig.Kind.TROOP};
                if (t.rank == 2) yield new Rig.Kind[] {Rig.Kind.CARRIAGE};
                if (t.rank == 0 && r.nextInt(3) != 0 && t.length < 3200) {
                    t.foot = true;
                    yield new Rig.Kind[0];
                }
                yield new Rig.Kind[] {t.rank == 0 ? Rig.Kind.CART : r.nextInt(4) == 0 ? Rig.Kind.RIDER : Rig.Kind.COACH};
            }
            case SEA -> new Rig.Kind[] {war ? Rig.Kind.WARSHIP : t.goods == Goods.FISH ? Rig.Kind.SMACK : load ? Rig.Kind.SHIP : t.rank >= 2 ? Rig.Kind.YACHT : Rig.Kind.FERRY};
            case SKY -> new Rig.Kind[] {t.rank >= 2 && !load || t.motive == Motive.MESSAGE ? Rig.Kind.SKIFF : Rig.Kind.AIRSHIP};
        };
        double haste = t.foot ? 0.42 : 9;
        for (Rig.Kind k : t.convoy) haste = Math.min(haste, k.haste);
        double sec = 0;
        for (Link l : g.links) sec += law.length(l) / Planner.pace(l, law.wear(l));
        t.pace = t.length / Math.max(1, sec) * haste;
        // Se sale ya por delante de la parada, que es de quien espera
        t.s = Math.max(t.s, margin(g.mode) + gap(t) * Math.max(0, t.convoy.length - 1));
    }

    private static double margin(Link.Mode m) { return m == Link.Mode.ROAD ? 9 : 22; }

    private static double gap(Trip t) { return 10.5; }

    private static boolean resolve(WorldAtlas atlas, Transit.Store st, Trip t, Transit.Law law) {
        Ways ways = atlas.ways();
        // Los continentes de los que habla el viaje, sin esperar por ellos
        boolean all = ways.open(t.from.substring(0, t.from.indexOf('/'))) & ways.open(t.to.substring(0, t.to.indexOf('/')));
        if (!all) return false;
        t.a = ways.place(t.from);
        t.b = ways.place(t.to);
        List<Link> legs = new ArrayList<>();
        for (String k : t.legs) {
            Link l = ways.find(k);
            if (l == null) {
                t.a = t.b = null;
                return false;
            }
            legs.add(l);
        }
        if (t.a == null || t.b == null || legs.isEmpty()) return false;
        t.stages = stages(t.a, legs);
        if (t.stage >= t.stages.size()) t.stage = t.stages.size() - 1;
        begin(t, law);
        return true;
    }

    // ---------- En marcha ----------

    /** Avanza medio segundo. Falso cuando el viaje ha terminado, bien o mal. */
    private static boolean step(ServerLevel level, WorldAtlas atlas, Transit.Store st, Trip t, long now) {
        if (t.a == null) {
            if ((now + t.id) % 100 != 3) return t.tries < 60;
            t.tries++;
            return resolve(atlas, st, t, new Transit.Law(level, atlas, null)) || t.tries < 60;
        }
        if (t.failed) return false;
        if (now < t.rest) return true;
        Stage g = t.now();
        if (t.seen()) {
            if (!follow(level, atlas, st, t, now)) return false;
        } else t.s += t.pace / 2;
        double end = (t.path == null ? t.length : t.path.length()) - margin(g.mode);
        if (t.s >= end) return arrive(level, atlas, st, t, now);
        if (!t.seen() && (now + t.id * 10L) % 20 == 3) show(level, atlas, st, t, now);
        return true;
    }

    private static boolean arrive(ServerLevel level, WorldAtlas atlas, Transit.Store st, Trip t, long now) {
        vanish(t);
        Transit.Law law = new Transit.Law(level, atlas, null);
        Stage g = t.now();
        double risk = g.links.stream().mapToDouble(law::risk).max().orElse(0);
        // Los caminos peligrosos se cobran lo suyo
        if (level.random.nextDouble() < risk * risk * 0.16) {
            lost++;
            if (t.goods != null) Transit.prosper(st, atlas, t.b, -0.03);
            return false;
        }
        t.s = 0;
        if (t.stage + 1 < t.stages.size()) {
            t.stage++;
            begin(t, law);
            t.rest = now + 1200;
            st.setDirty();
            // Si entretanto se ha cerrado el paso, se busca otro desde donde esta
            for (Link l : t.now().links) if (law.closed(l) != null) return reroute(atlas, st, t, law);
            return true;
        }
        arrived++;
        if (t.goods != null) {
            Transit.prosper(st, atlas, t.a, 0.025);
            Transit.prosper(st, atlas, t.b, t.motive == Motive.SUPPLY ? 0.01 : 0.035);
        } else if (t.motive != Motive.MILITARY && t.motive != Motive.MESSAGE) Transit.prosper(st, atlas, t.b, 0.008);
        if (t.back) return false;
        // Hecho lo que iba a hacer, se vuelve a casa
        Planner.Reach reach = Planner.explore(atlas.ways()::net, t.b, t.a, law, Planner.Wish.FAST);
        List<Link> legs = reach.way(t.a);
        if (legs == null || legs.isEmpty() || level.random.nextInt(4) == 0) return false;
        Settlement home = t.a;
        t.a = t.b;
        t.b = home;
        t.from = Ways.key(t.a, atlas);
        t.to = Ways.key(t.b, atlas);
        t.back = true;
        t.motive = t.motive == Motive.PASSENGERS || t.motive == Motive.MILITARY ? t.motive : Motive.HOME;
        t.goods = null;
        t.legs.clear();
        for (Link l : legs) t.legs.add(l.key);
        t.stages = stages(t.a, legs);
        t.stage = 0;
        begin(t, law);
        t.rest = now + 1600 + level.random.nextInt(2400);
        st.setDirty();
        return true;
    }

    private static boolean reroute(WorldAtlas atlas, Transit.Store st, Trip t, Transit.Law law) {
        Settlement here = t.now().from;
        List<Link> legs = here == t.b ? null : Planner.explore(atlas.ways()::net, here, t.b, law, Planner.Wish.FAST).way(t.b);
        if (legs == null || legs.isEmpty()) return false;
        t.a = here;
        t.from = Ways.key(here, atlas);
        t.legs.clear();
        for (Link l : legs) t.legs.add(l.key);
        t.stages = stages(here, legs);
        t.stage = 0;
        t.s = 0;
        begin(t, law);
        return true;
    }

    static void vanish(Trip t) {
        for (VehicleEntity v : t.cars) if (!v.isRemoved()) v.retire();
        for (CitizenEntity c : t.walkers) if (!c.isRemoved()) c.discard();
        t.cars.clear();
        t.walkers.clear();
    }

    // ---------- Tomar cuerpo ----------

    private static final double CLOSE = 54, FAR = 118, GONE = 140;

    private static void show(ServerLevel level, WorldAtlas atlas, Transit.Store st, Trip t, long now) {
        Stage g = t.now();
        boolean around = false;
        for (ServerPlayer p : level.players()) {
            // A ojo, para no trazar lo que nadie va a ver
            double f = Math.min(1, t.s / Math.max(1, t.length)), x = g.from.x + (g.to.x - g.from.x) * f, z = g.from.z + (g.to.z - g.from.z) * f;
            around |= Math.hypot(x - p.getX(), z - p.getZ()) < 380 + t.length * 0.14;
        }
        if (!around) return;
        if (t.path == null) {
            if (t.tracing == null) t.tracing = atlas.ways().trace(g.from, g.links);
            if (!t.tracing.isDone()) return;
            t.path = t.tracing.join();
            if (t.path == null) {
                // No hay por donde pasar de verdad: se queda en casa
                t.failed = true;
                return;
            }
            t.s *= t.path.length() / Math.max(1, t.length);
            t.length = t.path.length();
        }
        double[] at = t.path.at(t.s);
        double near = 1e9;
        ServerPlayer who = null;
        for (ServerPlayer p : level.players()) {
            double d = Math.hypot(at[0] - p.getX(), at[2] - p.getZ()) + Math.max(0, Math.abs(at[1] - p.getY()) - 60);
            if (d < near) {
                near = d;
                who = p;
            }
        }
        // Ni de la nada delante de las narices, ni donde no hay quien lo vea
        if (who == null || near > FAR || near < CLOSE && t.s > margin(g.mode) + 30 || t.length - t.s < 24) return;
        int seen = 0;
        for (Trip o : st.trips) if (o.seen() && o.cars.size() + o.walkers.size() > 0) {
            Vec3 p = o.cars.isEmpty() ? o.walkers.get(0).position() : o.cars.get(0).position();
            if (p.distanceTo(who.position()) < 200) seen += Math.max(1, o.cars.size());
        }
        if (seen + Math.max(1, t.convoy.length) > MOST || !level.isPositionEntityTicking(BlockPos.containing(at[0], at[1], at[2]))) return;
        embody(level, atlas, t, now);
    }

    static void embody(ServerLevel level, WorldAtlas atlas, Trip t, long now) {
        Stage g = t.now();
        Random r = new Random(t.seed * 7919L);
        shown++;
        if (t.foot) {
            int n = t.motive == Motive.PILGRIM ? 3 : 1 + r.nextInt(2);
            for (int i = 0; i < n; i++) {
                double[] p = t.path.at(Math.max(1, t.s - i * 1.6));
                CitizenEntity c = someone(level, t.id, t.race, CitizenEntity.Job.NONE, "", r);
                if (c == null) continue;
                c.moveTo(p[0] + i % 2, p[1] + 0.1, p[2], t.path.yaw(t.s, 2), 0);
                c.ahead = new Vec3(p[0], p[1], p[2]);
                level.addFreshEntity(c);
                t.walkers.add(c);
            }
            return;
        }
        for (int i = 0; i < t.convoy.length; i++) {
            VehicleEntity v = MiEjercito.VEHICLE.get().create(level);
            if (v == null) continue;
            Rig.Kind k = t.convoy[i];
            v.build(k, t.race, t.style, t.seed + i, t.goods == null ? "" : t.goods.block);
            v.trip = t.id;
            v.claimed = now;
            v.drive(t.path, Math.max(1, t.s - i * gap(t)), t.path.length() - margin(g.mode) + 1, t.pace / 20, g.mode == Link.Mode.ROAD ? Transit.lane(atlas, g.links.get(0)) : g.mode == Link.Mode.SEA ? 9 : 8);
            level.addFreshEntity(v);
            boolean arms = k == Rig.Kind.TROOP || k == Rig.Kind.WAR || k == Rig.Kind.WARSHIP || k == Rig.Kind.RIDER && t.motive != Motive.MESSAGE && t.convoy.length > 1;
            int crew = switch (k) {
                case COACH -> 2 + r.nextInt(3);
                case FERRY, AIRSHIP, WARSHIP -> 3 + r.nextInt(3);
                case CARRIAGE, YACHT, SHIP -> 3;
                case TROOP, ROYAL -> 3;
                case CART, WAGON, ORE, WAR, SMACK, SKIFF -> 1 + r.nextInt(2);
                case RIDER -> 1;
            };
            seat(level, v, g.from, crew, arms ? null : Transit.trade(g.mode), k == Rig.Kind.ROYAL ? "noble" : "", r);
            t.cars.add(v);
        }
    }

    /** Sube gente a un vehiculo: el primero conduce. "job" nulo es gente de armas. */
    static void seat(ServerLevel level, VehicleEntity v, Settlement from, int crew, @Nullable CitizenEntity.Job job, String class_, Random r) {
        for (int i = 0; i < Math.min(crew, v.rig().seats.size()); i++) {
            int race = Peoples.draw(from.percent, r.nextDouble());
            CitizenEntity c = someone(level, v.trip == 0 ? -1 : v.trip, race, job != null && i == 0 ? job : CitizenEntity.Job.NONE, i > 0 && class_.equals("noble") ? "noble" : "", r);
            if (c == null) return;
            if (job == null) {
                c.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                c.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                c.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
                c.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            }
            c.setNoAi(true);
            c.moveTo(v.getX(), v.getY() + 1, v.getZ(), v.getYRot(), 0);
            level.addFreshEntity(c);
            c.startRiding(v, true);
        }
    }

    @Nullable
    private static CitizenEntity someone(ServerLevel level, int trip, int race, CitizenEntity.Job job, String rank, Random r) {
        CitizenEntity c = MiEjercito.CITIZEN.get().create(level);
        if (c == null) return null;
        Race q = Race.values()[race];
        boolean female = r.nextBoolean();
        Genome g = Genome.random(r).withSex(female).withRace(q);
        String name = Stories.firstName(q, female, Map.of(), r) + " " + Stories.surname(q, Map.of(), r);
        c.travel(trip, g, name, rank.equals("noble") ? female ? "Condesa" : "Conde" : "", job);
        for (EquipmentSlot s : EquipmentSlot.values()) c.setDropChance(s, 0);
        return c;
    }

    /** Lo que se ve va por su cuenta: aqui solo se le sigue la pista. Falso si se ha perdido. */
    private static boolean follow(ServerLevel level, WorldAtlas atlas, Transit.Store st, Trip t, long now) {
        if (!t.walkers.isEmpty()) {
            t.walkers.removeIf(c -> !c.isAlive());
            if (t.walkers.isEmpty()) {
                lost++;
                return false;
            }
            CitizenEntity first = t.walkers.get(0);
            double before = t.s;
            t.s = Math.max(t.s, t.path.project(first.getX(), first.getZ(), t.s, 9));
            // Quien se atasca se adelanta un paso cuando nadie lo mira de cerca
            if (t.s - before < 0.15) t.looked++;
            else t.looked = 0;
            if (t.looked > 50) {
                t.looked = 0;
                if (level.getNearestPlayer(first, 24) == null) {
                    t.s += 6;
                    double[] p = t.path.at(t.s);
                    first.moveTo(p[0], p[1] + 0.2, p[2]);
                }
            }
            double lane = Transit.lane(atlas, t.now().links.get(0)), yaw = Math.toRadians(t.path.yaw(t.s, 2));
            for (int i = 0; i < t.walkers.size(); i++) {
                double[] p = t.path.at(t.s + 7 - i * 1.7);
                t.walkers.get(i).ahead = new Vec3(p[0] - Math.cos(yaw) * (lane + i % 2), p[1], p[2] - Math.sin(yaw) * (lane + i % 2));
            }
            if (level.getNearestPlayer(first, GONE) == null || !level.isPositionEntityTicking(first.blockPosition())) vanish(t);
            return true;
        }
        t.cars.removeIf(v -> v.isRemoved() || v.getPassengers().isEmpty());
        if (t.cars.isEmpty()) {
            lost++;
            if (t.goods != null) Transit.prosper(st, atlas, t.b, -0.03);
            return false;
        }
        VehicleEntity first = t.cars.get(0);
        for (VehicleEntity v : t.cars) v.claimed = now;
        t.s = first.along;
        ServerPlayer near = (ServerPlayer) level.getNearestPlayer(first.getX(), first.getY(), first.getZ(), 240, false);
        if (near == null || Math.hypot(near.getX() - first.getX(), near.getZ() - first.getZ()) > GONE || !level.isPositionEntityTicking(first.blockPosition())) {
            vanish(t);
            return true;
        }
        if (t.now().mode == Link.Mode.ROAD && now % 20 == 3) return encounters(level, atlas, t, first, near);
        return true;
    }

    /** Asaltos a las caravanas en tierra peligrosa, y patrullas que salen al paso de lo que se encuentran. */
    private static boolean encounters(ServerLevel level, WorldAtlas atlas, Trip t, VehicleEntity first, ServerPlayer near) {
        if (t.motive == Motive.MILITARY) {
            List<Mob> foes = level.getEntitiesOfClass(Mob.class, first.getBoundingBox().inflate(16, 6, 16), m -> m instanceof Enemy && m.isAlive() && (m.getY() > atlas.geography.column(m.getBlockX(), m.getBlockZ()).ground() - 3));
            if (foes.isEmpty()) return true;
            Transit.Law law = new Transit.Law(level, atlas, null);
            Fronts.defend(level, atlas, law.ruler(t.now().from), first.blockPosition(), foes.get(0));
            vanish(t);
            return false;
        }
        if (t.ambushed || t.goods == null && t.rank < 2 || first.left() < 80) return true;
        int x = first.getBlockX(), z = first.getBlockZ();
        Atlas.Place at = atlas.atlas.at(x, z);
        int danger = Realms.danger(atlas, Realms.politics(level.getServer()), at, null, x, z);
        // Una sola vez por viaje se tira el dado, ya en tierra de nadie
        t.ambushed = true;
        if (danger < 5 || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL || level.random.nextInt(24) >= danger) return true;
        ambush(level, t, first, near);
        return true;
    }

    static void ambush(ServerLevel level, Trip t, VehicleEntity first, ServerPlayer near) {
        double[] p = t.path.at(first.along + 34);
        for (int i = 0; i < 3; i++) {
            Pillager m = EntityType.PILLAGER.create(level);
            if (m == null) return;
            int px = (int) p[0] + (i - 1) * 3, pz = (int) p[2] + i * 2 - 2;
            m.moveTo(px + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz), pz + 0.5, 0, 0);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), net.minecraft.world.entity.MobSpawnType.EVENT, null, null);
            level.addFreshEntity(m);
            if (first.getFirstPassenger() instanceof CitizenEntity c) m.setTarget(c);
        }
        near.displayClientMessage(Component.literal("¡Bandidos! Van a asaltar una caravana").withStyle(net.minecraft.ChatFormatting.RED), true);
    }

    /** A quien va de viaje se le pregunta adonde. */
    static void talk(ServerPlayer player, CitizenEntity who) {
        if (who.getVehicle() instanceof VehicleEntity v && (v.trip == 0 || v.ticket != null)) {
            Voyages.touch(player, v);
            return;
        }
        for (Trip t : Transit.store(player.server).trips) {
            if (t.id != who.trip() || t.b == null) continue;
            double left = (t.path == null ? t.length : t.path.length()) - t.s;
            String text = who.getVehicle() != null && who.getJob().carries() || t.convoy.length > 1 ? "Este convoy " + t.text() : "Esta persona " + t.text();
            who.announce(switch (t.motive) {
                case MILITARY, SUPPLY -> "¡Paso libre! Servicio del reino, camino de " + t.b.name + ".";
                case HOME -> "De vuelta a casa, a " + t.b.name + ".";
                case PILGRIM -> "Peregrinamos a " + t.b.name + ".";
                default -> "Vengo de " + t.a.name + " y voy a " + t.b.name + ".";
            });
            player.sendSystemMessage(Component.literal(who.getName().getString() + ": ").withStyle(net.minecraft.ChatFormatting.GOLD).append(Component.literal(text + ". Viene de " + t.a.name + (t.now().to == t.b ? "" : "; antes pasa por " + t.now().to.name)
                    + ". Le quedan " + (int) left + " bloques, unos " + Voyages.time(left / Math.max(0.5, t.pace)) + ".").withStyle(net.minecraft.ChatFormatting.WHITE)));
            return;
        }
    }
}
