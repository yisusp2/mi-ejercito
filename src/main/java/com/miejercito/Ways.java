package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.RoadPlan;
import com.miejercito.mundo.RoadPlan.City;
import com.miejercito.mundo.RoadPlan.Node;
import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.urbe.Town;
import com.miejercito.mundo.via.*;
import net.minecraft.Util;
import net.minecraft.world.level.levelgen.structure.Structure;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * La red de transporte de un mundo: que vias hay, por donde van de verdad y donde se sube uno a cada cosa. Es la unica fuente:
 * de aqui salen las carreteras que se construyen, los viajes, los precios y lo que se ve en los mapas. No guarda nada; lo que
 * cambia con la partida lo lleva {@link Transit}.
 */
public final class Ways {
    /** Donde se coge el transporte en una poblacion: el vehiculo para en (x, y, z) y la gente espera al lado. */
    public record Stop(Settlement town, Link.Mode mode, double x, double y, double z, int waitX, int waitY, int waitZ, @Nullable Wayside.Post hut, @Nullable Link road, int index) {}

    final WorldAtlas atlas;
    final Seas seas;
    /** Si las carreteras de este mundo nacieron con la red; en los anteriores se aprovechan las que habia. */
    final boolean woven;
    private final Map<String, Web> webs = new ConcurrentHashMap<>();
    private final Map<Link, Roads.Road> roads = new ConcurrentHashMap<>();
    private final Map<Settlement, List<Roads.Road>> rings = new ConcurrentHashMap<>();
    private final Map<Link, Wayside.Furniture> furniture = new ConcurrentHashMap<>();
    private final Map<Settlement, Optional<Stop>> halts = new ConcurrentHashMap<>();
    private final Map<Link, List<double[]>> courses = new ConcurrentHashMap<>();

    Ways(WorldAtlas atlas, boolean woven) {
        this.atlas = atlas;
        this.woven = woven;
        seas = new Seas(atlas.geography);
    }

    private Structure.GenerationContext context() { return atlas.context(); }

    private int ground(int x, int z) { return atlas.geography.column(x, z).ground(); }

    // ---------- Carreteras ----------

    Web web(Continent c) {
        String tag = Politics.tag(c);
        Web known = webs.get(tag);
        if (known != null) return known;
        synchronized (webs) {
            known = webs.get(tag);
            if (known != null) return known;
            Web web = woven ? new Web(atlas.atlas, c) : new Web(atlas.atlas, c, inherit(c));
            if (woven) pave(web);
            webs.put(tag, web);
            return web;
        }
    }

    /** Si la red de ese continente ya esta levantada; si no, se levanta aparte y de momento no. */
    boolean open(String tag) {
        String land = "t" + tag.substring(1);
        if (webs.containsKey(land)) return true;
        if (working.add(land)) Util.backgroundExecutor().execute(() -> {
            try {
                String[] p = land.substring(1).split(":");
                web(atlas.atlas.continent(Integer.parseInt(p[0]), Integer.parseInt(p[1])));
                version++;
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("No se pudo levantar la red de {}", land, e);
            }
        });
        return false;
    }

    boolean open(Continent c) { return open(Politics.tag(c)); }

    /** Los tramos que salen de una poblacion, sin esperar por lo que aun no se sabe. */
    List<Link> net(Settlement s) {
        if (!s.sky && !open(atlas.atlas.continentAt(s.x, s.z))) return List.of();
        return links(s);
    }

