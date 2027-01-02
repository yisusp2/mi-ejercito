package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.RoadPlan;
import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.via.*;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.*;

/** Comprobaciones del transporte dentro del juego. Solo las lanza la prueba del repositorio. */
public final class TransitTest {
    private TransitTest() {}

    private static final Logger LOG = LogUtils.getLogger();

    static void check(boolean ok, String what, Object... with) { LOG.info("TRANSPORTE " + (ok ? "bien " : "FALLO ") + what, with); }

    public static Ways.Stop stop;
    public static String goal = "";
    private static int before, charged;
    private static double at;

    public static void report(ServerLevel level) {
        WorldAtlas atlas = WorldAtlas.of(level);
        Continent c = atlas.atlas.continentAt(0, 0);
        long t = System.nanoTime();
        Web web = atlas.ways().web(c);
        int[] n = new int[4];
        for (Link l : web.links) n[l.grade.ordinal()]++;
        LOG.info("TRANSPORTE red de {}: {} tramos {} en {} ms, tejida {}", c.name, web.links.size(), Arrays.toString(n), (System.nanoTime() - t) / 1000000, atlas.ways().woven);
        Realms.politics(level.getServer()).activate(c);
        atlas.ways().fleet(c);
    }

    private static List<Wayside.Post> inns(WorldAtlas atlas, Link l, String use) { return atlas.ways().furniture(l).posts().stream().filter(p -> p.house().spec() != null && p.house().spec().use().equals(use)).toList(); }

    public static Link road;

    /** Una gran ruta con venta: donde mirar y hacia donde. */
    @Nullable
    public static double[] inn(ServerLevel level) {
        WorldAtlas atlas = WorldAtlas.of(level);
        for (Link l : atlas.ways().web(atlas.atlas.continentAt(0, 0)).links) {
            if (l.grade != Grade.IMPERIAL || atlas.ways().course(l).isEmpty()) continue;
            List<Wayside.Post> all = inns(atlas, l, "posada");
            if (all.isEmpty()) continue;
            road = l;
            Wayside.Post p = all.get(0);
            Map<String, Integer> kinds = new TreeMap<>();
            for (Wayside.Post q : atlas.ways().furniture(l).posts()) kinds.merge(q.house().spec() == null ? q.house().lot().type() : q.house().spec().use(), 1, Integer::sum);
            LOG.info("TRANSPORTE {} de {} a {}: {} bloques, desgaste {}, a los lados {}, puertas {}", l.name, l.a.name, l.b.name, (int) atlas.ways().length(l), Ways.born(atlas.continent(l.a), l), kinds, atlas.ways().furniture(l).arches().size());
            List<double[]> way = atlas.ways().course(l);
            int i = 0;
            for (int k = 0; k < way.size(); k++) if (Math.hypot(way.get(k)[0] - p.roadX(), way.get(k)[2] - p.roadZ()) < Math.hypot(way.get(i)[0] - p.roadX(), way.get(i)[2] - p.roadZ())) i = k;
            double[] a = way.get(Math.max(0, i - 8)), b = way.get(Math.min(way.size() - 1, i + 3));
            return new double[] {a[0], a[1] + 9, a[2], b[0], b[1], b[2], p.house().lot().x(), p.house().lot().z()};
        }
        check(false, "no hay ninguna gran ruta con venta");
        return null;
    }

    /** Gasta a la fuerza un trecho de carretera y cuenta los adoquines que cambian. */
    public static void wear(ServerLevel level, double x, double z) {
        WorldAtlas atlas = WorldAtlas.of(level);
        Transit.Store st = Transit.store(level.getServer());
        st.wear.put(road.key, 0.6);
        int n = 0, all = 0;
        for (int i = -40; i <= 40; i++) for (int j = -40; j <= 40; j++) {
            if (!atlas.ways().road(road).near(atlas.context(), x + i, z + j, road.grade.half)) continue;
            all++;
            if (Transit.pave(level, atlas, st, road, (int) x + i, (int) z + j)) n++;
        }
        check(n > all / 20, "el firme se gasta: cambian {} de {} bloques, estado {}", n, all, Ways.STATES[Ways.state(Transit.wear(st, atlas, road))]);
        st.wear.remove(road.key);
    }

