package com.miejercito.mundo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * La geometria de las carreteras, sin nada de Minecraft para poder probarla aparte: por donde pasan,
 * a que altura, donde hay puente o tunel y que bloques se colocan.
 */
public final class RoadPlan {
    private RoadPlan() {}

    /** Una ciudad: su centro, el radio de la muralla y lo que ocupan alrededor sus campos. */
    public record City(int x, int y, int z, int radius, int fields) {
        public int box() { return radius + fields; }

        public boolean contains(int px, int pz, int reach) {
            return Math.abs(px - x) <= reach && Math.abs(pz - z) <= reach;
        }
    }

    /** Un punto del trazado. "depth" es lo metido que esta dentro del tunel desde la boca mas cercana. */
    public record Node(double x, double z, double y, boolean bridge, boolean tunnel, double depth, int style,
                       double along) {}

    /** Un punto de paso; "tunnel" si desde el hasta el siguiente se va en linea recta bajo la montana. */
    public record Way(int x, int z, boolean tunnel) {}

    public interface Terrain {
        /** Altura aproximada y barata, para elegir por donde pasar. */
        int rough(int x, int z);

        /** Altura del suelo firme, con precision. */
        int height(int x, int z);

        boolean ocean(int x, int z);

        boolean river(int x, int z);

        /** Hay (o habra) una construccion ajena: se rodea. */
        boolean blocked(int x, int z);

        int sea();
    }

    // ---------- Puertas ----------

    private static final int[][] SIDES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    /** Un punto frente a la puerta de ese lado (0 norte, 1 este, 2 sur, 3 oeste), a "out" del muro. */
    public static int[] gate(City city, int side, int out) {
        return new int[] {city.x + SIDES[side][0] * (city.radius + out), city.z + SIDES[side][1] * (city.radius + out)};
    }

    /** La puerta que mira hacia alli. */
    public static int side(City city, City towards) {
        int dx = towards.x - city.x, dz = towards.z - city.z;
        return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? 1 : 3 : dz > 0 ? 2 : 0;
    }

