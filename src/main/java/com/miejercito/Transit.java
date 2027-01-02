package com.miejercito;

import com.miejercito.mundo.RoadPlan;
import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.via.*;
import com.miejercito.reino.Census;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.*;

/**
 * El transporte en la partida: lo gastada que esta cada via, lo que prospera cada poblacion con el comercio, quien va de viaje
 * y los billetes de los jugadores. Las rutas salen de {@link Ways}; quien manda en cada sitio, de {@link Politics}.
 */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Transit {
    private Transit() {}

    static final class Store extends SavedData {
        /** Cuanto se aparta cada via de como nacio, y hasta que dia estan cortadas las que lo estan. */
        final Map<String, Double> wear = new HashMap<>();
        final Map<String, Long> cut = new HashMap<>();
        /** De -1 (aislada) a 1 (en auge). */
        final Map<String, Double> trade = new HashMap<>();
        final List<Traffic.Trip> trips = new ArrayList<>();
        final Map<UUID, Voyages.Ticket> tickets = new HashMap<>();
        /** Lo que se debe a quien no estaba para cobrarlo. */
        final Map<UUID, Integer> debts = new HashMap<>();
        final Map<String, Long> agents = new HashMap<>();
        long day = -1;
        int next = 1;

        @Override
        public CompoundTag save(CompoundTag tag) {
            CompoundTag w = new CompoundTag(), c = new CompoundTag(), t = new CompoundTag(), a = new CompoundTag(), d = new CompoundTag(), k = new CompoundTag();
            wear.forEach(w::putDouble);
            cut.forEach(c::putLong);
            trade.forEach(t::putDouble);
            agents.forEach(a::putLong);
            debts.forEach((id, n) -> d.putInt(id.toString(), n));
            tickets.forEach((id, q) -> k.put(id.toString(), q.save()));
            ListTag all = new ListTag();
            for (Traffic.Trip q : trips) all.add(q.save());
            tag.put("Wear", w);
            tag.put("Cut", c);
            tag.put("Trade", t);
            tag.put("Agents", a);
            tag.put("Debts", d);
            tag.put("Tickets", k);
            tag.put("Trips", all);
            tag.putLong("Day", day);
            tag.putInt("Next", next);
            return tag;
        }

        static Store load(CompoundTag tag) {
            Store s = new Store();
            CompoundTag w = tag.getCompound("Wear"), c = tag.getCompound("Cut"), t = tag.getCompound("Trade"), a = tag.getCompound("Agents"), d = tag.getCompound("Debts"), k = tag.getCompound("Tickets");
            for (String q : w.getAllKeys()) s.wear.put(q, w.getDouble(q));
            for (String q : c.getAllKeys()) s.cut.put(q, c.getLong(q));
            for (String q : t.getAllKeys()) s.trade.put(q, t.getDouble(q));
            for (String q : a.getAllKeys()) s.agents.put(q, a.getLong(q));
            for (String q : d.getAllKeys()) s.debts.put(UUID.fromString(q), d.getInt(q));
            for (String q : k.getAllKeys()) s.tickets.put(UUID.fromString(q), Voyages.Ticket.load(k.getCompound(q)));
            for (Tag q : tag.getList("Trips", Tag.TAG_COMPOUND)) s.trips.add(Traffic.Trip.load((CompoundTag) q));
            s.day = tag.getLong("Day");
            s.next = Math.max(1, tag.getInt("Next"));
            return s;
        }
    }

    private static volatile Store store;

    static Store store(MinecraftServer server) {
        Store s = store;
        if (s == null) store = s = server.overworld().getDataStorage().computeIfAbsent(Store::load, Store::new, "miejercito_transporte");
        return s;
    }

    static void forget() {
        store = null;
        PARKED.clear();
        Traffic.forget();
        Voyages.forget();
    }

    @SubscribeEvent
    public static void onStop(net.minecraftforge.event.server.ServerStoppedEvent event) { forget(); }

    // ---------- Las reglas de hoy ----------

    /** Lo que vale cada tramo ahora mismo, para todos o para un jugador concreto. */
    static final class Law implements Planner.Rules {
        final WorldAtlas atlas;
        final Politics p;
        final Store store;
        @Nullable final ServerPlayer player;
        /** Tramos que al trazarlos han resultado no servir. */
        final Set<Link> useless = new HashSet<>();
        private final Map<Settlement, String> rulers = new IdentityHashMap<>();
        private final Map<Settlement, Integer> strife = new IdentityHashMap<>();
        private final Map<String, Boolean> foes = new HashMap<>();

        Law(ServerLevel level, WorldAtlas atlas, @Nullable ServerPlayer player) {
            this.atlas = atlas;
            this.player = player;
            p = Realms.politics(level.getServer());
            store = store(level.getServer());
        }

        /** Quien manda hoy en una poblacion: el ocupante, si lo hay. */
        String ruler(Settlement s) {
            return rulers.computeIfAbsent(s, k -> {
                Continent c = atlas.continent(s);
                String o = p.occupier(c, s.domain);
                return o != null ? o : p.owner(c, s.domain);
            });
        }

        int strife(Settlement s) {
            return strife.computeIfAbsent(s, k -> {
                Continent c = atlas.continent(s);
                return p.active.contains(Politics.tag(c)) ? p.strife(c, s.domain) : 0;
            });
        }

        private boolean foe(String realm) {
            return player != null && foes.computeIfAbsent(realm, k -> Embassy.get(player.server).stance(player.getUUID(), atlas.atlas.realm(realm).uuid()) == Embassy.Stance.WAR);
        }

        @Override
        public double length(Link l) { return atlas.ways().length(l); }

        @Override
        public double risk(Link l) {
            double r = l.mode == Link.Mode.SKY ? 0.05 : (atlas.ways().danger(l) - 2.5) / 7;
            int s = Math.max(strife(l.a), strife(l.b));
            r += s == 3 ? 0.35 : s == 2 ? 0.12 : 0;
            if (l.mode == Link.Mode.ROAD) r -= switch (l.grade) {
                case IMPERIAL -> 0.14;
                case MAIN -> 0.08;
                case SECONDARY -> 0;
                case RURAL -> -0.06;
            };
            if (l.military) r -= 0.05;
            return Math.max(0, Math.min(1, r));
        }

        @Override
        public double wear(Link l) { return Transit.wear(store, atlas, l); }

        @Override
        public int toll(Link l) {
            String a = ruler(l.a), b = ruler(l.b);
            if (a.equals(b)) return 0;
            Politics.State s = p.state(a, b);
            return s == Politics.State.ALLIANCE || s == Politics.State.VASSALAGE ? 0 : s.friendly() ? 1 : 2;
        }

        @Override
        public String closed(Link l) {
            if (useless.contains(l)) return "no hay paso practicable entre " + l.a.name + " y " + l.b.name;
            Long until = store.cut.get(l.key);
            if (until != null && until >= store.day) return name(l) + " está cortada";
            if (atlas.ways().drawn(l) && atlas.ways().course(l).isEmpty()) return "no hay paso practicable entre " + l.a.name + " y " + l.b.name;
            String a = ruler(l.a), b = ruler(l.b);
            if (!a.equals(b) && p.atWar(a, b)) return "frontera cerrada: " + p.name(a) + " y " + p.name(b) + " están en guerra";
            if (strife(l.a) == 3 && strife(l.b) == 3) return name(l) + " atraviesa el frente";
            if (foe(a)) return p.name(a) + " está en guerra contigo";
            if (foe(b)) return p.name(b) + " está en guerra contigo";
            return null;
        }
    }

    static String name(Link l) { return l.name.isEmpty() ? "La ruta de " + l.a.name + " a " + l.b.name : l.name; }

    static double wear(Store st, WorldAtlas atlas, Link l) {
        return Math.max(0.02, Math.min(1, Ways.born(atlas.continent(l.a), l) + st.wear.getOrDefault(l.key, 0.0)));
    }

    // ---------- Comercio ----------

    static double trade(MinecraftServer server, WorldAtlas atlas, Settlement s) { return store(server).trade.getOrDefault(Ways.key(s, atlas), 0.0); }

    static void prosper(Store st, WorldAtlas atlas, Settlement s, double much) {
        st.trade.merge(Ways.key(s, atlas), much, (a, b) -> Math.max(-1, Math.min(1, a + b)));
        st.setDirty();
    }

    static String describe(double trade) {
        return trade > 0.5 ? "en auge" : trade > 0.15 ? "animado" : trade > -0.15 ? "normal" : trade > -0.5 ? "flojo" : "paralizado";
    }

    // ---------- El paso del tiempo ----------

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        long now = level.getGameTime();
        if (now % 10 != 3) return;
        WorldAtlas atlas = WorldAtlas.of(level);
        if (atlas == null) return;
        Store st = store(level.getServer());
        long today = Census.today(level.getServer());
        if (st.day < 0) st.day = today;
        while (st.day < today) {
            st.day++;
            newDay(level, atlas, st);
            // Tras una ausencia larga no hace falta contar dia a dia
            if (today - st.day > 20) st.day = today - 20;
        }
        Traffic.tick(level, atlas, st);
        Voyages.tick(level, atlas, st);
        if (now % 20 == 3) {
            stations(level, atlas, st);
            if (atlas.ways().woven) for (ServerPlayer player : level.players()) upkeep(level, atlas, st, player);
        }
    }

    /** Un dia de uso, guerra y arreglos en todas las vias conocidas. */
    static void newDay(ServerLevel level, WorldAtlas atlas, Store st) {
        Politics p = Realms.politics(level.getServer());
        Ways ways = atlas.ways();
        st.cut.values().removeIf(until -> until < st.day);
        st.trade.replaceAll((k, v) -> v * 0.93);
        st.trade.values().removeIf(v -> Math.abs(v) < 0.005);
        Law law = new Law(level, atlas, null);
        for (String tag : p.active) {
            if (tag.charAt(0) != 't' || !ways.open(tag)) continue;
            Continent c = p.continent(tag);
            Web web = ways.web(c);
            Random random = new Random(tag.hashCode() * 31L + st.day);
            for (Link l : web.links) {
                int s = Math.max(law.strife(l.a), law.strife(l.b));
                double d = st.wear.getOrDefault(l.key, 0.0), rich = (atlas.atlas.realm(law.ruler(l.a)).wealth + atlas.atlas.realm(law.ruler(l.b)).wealth) / 20.0;
                if (s == 3) {
                    d += 0.035 + random.nextDouble() * 0.03;
                    // En el frente se vuelan puentes y se cortan caminos; los estrategicos, los primeros
                    if (random.nextDouble() < (l.military ? 0.14 : 0.06)) st.cut.put(l.key, st.day + 1 + random.nextInt(2));
                } else {
                    if (s == 2) d += 0.008;
                    // Lo que pasa gasta y lo que se gana con el comercio repara, antes en lo importante
                    double care = (0.03 + 0.10 * rich) * (l.grade == Grade.IMPERIAL ? 1.5 : l.grade == Grade.MAIN ? 1.2 : l.grade == Grade.SECONDARY ? 0.9 : 0.6);
                    double goal = -0.06 * (st.trade.getOrDefault(Ways.key(l.a, atlas), 0.0) + st.trade.getOrDefault(Ways.key(l.b, atlas), 0.0));
                    d += (goal - d) * care + (random.nextDouble() - 0.5) * 0.006;
                }
                d = Math.max(-0.5, Math.min(0.9, d));
                if (Math.abs(d) < 0.004) st.wear.remove(l.key);
                else st.wear.put(l.key, d);
            }
            // Quien se queda sin salida lo nota, y quien comercia crece
            Map<String, double[]> sum = new HashMap<>();
            for (Settlement q : c.settlements) {
                if (q.parent >= 0 || q.realm < 0) continue;
                List<Link> mine = web.of(q);
                long shut = mine.stream().filter(l -> law.closed(l) != null || law.wear(l) > 0.85).count();
                if (!mine.isEmpty() && shut == mine.size()) prosper(st, atlas, q, -0.15);
                else if (shut * 2 > mine.size()) prosper(st, atlas, q, -0.05);
                double[] n = sum.computeIfAbsent(law.ruler(q), k -> new double[2]);
                n[0] += st.trade.getOrDefault(Ways.key(q, atlas), 0.0);
                n[1]++;
            }
            sum.forEach((realm, n) -> p.growth.merge(realm, Math.max(-0.004, Math.min(0.004, n[0] / n[1] * 0.02)), Double::sum));
        }
        st.setDirty();
        Realms.changed();
    }

    // ---------- El firme ----------

    private static final Set<String> WORN = new HashSet<>();

    /** Cambia poco a poco los adoquines de las carreteras que se han gastado o arreglado, sin tocar nada que no sea de la carretera. */
    private static void upkeep(ServerLevel level, WorldAtlas atlas, Store st, ServerPlayer player) {
        for (int n = 0; n < 6; n++) {
            int x = player.getBlockX() + level.random.nextInt(97) - 48, z = player.getBlockZ() + level.random.nextInt(97) - 48;
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
            Link l = atlas.ways().under(x + 0.5, z + 0.5);
            if (l != null && Math.abs(st.wear.getOrDefault(l.key, 0.0)) > 0.05) pave(level, atlas, st, l, x, z);
        }
    }

    /** Deja un bloque de la calzada como le toca hoy. Devuelve si lo ha cambiado. */
    static boolean pave(ServerLevel level, WorldAtlas atlas, Store st, Link l, int x, int z) {
        Roads.Road road = atlas.ways().road(l);
        if (road == null || !road.near(atlas.context(), x, z, l.grade.half)) return false;
        boolean edge = !road.near(atlas.context(), x, z, l.grade.half - 0.9);
        RoadPlan.Look look = atlas.ways().looks(road).get(Math.hypot(x - l.a.x, z - l.a.z) < Math.hypot(x - l.b.x, z - l.b.z) ? 0 : 1);
        String now = RoadPlan.paving(new RoadPlan.Look(look.grade(), look.palette(), wear(st, atlas, l)), x, z, edge);
        if (now == null) return false;
        BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        BlockState old = level.getBlockState(at), want = CityPiece.state(now);
        if (old == want || want.isAir()) return false;
        boolean ours = false;
        for (int k = 0; k <= 10 && !ours; k++) {
            String s = RoadPlan.paving(new RoadPlan.Look(look.grade(), look.palette(), k / 10.0), x, z, edge);
            ours = s != null && CityPiece.state(s) == old;
        }
        return ours && level.setBlock(at, want, 2);
    }

    // ---------- Estaciones ----------

    private static final Map<String, VehicleEntity> PARKED = new HashMap<>();

    static String slot(WorldAtlas atlas, Ways.Stop s) { return Ways.key(s.town(), atlas) + s.mode(); }

    static Rig.Kind common(Link.Mode mode) {
        return switch (mode) {
            case ROAD -> Rig.Kind.COACH;
            case SEA -> Rig.Kind.FERRY;
            case SKY -> Rig.Kind.AIRSHIP;
        };
    }

    static CitizenEntity.Job trade(Link.Mode mode) {
        return switch (mode) {
            case ROAD -> CitizenEntity.Job.COACHMAN;
            case SEA -> CitizenEntity.Job.CAPTAIN;
            case SKY -> CitizenEntity.Job.PILOT;
        };
    }

    /** Las paradas a menos de esa distancia, de las que ya se saben. */
    static List<Ways.Stop> near(WorldAtlas atlas, double x, double y, double z, double reach) {
        List<Ways.Stop> out = new ArrayList<>();
        List<Settlement> all = new ArrayList<>(atlas.atlas.near((int) x, (int) z, 150));
        Continent sky = y > 250 ? atlas.atlas.sky((int) x, (int) z) : null;
        if (sky != null) for (Settlement s : sky.settlements) if (Math.hypot(s.x - x, s.z - z) < 700) all.add(s);
        for (Settlement s : all) {
            if (s.parent >= 0 || s.realm < 0) continue;
            for (Link.Mode m : Link.Mode.values()) {
                Ways.Stop q = atlas.ways().known(s, m);
                if (q != null && Math.hypot(q.x() - x, q.z() - z) < reach && Math.abs(q.y() - y) < 60) out.add(q);
            }
        }
        return out;
    }

    /** En las estaciones con alguien cerca hay un vehiculo esperando y quien venda los billetes. */
    private static void stations(ServerLevel level, WorldAtlas atlas, Store st) {
        for (Iterator<VehicleEntity> it = PARKED.values().iterator(); it.hasNext(); ) {
            VehicleEntity v = it.next();
            if (v.isRemoved() || v.path != null) it.remove();
            else if (level.getNearestPlayer(v, 120) == null) {
                v.retire();
                it.remove();
            } else v.claimed = level.getGameTime();
        }
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() && player.tickCount < 40) continue;
            for (Ways.Stop s : near(atlas, player.getX(), player.getY(), player.getZ(), 88)) {
                BlockPos at = BlockPos.containing(s.x(), s.y(), s.z()), wait = new BlockPos(s.waitX(), s.waitY(), s.waitZ());
                if (!level.isPositionEntityTicking(at) || !level.isPositionEntityTicking(wait)) continue;
                staff(level, atlas, st, s, wait);
                park(level, atlas, s);
            }
        }
    }

    private static void staff(ServerLevel level, WorldAtlas atlas, Store st, Ways.Stop s, BlockPos wait) {
        String slot = slot(atlas, s);
        CitizenEntity.Job job = trade(s.mode());
        long now = level.getGameTime();
        if (now - st.agents.getOrDefault(slot, -100000L) < 24000) return;
        // El que nacio con la estacion vale; si falta, llega otro al dia siguiente
        if (level.getEntitiesOfClass(CitizenEntity.class, new AABB(wait).inflate(26, 12, 26), c -> c.getJob() == job && c.trip() == 0).isEmpty()) {
            BlockPos at = wait;
            for (int k = 0; k < 4 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); k++) at = at.above();
            Population.spawn(level, at, "work:" + job.name(), atlas.origin(s.town()));
        }
        st.agents.put(slot, now);
        st.setDirty();
    }

    @Nullable
    static VehicleEntity park(ServerLevel level, WorldAtlas atlas, Ways.Stop s) {
        String slot = slot(atlas, s);
        VehicleEntity v = PARKED.get(slot);
        if (v != null && !v.isRemoved() && v.path == null) return v;
        if (!level.getEntitiesOfClass(VehicleEntity.class, new AABB(BlockPos.containing(s.x(), s.y(), s.z())).inflate(s.mode() == Link.Mode.ROAD ? 6 : 12)).isEmpty()) return null;
        v = place(level, atlas, s, common(s.mode()));
        if (v != null) PARKED.put(slot, v);
        return v;
    }

    /** Pone un vehiculo con su conductor en la estacion, orientado como la via. */
    @Nullable
    static VehicleEntity place(ServerLevel level, WorldAtlas atlas, Ways.Stop s, Rig.Kind kind) {
        VehicleEntity v = MiEjercito.VEHICLE.get().create(level);
        if (v == null) return null;
        Settlement t = s.town();
        int seed = Math.floorMod(t.index * 131 + s.mode().ordinal(), 4096);
        v.build(kind, t.people(), t.style, seed, "");
        double x = s.x(), y = s.y(), z = s.z();
        float yaw = 0;
        if (s.road() != null) {
            com.miejercito.mundo.RoadPlan.Node[] r = atlas.ways().road(s.road()).route(atlas.context());
            int i = Math.max(1, Math.min(r.length - 2, s.index()));
            // Mirando hacia fuera de la poblacion, arrimado a su derecha
            boolean out = Math.hypot(r[i + 1].x() - t.x, r[i + 1].z() - t.z) > Math.hypot(r[i - 1].x() - t.x, r[i - 1].z() - t.z);
            double dx = (r[i + 1].x() - r[i - 1].x()) * (out ? 1 : -1), dz = (r[i + 1].z() - r[i - 1].z()) * (out ? 1 : -1), n = Math.hypot(dx, dz);
            yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            double lane = lane(atlas, s.road());
            x += 0.5 - dz / n * lane;
            z += 0.5 + dx / n * lane;
        } else if (s.mode() == Link.Mode.SEA) yaw = switch (s.index()) {
            case 2 -> -90;
            case -2 -> 90;
            case 1 -> 0;
            default -> 180;
        };
        v.park(x, s.mode() == Link.Mode.SEA ? y - 0.12 : y, z, yaw);
        v.claimed = level.getGameTime();
        if (!level.addFreshEntity(v)) return null;
        Traffic.seat(level, v, t, 1, trade(s.mode()), "", new Random(seed));
        return v;
    }

    /** Lo que se aparta un vehiculo del centro: lo que da el ancho de la via. */
    static double lane(WorldAtlas atlas, @Nullable Link l) { return l == null ? 0 : atlas.ways().woven ? Math.min(1.9, l.grade.half * 0.44) : 1.1; }

    static void claim(WorldAtlas atlas, Ways.Stop s) { PARKED.remove(slot(atlas, s)); }

    /** Deja sitio a quien llega. */
    static void clear(WorldAtlas atlas, Ways.Stop s) {
        VehicleEntity v = PARKED.remove(slot(atlas, s));
        if (v != null && !v.isRemoved() && v.path == null) v.retire();
    }

    /** El que acaba de llegar se queda esperando viajeros. */
    static void settle(WorldAtlas atlas, Ways.Stop s, VehicleEntity v, long now) {
        v.ticket = null;
        v.path = null;
        v.pace = 0;
        v.held = false;
        v.claimed = now;
        if (v.kind() == common(s.mode()) && !PARKED.containsKey(slot(atlas, s))) PARKED.put(slot(atlas, s), v);
    }

    // ---------- Para la ficha del lugar ----------

    static void zone(ServerLevel level, WorldAtlas atlas, @Nullable Settlement town, int x, int z, List<String> out, StringBuilder key) {
        Store st = store(level.getServer());
        Link l = atlas.ways().under(x + 0.5, z + 0.5);
        if (l != null) {
            int state = Ways.state(wear(st, atlas, l));
            Law law = new Law(level, atlas, null);
            String shut = law.closed(l);
            out.add("Vía");
            out.add(l.name + " (" + l.grade.label.toLowerCase() + (l.trade ? ", comercial" : "") + (l.military ? ", militar" : "") + "), de " + l.a.name + " a " + l.b.name);
            out.add("Estado de la vía");
            out.add(Ways.STATES[state] + (shut == null ? "" : ", cerrada: " + shut));
            key.append('v').append(l.key).append(state).append(shut != null);
        }
        if (town != null && town.realm >= 0 && town.parent < 0) {
            String how = describe(st.trade.getOrDefault(Ways.key(town, atlas), 0.0));
            out.add("Comercio");
            out.add(how);
            key.append(how);
        }
    }
}