    /** La estacion de ese medio mas cercana al centro que tenga adonde ir de un tiron, y el destino mas proximo. */
    @Nullable
    public static BlockPos station(ServerLevel level, int mode, double x, double z) {
        WorldAtlas atlas = WorldAtlas.of(level);
        Link.Mode m = Link.Mode.values()[mode];
        Transit.Law law = new Transit.Law(level, atlas, null);
        stop = null;
        List<Settlement> all = new ArrayList<>(atlas.atlas.continentAt(0, 0).settlements);
        all.removeIf(s -> s.parent >= 0 || s.realm < 0 || m == Link.Mode.SKY && s.gate == null);
        all.sort(Comparator.comparingDouble(s -> Math.hypot(s.x - x, s.z - z)));
        for (Settlement s : all) {
            List<Link> links = atlas.ways().links(s).stream().filter(l -> l.mode == m && law.closed(l) == null && l.guess < 2600 && (m != Link.Mode.SKY || l.other(s).sky)).sorted(Comparator.comparingDouble(l -> l.guess)).toList();
            if (links.isEmpty()) continue;
            Ways.Stop q = atlas.ways().stop(s, m);
            if (q == null || atlas.ways().path(s, links.subList(0, 1)) == null) continue;
            stop = q;
            goal = links.get(0).other(s).name;
            LOG.info("TRANSPORTE {} en {} ({},{},{}), hacia {} a {} bloques", m.label, s.name, q.waitX(), q.waitY(), q.waitZ(), goal, (int) atlas.ways().length(links.get(0)));
            return new BlockPos(q.waitX(), q.waitY(), q.waitZ());
        }
        check(false, "no hay estacion de {}; flota explorada {}", m, atlas.ways().surveyed(atlas.atlas.continentAt(0, 0)));
        return null;
    }

    private static int emeralds(ServerPlayer p) { return p.getInventory().countItem(Items.EMERALD); }

