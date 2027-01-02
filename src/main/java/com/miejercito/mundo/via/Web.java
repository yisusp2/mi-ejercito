package com.miejercito.mundo.via;

import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.atlas.Settlement.Kind;

import java.util.*;

/**
 * La red de caminos de un continente. No es una lista de carreteras sueltas: primero se ve que poblaciones son vecinas de
 * verdad, y despues se reparten las categorias segun quien tiene que pasar por cada tramo. Sale de la semilla, asi que
 * siempre es la misma.
 */
public final class Web {
    /** Lo mas lejos que se tiende un tramo sin pasar por otra poblacion. */
    private static final int FAR = 3600, STEP = 96;

    public final Continent land;
    public final List<Link> links = new ArrayList<>();
    private final Map<Settlement, List<Link>> at = new IdentityHashMap<>();

    /** La red de un mundo anterior: las carreteras ya estan decididas y solo se ordenan. */
    public Web(Atlas atlas, Continent land, List<Settlement[]> pairs) {
        this.land = land;
        for (Settlement[] p : pairs) links.add(new Link(land.ci + ":" + land.cj + ":v" + links.size(), Link.Mode.ROAD, p[0], p[1], Math.hypot(p[0].x - p[1].x, p[0].z - p[1].z) * 1.16, 1));
        finish(atlas);
    }

    private void finish(Atlas atlas) {
        for (Link l : links) {
            at.computeIfAbsent(l.a, k -> new ArrayList<>()).add(l);
            at.computeIfAbsent(l.b, k -> new ArrayList<>()).add(l);
        }
        List<Settlement> all = new ArrayList<>();
        for (Settlement s : land.settlements) if (s.parent < 0 && s.realm >= 0 && !s.sky) all.add(s);
        rank(all);
        christen(atlas);
        order();
    }

    public Web(Atlas atlas, Continent land) {
        this.land = land;
        List<Settlement> all = new ArrayList<>();
        for (Settlement s : land.settlements) if (s.parent < 0 && s.realm >= 0 && !s.sky) all.add(s);
        weave(atlas.land, all);
        finish(atlas);
    }

    public List<Link> of(Settlement s) { return at.getOrDefault(s, List.of()); }

    // ---------- Quien es vecino de quien ----------