    /**
     * El camino de ronda que une una puerta sin carretera con otra que si la tiene, rodeando los campos.
     */
    public static List<Way> ring(City city, int from, int to) {
        int d = city.fields + 3;
        List<int[]> corners = new ArrayList<>();
        corners.add(gate(city, from, 3));
        corners.add(gate(city, from, d));
        int reach = city.radius + d;
        int turn = Math.floorMod(to - from, 4) == 3 ? -1 : 1;
        for (int side = from; side != to; side = Math.floorMod(side + turn, 4)) {
            int next = Math.floorMod(side + turn, 4);
            corners.add(new int[] {city.x + (SIDES[side][0] + SIDES[next][0]) * reach,
                    city.z + (SIDES[side][1] + SIDES[next][1]) * reach});
            corners.add(gate(city, next, d));
        }
        // Puntos seguidos, para que las curvas no se salgan hacia los campos
        List<Way> way = new ArrayList<>();
        for (int i = 0; i + 1 < corners.size(); i++) {
            int[] a = corners.get(i), b = corners.get(i + 1);
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / 12.0D));
            for (int s = 0; s < steps; s++) {
                way.add(new Way(a[0] + (b[0] - a[0]) * s / steps, a[1] + (b[1] - a[1]) * s / steps, false));
            }
        }
        int[] end = corners.get(corners.size() - 1);
        way.add(new Way(end[0], end[1], false));
        return way;
    }

    // ---------- Por donde pasar ----------

    public static final int CELL = 32;
    /** Lo que puede desviarse un camino de la linea entre sus extremos. */
    public static final int DETOUR = 160;

    /** El recorrido completo de puerta a puerta entre dos ciudades, o null si no hay por donde. */
    public static List<Way> connect(Terrain terrain, City a, City b, List<City> avoid, Set<Long> used) {
        int leave = side(a, b), arrive = side(b, a);
        // De la puerta se sale recto hasta dejar atras los campos
        int[] out = gate(a, leave, a.fields() + 16), in = gate(b, arrive, b.fields() + 16);
        List<Way> found = search(terrain, out, in, avoid, used, true);
        // Antes que dejar una ciudad aislada, se admite aguas hondas y pasar junto a construcciones
        if (found == null) found = search(terrain, out, in, avoid, used, false);
        if (found == null) return null;
        List<Way> way = new ArrayList<>();
        int[] first = gate(a, leave, 3), last = gate(b, arrive, 3);
        way.add(new Way(first[0], first[1], false));
        way.add(new Way(out[0], out[1], false));
        // Las celdas pegadas a los extremos sobran: harian un rizo frente a la puerta
        for (int i = 1; i < found.size() - 1; i++) {
            Way point = found.get(i);
            boolean crowded = Math.hypot(point.x - out[0], point.z - out[1]) < 34
                    || Math.hypot(point.x - in[0], point.z - in[1]) < 34;
            if (!crowded || point.tunnel || found.get(i - 1).tunnel) way.add(point);
        }
        way.add(new Way(in[0], in[1], false));
        way.add(new Way(last[0], last[1], false));
        return way;
    }

    private static long cell(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    private static int centre(int cell) { return cell * CELL + CELL / 2; }

    private record Step(long cell, double cost, double estimate) {}

    private record Link(long parent, boolean tunnel) {}

    /**
     * El camino mas comodo entre dos puntos en una rejilla de 32 bloques, o null si no hay forma.
     *
     * @param used celdas por las que ya pasa otra carretera: se aprovechan en vez de abrir otra al lado.
     *             Se anaden las de este camino.
     */
    public static List<Way> search(Terrain terrain, int[] start, int[] goal, List<City> avoid, Set<Long> used,
                                   boolean strict) {
        int sx = Math.floorDiv(start[0], CELL), sz = Math.floorDiv(start[1], CELL);
        int gx = Math.floorDiv(goal[0], CELL), gz = Math.floorDiv(goal[1], CELL);
        int lowX = Math.floorDiv(Math.min(start[0], goal[0]) - DETOUR, CELL);
        int highX = Math.floorDiv(Math.max(start[0], goal[0]) + DETOUR, CELL);
        int lowZ = Math.floorDiv(Math.min(start[1], goal[1]) - DETOUR, CELL);
        int highZ = Math.floorDiv(Math.max(start[1], goal[1]) + DETOUR, CELL);
        long first = cell(sx, sz), last = cell(gx, gz);
        PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingDouble(Step::estimate));
        Map<Long, Double> costs = new HashMap<>();
        Map<Long, Link> links = new HashMap<>();
        Map<Long, Boolean> passable = new HashMap<>();
        Set<Long> closed = new HashSet<>();
        costs.put(first, 0.0D);
        open.add(new Step(first, 0, 0));
        while (!open.isEmpty() && closed.size() < 4000) {
            Step step = open.poll();
            if (!closed.add(step.cell)) continue;
            int cx = (int) (step.cell >> 32), cz = (int) step.cell;
            if (step.cell == last) {
                LinkedList<Way> path = new LinkedList<>();
                boolean tunnel = false;
                long at = step.cell;
                while (true) {
                    path.addFirst(new Way(centre((int) (at >> 32)), centre((int) at), tunnel));
                    used.add(at);
                    Link link = links.get(at);
                    if (link == null) break;
                    tunnel = link.tunnel;
                    at = link.parent;
                }
                return path;
            }
            int hx = centre(cx), hz = centre(cz);
            int here = terrain.rough(hx, hz);
            boolean deepHere = deep(terrain, hx, hz);
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    if (i == 0 && j == 0) continue;
                    // k = 1 es un paso normal; mas largos, un tunel recto
                    for (int k = 1; k <= 6; k++) {
                        int nx = cx + i * k, nz = cz + j * k;
                        if (nx < lowX || nx > highX || nz < lowZ || nz > highZ) break;
                        long next = cell(nx, nz);
                        int px = centre(nx), pz = centre(nz);
                        boolean end = next == last || next == first;
                        if (!end && !passable.computeIfAbsent(next, key -> free(terrain, avoid, px, pz, strict))) {
                            continue;
                        }
                        if (closed.contains(next)) continue;
                        // Tampoco se cuela entre dos celdas por encima de algo
                        if (k == 1 && (inCity(avoid, (hx + px) / 2, (hz + pz) / 2, 8) && !end && step.cell != first
                                || strict && terrain.blocked((hx + px) / 2, (hz + pz) / 2))) continue;
                        int there = terrain.rough(px, pz);
                        double length = Math.hypot(i, j) * CELL * k, weight;
                        if (k == 1) {
                            boolean river = terrain.river(px, pz), deep = deep(terrain, px, pz);
                            // Lagos y brazos de mar no se cruzan: solo lo que salva un puente
                            if (strict && deep && deepHere && !end) continue;
                            double climb = Math.abs(there - here);
                            weight = 1.0D + climb * climb / 40.0D + (river ? 3.0D : deep ? 9.0D : 0.0D);
                        } else {
                            if (Math.abs(there - here) > length * 0.25D
                                    || !mountain(terrain, avoid, cx, cz, i, j, k, Math.max(here, there) + 10)) continue;
                            weight = 1.6D;
                        }
                        if (used.contains(next)) weight *= 0.55D;
                        double cost = step.cost + length * weight;
                        if (cost >= costs.getOrDefault(next, Double.MAX_VALUE)) continue;
                        costs.put(next, cost);
                        links.put(next, new Link(step.cell, k > 1));
                        open.add(new Step(next, cost, cost + Math.hypot(gx - nx, gz - nz) * CELL * 1.1D));
                    }
                }
            }
        }
        return null;
    }

    private static boolean inCity(List<City> cities, int x, int z, int margin) {
        for (City c : cities) {
            if (c.contains(x, z, c.box() + margin)) return true;
        }
        return false;
    }

    private static boolean free(Terrain terrain, List<City> avoid, int x, int z, boolean strict) {
        if (inCity(avoid, x, z, 8) || terrain.ocean(x, z)) return false;
        if (!strict) return true;
        for (int dx = -12; dx <= 12; dx += 12) {
            for (int dz = -12; dz <= 12; dz += 12) {
                if (terrain.blocked(x + dx, z + dz)) return false;
            }
        }
        return true;
    }

    private static boolean deep(Terrain terrain, int x, int z) {
        return !terrain.river(x, z) && terrain.rough(x, z) < terrain.sea() - 3;
    }

    /** Si entre las dos bocas hay de verdad una montana. A veces se prefiere rodearla o subirla. */
    private static boolean mountain(Terrain terrain, List<City> avoid, int cx, int cz, int i, int j, int k, int above) {
        int mx = Math.floorDiv(cx + i * k / 2, 4), mz = Math.floorDiv(cz + j * k / 2, 4);
        if (Math.floorMod(mx * 7919 + mz * 104729, 4) == 0) return false;
        for (int n = 1; n < k; n++) {
            int x = centre(cx + i * n), z = centre(cz + j * n);
            if (terrain.rough(x, z) < above || inCity(avoid, x, z, 8) || terrain.blocked(x, z)) return false;
        }
        return true;
    }

    // ---------- Alturas ----------

    /** Medio bloque por bloque avanzado: se sube andando, sin saltar. */
    private static final double SLOPE = 0.45D;
    /** Con este espesor por encima de la calzada se perfora en vez de abrir una zanja. */
    private static final int COVER = 7;

    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5D * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - 3 * c + d - a) * t * t * t);
    }

    /** El trazado definitivo: curvas suaves, pegado al terreno, con sus puentes y tuneles. */
    public static Node[] plot(Terrain terrain, List<Way> way, List<City> ends, int styles,
                              List<Node[]> before) {
        List<double[]> points = new ArrayList<>();
        List<int[]> bores = new ArrayList<>();
        for (int i = 0; i + 1 < way.size(); i++) {
            Way p0 = way.get(Math.max(0, i - 1)), p1 = way.get(i), p2 = way.get(i + 1),
                    p3 = way.get(Math.min(way.size() - 1, i + 2));
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(p2.x - p1.x, p2.z - p1.z) / 2.0D));
            if (p1.tunnel) bores.add(new int[] {points.size(), points.size() + steps});
            for (int s = 0; s < steps; s++) {
                double t = s / (double) steps;
                points.add(p1.tunnel ? new double[] {p1.x + (p2.x - p1.x) * t, p1.z + (p2.z - p1.z) * t}
                        : new double[] {spline(p0.x, p1.x, p2.x, p3.x, t), spline(p0.z, p1.z, p2.z, p3.z, t)});
            }
        }
        points.add(new double[] {way.get(way.size() - 1).x, way.get(way.size() - 1).z});

        int n = points.size(), sea = terrain.sea();
        double[] ground = new double[n], along = new double[n];
        // Se mide uno de cada cuatro puntos (unos 8 bloques) y el resto se interpola
        for (int i = 0; i < n; i += 4) ground[i] = height(terrain, points.get(i));
        ground[n - 1] = height(terrain, points.get(n - 1));
        for (int i = 0; i < n; i++) {
            if (i % 4 != 0 && i != n - 1) {
                int low = i - i % 4, high = Math.min(n - 1, low + 4);
                ground[i] = ground[low] + (ground[high] - ground[low]) * (i - low) / (high - low);
            }
            if (i > 0) {
                along[i] = along[i - 1] + Math.hypot(points.get(i)[0] - points.get(i - 1)[0],
                        points.get(i)[1] - points.get(i - 1)[1]);
            }
        }
        boolean[] water = new boolean[n];
        for (int i = 0; i < n; i++) water[i] = ground[i] < sea - 0.5D;
        for (int[] bore : bores) Arrays.fill(water, bore[0], Math.min(n, bore[1] + 1), false);
        // Dos brazos de agua muy juntos se cruzan con un solo puente
        for (int i = 0, last = -100; i < n; i++) {
            if (!water[i]) continue;
            if (i - last > 1 && i - last <= 10) Arrays.fill(water, last + 1, i, true);
            last = i;
        }

        // Sin baches ni picos sueltos
        double[] y = new double[n];
        for (int i = 0; i < n; i++) {
            double sum = 0;
            int count = 0;
            for (int j = Math.max(0, i - 3); j <= Math.min(n - 1, i + 3); j++, count++) sum += ground[j];
            y[i] = sum / count;
        }
        for (int[] bore : bores) {
            int a = bore[0], b = Math.min(n - 1, bore[1]);
            double from = y[a], to = y[b];
            for (int i = a; i <= b; i++) y[i] = from + (to - from) * (i - a) / Math.max(1, b - a);
        }
        // La calzada nunca se levanta sobre el terreno para suavizar: en las cuestas, excava
        for (int i = 1; i < n; i++) y[i] = Math.min(y[i], y[i - 1] + SLOPE * (along[i] - along[i - 1]));
        for (int i = n - 2; i >= 0; i--) y[i] = Math.min(y[i], y[i + 1] + SLOPE * (along[i + 1] - along[i]));

        // Junto a una ciudad el terreno se iguala a ella: alli la calzada va a su altura
        boolean[] flat = new boolean[n];
        for (City city : ends) {
            for (int i = 0; i < n; i++) {
                if (city.contains((int) points.get(i)[0], (int) points.get(i)[1], city.box() + 4)) {
                    flat[i] = true;
                    y[i] = city.y;
                    water[i] = false;
                }
            }
        }
        // Donde coincide con una carretera anterior va a su misma altura: asi los cruces quedan lisos
        for (int i = 0; i < n; i++) {
            if (flat[i]) continue;
            double best = 3.5D;
            for (Node[] other : before) {
                for (Node node : other) {
                    if (node.tunnel() || Math.abs(node.x() - points.get(i)[0]) >= best) continue;
                    double d = Math.hypot(node.x() - points.get(i)[0], node.z() - points.get(i)[1]);
                    if (d < best) {
                        best = d;
                        y[i] = node.y();
                        flat[i] = true;
                    }
                }
            }
        }
        // Rampas hasta esas alturas fijas, y hasta el tablero de los puentes
        for (int i = 0; i < n; i++) if (water[i]) y[i] = sea + 1.5D;
        ramp(y, along, flat);
        ramp(y, along, water);

        boolean[] tunnel = new boolean[n];
        for (int i = 0; i < n; i++) tunnel[i] = !water[i] && !flat[i] && ground[i] - y[i] >= COVER;
        // Ni huecos sueltos en mitad de un tunel ni tuneles de cuatro pasos
        for (int i = 0, last = -100; i < n; i++) {
            if (!tunnel[i]) continue;
            if (i - last > 1 && i - last <= 6) Arrays.fill(tunnel, last + 1, i, true);
            last = i;
        }
        // La boca se adelanta unos bloques para que el arco asome de la ladera
        boolean[] dug = tunnel.clone();
        for (int i = 0; i < n; i++) {
            for (int j = Math.max(0, i - 2); j <= Math.min(n - 1, i + 2); j++) {
                if (dug[j] && !water[i] && !flat[i]) tunnel[i] = true;
            }
        }
        double[] depth = new double[n];
        for (int i = 0; i < n; ) {
            if (!tunnel[i]) {
                i++;
                continue;
            }
            int end = i;
            while (end + 1 < n && tunnel[end + 1]) end++;
            if (along[end] - along[i] < 10.0D) Arrays.fill(tunnel, i, end + 1, false);
            else for (int k = i; k <= end; k++) depth[k] = Math.min(along[k] - along[i], along[end] - along[k]);
            i = end + 1;
        }

        Node[] nodes = new Node[n];
        int style = 0;
        boolean onBridge = false;
        for (int i = 0; i < n; i++) {
            boolean bridge = water[i] || i > 0 && water[i - 1] || i + 1 < n && water[i + 1];
            if (bridge && !onBridge) {
                style = Math.floorMod((int) points.get(i)[0] * 31 + (int) points.get(i)[1], styles);
            }
            onBridge = bridge;
            nodes[i] = new Node(points.get(i)[0], points.get(i)[1], y[i], bridge, tunnel[i], depth[i], style, along[i]);
        }
        return nodes;
    }

    private static double height(Terrain terrain, double[] point) {
        return terrain.height((int) Math.round(point[0]), (int) Math.round(point[1]));
    }

    /** Acerca los puntos libres a los fijos para que nunca haya mas pendiente que la permitida. */
    private static void ramp(double[] y, double[] along, boolean[] fixed) {
        int n = y.length;
        for (int pass = 0; pass < 2; pass++) {
            double at = Double.NaN, height = 0;
            for (int k = 0; k < n; k++) {
                int i = pass == 0 ? k : n - 1 - k;
                if (fixed[i]) {
                    at = along[i];
                    height = y[i];
                } else if (!Double.isNaN(at)) {
                    double room = SLOPE * Math.abs(along[i] - at);
                    y[i] = Math.max(height - room, Math.min(height + room, y[i]));
                }
            }
        }
    }

    // ---------- Construccion ----------

    /** Lo que se puede mirar y cambiar del mundo al construir. */
    public interface World {
        /** Dentro de los chunks que se pueden tocar ahora. */
        boolean writable(int x, int z);

        /** Una ciudad u otra construccion: no se toca. */
        boolean protect(int x, int z);

        /** El suelo firme bajo arboles, hierba y nieve; o la superficie del agua. */
        int surface(int x, int z);

        boolean water(int x, int y, int z);

        boolean air(int x, int y, int z);

        /** Bloque entero en el que apoyarse. */
        boolean firm(int x, int y, int z);

        boolean log(int x, int y, int z);

        /** Hojas de un arbol natural. */
        boolean leaves(int x, int y, int z);

        /** Hierba, flores, nieve, enredaderas... lo que se quedaria flotando. */
        boolean loose(int x, int y, int z);

        void set(int x, int y, int z, String block);
    }

    /** Un trozo de carretera. */
    public record Segment(int road, Node a, Node b) {}

    /** Materiales de un puente: tablero, losa, barandilla, pilar y techo (o nada). */
    private record Bridge(String deck, String slab, String rail, String pier, String roof, boolean arches) {}

    private static final Bridge[] BRIDGES = {
            new Bridge("stone_bricks", "stone_brick_slab", "stone_brick_wall", "stone_bricks", null, true),
            new Bridge("spruce_planks", "spruce_slab", "spruce_fence", "spruce_log", null, false),
            new Bridge("oak_planks", "oak_slab", "oak_fence", "stripped_oak_log", "dark_oak_slab", false),
            new Bridge("mossy_stone_bricks", "mossy_stone_brick_slab", "mossy_cobblestone_wall", "mossy_cobblestone",
                    null, true),
            new Bridge("bricks", "brick_slab", "brick_wall", "bricks", null, true),
    };
    public static final int STYLES = 5;

    private static final double ROAD = 2.6D, TUNNEL = 4.7D, PORTAL = 5.8D;

    /** El punto de una carretera mas cercano a una columna. "side" dice a que mano cae. */
    private record Hit(double distance, double side, double y, double along, double depth, boolean bridge,
                       boolean tunnel, int style, boolean alongX, String outward) {}

    private static Hit hit(Segment segment, int x, int z) {
        Node a = segment.a, b = segment.b;
        double dx = b.x() - a.x(), dz = b.z() - a.z(), len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - a.x()) * dx + (z - a.z()) * dz) / len));
        double d = Math.hypot(x - a.x() - t * dx, z - a.z() - t * dz);
        boolean tunnel = a.tunnel() || b.tunnel();
        double depth = a.depth() + (b.depth() - a.depth()) * t;
        if (d > (tunnel ? depth < 2.5D ? PORTAL : TUNNEL : ROAD)) return null;
        double side = Math.signum(dx * (z - a.z()) - dz * (x - a.x()));
        Node close = t < 0.5D ? a : b;
        boolean alongX = Math.abs(dx) > Math.abs(dz);
        String outward = alongX ? side * Math.signum(dx) > 0 ? "south" : "north"
                : side * Math.signum(dz) > 0 ? "west" : "east";
        return new Hit(d, side, a.y() + (b.y() - a.y()) * t, a.along() + (b.along() - a.along()) * t, depth,
                close.bridge(), tunnel, close.style(), alongX, outward);
    }

    /**
     * Las calzadas que pasan por una columna, de abajo arriba. Donde se cruzan o se juntan varias a una
     * altura parecida se funden en una sola, para que no queden escalones.
     */
    private static List<Hit> hits(List<Segment> segments, int x, int z) {
        Map<Integer, Hit> nearest = null;
        for (Segment segment : segments) {
            if (Math.abs(segment.a.x() - x) > 9 || Math.abs(segment.a.z() - z) > 9) continue;
            Hit hit = hit(segment, x, z);
            if (hit == null) continue;
            if (nearest == null) nearest = new HashMap<>();
            Hit old = nearest.get(segment.road);
            if (old == null || hit.distance < old.distance) nearest.put(segment.road, hit);
        }
        if (nearest == null) return List.of();
        List<Hit> found = new ArrayList<>(nearest.values());
        found.sort(Comparator.comparingDouble(Hit::y).thenComparingDouble(Hit::distance));
        List<Hit> merged = new ArrayList<>();
        for (int i = 0; i < found.size(); ) {
            int end = i;
            while (end + 1 < found.size() && (found.get(end + 1).y - found.get(i).y < 4.0D
                    || !found.get(end + 1).tunnel && !found.get(i).tunnel)) end++;
            Hit best = found.get(i);
            double sum = 0, weights = 0;
            for (int k = i; k <= end; k++) {
                Hit hit = found.get(k);
                double weight = Math.pow(Math.max(0.2D, TUNNEL + 0.5D - hit.distance), 3);
                sum += hit.y * weight;
                weights += weight;
                // Manda el tunel, y si no el que pasa mas cerca
                if (hit.tunnel && !best.tunnel || hit.tunnel == best.tunnel && hit.distance < best.distance) best = hit;
            }
            merged.add(new Hit(best.distance, best.side, sum / weights, best.along, best.depth, best.bridge,
                    best.tunnel, best.style, best.alongX, best.outward));
            i = end + 1;
        }
        return merged;
    }

    private static int mix(int x, int y, int z, int of) {
        return Math.floorMod(x * 31 + z * 17 + y * 13 + x * z, of);
    }

    /** Construye lo que toca al chunk cuya esquina es (x0, z0). Devuelve si ha puesto algo. */
    public static boolean build(World world, List<Segment> segments, int x0, int z0) {
        boolean placed = false;
        // Tambien los chunks de al lado: sus arboles pueden haberse generado despues de su calzada
        for (int x = x0 - 16; x < x0 + 32; x++) {
            for (int z = z0 - 16; z < z0 + 32; z++) {
                boolean own = x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16;
                if (!world.writable(x, z) || world.protect(x, z)) continue;
                for (Hit hit : hits(segments, x, z)) {
                    if (hit.tunnel) {
                        if (own) tunnel(world, hit, x, z);
                    } else if (own) {
                        column(world, hit, x, z);
                    } else {
                        clearTrees(world, x, (int) Math.floor(hit.y), z);
                    }
                    placed |= own;
                }
            }
        }
        for (Segment segment : segments) lamp(world, segment, x0, z0, segments);
        return placed;
    }

    private static void clearTrees(World world, int x, int y, int z) {
        for (int up = y + 1; up <= y + 9; up++) {
            if (world.log(x, up, z)) fell(world, x, up, z);
            else if (up <= y + 4 && (world.leaves(x, up, z) || world.loose(x, up, z))) world.set(x, up, z, "air");
        }
    }

    /** Tala el arbol entero: troncos unidos y las hojas que cuelgan de ellos. */
    static void fell(World world, int x, int y, int z) {
        ArrayDeque<int[]> open = new ArrayDeque<>();
        Set<List<Integer>> seen = new HashSet<>();
        open.add(new int[] {x, y, z, 0});
        seen.add(List.of(x, y, z));
        int budget = 700;
        while (!open.isEmpty() && budget-- > 0) {
            int[] at = open.poll();
            boolean trunk = world.log(at[0], at[1], at[2]);
            world.set(at[0], at[1], at[2], "air");
            // Desde un tronco se salta tambien en diagonal; las hojas, hasta cuatro de distancia
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int px = at[0] + dx, py = at[1] + dy, pz = at[2] + dz;
                        int steps = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                        if (steps == 0 || !world.writable(px, pz) || world.protect(px, pz)) continue;
                        boolean log = world.log(px, py, pz);
                        boolean follow = log ? trunk : steps == 1 && at[3] < 4 && (world.leaves(px, py, pz)
                                || world.loose(px, py, pz));
                        if (follow && seen.add(List.of(px, py, pz))) {
                            open.add(new int[] {px, py, pz, log ? 0 : at[3] + 1});
                        }
                    }
                }
            }
        }
    }

    private static void column(World world, Hit hit, int x, int z) {
        int ground = world.surface(x, z);
        boolean edge = hit.distance > 1.7D;
        boolean water = world.water(x, ground, z);
        boolean bridge = water || hit.bridge && ground < (int) Math.floor(hit.y) - 1;
        // Se arrima al suelo real, como mucho medio bloque para no crear escalones entre vecinos
        double snap = ground + 0.25D - hit.y;
        double level = bridge || Math.abs(snap) > 1.5D ? hit.y : hit.y + Math.max(-0.25D, Math.min(0.25D, snap));
        int y = (int) Math.floor(level);
        boolean half = level - y >= 0.5D;
        clearTrees(world, x, y, z);
        for (int up = y + 1; up <= Math.max(y + 5, ground + 2); up++) {
            if (!world.air(x, up, z) && !world.water(x, up, z)) {
                if (world.log(x, up, z)) fell(world, x, up, z);
                else world.set(x, up, z, "air");
            }
        }
        // Nada colgando de lo que se ha quitado
        for (int up = Math.max(y + 6, ground + 3); up <= y + 12; up++) {
            if (world.loose(x, up, z) || world.leaves(x, up, z)) world.set(x, up, z, "air");
        }
        if (bridge) {
            bridge(world, hit, x, y, z, half, edge);
            return;
        }
        // Terraplen donde el terreno queda por debajo
        for (int fill = ground + 1; fill < y; fill++) {
            world.set(x, fill, z, edge || y - ground > 3 ? "cobblestone" : "dirt");
        }
        int mix = mix(x, 0, z, 11);
        String paving = edge ? mix < 5 ? "cobblestone" : mix < 8 ? "andesite" : "mossy_cobblestone"
                : mix < 6 ? "dirt_path" : mix < 9 ? "gravel" : "cobblestone";
        // La grava sin apoyo caeria, y el sendero bajo una losa se volveria tierra
        if (paving.equals("gravel") && !world.firm(x, y - 1, z) || half && paving.equals("dirt_path")) {
            paving = "cobblestone";
        }
        world.set(x, y, z, paving);
        if (half) world.set(x, y + 1, z, mix < 3 ? "mossy_cobblestone_slab" : "cobblestone_slab");
    }

    private static void bridge(World world, Hit hit, int x, int y, int z, boolean half, boolean edge) {
        Bridge kind = BRIDGES[hit.style];
        world.set(x, y, z, kind.deck);
        if (half && !edge) world.set(x, y + 1, z, kind.slab);
        double pier = hit.along % 9.0D;
        boolean onPier = pier < 1.6D;
        // Pilares hasta el lecho y arcos que arrancan de ellos
        if (onPier) {
            for (int down = y - 1; down > y - 24; down--) {
                if (!world.water(x, down, z) && !world.air(x, down, z) && !world.loose(x, down, z)) break;
                world.set(x, down, z, kind.pier);
            }
        } else if (kind.arches && (pier < 2.8D || pier > 7.8D) && world.air(x, y - 1, z)) {
            world.set(x, y - 1, z, kind.pier);
        }
        if (edge) {
            world.set(x, y + 1, z, half ? kind.deck : kind.rail);
            if (half) world.set(x, y + 2, z, kind.rail);
            int top = half ? y + 2 : y + 1;
            if (kind.roof != null && hit.along % 4.0D < 1.4D) {
                for (int up = top + 1; up <= y + 4; up++) world.set(x, up, z, kind.rail);
            } else if (kind.roof == null && onPier) {
                world.set(x, top + 1, z, "lantern");
            }
        }
        if (kind.roof != null) {
            world.set(x, y + 5, z, kind.roof);
            if (hit.distance < 1.0D) {
                world.set(x, y + 5, z, kind.deck);
                world.set(x, y + 6, z, kind.roof);
                if (hit.along % 8.0D < 1.4D && hit.distance < 0.6D) world.set(x, y + 4, z, "lantern[hanging=true]");
            }
        }
    }

    private static String masonry(int x, int y, int z) {
        int mix = mix(x, y, z, 13);
        return mix < 3 ? "mossy_stone_bricks" : mix < 5 ? "cracked_stone_bricks" : mix < 6 ? "cobblestone"
                : "stone_bricks";
    }

    /**
     * El tunel: pasillo de cinco con arcos de madera y faroles cada seis bloques, jardineras entre ellos
     * y boca escalonada de ladrillo con pilares.
     */
    private static void tunnel(World world, Hit hit, int x, int z) {
        int y = (int) Math.floor(hit.y);
        double d = hit.distance, phase = hit.along % 6.0D;
        boolean portal = hit.depth < 2.5D, arch = phase < 1.3D;
        if (d > TUNNEL) {
            // Escalon exterior de la boca, y a un lado la chimenea
            for (int up = 0; up <= 3; up++) world.set(x, y + up, z, up == 3 ? "stone_brick_slab" : "deepslate_bricks");
            if (hit.side > 0 && hit.depth >= 1.0D && hit.depth < 2.0D && d < 5.6D) {
                for (int up = 0; up <= 8; up++) world.set(x, y + up, z, up < 7 ? "cobblestone" : "mossy_cobblestone");
                world.set(x, y + 9, z, "campfire");
            }
            return;
        }
        if (!world.firm(x, y - 1, z)) world.set(x, y - 1, z, "cobblestone");
        if (d > 3.5D) {
            for (int up = 0; up <= 5; up++) {
                String block = portal ? "deepslate_bricks" : masonry(x, y + up, z);
                if (portal && hit.depth < 1.2D && up > 0 && up < 5) block = "stripped_spruce_log[axis=y]";
                world.set(x, y + up, z, block);
            }
        } else {
            int mix = mix(x, 0, z, 12);
            boolean side = d > 2.5D;
            world.set(x, y, z, side ? mix < 5 ? "moss_block" : mix < 9 ? "mossy_cobblestone" : "cobblestone"
                    : mix < 6 ? "cobblestone" : mix < 8 ? "andesite" : mix < 10 ? "gravel" : "mossy_cobblestone");
            for (int up = 1; up <= 4; up++) world.set(x, y + up, z, "air");
            world.set(x, y + 5, z, portal ? "deepslate_bricks" : masonry(x, y + 5, z));
            if (arch) {
                if (side) {
                    for (int up = 1; up <= 3; up++) world.set(x, y + up, z, "stripped_spruce_log[axis=y]");
                    world.set(x, y + 4, z, "spruce_planks");
                } else {
                    world.set(x, y + 4, z, "stripped_spruce_log[axis=" + (hit.alongX ? "z" : "x") + "]");
                    // Tornapuntas junto a los pilares y faroles colgando de la viga
                    if (d > 1.5D) world.set(x, y + 3, z, "spruce_stairs[half=top,facing=" + hit.outward + "]");
                    else if (d > 0.6D) world.set(x, y + 3, z, "lantern[hanging=true]");
                }
            } else if (side) {
                if (phase >= 3.0D && phase < 4.2D) {
                    // Jardinera
                    world.set(x, y + 1, z, "barrel[facing=up]");
                    String[] plants = {"flowering_azalea_leaves[persistent=true]", "potted_cornflower",
                            "potted_allium", "potted_oxeye_daisy", "potted_fern"};
                    world.set(x, y + 2, z, plants[mix(x, 1, z, plants.length)]);
                } else if (mix(x, 2, z, 5) < 2) {
                    // Follaje colgando del techo
                    world.set(x, y + 4, z, "azalea_leaves[persistent=true]");
                }
            }
        }
        if (portal) {
            // El remate escalonado sobre la boca
            world.set(x, y + 6, z, "deepslate_bricks");
            world.set(x, y + 7, z, d <= 3.5D ? "stone_bricks" : "stone_brick_slab");
            if (d <= 2.0D) world.set(x, y + 8, z, "stone_brick_slab");
            if (hit.depth < 1.2D && d > 2.5D && d <= 3.5D && !arch) world.set(x, y + 4, z, "lantern[hanging=true]");
        }
    }

    /** Un farol cada veintiocho bloques, a un lado del camino. */
    private static void lamp(World world, Segment segment, int x0, int z0, List<Segment> segments) {
        Node a = segment.a, b = segment.b;
        if (a.bridge() || b.bridge() || a.tunnel() || b.tunnel()
                || Math.floor(a.along() / 28.0D) == Math.floor(b.along() / 28.0D)) return;
        double dx = b.x() - a.x(), dz = b.z() - a.z(), length = Math.max(0.1D, Math.hypot(dx, dz));
        int x = (int) Math.round(a.x() - dz / length * 3.6D), z = (int) Math.round(a.z() + dx / length * 3.6D);
        if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16 || world.protect(x, z) || !hits(segments, x, z).isEmpty()) {
            return;
        }
        int y = world.surface(x, z);
        if (world.water(x, y, z) || Math.abs(y - a.y()) > 3) return;
        clearTrees(world, x, y, z);
        world.set(x, y, z, "cobblestone");
        world.set(x, y + 1, z, "cobblestone_wall");
        world.set(x, y + 2, z, "spruce_fence");
        world.set(x, y + 3, z, "lantern");
    }
}