    /** El jugador, a pie y con ese dinero, delante de la estacion. */
    public static void stand(ServerLevel level, ServerPlayer player, int money) {
        player.setGameMode(GameType.SURVIVAL);
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 999999, 4, false, false));
        player.getInventory().clearContent();
        for (int left = money; left > 0; left -= 64) player.getInventory().add(new ItemStack(Items.EMERALD, Math.min(64, left)));
        player.teleportTo(level, stop.waitX() + 0.5, stop.waitY(), stop.waitZ() + 0.5, 0, 0);
        before = emeralds(player);
    }

    public static void staffed(ServerLevel level) {
        long agents = level.getEntitiesOfClass(CitizenEntity.class, new net.minecraft.world.phys.AABB(new BlockPos(stop.waitX(), stop.waitY(), stop.waitZ())).inflate(30), c -> c.getJob() == Transit.trade(stop.mode()) && c.trip() == 0).size();
        VehicleEntity v = level.getEntitiesOfClass(VehicleEntity.class, new net.minecraft.world.phys.AABB(BlockPos.containing(stop.x(), stop.y(), stop.z())).inflate(20)).stream().findFirst().orElse(null);
        check(agents > 0 && v != null && !v.getPassengers().isEmpty(), "estacion atendida: {} encargados, vehiculo {} con {} a bordo", agents, v == null ? "ninguno" : v.kind().label, v == null ? 0 : v.getPassengers().size());
    }

    public static void offer(ServerLevel level, ServerPlayer player) { Voyages.offer(player, WorldAtlas.of(level), stop); }

    /** Sin dinero no hay viaje, y un presupuesto caducado no se puede reutilizar. */
    public static void poor(ServerLevel level, ServerPlayer player, int quote) {
        boolean sold = Voyages.buy(player, quote);
        check(!sold && !Transit.store(player.server).tickets.containsKey(player.getUUID()), "sin dinero no se viaja");
    }

    /** Paga dos veces seguidas el mismo presupuesto: solo puede cobrarse una. */
    public static void buy(ServerLevel level, ServerPlayer player, int quote, int total) {
        before = emeralds(player);
        boolean one = Voyages.buy(player, quote), two = Voyages.buy(player, quote);
        charged = before - emeralds(player);
        check(one && !two && charged == total && total > 0, "cobro unico: costaba {} y se han pagado {}", total, charged);
        Voyages.Ticket t = Transit.store(player.server).tickets.get(player.getUUID());
        check(t != null && t.car != null, "vehiculo listo: {}", t == null || t.car == null ? "no" : t.car.kind().label);
        if (t != null && t.car != null) Voyages.touch(player, t.car);
        check(player.getVehicle() instanceof VehicleEntity, "el jugador sube");
    }

    private static Voyages.Ticket ticket(ServerPlayer p) { return Transit.store(p.server).tickets.get(p.getUUID()); }

    public static void progress(ServerPlayer player, boolean moving) {
        Voyages.Ticket t = ticket(player);
        if (t == null || t.car == null || t.car.path == null) {
            check(false, "el viaje no avanza: {}", t == null ? "sin billete" : t.car == null ? "sin vehiculo" : "sin arrancar");
            return;
        }
        double[] p = t.car.path.at(t.car.along);
        double off = Math.hypot(p[0] - player.getX(), p[2] - player.getZ());
        check(!moving || t.car.along > at + 8 && off < 16 && player.getVehicle() == t.car, "va por {} de {} bloques (antes {}), a {} del eje, velocidad {}, muros {}", (int) t.car.along, (int) t.car.path.length(), (int) at, String.format("%.1f", off), String.format("%.2f", t.car.pace), VehicleEntity.walls);
        at = t.car.along;
    }

    /** Guarda y vuelve a leer todo, y deja al jugador como si acabara de entrar en la partida. */
    public static void reload(ServerLevel level, ServerPlayer player) {
        Transit.Store st = Transit.store(level.getServer());
        CompoundTag saved = st.save(new CompoundTag());
        Transit.Store again = Transit.Store.load(saved);
        check(again.save(new CompoundTag()).equals(saved) && again.tickets.size() == st.tickets.size() && again.trips.size() == st.trips.size(), "se guarda entero: {} billetes, {} viajes", again.tickets.size(), again.trips.size());
        Voyages.Ticket t = ticket(player);
        if (t == null) return;
        at = t.s = t.car.along;
        t.car.retire();
        st.tickets.put(player.getUUID(), again.tickets.get(player.getUUID()));
        ticket(player).s = at;
    }

    /** Salta hasta poco antes de llegar. */
    public static void skip(ServerPlayer player, double left) {
        Voyages.Ticket t = ticket(player);
        if (t == null || t.car == null || t.car.path == null) return;
        t.car.along = Math.max(t.car.along, t.car.path.length() - left);
        at = t.car.along;
    }

    public static void arrived(ServerPlayer player) {
        WorldAtlas atlas = WorldAtlas.of(player.serverLevel());
        Settlement to = null;
        for (Link l : atlas.ways().links(stop.town())) if (l.mode == stop.mode() && l.other(stop.town()).name.equals(goal)) to = l.other(stop.town());
        Ways.Stop s = to == null ? null : atlas.ways().stop(to, stop.mode());
        double d = s == null ? 1e9 : Math.hypot(s.waitX() - player.getX(), s.waitZ() - player.getZ());
        check(ticket(player) == null && player.getVehicle() == null && d < 12 && Math.abs(player.getY() - s.waitY()) < 4, "llegada a {}: a {} bloques de la estacion, en {}, quedan {} esmeraldas de {}", goal, String.format("%.1f", d), player.blockPosition().toShortString(), emeralds(player), before);
        check(emeralds(player) == before - charged, "no se ha vuelto a cobrar");
    }

    /** Un viaje con todo cerrado: hay que decirlo y no cobrar. */
    public static void blocked(ServerLevel level, ServerPlayer player) {
        WorldAtlas atlas = WorldAtlas.of(level);
        Politics p = Realms.politics(level.getServer());
        Transit.Law law = new Transit.Law(level, atlas, null);
        for (Link l : atlas.ways().web(atlas.atlas.continentAt(0, 0)).links) {
            String a = law.ruler(l.a), b = law.ruler(l.b);
            if (a.equals(b) || p.atWar(a, b) || law.closed(l) != null) continue;
            int toll = law.toll(l);
            Politics.War w = p.provoke(a, b, "una prueba", atlas.continent(l.a), l.a.domain);
            String why = new Transit.Law(level, atlas, null).closed(l);
            p.wars.remove(w);
            p.bond(a, b).state = Politics.State.TRUCE;
            String later = new Transit.Law(level, atlas, null).closed(l);
            check(why != null && later == null, "frontera: peaje {} en paz; en guerra «{}»; tras la tregua {}", toll, why, later == null ? "abierta" : later);
            return;
        }
    }

    private static final List<Traffic.Trip> TRIPS = new ArrayList<>();
    private static double[] was;

    /** Pone en la carretera de la venta una caravana, una comitiva noble, una patrulla y unos caminantes. */
    public static void convoys(ServerLevel level, double x, double z) {
        WorldAtlas atlas = WorldAtlas.of(level);
        Transit.Store st = Transit.store(level.getServer());
        Transit.Law law = new Transit.Law(level, atlas, null);
        Path path = atlas.ways().path(road.a, List.of(road));
        if (path == null) {
            check(false, "sin recorrido para la caravana");
            return;
        }
        double here = 0, best = 1e9;
        for (double s = 0; s < path.length(); s += 2) {
            double[] q = path.at(s);
            double d = Math.hypot(q[0] - x, q[2] - z);
            if (d < best) {
                best = d;
                here = s;
            }
        }
        Object[][] all = {{Traffic.Motive.TRADE, 2, -6.0, Traffic.Goods.FOOD}, {Traffic.Motive.COURT, 3, -52.0, null}, {Traffic.Motive.PILGRIM, 0, 14.0, null}};
        for (Object[] one : all) {
            Traffic.Trip t = new Traffic.Trip();
            t.motive = (Traffic.Motive) one[0];
            t.rank = (int) one[1];
            t.goods = (Traffic.Goods) one[3];
            t.race = road.a.people();
            t.style = road.a.style;
            t.seed = 77;
            Traffic.enroll(atlas, st, t, road.a, road.b, List.of(road), law, level.getGameTime());
            if (t.rank == 0) {
                t.foot = true;
                t.convoy = new Rig.Kind[0];
            }
            t.path = path;
            t.length = path.length();
            t.s = Math.max(40, here + (double) one[2]);
            t.ambushed = true;
            Traffic.embody(level, atlas, t, level.getGameTime());
            TRIPS.add(t);
        }
        was = TRIPS.stream().mapToDouble(t -> t.s).toArray();
    }

    public static void moved(ServerLevel level) {
        for (int i = 0; i < TRIPS.size(); i++) {
            Traffic.Trip t = TRIPS.get(i);
            check(t.s > was[i] + 10 || !t.seen(), "{}: {} bloques andados, {} carros, {} a pie", t.text(), (int) (t.s - was[i]), t.cars.size(), t.walkers.size());
        }
    }

    /** Los viajes acaban en su destino y hacen prosperar; y cuanto cuesta llevar la cuenta de todo. */
    public static void finish(ServerLevel level) {
        WorldAtlas atlas = WorldAtlas.of(level);
        Transit.Store st = Transit.store(level.getServer());
        Traffic.Trip t = TRIPS.get(0);
        double old = Transit.trade(level.getServer(), atlas, road.b);
        Traffic.vanish(t);
        t.s = t.length;
        int n = Traffic.arrived + Traffic.lost;
        Traffic.tick(level, atlas, st);
        check(Traffic.arrived + Traffic.lost > n && Transit.trade(level.getServer(), atlas, road.b) != old, "la mercancia llega: comercio de {} de {} a {}", road.b.name, old, Transit.trade(level.getServer(), atlas, road.b));
        Map<String, Integer> why = new TreeMap<>();
        Random r = new Random(5);
        int made = 0;
        long time = System.nanoTime();
        List<Settlement> all = atlas.atlas.continentAt(0, 0).settlements.stream().filter(s -> s.parent < 0 && s.realm >= 0).toList();
        for (int i = 0; i < 60; i++) {
            Traffic.Trip q = Traffic.plan(level, atlas, st, all.get(r.nextInt(all.size())), null, r);
            if (q == null) continue;
            made++;
            why.merge(q.motive + "/" + (q.foot ? "A PIE" : q.convoy[0]), 1, Integer::sum);
            if (q.a == q.b || q.legs.isEmpty()) check(false, "viaje sin sentido {}", q.text());
            st.trips.remove(q);
        }
        check(made > 50, "{} viajes de 60 con destino, {} ms cada uno: {}", made, (System.nanoTime() - time) / 60 / 1e6, why);
        time = System.nanoTime();
        Transit.newDay(level, atlas, st);
        LOG.info("TRANSPORTE un dia de mantenimiento: {} ms; viajes vivos {}, vistos {}, acabados {}, perdidos {}, muros {}", (System.nanoTime() - time) / 1e6, st.trips.size(), Traffic.shown, Traffic.arrived, Traffic.lost, VehicleEntity.walls);
        for (Traffic.Trip q : TRIPS) {
            Traffic.vanish(q);
            st.trips.remove(q);
        }
    }

    /** En un mundo de antes de la red tambien se puede viajar, por las carreteras que ya tenia. */
    public static void old(ServerLevel level) {
        WorldAtlas atlas = WorldAtlas.of(level);
        long time = System.nanoTime();
        Ways ways = new Ways(atlas, false);
        Web web = ways.web(atlas.atlas.continentAt(0, 0));
        Link l = web.links.stream().min(Comparator.comparingDouble(q -> Math.hypot(q.a.x, q.a.z))).orElse(null);
        Path p = l == null ? null : ways.path(l.a, List.of(l));
        check(l != null && p != null, "mundo anterior: {} tramos en {} ms; de {} a {} hay {} bloques", web.links.size(), (System.nanoTime() - time) / 1000000, l == null ? "" : l.a.name, l == null ? "" : l.b.name, p == null ? -1 : (int) p.length());
    }

    /** Donde esta el vehiculo del jugador, para mirarlo desde fuera. */
    @Nullable
    public static double[] car(ServerPlayer player) {
        Voyages.Ticket t = ticket(player);
        return t == null || t.car == null ? null : new double[] {t.car.getX(), t.car.getY(), t.car.getZ(), t.car.getYRot()};
    }
}