    /** Dos poblaciones se unen si no hay una tercera que quede mejor de paso. Asi salen cruces y anillos, no una estrella. */
    private void weave(Land view, List<Settlement> all) {
        int n = all.size();
        double[][] cost = new double[n][n], effort = new double[n][n];
        for (double[] row : cost) Arrays.fill(row, Double.POSITIVE_INFINITY);
        for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) {
            Settlement a = all.get(i), b = all.get(j);
            double d = Math.hypot(a.x - b.x, a.z - b.z);
            if (d > FAR) continue;
            double e = effort(view, a, b, d);
            if (e < 0) continue;
            effort[i][j] = e;
            cost[i][j] = cost[j][i] = d * e;
        }
        int id = 0;
        for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) {
            double c = cost[i][j];
            if (Double.isInfinite(c)) continue;
            boolean between = false;
            for (int k = 0; k < n && !between; k++) between = k != i && k != j && Math.max(cost[i][k], cost[j][k]) < c * 0.97;
            if (between) continue;
            Settlement a = all.get(i), b = all.get(j);
            double d = Math.hypot(a.x - b.x, a.z - b.z);
            links.add(new Link(land.ci + ":" + land.cj + ":r" + id++, Link.Mode.ROAD, a, b, d * 1.16, effort[i][j]));
        }
    }

    /** Lo que se hace de mas por las cuestas y el agua en linea recta; negativo si hay mar de por medio. */
    private static double effort(Land view, Settlement a, Settlement b, double d) {
        int steps = Math.max(2, (int) (d / STEP)), sea = 0;
        double sum = 0, before = Double.NaN;
        for (int k = 1; k < steps; k++) {
            int x = a.x + (b.x - a.x) * k / steps, z = a.z + (b.z - a.z) * k / steps;
            Land.Spot s = view.spot(x, z);
            if (s.coast() < -6 || s.abyss() > 0.1) {
                if (++sea > 3) return -1;
                sum += 2.5;
            } else {
                sea = 0;
                sum += Math.min(2.2, s.mountain() / 130) + (Double.isNaN(before) ? 0 : Math.min(1.5, Math.abs(s.height() - before) / 42)) + (s.lake() ? 0.8 : s.river() ? 0.15 : 0);
            }
            before = s.height();
        }
        return 1 + sum / steps;
    }

    // ---------- Categorias ----------

    private void rank(List<Settlement> all) {
        // Las capitales entre si: con un imperio o dos reinos de peso, calzada; si no, camino real
        for (Realm r : land.realms) {
            Settlement seat = land.settlements.get(r.capital);
            for (int o : r.neighbours.keySet()) {
                if (o < r.index) continue;
                Realm other = land.realms.get(o);
                boolean great = r.empire || other.empire || r.size.ordinal() + other.size.ordinal() >= 4;
                path(seat, land.settlements.get(other.capital), great ? Grade.IMPERIAL : Grade.MAIN, false, false);
            }
        }
        for (Realm r : land.realms) {
            Settlement seat = land.settlements.get(r.capital);
            for (Settlement s : all) {
                if (s.realm != r.index || s == seat) continue;
                if (s.kind == Kind.DUCAL || s.extent >= 900 || s.extent >= 600 && (s.kind == Kind.TRADE || s.kind == Kind.PORT || s.kind == Kind.UNIVERSITY || s.kind == Kind.RELIGIOUS)) path(seat, s, Grade.MAIN, false, false);
            }
        }
        for (Realm r : land.realms) {
            Settlement seat = land.settlements.get(r.capital);
            for (Settlement s : all) {
                if (s.realm != r.index) continue;
                if (s.kind == Kind.MILITARY || s.kind == Kind.BORDER) path(seat, s, Grade.SECONDARY, true, false);
                // Cada cual lleva lo suyo al mercado que le pilla mas a mano
                boolean makes = s.kind == Kind.MINING || s.kind == Kind.INDUSTRIAL || s.kind == Kind.FARMING || s.kind == Kind.FISHING || s.kind == Kind.FOREST || s.kind == Kind.RANCH;
                if (makes) path(s, market(s), s.extent >= 420 || s.kind == Kind.MINING || s.kind == Kind.INDUSTRIAL ? Grade.SECONDARY : Grade.RURAL, false, s.extent >= 420 || s.kind == Kind.MINING || s.kind == Kind.INDUSTRIAL);
                if (s.kind == Kind.TRADE || s.kind == Kind.PORT) path(s, market(s), Grade.MAIN, false, true);
            }
        }
        for (Link l : links) if (l.grade == Grade.RURAL && Math.max(l.a.extent, l.b.extent) >= 500) l.grade = Grade.SECONDARY;
    }

    /** El mercado mas cercano por camino: una ciudad comercial, un puerto o una capital. */
    private Settlement market(Settlement from) {
        return walk(from, s -> s != from && s.extent >= 500 && (s.kind == Kind.TRADE || s.kind == Kind.PORT || s.kind == Kind.ROYAL || s.kind == Kind.IMPERIAL || s.kind == Kind.DUCAL), null);
    }

    private void path(Settlement from, Settlement to, Grade grade, boolean military, boolean trade) {
        if (from == null || to == null) return;
        List<Link> way = new ArrayList<>();
        walk(from, s -> s == to, way);
        for (Link l : way) {
            l.grade = l.grade.over(grade);
            l.military |= military;
            l.trade |= trade;
        }
    }

    /** Dijkstra hasta el primero que cumpla. Los tramos ya mejorados atraen a los demas: por eso se comparten. */
    private Settlement walk(Settlement from, java.util.function.Predicate<Settlement> goal, List<Link> way) {
        Map<Settlement, Double> best = new IdentityHashMap<>();
        Map<Settlement, Link> by = new IdentityHashMap<>();
        PriorityQueue<Map.Entry<Settlement, Double>> queue = new PriorityQueue<>(Comparator.<Map.Entry<Settlement, Double>>comparingDouble(Map.Entry::getValue).thenComparingInt(e -> e.getKey().index));
        best.put(from, 0.0);
        queue.add(Map.entry(from, 0.0));
        while (!queue.isEmpty()) {
            var e = queue.poll();
            Settlement s = e.getKey();
            if (e.getValue() > best.get(s)) continue;
            if (goal.test(s)) {
                if (way != null) for (Settlement k = s; k != from; k = by.get(k).other(k)) way.add(by.get(k));
                return s;
            }
            for (Link l : of(s)) {
                double d = e.getValue() + l.guess * l.effort * (l.grade == Grade.IMPERIAL ? 0.7 : l.grade == Grade.MAIN ? 0.8 : l.grade == Grade.SECONDARY ? 0.92 : 1);
                Settlement o = l.other(s);
                if (d >= best.getOrDefault(o, Double.POSITIVE_INFINITY)) continue;
                best.put(o, d);
                by.put(o, l);
                queue.add(Map.entry(o, d));
            }
        }
        return null;
    }

    /** Enlaces directos entre puertos o muelles celestes: los vecinos de cada cual, sin una estrella en medio. */
    public static List<Link> mesh(List<Settlement> all, Link.Mode mode, String prefix, double far) {
        List<Link> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) for (int j = i + 1; j < all.size(); j++) {
            Settlement a = all.get(i), b = all.get(j);
            double d = Math.hypot(a.x - b.x, a.z - b.z);
            if (d > far) continue;
            boolean between = false;
            for (Settlement c : all) between |= c != a && c != b && Math.max(Math.hypot(a.x - c.x, a.z - c.z), Math.hypot(b.x - c.x, b.z - c.z)) < d * 0.9;
            if (!between) out.add(direct(mode, prefix + out.size(), a, b));
        }
        return out;
    }

    public static Link direct(Link.Mode mode, String key, Settlement a, Settlement b) {
        Link l = new Link(key, mode, a, b, Math.hypot(a.x - b.x, a.z - b.z) * (mode == Link.Mode.SEA ? 1.35 : 1.1) + (mode == Link.Mode.SKY ? Math.abs(a.y - b.y) + 80 : 0), 1);
        l.grade = Math.max(a.extent, b.extent) >= 1200 ? Grade.IMPERIAL : Math.max(a.extent, b.extent) >= 700 ? Grade.MAIN : Grade.SECONDARY;
        l.trade = true;
        l.name = (mode == Link.Mode.SEA ? "Ruta marítima de " : "Ruta celeste de ") + a.name + " a " + b.name;
        return l;
    }

    // ---------- Quien se traza antes ----------

    private final Map<Link, List<Link>> before = new IdentityHashMap<>();

    /** Los tramos que se trazan antes que ese y de los que aprovecha el recorrido, para que no haya dos caminos a la par. */
    public List<Link> before(Link l) { return before.getOrDefault(l, List.of()); }

    /**
     * Por turnos: en cada uno, tramos que no se estorban. Asi para trazar uno solo hacen falta unos pocos de al lado, y no
     * medio continente.
     */
    private void order() {
        List<Link> sorted = new ArrayList<>(links);
        sorted.sort(Comparator.comparing((Link l) -> l.grade).thenComparing(l -> l.guess).thenComparing(l -> l.key));
        Map<Link, Integer> turn = new IdentityHashMap<>();
        for (Link l : sorted) {
            List<Link> close = new ArrayList<>();
            BitSet taken = new BitSet();
            for (Link o : turn.keySet()) {
                if (!close(l, o)) continue;
                close.add(o);
                taken.set(turn.get(o));
            }
            int mine = taken.nextClearBit(0);
            turn.put(l, mine);
            List<Link> first = new ArrayList<>();
            for (Link o : close) if (turn.get(o) < mine) first.add(o);
            first.sort(Comparator.comparing((Link o) -> turn.get(o)).thenComparing(o -> o.key));
            before.put(l, first);
        }
    }

    private static boolean close(Link a, Link b) {
        return a.has(b.a) || a.has(b.b) || java.awt.geom.Line2D.linesIntersect(a.a.x, a.a.z, a.b.x, a.b.z, b.a.x, b.a.z, b.b.x, b.b.z);
    }

    /** Una poblacion tal como la ven las carreteras: por donde se entra y que hay que rodear. */
    public static com.miejercito.mundo.RoadPlan.City city(Settlement s, java.util.function.IntBinaryOperator ground) {
        return s.reach > 0 ? new com.miejercito.mundo.RoadPlan.City(s.x, s.y, s.z, com.miejercito.mundo.urbe.Town.coreSize(s).radius, com.miejercito.mundo.Walls.MARGIN)
                : new com.miejercito.mundo.RoadPlan.City(s.x, ground.applyAsInt(s.x, s.z), s.z, 10, 2);
    }

    // ---------- Nombres ----------

    private static final String[] WARES = {"de la Sal", "del Hierro", "del Trigo", "de la Lana", "del Ámbar", "de las Especias", "de la Plata", "del Vino", "de la Seda", "del Cobre", "de los Mercaderes", "de la Madera"};
    private static final String[] ARMS = {"de las Lanzas", "de los Estandartes", "del Escudo", "de la Guardia", "de los Veteranos", "del Yelmo", "de la Frontera"};

    private void christen(Atlas atlas) {
        for (Link l : links) {
            Settlement big = l.a.extent >= l.b.extent ? l.a : l.b, small = l.other(big);
            int roll = Math.floorMod(Long.hashCode(atlas.land.seed() * 31 + l.key.hashCode() * 7919L), 9973);
            l.name = switch (l.grade) {
                case IMPERIAL -> l.trade && roll % 3 == 0 ? "Calzada " + WARES[roll % WARES.length] : "Calzada Imperial de " + big.name + " a " + small.name;
                case MAIN -> l.trade && roll % 2 == 0 ? "Ruta " + WARES[roll % WARES.length] : "Camino Real de " + small.name;
                case SECONDARY -> l.military && roll % 2 == 0 ? "Vía " + ARMS[roll % ARMS.length] : l.trade && roll % 3 == 0 ? "Ruta " + WARES[roll % WARES.length] : "Carretera de " + small.name + " a " + big.name;
                case RURAL -> "Camino de " + small.name;
            };
        }
    }
}