    java.util.concurrent.CompletableFuture<Path> trace(Settlement from, List<Link> legs) {
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                return path(from, legs);
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("No se pudo trazar el viaje desde {} por {}", from.name, legs, e);
                return null;
            }
        }, Util.backgroundExecutor());
    }

    /** El peligro de las tierras por las que pasa, de 1 a 10. */
    double danger(Link l) {
        if (l.mode == Link.Mode.SKY) return 2;
        return dangers.computeIfAbsent(l, k -> {
            double sum = 0;
            for (int i = 1; i < 8; i++) {
                Region g = atlas.atlas.at(l.a.x + (l.b.x - l.a.x) * i / 8, l.a.z + (l.b.z - l.a.z) * i / 8).regionOrNull();
                sum += g == null ? 3 : g.danger;
            }
            return sum / 7;
        });
    }

    private final Map<Link, Double> dangers = new ConcurrentHashMap<>();

    City city(Settlement s) { return Web.city(s, this::ground); }

    private void pave(Web web) {
        List<Settlement> all = new ArrayList<>();
        for (Settlement s : web.land.settlements) if (s.parent < 0 && s.realm >= 0) all.add(s);
        for (Link l : web.links) road(web, l, all);
    }

    private Roads.Road road(Web web, Link l, List<Settlement> all) {
        Roads.Road known = roads.get(l);
        if (known != null) return known;
        List<Roads.Road> before = new ArrayList<>();
        for (Link o : web.before(l)) before.add(road(web, o, all));
        List<City> avoid = new ArrayList<>();
        int x0 = Math.min(l.a.x, l.b.x) - 520, x1 = Math.max(l.a.x, l.b.x) + 520, z0 = Math.min(l.a.z, l.b.z) - 520, z1 = Math.max(l.a.z, l.b.z) + 520;
        for (Settlement s : all) if (s.x > x0 && s.x < x1 && s.z > z0 && s.z < z1) avoid.add(city(s));
        Roads.Road r = new Roads.Road(city(l.a), city(l.b), avoid, before, null, l);
        roads.put(l, r);
        return r;
    }

    /** Las carreteras que ya tenia un mundo anterior, para montar la red sobre ellas. */
    private List<Settlement[]> inherit(Continent c) {
        Map<Long, Settlement> at = new HashMap<>();
        for (Settlement s : c.settlements) at.put((long) s.x << 32 | s.z & 0xffffffffL, s);
        List<Settlement[]> out = new ArrayList<>();
        List<Roads.Road> found = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int half = c.width / 2 + 2560, r0 = KingdomStructure.region((int) (c.cx - half) >> 4), r1 = KingdomStructure.region((int) (c.cx + half) >> 4), q0 = KingdomStructure.region((int) (c.cz - half) >> 4), q1 = KingdomStructure.region((int) (c.cz + half) >> 4);
        for (int i = r0; i <= r1; i++) for (int j = q0; j <= q1; j++) for (Roads.Road r : Roads.roads(context(), i, j)) {
            Settlement a = at.get((long) r.from.x() << 32 | r.from.z() & 0xffffffffL), b = at.get((long) r.to.x() << 32 | r.to.z() & 0xffffffffL);
            if (a == null || b == null || a == b || !seen.add(Math.min(a.index, b.index) + ":" + Math.max(a.index, b.index))) continue;
            out.add(new Settlement[] {a, b});
            found.add(r);
        }
        old.put(Politics.tag(c), found);
        return out;
    }

    private final Map<String, List<Roads.Road>> old = new ConcurrentHashMap<>();

    @Nullable
    Roads.Road road(Link l) {
        if (woven) return roads.get(l);
        // En un mundo anterior el tramo numero n es la carretera numero n de las heredadas
        List<Roads.Road> all = old.get("t" + l.key.substring(0, l.key.lastIndexOf(":v")));
        int n = Integer.parseInt(l.key.substring(l.key.lastIndexOf(":v") + 2));
        return all == null || n >= all.size() ? null : all.get(n);
    }

    /** Los continentes a los que puede pertenecer una carretera que pase por ahi. */
    List<Continent> around(int x, int z, int reach) {
        List<Continent> out = new ArrayList<>();
        for (int k = 0; k < 5; k++) {
            Continent c = atlas.atlas.continentAt(x + (k == 4 ? 0 : (k % 2 * 2 - 1) * reach), z + (k == 4 ? 0 : (k / 2 * 2 - 1) * reach));
            if (!out.contains(c)) out.add(c);
        }
        return out;
    }

    /** Las carreteras y rondas que pueden pisar ese cuadro. */
    List<Roads.Road> crossing(int x0, int z0, int x1, int z1) { return crossing(x0, z0, x1, z1, true); }

    private List<Roads.Road> crossing(int x0, int z0, int x1, int z1, boolean wait) {
        List<Roads.Road> out = new ArrayList<>();
        for (Continent c : around((x0 + x1) / 2, (z0 + z1) / 2, 1900)) {
            if (!wait && !open(c)) continue;
            Web web = web(c);
            for (Link l : web.links) {
                Roads.Road r = roads.get(l);
                if (r.touches(x0, z0, x1, z1)) out.add(r);
            }
            for (Settlement s : c.settlements) {
                if (s.parent >= 0 || s.realm < 0) continue;
                int m = city(s).box() + 24;
                if (s.x + m < x0 || s.x - m > x1 || s.z + m < z0 || s.z - m > z1) continue;
                out.addAll(rings(web, s));
            }
        }
        return out;
    }

    // ---------- Rondas: lo que une unas puertas con otras ----------

    private static int side(City c, Link l, Settlement s) {
        Settlement o = l.other(s);
        return RoadPlan.side(c, new City(o.x, 0, o.z, 0, 0));
    }

    /** Los arcos de ronda que hacen falta: {de, a}, por lados de la poblacion. */
    private List<int[]> arcs(Web web, Settlement s) {
        City c = city(s);
        boolean[] used = new boolean[4];
        int n = 0;
        for (Link l : web.of(s)) {
            int q = side(c, l, s);
            if (!used[q]) n++;
            used[q] = true;
        }
        List<int[]> out = new ArrayList<>();
        if (n < 2) return out;
        for (int a = 0; a < 4; a++) if (used[a] && used[(a + 1) % 4]) out.add(new int[] {a, (a + 1) % 4});
        for (int a = 0; a < 2; a++) if (used[a] && used[a + 2] && !used[(a + 1) % 4] && !used[(a + 3) % 4]) out.add(new int[] {a, a + 2});
        return out;
    }

    private List<Roads.Road> rings(Web web, Settlement s) {
        List<Roads.Road> known = rings.get(s);
        if (known != null) return known;
        List<Roads.Road> out = new ArrayList<>();
        City c = city(s);
        Link best = null;
        for (Link l : web.of(s)) if (best == null || l.grade.ordinal() < best.grade.ordinal()) best = l;
        for (int[] a : arcs(web, s)) {
            Roads.Road r = new Roads.Road(c, c, List.of(c), List.of(), RoadPlan.ring(c, a[0], a[1]), best);
            out.add(r);
        }
        rings.put(s, out);
        return out;
    }

    // ---------- Aspecto ----------

    /** Lo gastada que esta una via cuando nace el mundo: segun lo ricos que son sus reinos y lo que importa. */
    public static double born(Continent c, Link l) {
        if (l.mode != Link.Mode.ROAD) return 0.1;
        double wealth = (c.realms.get(l.a.realm).wealth + c.realms.get(l.b.realm).wealth) / 2.0 + (l.a.wealth + l.b.wealth) / 20.0;
        double grade = switch (l.grade) {
            case IMPERIAL -> -0.16;
            case MAIN -> -0.05;
            case SECONDARY -> 0.06;
            case RURAL -> 0.13;
        };
        double w = 0.66 - wealth * 0.075 + grade + 0.24 * (Dice.roll(l.key.hashCode(), c.ci, c.cj, 950) - 0.5);
        return Math.max(0.02, Math.min(0.9, w));
    }

    public static final String[] STATES = {"Excelente", "Bueno", "Normal", "Deteriorado", "Muy deteriorado", "Abandonado"};

    public static int state(double wear) { return wear < 0.13 ? 0 : wear < 0.26 ? 1 : wear < 0.42 ? 2 : wear < 0.6 ? 3 : wear < 0.8 ? 4 : 5; }

    /** El aspecto de una carretera en cada punto: de una punta a la otra cambia la piedra, segun de quien es la tierra. */
    List<RoadPlan.Look> looks(Roads.Road r) {
        Link l = r.link;
        Continent c = atlas.atlas.continentAt(l.a.x, l.a.z);
        double wear = born(c, l);
        boolean ring = r.from.equals(r.to);
        Grade g = ring ? l.grade == Grade.IMPERIAL ? Grade.MAIN : l.grade : l.grade;
        if (ring) {
            Settlement s = city(l.a).equals(r.from) ? l.a : l.b;
            RoadPlan.Look k = new RoadPlan.Look(g, Wayside.palette(c, s.realm, s), Math.min(wear, 0.5));
            return List.of(k, k);
        }
        return List.of(new RoadPlan.Look(g, Wayside.palette(c, l.a.realm, l.a), wear), new RoadPlan.Look(g, Wayside.palette(c, l.b.realm, l.b), wear));
    }

    // ---------- A los lados ----------

    private final class Ground implements Wayside.Site {
        private final Roads.Road self;
        private final boolean town;

        Ground(Roads.Road self, boolean town) {
            this.self = self;
            this.town = town;
        }

        @Override
        public int height(int x, int z) { return ground(x, z); }

        @Override
        public boolean wet(int x, int z) { return atlas.geography.column(x, z).wet(); }

        @Override
        public boolean busy(int x, int z) {
            if (!town && atlas.settled(x, z, 26)) return true;
            if (atlas.geography.scenic(x, z)) return true;
            for (Roads.Road r : crossing(x - 6, z - 6, x + 6, z + 6)) if (r != self && r.near(context(), x + 0.5, z + 0.5, r.link.grade.half + 1)) return true;
            return false;
        }

        @Override
        public int realm(int x, int z) { return atlas.atlas.at(x, z).realm(); }
    }

    Wayside.Furniture furniture(Link l) {
        Wayside.Furniture known = furniture.get(l);
        if (known != null) return known;
        Roads.Road r = roads.get(l);
        known = Wayside.plan(l, r.route(context()), atlas.atlas.continentAt(l.a.x, l.a.z), new Ground(r, false), atlas.geography.worldSeed);
        furniture.put(l, known);
        return known;
    }

    /** Los edificios de camino que tocan ese cuadro, con las paradas de las poblaciones. */
    List<Wayside.Post> posts(int x0, int z0, int x1, int z1) {
        List<Wayside.Post> out = new ArrayList<>();
        if (!woven) return out;
        for (Roads.Road r : crossing(x0 - 30, z0 - 30, x1 + 30, z1 + 30)) {
            if (r.from.equals(r.to) || !r.near(context(), (x0 + x1) / 2.0, (z0 + z1) / 2.0, 44)) continue;
            for (Wayside.Post p : furniture(r.link).posts()) if (p.near(x0, z0, x1, z1)) out.add(p);
        }
        for (Settlement s : atlas.atlas.near((x0 + x1) / 2, (z0 + z1) / 2, 40)) {
            if (s.parent >= 0 || s.realm < 0 || Math.hypot(s.x - x0, s.z - z0) > 230) continue;
            Stop stop = halt(s);
            if (stop != null && stop.hut != null && stop.hut.near(x0, z0, x1, z1)) out.add(stop.hut);
        }
        return out;
    }

    // ---------- Donde se sube ----------

    /** La parada de carruajes: junto a la mejor carretera de la poblacion, nada mas salir de la ronda. */
    @Nullable
    public Stop halt(Settlement s) {
        Optional<Stop> known = halts.get(s);
        if (known != null) return known.orElse(null);
        Stop found = s.sky ? null : findHalt(s);
        halts.put(s, Optional.ofNullable(found));
        return found;
    }

    @Nullable
    private Stop findHalt(Settlement s) {
        Continent c = atlas.atlas.continentAt(s.x, s.z);
        List<Link> mine = new ArrayList<>(web(c).of(s));
        mine.sort(Comparator.comparing((Link l) -> l.grade).thenComparing(l -> l.key));
        for (int pass = 0; pass < 2; pass++) for (Link l : mine) {
            Roads.Road r = road(l);
            Node[] route = r == null ? new Node[0] : r.route(context());
            if (route.length < 40) continue;
            boolean first = l.a == s;
            City city = city(s);
            int start = junction(route, city, side(city, l, s), first);
            for (int k = 0; k < 16; k++) {
                int i = first ? start + 7 + k * 3 : start - 7 - k * 3;
                if (i < 6 || i > route.length - 7 || route[i].bridge() || route[i].tunnel()) continue;
                for (int side = -1; side <= 1; side += 2) {
                    Wayside.Post hut = Wayside.fit(woven ? l.grade.half : 2.6, route, i, side, "parada", Wayside.palette(c, s.realm, s), c.realms.get(s.realm), new Ground(r, true), s.style, s, pass == 0 ? 5 : 11);
                    if (hut == null) continue;
                    int[] at = CityPlan.turn(hut.house().lot(), 5, 1);
                    return new Stop(s, Link.Mode.ROAD, route[i].x(), route[i].y() + 1, route[i].z(), at[0], hut.house().y() + 1, at[1], woven ? hut : null, l, i);
                }
            }
        }
        return null;
    }

    /** El punto del trazado que queda sobre la ronda: de ahi hacia dentro solo esta la puerta. */
    private static int junction(Node[] route, City city, int side, boolean first) {
        int[] g = RoadPlan.gate(city, side, city.fields() + 3);
        int best = first ? 0 : route.length - 1;
        double near = 1e9;
        for (int k = 0; k < Math.min(route.length, 60); k++) {
            int i = first ? k : route.length - 1 - k;
            double d = Math.hypot(route[i].x() - g[0], route[i].z() - g[1]);
            if (d < near) {
                near = d;
                best = i;
            }
        }
        return best;
    }

    private final Map<Settlement, Optional<Stop>> berths = new ConcurrentHashMap<>();

    /** El muelle del que salen barcos grandes, o null si de ahi no se llega a mar abierto. */
    @Nullable
    public Stop berth(Settlement s) {
        Optional<Stop> known = berths.get(s);
        if (known != null) return known.orElse(null);
        Stop found = null;
        if (!s.sky && s.coastal && s.parent < 0 && s.realm >= 0) {
            double best = -1;
            for (int[] p : atlas.town(s).berths()) {
                double x = p[0] + p[2] * (p[4] + 9.0) + 0.5, z = p[1] + p[3] * (p[4] + 9.0) + 0.5;
                if (p[5] != com.miejercito.mundo.terreno.GeoConfig.WATER || p[4] < 9 || !seas.berth(x + p[2] * 12, z + p[3] * 12) || !seas.sail(x, z)) continue;
                double v = p[4] - Math.hypot(p[0] - s.x, p[1] - s.z) * 0.02;
                if (v <= best && best >= 0) continue;
                best = Math.max(0, v);
                found = new Stop(s, Link.Mode.SEA, x, p[5] + 1, z, p[0] + p[2], p[5] + 2, p[1] + p[3], null, null, p[2] * 2 + p[3]);
            }
        }
        berths.put(s, Optional.ofNullable(found));
        return found;
    }

    private final Map<Settlement, Optional<Stop>> docks = new ConcurrentHashMap<>();

    /** El embarcadero de las naves celestes; en los mundos anteriores, delante del arco. */
    @Nullable
    public Stop dock(Settlement s) {
        Optional<Stop> known = docks.get(s);
        if (known != null) return known.orElse(null);
        Stop found = null;
        if (s.parent < 0 && s.realm >= 0 && (s.sky || s.gate != null)) {
            Town t = atlas.town(s);
            for (String type : new String[] {"embarcadero", "portal"}) {
                if (found != null) break;
                for (Town.Building b : t.works) {
                    if (!b.lot().type().equals(type)) continue;
                    boolean pad = type.equals("embarcadero");
                    int[] mid = CityPlan.turn(b.lot(), pad ? 9 : 5, pad ? 10 : -7), by = CityPlan.turn(b.lot(), pad ? 9 : 5, pad ? 2 : -1);
                    found = new Stop(s, Link.Mode.SKY, mid[0] + 0.5, b.y() + 1.6, mid[1] + 0.5, by[0], b.y() + 1, by[1], null, null, 0);
                    break;
                }
            }
            // Una ciudad celeste sin embarcadero aun tiene plaza
            if (found == null && s.sky) {
                int[] p = t.plaza(0);
                int x = p == null ? s.x : p[0], z = p == null ? s.z : p[1], y = (int) Math.round(t.level(x, z));
                found = new Stop(s, Link.Mode.SKY, x + 0.5, y + 7.5, z + 6.5, x + 3, y + 1, z + 6, null, null, 0);
            }
        }
        docks.put(s, Optional.ofNullable(found));
        return found;
    }

    @Nullable
    public Stop stop(Settlement s, Link.Mode mode) {
        return switch (mode) {
            case ROAD -> halt(s);
            case SEA -> berth(s);
            case SKY -> dock(s);
        };
    }

    /** La parada, si ya se sabe o averiguarlo es barato; si no, se mira aparte y de momento null. */
    @Nullable
    Stop known(Settlement s, Link.Mode mode) {
        Map<Settlement, Optional<Stop>> book = mode == Link.Mode.ROAD ? halts : mode == Link.Mode.SEA ? berths : docks;
        if (s.sky ? mode != Link.Mode.SKY : mode == Link.Mode.SKY && s.gate == null || mode == Link.Mode.SEA && !trades(s)) return null;
        Optional<Stop> q = book.get(s);
        if (q != null) return q.orElse(null);
        if (working.add(mode + "/" + key(s, atlas))) Util.backgroundExecutor().execute(() -> {
            try {
                stop(s, mode);
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("No se encuentra la parada de {}", s.name, e);
                book.put(s, Optional.empty());
            }
        });
        return null;
    }

    // ---------- Mar y cielo ----------

    private final Map<String, List<Link>> fleets = new ConcurrentHashMap<>();
    private final Set<String> working = ConcurrentHashMap.newKeySet();
    /** Cambia cuando se descubre una ruta nueva o que otra no existe: los mapas se repintan. */
    volatile int version;

    private static boolean trades(Settlement s) {
        return s.parent < 0 && s.realm >= 0 && s.coastal && (s.extent >= 420 || s.kind == Settlement.Kind.PORT || s.kind == Settlement.Kind.FISHING || s.kind == Settlement.Kind.TRADE || s.kind == Settlement.Kind.COLONY);
    }

    /** Las rutas de mar de un continente, ya comprobadas; vacio mientras se exploran. */
    List<Link> fleet(Continent c) {
        List<Link> known = fleets.get(Politics.tag(c));
        if (known != null) return known;
        if (working.add("f" + Politics.tag(c))) Util.backgroundExecutor().execute(() -> {
            try {
                survey(c);
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("No se pudo explorar el mar de {}", c.name, e);
                fleets.put(Politics.tag(c), List.of());
            }
        });
        return List.of();
    }

    boolean surveyed(Continent c) { return fleets.containsKey(Politics.tag(c)); }

    /** Busca los puertos de verdad y deja solo las rutas que se pueden navegar. */
    private void survey(Continent c) {
        List<Settlement> ports = ports(c);
        List<Link> good = new ArrayList<>();
        for (Link l : Web.mesh(ports, Link.Mode.SEA, c.ci + ":" + c.cj + ":m", 9000)) if (!course(l).isEmpty()) good.add(l);
        fleets.put(Politics.tag(c), List.copyOf(good));
        version++;
        // Y despues, con calma, la linea que lleva a cada continente vecino
        Settlement home = ports.stream().max(Comparator.comparingInt((Settlement s) -> s.extent).thenComparingInt(s -> -s.index)).orElse(null);
        if (home == null) return;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            if (i == 0 && j == 0) continue;
            Continent o = atlas.atlas.continent(c.ci + i, c.cj + j);
            Settlement there = ports(o).stream().max(Comparator.comparingInt((Settlement s) -> s.extent).thenComparingInt(s -> -s.index)).orElse(null);
            if (there == null) continue;
            boolean mine = i > 0 || i == 0 && j > 0;
            Continent first = mine ? c : o, last = mine ? o : c;
            Link l = Web.direct(Link.Mode.SEA, first.ci + ":" + first.cj + ":o" + last.ci + ":" + last.cj, mine ? home : there, mine ? there : home);
            if (course(l).isEmpty()) continue;
            good.add(l);
            fleets.put(Politics.tag(c), List.copyOf(good));
            version++;
        }
    }

    private List<Settlement> ports(Continent c) {
        List<Settlement> out = new ArrayList<>();
        for (Settlement s : c.settlements) if (trades(s) && berth(s) != null) out.add(s);
        return out;
    }

    /** Las rutas de un archipielago celeste y las que bajan a la tierra. */
    List<Link> flights(@Nullable Continent sky) {
        if (sky == null || sky.heaven == null) return List.of();
        return skies.computeIfAbsent(Politics.tag(sky), k -> {
            List<Settlement> up = new ArrayList<>();
            for (Settlement s : sky.settlements) if (s.realm >= 0 && s.parent < 0) up.add(s);
            List<Link> out = new ArrayList<>(Web.mesh(up, Link.Mode.SKY, "c" + sky.ci + ":" + sky.cj + ":a", 6000));
            for (Settlement s : up) if (s.gate != null) out.add(Web.direct(Link.Mode.SKY, "c" + sky.ci + ":" + sky.cj + ":b" + s.index, s, s.gate));
            return List.copyOf(out);
        });
    }

    private final Map<String, List<Link>> skies = new ConcurrentHashMap<>();

    /** Todos los tramos que salen de una poblacion, los de todos los medios que ya se conocen. */
    List<Link> links(Settlement s) {
        List<Link> out = new ArrayList<>();
        if (s.sky) {
            for (Link l : flights(atlas.atlas.sky(s.x, s.z))) if (l.has(s)) out.add(l);
            return out;
        }
        Continent c = atlas.atlas.continentAt(s.x, s.z);
        out.addAll(web(c).of(s));
        for (Link l : fleet(c)) if (l.has(s)) out.add(l);
        if (s.gate != null) for (Link l : flights(atlas.atlas.sky(s.gate.x, s.gate.z))) if (l.has(s)) out.add(l);
        return out;
    }

    // ---------- Recorridos ----------

    /** Por donde va un tramo, de su primera poblacion a la segunda; vacio si al trazarlo no ha habido por donde. */
    List<double[]> course(Link l) {
        List<double[]> known = courses.get(l);
        if (known != null) return known;
        List<double[]> out = new ArrayList<>();
        switch (l.mode) {
            case ROAD -> {
                Roads.Road r = road(l);
                if (r != null) {
                    Node[] route = r.route(context());
                    boolean turned = route.length > 0 && Math.hypot(route[0].x() - l.a.x, route[0].z() - l.a.z) > Math.hypot(route[route.length - 1].x() - l.a.x, route[route.length - 1].z() - l.a.z);
                    for (int i = 0; i < route.length; i++) {
                        Node n = route[turned ? route.length - 1 - i : i];
                        out.add(new double[] {n.x() + 0.5, n.y() + 1, n.z() + 0.5});
                    }
                }
            }
            case SEA -> {
                Stop a = berth(l.a), b = berth(l.b);
                if (a != null && b != null) {
                    List<double[]> way = seas.route(a.x + ahead(a)[0] * 12, a.z + ahead(a)[1] * 12, b.x + ahead(b)[0] * 12, b.z + ahead(b)[1] * 12);
                    if (way != null) {
                        out.add(new double[] {a.x, a.y, a.z});
                        for (double[] p : way) out.add(new double[] {p[0], a.y, p[1]});
                        out.add(new double[] {b.x, b.y, b.z});
                    }
                }
            }
            case SKY -> {
                Stop a = dock(l.a), b = dock(l.b);
                if (a != null && b != null) fly(a, b, out);
            }
        }
        courses.put(l, out);
        return out;
    }

    private static int[] ahead(Stop s) { return s.index == 2 ? new int[] {1, 0} : s.index == -2 ? new int[] {-1, 0} : new int[] {0, s.index}; }

    /** Se despega en vertical, se busca un hueco entre las islas, se cruza por encima de todas y se baja a plomo. */
    private void fly(Stop a, Stop b, List<double[]> out) {
        Continent sky = atlas.atlas.sky((int) (a.town.sky ? a.x : b.x), (int) (a.town.sky ? a.z : b.z));
        if (sky == null) return;
        double high = Math.max(a.y, b.y) + 50;
        for (Heaven.Isle i : sky.heaven.isles) high = Math.max(high, i.y() + 62);
        rise(a, sky.heaven, high, out);
        List<double[]> down = new ArrayList<>();
        rise(b, sky.heaven, high, down);
        double[] p = out.get(out.size() - 1), q = down.get(down.size() - 1);
        // Un arco suave de un lado a otro
        for (int k = 1; k < 24; k++) {
            double t = k / 24.0;
            out.add(new double[] {p[0] + (q[0] - p[0]) * t, high + 10 * Math.sin(Math.PI * t), p[2] + (q[2] - p[2]) * t});
        }
        Collections.reverse(down);
        out.addAll(down);
        List<double[]> flat = soften(out);
        out.clear();
        out.addAll(flat);
    }

    private static void rise(Stop s, Heaven h, double high, List<double[]> out) {
        out.add(new double[] {s.x, s.y, s.z});
        if (s.town.sky) {
            out.add(new double[] {s.x, s.y + 30, s.z});
            out.add(new double[] {s.x, high, s.z});
            return;
        }
        double low = Math.max(s.y + 46, 250);
        // Desde la tierra hay que salir de debajo de las islas
        double px = s.x, pz = s.z;
        boolean clear = false;
        for (int ring = 0; ring < 60 && !clear; ring++) for (int k = 0; k < (ring == 0 ? 1 : 16) && !clear; k++) {
            double x = s.x + Math.cos(k * 0.3927) * ring * 22, z = s.z + Math.sin(k * 0.3927) * ring * 22;
            boolean open = true;
            for (int q = 0; q < 9 && open; q++) open = h.at((int) (x + (q % 3 - 1) * 22), (int) (z + (q / 3 - 1) * 22)) == null;
            if (!open) continue;
            px = x;
            pz = z;
            clear = true;
        }
        out.add(new double[] {s.x, s.y + 40, s.z});
        out.add(new double[] {px, low, pz});
        out.add(new double[] {px, high, pz});
    }

    /** Redondea las esquinas de una ruta en el aire. */
    private static List<double[]> soften(List<double[]> way) {
        for (int pass = 0; pass < 3; pass++) {
            List<double[]> next = new ArrayList<>();
            next.add(way.get(0));
            for (int i = 0; i + 1 < way.size(); i++) {
                double[] a = way.get(i), b = way.get(i + 1);
                for (double t : new double[] {0.22, 0.78}) {
                    if (i == 0 && t < 0.5 || i + 2 == way.size() && t > 0.5) continue;
                    next.add(new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t});
                }
            }
            next.add(way.get(way.size() - 1));
            way = next;
        }
        return way;
    }

    /** Si ese tramo ya esta trazado: preguntar por el sale gratis. */
    boolean drawn(Link l) { return courses.containsKey(l); }

    double length(Link l) {
        List<double[]> c = courses.get(l);
        if (c == null) return l.guess;
        return lengths.computeIfAbsent(l, k -> {
            double sum = 0;
            for (int i = 1; i < c.size(); i++) sum += Math.hypot(c.get(i)[0] - c.get(i - 1)[0], c.get(i)[2] - c.get(i - 1)[2]) + Math.abs(c.get(i)[1] - c.get(i - 1)[1]) * (l.mode == Link.Mode.SKY ? 1 : 0);
            return sum;
        });
    }

    private final Map<Link, Double> lengths = new ConcurrentHashMap<>();

    /**
     * El recorrido entero de una parada a otra por tramos del mismo medio, pasando de una carretera a la siguiente por las
     * rondas. Null si alguno no existe de verdad.
     */
    @Nullable
    public Path path(Settlement from, List<Link> legs) {
        List<double[]> out = new ArrayList<>();
        int[] starts = new int[legs.size()];
        Settlement at = from;
        for (int n = 0; n < legs.size(); n++) {
            Link l = legs.get(n);
            List<double[]> course = new ArrayList<>(course(l));
            if (course.isEmpty()) return null;
            if (l.b == at) Collections.reverse(course);
            Settlement to = l.other(at);
            starts[n] = out.size();
            if (l.mode != Link.Mode.ROAD) {
                out.addAll(course);
                at = to;
                continue;
            }
            City here = city(at), there = city(to);
            int a = near(course, here, side(here, l, at), true), b = near(course, there, side(there, l, to), false);
            if (b <= a) return null;
            if (n == 0) {
                Stop s = halt(at);
                if (s == null) return null;
                if (s.road == l) a = closest(course, s.x + 0.5, s.z + 0.5);
                else if (!lead(out, s, at, l, false)) return null;
            } else out.addAll(round(at, side(here, legs.get(n - 1), at), side(here, l, at)));
            Stop end = n == legs.size() - 1 ? halt(to) : null;
            if (n == legs.size() - 1 && end == null) return null;
            if (end != null && end.road == l) b = closest(course, end.x + 0.5, end.z + 0.5);
            if (b > a) out.addAll(course.subList(a, b + 1));
            if (end != null && end.road != l && !lead(out, end, to, l, true)) return null;
            at = to;
        }
        if (out.size() < 2) return null;
        // Los empalmes no casan al bloque: se alisan
        return Path.of(even(out, starts), starts);
    }

    /** De la parada a la ronda y por ella hasta la puerta del tramo, o al reves. */
    private boolean lead(List<double[]> out, Stop s, Settlement town, Link l, boolean arriving) {
        List<double[]> own = new ArrayList<>(course(s.road));
        if (own.isEmpty()) return false;
        if (s.road.b == town) Collections.reverse(own);
        City c = city(town);
        int gate = near(own, c, side(c, s.road, town), true), at = closest(own, s.x + 0.5, s.z + 0.5);
        List<double[]> piece = new ArrayList<>(own.subList(Math.min(gate, at), Math.max(gate, at) + 1));
        if (arriving) {
            out.addAll(round(town, side(c, l, town), side(c, s.road, town)));
            out.addAll(piece);
        } else {
            Collections.reverse(piece);
            out.addAll(piece);
            out.addAll(round(town, side(c, s.road, town), side(c, l, town)));
        }
        return true;
    }

    private static int near(List<double[]> course, City c, int side, boolean first) {
        int[] g = RoadPlan.gate(c, side, c.fields() + 3);
        int best = first ? 0 : course.size() - 1;
        double least = 1e9;
        for (int k = 0; k < Math.min(60, course.size()); k++) {
            int i = first ? k : course.size() - 1 - k;
            double d = Math.hypot(course.get(i)[0] - g[0], course.get(i)[2] - g[1]);
            if (d < least) {
                least = d;
                best = i;
            }
        }
        return best;
    }

    private static int closest(List<double[]> course, double x, double z) {
        int best = 0;
        double least = 1e18;
        for (int i = 0; i < course.size(); i++) {
            double d = Math.hypot(course.get(i)[0] - x, course.get(i)[2] - z);
            if (d < least) {
                least = d;
                best = i;
            }
        }
        return best;
    }

    /** El rodeo por fuera de la muralla de una puerta a otra, por donde hay ronda. */
    private List<double[]> round(Settlement s, int from, int to) {
        List<double[]> out = new ArrayList<>();
        if (from == to) return out;
        City c = city(s);
        int turn = Math.floorMod(to - from, 4);
        // Con las dos puertas enfrentadas se va por donde haya camino hecho
        if (turn == 2) {
            boolean clockwise = true;
            if (!s.sky) {
                List<int[]> arcs = arcs(web(atlas.atlas.continentAt(s.x, s.z)), s);
                boolean a = false, b = false;
                for (int[] q : arcs) {
                    a |= q[0] == from && q[1] == (from + 1) % 4 || q[0] == from && q[1] == to;
                    b |= q[1] == from && q[0] == (from + 3) % 4 || q[0] == to && q[1] == from;
                }
                clockwise = a || !b;
            }
            int mid = Math.floorMod(from + (clockwise ? 1 : 3), 4);
            out.addAll(round(s, from, mid));
            out.addAll(round(s, mid, to));
            return out;
        }
        List<RoadPlan.Way> ring = RoadPlan.ring(c, from, to);
        // La ronda empieza y acaba en las puertas: lo que entra hacia ellas sobra
        int[] a = RoadPlan.gate(c, from, c.fields() + 3), b = RoadPlan.gate(c, to, c.fields() + 3);
        int i = 0, j = ring.size() - 1;
        for (int k = 0; k < ring.size(); k++) {
            if (Math.hypot(ring.get(k).x() - a[0], ring.get(k).z() - a[1]) < 1) i = k;
            if (Math.hypot(ring.get(k).x() - b[0], ring.get(k).z() - b[1]) < 1 && j == ring.size() - 1) j = k;
        }
        for (int k = i; k <= j; k++) out.add(new double[] {ring.get(k).x() + 0.5, c.y() + 1, ring.get(k).z() + 0.5});
        return out;
    }

    /** Junta los trozos en pasos parecidos y redondea un poco, sin mover los extremos. */
    private static List<double[]> even(List<double[]> in, int[] starts) {
        List<double[]> out = new ArrayList<>();
        int[] moved = new int[starts.length];
        for (int i = 0; i < in.size(); i++) {
            for (int k = 0; k < starts.length; k++) if (starts[k] == i) moved[k] = out.size();
            double[] p = in.get(i);
            if (!out.isEmpty()) {
                double[] q = out.get(out.size() - 1);
                double d = Math.hypot(p[0] - q[0], p[2] - q[2]);
                if (d < 0.4 && i < in.size() - 1) continue;
                int n = (int) (d / 3);
                for (int k = 1; k <= n && d < 60; k++) {
                    double t = k / (n + 1.0);
                    out.add(new double[] {q[0] + (p[0] - q[0]) * t, q[1] + (p[1] - q[1]) * t, q[2] + (p[2] - q[2]) * t});
                }
            }
            out.add(p.clone());
        }
        for (int pass = 0; pass < 3; pass++) for (int i = 1; i < out.size() - 1; i++) {
            double[] a = out.get(i - 1), p = out.get(i), b = out.get(i + 1);
            if (Math.hypot(a[0] - b[0], a[2] - b[2]) > 14) continue;
            for (int k = 0; k < 3; k++) p[k] = p[k] * 0.5 + (a[k] + b[k]) * 0.25;
        }
        System.arraycopy(moved, 0, starts, 0, starts.length);
        return out;
    }

    /** La via por la que se esta pasando, o null. */
    @Nullable
    Link under(double x, double z) {
        if (!woven) return null;
        Link best = null;
        for (Roads.Road r : crossing((int) x - 2, (int) z - 2, (int) x + 2, (int) z + 2, false)) {
            if (!r.ready() || !r.near(context(), x, z, r.link.grade.half + 1.2)) continue;
            if (best == null || r.link.grade.ordinal() < best.grade.ordinal()) best = r.link;
        }
        return best;
    }

    /** Busca un tramo por su clave. */
    @Nullable
    Link find(String key) {
        try {
            boolean sky = key.startsWith("c");
            String[] p = key.substring(sky ? 1 : 0).split(":");
            int i = Integer.parseInt(p[0]), j = Integer.parseInt(p[1]);
            List<Link> all = sky ? flights(atlas.atlas.heaven(i, j)) : p[2].startsWith("m") || p[2].startsWith("o") ? fleet(atlas.atlas.continent(i, j)) : web(atlas.atlas.continent(i, j)).links;
            for (Link l : all) if (l.key.equals(key)) return l;
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }

    static String key(Settlement s, WorldAtlas atlas) { return Politics.tag(atlas.continent(s)) + "/" + s.index; }

    @Nullable
    Settlement place(String key) {
        try {
            String[] p = key.substring(1).split("[:/]");
            Continent c = key.charAt(0) == 'c' ? atlas.atlas.heaven(Integer.parseInt(p[0]), Integer.parseInt(p[1])) : atlas.atlas.continent(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
            return c.settlements.get(Integer.parseInt(p[2]));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
