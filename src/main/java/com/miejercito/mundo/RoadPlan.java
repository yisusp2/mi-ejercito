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

    /** Un punto del trazado. */
    public record Node(double x, double z, double y, boolean bridge, boolean tunnel, int style, double along) {}

    /**
     * Un tunel recto y llano: la primera boca esta en (x, z), avanza en (dx, dz) "length" bloques y "y" es
     * la altura de su suelo.
     */
    public record Tunnel(int x, int z, int dx, int dz, int length, int y) {}

    /**
     * Un punto de paso; "tunnel" si desde el hasta el siguiente se va en linea recta bajo la montana, y
     * "gorge" si se va en linea recta por encima de un barranco.
     */
    public record Way(int x, int z, boolean tunnel, boolean gorge) {
        public Way(int x, int z, boolean tunnel) { this(x, z, tunnel, false); }

        boolean straight() { return tunnel || gorge; }
    }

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

        /** Ultimo bloque de agua en ese punto, o un numero muy bajo si esta seco. */
        default int water(int x, int z) { return height(x, z) < sea() ? sea() : DRY; }

        /** Agua demasiado honda para vadearla con un puente corriente. */
        default boolean deep(int x, int z) { return !river(x, z) && rough(x, z) < sea() - 3; }

        /** Cada cuantos puntos del trazado se mide el terreno: 1 si medir es barato. */
        default int stride() { return 4; }
    }

    private static final int DRY = -9999;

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
    public static final int DETOUR = 224;

    /** El recorrido completo de puerta a puerta entre dos ciudades, o null si no hay por donde. */
    public static List<Way> connect(Terrain terrain, City a, City b, List<City> avoid, Set<Long> used) {
        int leave = side(a, b), arrive = side(b, a);
        // De la puerta se sale recto hasta dejar atras los campos
        int[] out = gate(a, leave, a.fields() + 16), in = gate(b, arrive, b.fields() + 16);
        // Si el recorrido pide un puente larguisimo, se vetan esas celdas y se busca otro
        Set<Long> banned = new HashSet<>();
        List<Way> found = null;
        for (int attempt = 0; attempt < 6 && found == null; attempt++) {
            Set<Long> mine = new HashSet<>(used);
            found = search(terrain, out, in, avoid, mine, true, banned);
            // Antes que dejar una ciudad aislada, se admite aguas hondas y pasar junto a construcciones
            if (found == null) found = search(terrain, out, in, avoid, mine, false, banned);
            if (found == null) return null;
            if (longWater(terrain, found, banned)) found = null;
            else used.addAll(mine);
        }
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
            if (!crowded || point.straight() || found.get(i - 1).straight()) way.add(point);
        }
        way.add(new Way(in[0], in[1], false));
        way.add(new Way(last[0], last[1], false));
        return way;
    }

    /** El puente mas largo que se admite: un rio ancho, nunca un brazo de mar. */
    private static final int BRIDGE = 144;

    private static boolean longWater(Terrain terrain, List<Way> way, Set<Long> banned) {
        List<Long> run = new ArrayList<>();
        double wet = 0;
        boolean found = false;
        for (int i = 0; i + 1 < way.size(); i++) {
            Way a = way.get(i), b = way.get(i + 1);
            double length = Math.hypot(b.x - a.x, b.z - a.z);
            int steps = Math.max(1, (int) (length / 8));
            for (int s = 0; s < steps; s++) {
                int x = a.x + (b.x - a.x) * s / steps, z = a.z + (b.z - a.z) * s / steps;
                if (!a.tunnel && terrain.water(x, z) > terrain.height(x, z)) {
                    wet += length / steps;
                    run.add(cell(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL)));
                    if (wet > BRIDGE) {
                        banned.addAll(run);
                        found = true;
                    }
                } else {
                    wet = 0;
                    run.clear();
                }
            }
        }
        return found;
    }

    private static long cell(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    private static int centre(int cell) { return cell * CELL + CELL / 2; }

    private record Step(long cell, double cost, double estimate) {}

    private record Link(long parent, boolean tunnel, boolean gorge) {}

    /**
     * El camino mas comodo entre dos puntos en una rejilla de 32 bloques, o null si no hay forma.
     *
     * @param used celdas por las que ya pasa otra carretera: se aprovechan en vez de abrir otra al lado.
     *             Se anaden las de este camino.
     */
    public static List<Way> search(Terrain terrain, int[] start, int[] goal, List<City> avoid, Set<Long> used,
                                   boolean strict, Set<Long> banned) {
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
        while (!open.isEmpty() && closed.size() < 6000) {
            Step step = open.poll();
            if (!closed.add(step.cell)) continue;
            int cx = (int) (step.cell >> 32), cz = (int) step.cell;
            if (step.cell == last) {
                LinkedList<Way> path = new LinkedList<>();
                boolean tunnel = false, gorge = false;
                long at = step.cell;
                while (true) {
                    path.addFirst(new Way(centre((int) (at >> 32)), centre((int) at), tunnel, gorge));
                    used.add(at);
                    Link link = links.get(at);
                    if (link == null) break;
                    if (link.tunnel || link.gorge) {
                        // Tambien las de dentro del tunel: otra carretera lo aprovechara en vez de abrir otro
                        int ax = (int) (at >> 32), az = (int) at, bx = (int) (link.parent >> 32), bz = (int) link.parent;
                        int steps = Math.max(Math.abs(ax - bx), Math.abs(az - bz));
                        for (int k = 1; k < steps; k++) used.add(cell(ax + (bx - ax) * k / steps, az + (bz - az) * k / steps));
                    }
                    tunnel = link.tunnel;
                    gorge = link.gorge;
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
                    // k = 1 es un paso normal; mas largos, un tunel recto (nunca en diagonal)
                    for (int k = 1; k <= (i == 0 || j == 0 ? 12 : 1); k++) {
                        int nx = cx + i * k, nz = cz + j * k;
                        if (nx < lowX || nx > highX || nz < lowZ || nz > highZ) break;
                        long next = cell(nx, nz);
                        int px = centre(nx), pz = centre(nz);
                        boolean end = next == last || next == first;
                        if (!end && !passable.computeIfAbsent(next, key -> free(terrain, avoid, px, pz, strict))) {
                            continue;
                        }
                        if (closed.contains(next) || !end && banned.contains(next)) continue;
                        // Tampoco se cuela entre dos celdas por encima de algo
                        if (k == 1 && (inCity(avoid, (hx + px) / 2, (hz + pz) / 2, 8) && !end && step.cell != first
                                || strict && terrain.blocked((hx + px) / 2, (hz + pz) / 2))) continue;
                        int there = terrain.rough(px, pz);
                        double length = Math.hypot(i, j) * CELL * k, weight;
                        // Un barranco hondo se salva de borde a borde con un puente de madera
                        boolean gorge = k <= 5 && (i == 0 || j == 0) && !end && step.cell != first
                                && gorge(terrain, avoid, hx, hz, px, pz);
                        if (gorge) {
                            weight = 1.3D + 24.0D / length;
                        } else if (k == 1) {
                            boolean river = terrain.river(px, pz), deep = deep(terrain, px, pz);
                            // Lagos y brazos de mar no se cruzan: solo lo que salva un puente
                            if (strict && deep && deepHere && !end) continue;
                            double climb = Math.abs(there - here);
                            weight = 1.0D + climb * climb / 40.0D + (river ? 3.0D : deep ? 9.0D : 0.0D);
                        } else {
                            if (Math.abs(there - here) > 12 || deepHere
                                    || !mountain(terrain, avoid, cx, cz, i, j, k, Math.max(here, there))) continue;
                            weight = 1.15D;
                        }
                        if (used.contains(next)) weight *= k > 1 && used.contains(step.cell) ? 0.3D : 0.55D;
                        double cost = step.cost + length * weight;
                        if (cost >= costs.getOrDefault(next, Double.MAX_VALUE)) continue;
                        costs.put(next, cost);
                        links.put(next, new Link(step.cell, k > 1 && !gorge, gorge));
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
        return terrain.deep(x, z);
    }

    /** Si entre las dos bocas hay una montana grande de verdad. */
    private static boolean mountain(Terrain terrain, List<City> avoid, int cx, int cz, int i, int j, int k, int base) {
        int top = Integer.MIN_VALUE;
        for (int n = 1; n < k; n++) {
            int x = centre(cx + i * n), z = centre(cz + j * n), height = terrain.rough(x, z);
            if (height < base + 8 || inCity(avoid, x, z, 8) || terrain.blocked(x, z)) return false;
            top = Math.max(top, height);
        }
        return top >= base + 20;
    }

    /** Si entre esos dos puntos, casi a la misma altura, el suelo se hunde de golpe. */
    private static boolean gorge(Terrain terrain, List<City> avoid, int ax, int az, int bx, int bz) {
        int a = terrain.rough(ax, az), b = terrain.rough(bx, bz), base = Math.min(a, b);
        if (Math.abs(a - b) > 9) return false;
        int steps = Math.max(Math.abs(bx - ax), Math.abs(bz - az)) / 4, low = base, hollow = 0;
        for (int i = 1; i < steps; i++) {
            int x = ax + (bx - ax) * i / steps, z = az + (bz - az) * i / steps, height = terrain.rough(x, z);
            if (height > base + 3 || terrain.ocean(x, z)) return false;
            low = Math.min(low, height);
            if (height >= base - 2) continue;
            // Un trecho llano antes y despues, para entrar de frente y no doblando por entre los postes
            if (i <= 2 || i >= steps - 2) return false;
            hollow++;
        }
        // Hondo de verdad para lo ancho que es: un valle abierto se baja y se sube
        if (hollow < 3 || base - low < Math.max(Spans.DEEP, hollow * 4 * 0.33D)) return false;
        for (int i = 0; i <= steps; i += 4) {
            int x = ax + (bx - ax) * i / steps, z = az + (bz - az) * i / steps;
            if (terrain.blocked(x, z) || inCity(avoid, x, z, 8)) return false;
        }
        return true;
    }

    // ---------- Alturas ----------

    /** Medio bloque por bloque avanzado: se sube andando, sin saltar. */
    private static final double SLOPE = 0.45D;
    /** Lo que tiene que sobresalir el terreno para que ahi asome la boca, y para que merezca tunel. */
    private static final int MOUTH = 4, COVER = 10;

    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5D * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - 3 * c + d - a) * t * t * t);
    }

    /** Arrima el punto a una carretera anterior si pasa cerca, para que haya una sola y no dos a la par. */
    private static void merge(double[] point, List<Node[]> before) {
        double best = 14.0D, qx = 0, qz = 0;
        for (Node[] other : before) {
            for (int k = 0; k + 1 < other.length; k++) {
                Node a = other[k], b = other[k + 1];
                if (Math.abs(a.x() - point[0]) > 17 || Math.abs(a.z() - point[1]) > 17) continue;
                double dx = b.x() - a.x(), dz = b.z() - a.z(), len = dx * dx + dz * dz;
                double t = len == 0 ? 0
                        : Math.max(0, Math.min(1, ((point[0] - a.x()) * dx + (point[1] - a.z()) * dz) / len));
                double d = Math.hypot(point[0] - a.x() - t * dx, point[1] - a.z() - t * dz);
                if (d < best) {
                    best = d;
                    qx = a.x() + t * dx;
                    qz = a.z() + t * dz;
                }
            }
        }
        if (best >= 14.0D) return;
        double weight = Math.min(1.0D, (14.0D - best) / 8.0D);
        point[0] += (qx - point[0]) * weight;
        point[1] += (qz - point[1]) * weight;
    }

    /** El trazado definitivo: curvas suaves, pegado al terreno, con sus puentes y tuneles. */
    public static Node[] plot(Terrain terrain, List<Way> way, List<City> ends, int styles,
                              List<Node[]> before) {
        List<double[]> points = new ArrayList<>();
        List<int[]> bores = new ArrayList<>(), gaps = new ArrayList<>();
        for (int i = 0; i + 1 < way.size(); i++) {
            Way p0 = way.get(Math.max(0, i - 1)), p1 = way.get(i), p2 = way.get(i + 1),
                    p3 = way.get(Math.min(way.size() - 1, i + 2));
            double span = Math.hypot(p2.x - p1.x, p2.z - p1.z);
            int steps = Math.max(1, (int) Math.ceil(span / 2.0D));
            if (p1.straight()) (p1.tunnel ? bores : gaps).add(new int[] {points.size(), points.size() + steps});
            for (int s = 0; s < steps; s++) {
                double t = s / (double) steps;
                points.add(p1.straight() ? new double[] {p1.x + (p2.x - p1.x) * t, p1.z + (p2.z - p1.z) * t}
                        : new double[] {spline(p0.x, p1.x, p2.x, p3.x, t), spline(p0.z, p1.z, p2.z, p3.z, t)});
            }
        }
        points.add(new double[] {way.get(way.size() - 1).x, way.get(way.size() - 1).z});

        int n = points.size(), sea = terrain.sea();
        boolean[] straight = new boolean[n];
        for (int[] bore : bores) Arrays.fill(straight, bore[0], Math.min(n, bore[1] + 1), true);
        for (int[] gap : gaps) Arrays.fill(straight, gap[0], Math.min(n, gap[1] + 1), true);
        for (int i = 2; i < n - 2; i++) if (!straight[i]) merge(points.get(i), before);

        double[] ground = new double[n], along = new double[n];
        // Si medir es caro, uno de cada cuatro puntos (unos 8 bloques) y el resto se interpola
        int stride = terrain.stride();
        double[] pool = new double[n];
        Arrays.fill(pool, DRY);
        for (int i = 0; i < n; i += stride) ground[i] = height(terrain, points.get(i));
        ground[n - 1] = height(terrain, points.get(n - 1));
        for (int i = 0; i < n; i++) {
            if (i % stride != 0 && i != n - 1) {
                int low = i - i % stride, high = Math.min(n - 1, low + stride);
                ground[i] = ground[low] + (ground[high] - ground[low]) * (i - low) / (high - low);
            }
        }
        boolean[] water = new boolean[n];
        for (int i = 0; i < n; i++) {
            double level = stride > 1 ? sea : terrain.water((int) Math.round(points.get(i)[0]), (int) Math.round(points.get(i)[1]));
            if (ground[i] >= level - 0.5D) continue;
            water[i] = !straight[i];
            pool[i] = level;
            // Para las cuestas cuenta la superficie del agua, no el fondo
            ground[i] = level;
        }
        // Dos brazos de agua muy juntos se cruzan con un solo puente
        for (int i = 0, last = -100; i < n; i++) {
            if (!water[i]) continue;
            if (i - last > 1 && i - last <= 10) Arrays.fill(water, last + 1, i, true);
            last = i;
        }
        // Los puentes van rectos de orilla a orilla
        List<int[]> spans = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (!water[i]) continue;
            int end = i;
            while (end + 1 < n && water[end + 1]) end++;
            int a = Math.max(0, i - 3), b = Math.min(n - 1, end + 3);
            // Un solo tablero, por encima del agua mas alta que cruza
            double top = DRY;
            for (int k = i; k <= end; k++) top = Math.max(top, pool[k]);
            Arrays.fill(pool, a, b + 1, top);
            double[] from = points.get(a).clone(), to = points.get(b).clone();
            // Un puente larguisimo no se construye
            if (Math.hypot(to[0] - from[0], to[1] - from[1]) > BRIDGE + 48) return new Node[0];
            if (florid(terrain, points, ground, straight, top, a, b, from, to, ends, before)) spans.add(new int[] {a, b});
            for (int k = a; k <= b; k++) {
                double t = (k - a) / (double) Math.max(1, b - a);
                points.set(k, new double[] {from[0] + (to[0] - from[0]) * t, from[1] + (to[1] - from[1]) * t});
            }
            i = end;
        }
        for (int i = 1; i < n; i++) {
            along[i] = along[i - 1] + Math.hypot(points.get(i)[0] - points.get(i - 1)[0],
                    points.get(i)[1] - points.get(i - 1)[1]);
        }

        // Entre excavar en las cuestas y levantarse en las hondonadas, a medias y sin pasarse de pendiente
        double[] smooth = new double[n];
        for (int i = 0; i < n; i++) {
            double sum = 0;
            int count = 0;
            for (int j = Math.max(0, i - 5); j <= Math.min(n - 1, i + 5); j++, count++) sum += ground[j];
            smooth[i] = sum / count;
        }
        double[] low = smooth.clone(), high = smooth.clone();
        for (int i = 1; i < n; i++) {
            low[i] = Math.min(low[i], low[i - 1] + SLOPE * (along[i] - along[i - 1]));
            high[i] = Math.max(high[i], high[i - 1] - SLOPE * (along[i] - along[i - 1]));
        }
        for (int i = n - 2; i >= 0; i--) {
            low[i] = Math.min(low[i], low[i + 1] + SLOPE * (along[i + 1] - along[i]));
            high[i] = Math.max(high[i], high[i + 1] - SLOPE * (along[i + 1] - along[i]));
        }
        double[] y = new double[n];
        // Nunca por debajo del nivel del agua: se inundaria
        for (int i = 0; i < n; i++) {
            double wet = sea;
            for (int j = Math.max(0, i - 5); j <= Math.min(n - 1, i + 5); j++) wet = Math.max(wet, pool[j]);
            y[i] = Math.max(wet + 1.0D, low[i] * 0.8D + high[i] * 0.2D);
        }

        boolean[] fixed = new boolean[n];
        // Junto a una ciudad el terreno se iguala a ella: alli la calzada va a su altura
        for (City city : ends) {
            for (int i = 0; i < n; i++) {
                if (city.contains((int) points.get(i)[0], (int) points.get(i)[1], city.box() + 4)) {
                    fixed[i] = true;
                    y[i] = city.y;
                    water[i] = false;
                }
            }
        }
        for (int i = 0; i < n; i++) {
            if (water[i]) {
                y[i] = pool[i] + 2.0D;
                fixed[i] = true;
            }
        }
        // Los floridos arrancan de la orilla, no de la misma agua: asi el ojo queda alto
        int[] special = new int[n];
        for (int[] span : spans) {
            int a = span[0], b = span[1];
            double level = Math.max(pool[a] + 4, Math.min(pool[a] + 6, Math.round(Math.min(ground[a - 2], ground[b + 2]))));
            for (int i = a; i <= b; i++) {
                y[i] = level;
                fixed[i] = true;
                water[i] = true;
            }
        }
        // Los de madera, llanos de borde a borde del barranco
        for (int[] gap : gaps) {
            int a = gap[0], b = Math.min(n - 1, gap[1]);
            double least = sea + 1.0D, most = 1000.0D;
            for (int i = 0; i < n; i++) {
                if (!fixed[i] || i > a && i < b) continue;
                double room = SLOPE * Math.max(0, (i <= a ? along[a] - along[i] : along[i] - along[b]) - 6);
                least = Math.max(least, y[i] - room);
                most = Math.min(most, y[i] + room);
            }
            double floor = Math.round(Math.min(ground[a], ground[b]));
            // El que ya cruza por aqui manda
            double[] middle = points.get((a + b) / 2);
            for (Node[] other : before) {
                for (Node node : other) if (node.style() == Spans.TIMBER && node.bridge() && Math.hypot(node.x() - middle[0], node.z() - middle[1]) < 2) floor = node.y();
            }
            if (least > most + 1) continue;
            floor = Math.max(least, Math.min(most, floor));
            int first = -1, last = -1;
            double deep = 0;
            for (int i = a; i <= b; i++) {
                deep = Math.max(deep, floor - ground[i]);
                if (ground[i] >= floor - 1.5D) continue;
                if (first < 0) first = i;
                last = i;
            }
            if (first < 0 || deep < Spans.DEEP - 8) continue;
            first = Math.max(0, first - 1);
            last = Math.min(n - 1, last + 1);
            for (int i = Math.max(0, first - 3); i <= Math.min(n - 1, last + 3); i++) {
                y[i] = Math.round(floor);
                fixed[i] = true;
            }
            Arrays.fill(special, first, last + 1, Spans.TIMBER);
        }
        // Donde coincide con una carretera anterior va a su misma altura: asi los cruces quedan lisos
        boolean[] borrowed = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (fixed[i]) continue;
            double best = 3.5D;
            for (Node[] other : before) {
                for (Node node : other) {
                    if (Math.abs(node.x() - points.get(i)[0]) >= best) continue;
                    double d = Math.hypot(node.x() - points.get(i)[0], node.z() - points.get(i)[1]);
                    if (d < best) {
                        best = d;
                        y[i] = node.y();
                        fixed[i] = true;
                        borrowed[i] = true;
                    }
                }
            }
        }
        // Los tuneles: un unico suelo llano, de donde la montana tapa de sobra hasta donde deja de taparlo
        boolean[] tunnel = new boolean[n];
        for (int[] bore : bores) {
            int a = bore[0], b = Math.min(n - 1, bore[1]);
            // Que desde los puentes y ciudades cercanos se llegue a la boca sin un escalon
            double least = sea + 1.0D, most = 1000.0D;
            for (int i = 0; i < n; i++) {
                if (!fixed[i] || borrowed[i] || i > a && i < b) continue;
                double room = SLOPE * Math.max(0, (i <= a ? along[a] - along[i] : along[i] - along[b]) - 12);
                least = Math.max(least, y[i] - room);
                most = Math.min(most, y[i] + room);
            }
            if (least > most + 1) continue;
            int floor = (int) Math.round(Math.max(least, Math.min(most, Math.min(ground[a], ground[b]))));
            int first = -1, last = -1;
            double top = 0;
            for (int i = a; i <= b; i++) {
                top = Math.max(top, ground[i] - floor);
                if (ground[i] >= floor + MOUTH) {
                    if (first < 0) first = i;
                    last = i;
                }
            }
            if (first < 0 || top < COVER || along[last] - along[first] < 32.0D) continue;
            Arrays.fill(tunnel, first, last + 1, true);
            int start = Math.max(0, first - 5), stop = Math.min(n - 1, last + 5);
            for (int i = start; i <= stop; i++) {
                if (water[i]) continue;
                y[i] = floor;
                fixed[i] = true;
                borrowed[i] = false;
            }
            // Las alturas tomadas de otra carretera que obligarian a un escalon junto al tunel se sueltan
            for (int i = 0; i < n; i++) {
                if (borrowed[i] && Math.min(Math.abs(along[i] - along[start]), Math.abs(along[i] - along[stop]))
                        < Math.abs(y[i] - floor) / SLOPE + 3) {
                    fixed[i] = false;
                }
            }
        }
        // Rampas hasta todas esas alturas fijas
        ramp(y, along, fixed);
        for (int i = 0; i < n; i++) {
            if (tunnel[i] || pool[i] <= DRY || y[i] > pool[i] + 2.0D) continue;
            y[i] = pool[i] + 2.0D;
            water[i] = true;
        }
        // Si dos alturas fijas no casan (dos puentes seguidos a distinto nivel), se levanta la mas baja
        for (int i = 1; i < n; i++) {
            if (!tunnel[i]) y[i] = Math.max(y[i], y[i - 1] - SLOPE * (along[i] - along[i - 1]));
        }
        for (int i = n - 2; i >= 0; i--) {
            if (!tunnel[i]) y[i] = Math.max(y[i], y[i + 1] - SLOPE * (along[i + 1] - along[i]));
        }

        // El puente sigue hasta donde la calzada llega al suelo: junto a una ciudad en alto, un buen trecho
        boolean[] deck = water.clone();
        for (int i = 0; i < n; i++) deck[i] |= special[i] > 0;
        for (int i = 1; i < n; i++) deck[i] |= deck[i - 1] && !tunnel[i] && y[i] - ground[i] > 3.0D;
        for (int i = n - 2; i >= 0; i--) deck[i] |= deck[i + 1] && !tunnel[i] && y[i] - ground[i] > 3.0D;

        // Los floridos que al final han quedado como se queria: llanos y sin calzada en alto a los lados
        for (int[] span : spans) {
            int a = span[0], b = span[1];
            boolean good = !deck[a - 2] && !deck[b + 2];
            for (int i = a; i <= b; i++) good &= Math.abs(y[i] - y[a]) < 0.05D && !tunnel[i];
            if (!good) continue;
            for (int i = a; i <= b; i++) {
                y[i] += Spans.rise(along[i] - along[a], along[b] - along[a]);
                special[i] = Spans.FLORID;
            }
        }

        Node[] nodes = new Node[n];
        int style = 0;
        boolean onBridge = false;
        for (int i = 0; i < n; i++) {
            boolean bridge = deck[i] || i > 0 && deck[i - 1] || i + 1 < n && deck[i + 1];
            if (bridge && !onBridge) {
                style = Math.floorMod((int) points.get(i)[0] * 31 + (int) points.get(i)[1], styles);
            }
            onBridge = bridge;
            // Junto a uno de los especiales la calzada es camino normal hasta su mismo borde
            boolean beside = special[i] == 0 && !deck[i] && (i > 0 && special[i - 1] > 0 || i + 1 < n && special[i + 1] > 0);
            int by = 0;
            for (int j = Math.max(0, i - 6); j <= Math.min(n - 1, i + 6); j++) by = Math.max(by, special[j]);
            nodes[i] = new Node(points.get(i)[0], points.get(i)[1], y[i], bridge && !beside, tunnel[i],
                    special[i] > 0 ? special[i] : bridge && !beside ? style : by, along[i]);
        }
        return nodes;
    }

    /**
     * Si entre esas dos orillas va un puente florido. Entonces lo pone a una linea de bloques (moviendo un
     * poco "from" y "to"), que es como lucen sus arcos, y dobla el camino hacia el.
     */
    private static boolean florid(Terrain terrain, List<double[]> points, double[] ground, boolean[] straight, double pool,
                                  int a, int b, double[] from, double[] to, List<City> ends, List<Node[]> before) {
        int n = points.size();
        if (a < 12 || b > n - 13) return false;
        double dx = to[0] - from[0], dz = to[1] - from[1], mx = (from[0] + to[0]) / 2, mz = (from[1] + to[1]) / 2;
        boolean alongX = Math.abs(dx) > Math.abs(dz);
        double length = Math.max(Math.abs(dx), Math.abs(dz)), skew = Math.min(Math.abs(dx), Math.abs(dz));
        if (length < Spans.SHORT || length > Spans.LONG || skew > length * 0.8D || skew > 20) return false;
        for (int i = a - 12; i <= b + 12; i++) {
            if (straight[i]) return false;
            for (City city : ends) if (city.contains((int) points.get(i)[0], (int) points.get(i)[1], city.box() + 10)) return false;
        }
        for (Node[] other : before) {
            for (Node node : other) if (Math.hypot(node.x() - mx, node.z() - mz) < length / 2 + 14) return false;
        }
        double[] p = {alongX ? from[0] : Math.round(mx), alongX ? Math.round(mz) : from[1]},
                q = {alongX ? to[0] : Math.round(mx), alongX ? Math.round(mz) : to[1]};
        double ux = alongX ? Math.signum(dx) : 0, uz = alongX ? 0 : Math.signum(dz);
        // Que las dos orillas nuevas sean tierra, y ni mas bajas que el agua ni un risco
        for (int out = 0; out <= 6; out += 3) {
            for (int l = -3; l <= 3; l += 3) {
                for (double[] at : new double[][] {{p[0] - ux * out - uz * l, p[1] - uz * out + ux * l}, {q[0] + ux * out - uz * l, q[1] + uz * out + ux * l}}) {
                    int x = (int) Math.round(at[0]), z = (int) Math.round(at[1]), height = terrain.height(x, z);
                    if (terrain.water(x, z) > height || height < pool || height > pool + 11) return false;
                }
            }
        }
        for (int side = 0; side < 2; side++) {
            double[] old = side == 0 ? from : to, now = side == 0 ? p : q;
            double sx = now[0] - old[0], sz = now[1] - old[1];
            for (int k = 1; k <= 11; k++) {
                int i = side == 0 ? a - k : b + k;
                double w = 1 - k / 12.0D;
                w = w * w * (3 - 2 * w);
                double[] point = points.get(i);
                points.set(i, new double[] {point[0] + sx * w, point[1] + sz * w});
                ground[i] = Math.max(pool, height(terrain, points.get(i)));
            }
        }
        System.arraycopy(p, 0, from, 0, 2);
        System.arraycopy(q, 0, to, 0, 2);
        return true;
    }

    /** Los tuneles de un recorrido. */
    public static List<Tunnel> tunnels(Node[] route) {
        List<Tunnel> found = new ArrayList<>();
        for (int i = 0; i < route.length; i++) {
            if (!route[i].tunnel()) continue;
            int end = i;
            while (end + 1 < route.length && route[end + 1].tunnel()) end++;
            Node a = route[i], b = route[end];
            int dx = (int) Math.round(b.x() - a.x()), dz = (int) Math.round(b.z() - a.z());
            if (dx != 0 || dz != 0) {
                found.add(new Tunnel((int) Math.round(a.x()), (int) Math.round(a.z()), Integer.signum(dx),
                        Integer.signum(dz), Math.abs(dx) + Math.abs(dz), (int) Math.floor(a.y())));
            }
            i = end;
        }
        return found;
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

        /** A cuantos bloques de un tronco estan esas hojas; 0 si no se sabe. */
        int leafDistance(int x, int y, int z);

        /** Rebaja el terreno de "from" a "to" dejando arriba el mismo material. */
        void lower(int x, int z, int from, int to);

        /** Hierba, flores, nieve, enredaderas... lo que se quedaria flotando. */
        boolean loose(int x, int y, int z);

        void set(int x, int y, int z, String block);

        /** Tierra en la que crecen las flores. */
        default boolean soil(int x, int y, int z) { return false; }
    }

    /** Como es una calzada: su categoria, con que piedra se hace por alli y lo gastada que esta (de 0 a 1). */
    public record Look(com.miejercito.mundo.via.Grade grade, Palette palette, double wear) {}

    /** Un trozo de carretera. "half" va del eje al borde; sin "look" es la calzada de siempre. */
    public record Segment(int road, Node a, Node b, double half, Look look) {
        public Segment(int road, Node a, Node b) { this(road, a, b, ROAD, null); }
    }

    /** Un arco sobre la calzada: el de una aduana o la cabecera de un gran puente. Se pasa por debajo en (dx, dz). */
    public record Arch(double x, double z, int y, double dx, double dz, double half, Palette palette) {
        public boolean near(int x0, int z0, int x1, int z1) { return x - 10 <= x1 && x + 10 >= x0 && z - 10 <= z1 && z + 10 >= z0; }
    }

    /** Materiales de un puente: tablero, losa, barandilla y pilar. */
    private record Bridge(String deck, String slab, String rail, String pier, boolean arches) {}

    private static final Bridge[] BRIDGES = {
            new Bridge("stone_bricks", "stone_brick_slab", "stone_brick_wall", "stone_bricks", true),
            new Bridge("spruce_planks", "spruce_slab", "spruce_fence", "spruce_log", false),
            new Bridge("oak_planks", "oak_slab", "oak_fence", "stripped_oak_log", false),
            new Bridge("mossy_stone_bricks", "mossy_stone_brick_slab", "mossy_cobblestone_wall", "mossy_cobblestone",
                    true),
            new Bridge("bricks", "brick_slab", "brick_wall", "bricks", true),
            // Los dos de Spans: esto es solo para lo que otra carretera tenga al lado
            new Bridge("stone_bricks", "stone_brick_slab", "stone_brick_wall", "stone_bricks", false),
            new Bridge("spruce_planks", "spruce_slab", "spruce_fence", "oak_log", false),
    };
    /** Los corrientes, que salen a suertes; los de Spans dependen del sitio. */
    public static final int STYLES = 5;

    private static final double ROAD = 2.6D, BANK = 6.4D;

    /** El punto de una carretera mas cercano a una columna. */
    private record Hit(double distance, double y, double along, boolean bridge, int style, double half, Look look) {
        boolean edge() { return distance > half - 0.9D; }
    }

    private static Hit hit(Segment segment, int x, int z, double reach) {
        Node a = segment.a, b = segment.b;
        if (a.tunnel() && b.tunnel()) return null;
        double dx = b.x() - a.x(), dz = b.z() - a.z(), len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - a.x()) * dx + (z - a.z()) * dz) / len));
        double d = Math.hypot(x - a.x() - t * dx, z - a.z() - t * dz);
        if (d > reach) return null;
        Node close = t < 0.5D ? a : b;
        return new Hit(d, a.y() + (b.y() - a.y()) * t, a.along() + (b.along() - a.along()) * t, close.bridge(),
                close.style(), segment.half, segment.look);
    }

    /** La calzada de una columna. Donde se juntan varias se funden en una, para que no queden escalones. */
    private static Hit road(List<Segment> segments, int x, int z) {
        Map<Integer, Hit> nearest = null;
        for (Segment segment : segments) {
            if (Math.abs(segment.a.x() - x) > 9 || Math.abs(segment.a.z() - z) > 9) continue;
            Hit hit = hit(segment, x, z, segment.half);
            if (hit == null) continue;
            if (nearest == null) nearest = new HashMap<>();
            Hit old = nearest.get(segment.road);
            if (old == null || hit.distance < old.distance) nearest.put(segment.road, hit);
        }
        if (nearest == null) return null;
        Hit best = null;
        double sum = 0, weights = 0;
        boolean bridge = false;
        for (Hit hit : nearest.values()) {
            double weight = Math.pow(Math.max(0.2D, hit.half + 0.4D - hit.distance), 3);
            sum += hit.y * weight;
            weights += weight;
            bridge |= hit.bridge;
            if (best == null || hit.distance / hit.half < best.distance / best.half) best = hit;
        }
        return new Hit(best.distance, sum / weights, best.along, bridge, best.style, best.half, best.look);
    }

    static int mix(int x, int y, int z, int of) {
        return Math.floorMod(x * 31 + z * 17 + y * 13 + x * z, of);
    }

    /** Construye lo que toca al chunk cuya esquina es (x0, z0). Devuelve si ha puesto algo. */
    public static boolean build(World real, List<Segment> segments, List<Tunnel> tunnels, List<Spans.Span> spans, int x0,
                                int z0) { return build(real, segments, tunnels, spans, List.of(), x0, z0); }

    public static boolean build(World real, List<Segment> segments, List<Tunnel> tunnels, List<Spans.Span> spans, List<Arch> arches, int x0,
                                int z0) {
        boolean placed = false;
        World world = spans.isEmpty() ? real : new Careful(real, spans);
        // Tambien los chunks de al lado: sus arboles pueden haberse generado despues de su calzada
        for (int x = x0 - 16; x < x0 + 32; x++) {
            for (int z = z0 - 16; z < z0 + 32; z++) {
                boolean own = x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16;
                if (!world.writable(x, z) || world.protect(x, z) || bored(tunnels, x, z)
                        || owned(spans, x, z)) continue;
                Hit hit = road(segments, x, z);
                if (hit != null) {
                    if (own) column(world, hit, x, z);
                    else clearTrees(world, x, (int) Math.floor(hit.y), z);
                    placed |= own;
                } else if (own) {
                    bank(world, segments, x, z);
                }
            }
        }
        for (Segment segment : segments) lamp(world, segment, x0, z0, segments, tunnels);
        for (Arch arch : arches) for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) if (!world.protect(x, z)) arch(world, arch, x, z);
        for (Spans.Span span : spans) {
            // Primero se quitan los arboles de todo su sitio y despues se construye
            for (int pass = 0; pass < 2; pass++) {
                for (int x = x0; x < x0 + 16; x++) {
                    for (int z = z0; z < z0 + 16; z++) {
                        if (world.protect(x, z) || bored(tunnels, x, z)) continue;
                        int t = span.along(x, z);
                        if (t < -7 || t > span.length() + 7 || Math.abs(span.aside(x, z)) > 7) continue;
                        if (pass == 1) Spans.column(world, span, x, z);
                        else if (t >= -2 && t <= span.length() + 2 && Math.abs(span.aside(x, z)) <= 5) clearTrees(world, x, (int) span.y(), z);
                        placed = true;
                    }
                }
            }
        }
        for (Tunnel tunnel : tunnels) {
            for (int x = x0; x < x0 + 16; x++) {
                for (int z = z0; z < z0 + 16; z++) {
                    int t = (x - tunnel.x) * tunnel.dx + (z - tunnel.z) * tunnel.dz;
                    int l = (z - tunnel.z) * tunnel.dx - (x - tunnel.x) * tunnel.dz;
                    int p = Math.min(t, tunnel.length - t);
                    if (t < -6 || t > tunnel.length + 6 || Math.abs(l) > (p <= 3 ? 11 : 6) || world.protect(x, z)) {
                        continue;
                    }
                    // Distancia hacia dentro desde la boca mas cercana
                    tunnel(world, tunnel.y, p, t, l, x, z, tunnel.dx != 0 ? "x" : "z", tunnel);
                    placed = true;
                }
            }
        }
        return placed;
    }

    private static boolean owned(List<Spans.Span> spans, int x, int z) {
        for (Spans.Span span : spans) if (span.owns(x, z)) return true;
        return false;
    }

    /** El mundo, sin tomar por un arbol la madera de un puente que ya este puesta en el chunk de al lado. */
    private record Careful(World world, List<Spans.Span> spans) implements World {
        @Override
        public boolean log(int x, int y, int z) {
            if (!world.log(x, y, z)) return false;
            for (Spans.Span span : spans) if (span.wood(x, y, z)) return false;
            return true;
        }

        @Override
        public boolean writable(int x, int z) { return world.writable(x, z); }

        @Override
        public boolean protect(int x, int z) { return world.protect(x, z); }

        @Override
        public int surface(int x, int z) { return world.surface(x, z); }

        @Override
        public boolean water(int x, int y, int z) { return world.water(x, y, z); }

        @Override
        public boolean air(int x, int y, int z) { return world.air(x, y, z); }

        @Override
        public boolean firm(int x, int y, int z) { return world.firm(x, y, z); }

        @Override
        public boolean leaves(int x, int y, int z) { return world.leaves(x, y, z); }

        @Override
        public int leafDistance(int x, int y, int z) { return world.leafDistance(x, y, z); }

        @Override
        public void lower(int x, int z, int from, int to) { world.lower(x, z, from, to); }

        @Override
        public boolean loose(int x, int y, int z) { return world.loose(x, y, z); }

        @Override
        public void set(int x, int y, int z, String block) { world.set(x, y, z, block); }

        @Override
        public boolean soil(int x, int y, int z) { return world.soil(x, y, z); }
    }

    private static boolean bored(List<Tunnel> tunnels, int x, int z) {
        for (Tunnel tunnel : tunnels) {
            int t = (x - tunnel.x) * tunnel.dx + (z - tunnel.z) * tunnel.dz;
            int l = (z - tunnel.z) * tunnel.dx - (x - tunnel.x) * tunnel.dz;
            if (t >= 0 && t <= tunnel.length && Math.abs(l) <= 5) return true;
        }
        return false;
    }

    /** Los lados de una excavacion, en talud en vez de en pared, y sin agua que se cuele. */
    private static void bank(World world, List<Segment> segments, int x, int z) {
        Hit near = null;
        for (Segment segment : segments) {
            if (segment.a.bridge() || Math.abs(segment.a.x() - x) > 12 || Math.abs(segment.a.z() - z) > 12) continue;
            Hit hit = hit(segment, x, z, segment.half + BANK);
            if (hit != null && (near == null || hit.distance - hit.half < near.distance - near.half)) near = hit;
        }
        if (near == null) return;
        int y = (int) Math.floor(near.y), ground = world.surface(x, z);
        if (world.water(x, ground, z)) return;
        int allowed = y + 1 + (int) Math.floor(Math.max(0, near.distance - near.half));
        if (ground > allowed && ground - y <= 20) {
            clearTrees(world, x, allowed, z);
            world.lower(x, z, ground, allowed);
        }
        if (near.distance <= near.half + 1.4D) {
            for (int up = y + 1; up <= y + 3; up++) {
                if (world.water(x, up, z)) world.set(x, up, z, "cobblestone");
            }
        }
    }

    private static void clearTrees(World world, int x, int y, int z) {
        for (int up = y + 1; up <= y + 10; up++) {
            if (world.log(x, up, z)) {
                fell(world, x, up, z);
            } else if (up <= y + 7 && world.leaves(x, up, z)) {
                // Si sus hojas estorban, cae el arbol entero: nada de medias copas
                int[] trunk = trunk(world, x, up, z);
                if (trunk != null) fell(world, trunk[0], trunk[1], trunk[2]);
                if (world.leaves(x, up, z)) world.set(x, up, z, "air");
            } else if (up <= y + 4 && world.loose(x, up, z)) {
                world.set(x, up, z, "air");
            }
        }
    }

    private static final int[][] FACES = {{0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};

    /** El tronco del que cuelgan esas hojas. */
    private static int[] trunk(World world, int x, int y, int z) {
        ArrayDeque<int[]> open = new ArrayDeque<>();
        Set<List<Integer>> seen = new HashSet<>();
        open.add(new int[] {x, y, z, 0});
        while (!open.isEmpty()) {
            int[] at = open.poll();
            for (int[] face : FACES) {
                int px = at[0] + face[0], py = at[1] + face[1], pz = at[2] + face[2];
                if (!world.writable(px, pz) || world.protect(px, pz)) continue;
                if (world.log(px, py, pz)) return new int[] {px, py, pz};
                if (at[3] < 6 && world.leaves(px, py, pz) && seen.add(List.of(px, py, pz))) {
                    open.add(new int[] {px, py, pz, at[3] + 1});
                }
            }
        }
        return null;
    }

    /** Tala el arbol entero: troncos unidos y las hojas que cuelgan de ellos. */
    static void fell(World world, int x, int y, int z) {
        ArrayDeque<int[]> open = new ArrayDeque<>();
        Set<List<Integer>> seen = new HashSet<>();
        open.add(new int[] {x, y, z, 0});
        seen.add(List.of(x, y, z));
        int budget = 1500;
        while (!open.isEmpty() && budget-- > 0) {
            int[] at = open.poll();
            boolean trunk = world.log(at[0], at[1], at[2]);
            // Desde un tronco se salta tambien en diagonal; las hojas, alejandose de el
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int px = at[0] + dx, py = at[1] + dy, pz = at[2] + dz;
                        int steps = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                        if (steps == 0 || !world.writable(px, pz) || world.protect(px, pz)) continue;
                        boolean log = world.log(px, py, pz);
                        boolean follow = log && trunk;
                        if (!log && steps == 1 && at[3] < 6) {
                            if (world.leaves(px, py, pz)) {
                                int far = world.leafDistance(px, py, pz);
                                follow = far == 0 ? at[3] < 4 : far > at[3];
                            } else {
                                follow = world.loose(px, py, pz);
                            }
                        }
                        if (follow && seen.add(List.of(px, py, pz))) {
                            open.add(new int[] {px, py, pz, log ? 0 : at[3] + 1});
                        }
                    }
                }
            }
            world.set(at[0], at[1], at[2], "air");
        }
    }

    private static void column(World world, Hit hit, int x, int z) {
        int ground = world.surface(x, z);
        boolean edge = hit.edge();
        boolean water = world.water(x, ground, z);
        boolean bridge = water || hit.bridge && ground < (int) Math.floor(hit.y) - 1;
        double wanted = hit.y;
        // Se arrima al suelo real, muy poco para no crear escalones entre vecinos
        double snap = ground + 0.25D - hit.y;
        // (a la entrada de uno de los puentes especiales no: tiene que casar con el)
        if (!bridge && hit.style < Spans.FLORID && Math.abs(snap) <= 1.5D) wanted += Math.max(-0.25D, Math.min(0.25D, snap));
        // En medios bloques justos: sin esto los redondeos dejaban huecos sueltos
        double level = Math.round(wanted * 2.0D + 0.001D) / 2.0D;
        int y = (int) Math.floor(level);
        boolean half = level - y >= 0.5D;
        clearTrees(world, x, y, z);
        for (int up = y + 1; up <= Math.max(y + 5, ground + 2); up++) {
            if (!world.air(x, up, z) && !(bridge && world.water(x, up, z))) {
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
        String paving = paving(hit.look, x, z, edge);
        // Un camino rural se pierde por los bordes en la hierba
        if (paving == null) {
            if (ground == y && !half) return;
            paving = "coarse_dirt";
        }
        // La grava sin apoyo caeria, y el sendero bajo una losa se volveria tierra
        if (paving.equals("gravel") && !world.firm(x, y - 1, z) || half && paving.equals("dirt_path")) {
            paving = "cobblestone";
        }
        world.set(x, y, z, paving);
        if (half) world.set(x, y + 1, z, hit.look != null && hit.look.grade.ordinal() < 2 ? com.miejercito.mundo.urbe.Weave.slab(paving) : mix < 3 ? "mossy_cobblestone_slab" : "cobblestone_slab");
    }

    private static int roll(int x, int z, int n) {
        int h = x * 73428767 ^ z * 91278347 ^ n * 15485863;
        h = (h ^ h >>> 13) * 1274126177;
        return Math.floorMod(h ^ h >>> 16, 100);
    }

    /** Lo que se ve de una via gastada. */
    private static String worn(Look k, int roll) {
        if (k.wear > 0.72 && roll < (k.wear - 0.72) * 130) return "grass_block";
        boolean paved = k.grade.ordinal() < 2;
        return roll % 4 == 0 ? "gravel" : roll % 4 == 1 ? paved ? "cracked_stone_bricks" : "coarse_dirt" : roll % 4 == 2 ? "mossy_cobblestone" : paved ? "cobblestone" : "dirt";
    }

    /** El firme de un bloque de calzada segun la via; null donde se deja el suelo como este. Siempre sale lo mismo para el mismo sitio. */
    public static String paving(Look k, int x, int z, boolean edge) {
        if (k == null) {
            int mix = mix(x, 0, z, 11);
            return edge ? mix < 5 ? "cobblestone" : mix < 8 ? "andesite" : "mossy_cobblestone" : mix < 6 ? "dirt_path" : mix < 9 ? "gravel" : "cobblestone";
        }
        int h = roll(x, z, 1), w = roll(x, z, 2);
        if (w < k.wear * 78) return worn(k, w);
        Palette p = k.palette;
        boolean dry = p.lane().equals("packed_mud");
        return switch (k.grade) {
            case IMPERIAL -> edge ? p.stone() : h < 52 ? p.plaza() : h < 72 ? "polished_andesite" : h < 88 ? p.stone() : "andesite";
            case MAIN -> edge ? h < 60 ? p.stone() : p.base() : h < 38 ? p.base() : h < 62 ? dry ? p.plaza() : "andesite" : h < 80 ? p.stone() : h < 90 ? "gravel" : "cobblestone";
            case SECONDARY -> edge ? h < 46 ? p.base() : h < 74 ? dry ? "packed_mud" : "andesite" : dry ? "cobblestone" : "mossy_cobblestone"
                    : h < 54 ? dry ? "packed_mud" : "dirt_path" : h < 80 ? "gravel" : p.base();
            case RURAL -> edge ? h < 48 ? null : h < 76 ? "coarse_dirt" : "gravel" : h < 64 ? dry ? "packed_mud" : "dirt_path" : h < 84 ? "coarse_dirt" : h < 94 ? "gravel" : "rooted_dirt";
        };
    }

    private static Bridge bridge(Hit hit) {
        if (hit.look == null || hit.style >= Spans.FLORID) return BRIDGES[hit.style];
        Palette p = hit.look.palette;
        return switch (hit.look.grade) {
            case IMPERIAL -> new Bridge(p.stone(), com.miejercito.mundo.urbe.Weave.slab(p.stone()), p.stoneWall(), p.stone(), true);
            case MAIN -> BRIDGES[new int[] {0, 3, 4}[hit.style % 3]];
            case SECONDARY -> BRIDGES[hit.style];
            case RURAL -> BRIDGES[1 + hit.style % 2];
        };
    }

    private static void bridge(World world, Hit hit, int x, int y, int z, boolean half, boolean edge) {
        Bridge kind = bridge(hit);
        world.set(x, y, z, kind.deck);
        if (half) world.set(x, y + 1, z, kind.slab);
        double pier = hit.along % 9.0D;
        boolean onPier = pier < 1.6D;
        // Pilares hasta el lecho y arcos que arrancan de ellos
        if (onPier) {
            for (int down = y - 1; down > y - 70; down--) {
                if (!world.water(x, down, z) && !world.air(x, down, z) && !world.loose(x, down, z)) break;
                world.set(x, down, z, kind.pier);
            }
        } else if (kind.arches && (pier < 2.8D || pier > 7.8D) && (world.air(x, y - 1, z) || world.water(x, y - 1, z))) {
            world.set(x, y - 1, z, kind.pier);
        }
        if (edge) {
            world.set(x, y + 1, z, half ? kind.deck : kind.rail);
            if (half) world.set(x, y + 2, z, kind.rail);
            if (onPier) world.set(x, (half ? y + 3 : y + 2), z, "lantern");
        }
    }

    private static String masonry(int x, int y, int z) {
        int mix = mix(x, y, z, 13);
        return mix < 3 ? "mossy_stone_bricks" : mix < 5 ? "cracked_stone_bricks" : mix < 6 ? "cobblestone"
                : "stone_bricks";
    }

    /** Piedra oscura de la boca, como la de la referencia. */
    private static String frame(int x, int y, int z) {
        int mix = mix(x, y, z, 12);
        return mix < 4 ? "stone_bricks" : mix < 7 ? "cobbled_deepslate" : mix < 9 ? "deepslate_bricks"
                : mix < 10 ? "mossy_stone_bricks" : "andesite";
    }

    /** Altura de la fachada segun lo lejos del centro: arco escalonado, de dentro a fuera. */
    private static final int[] FACADE = {8, 8, 8, 7, 6, 4};

    /**
     * Una columna del tunel. "p" es lo metida que esta desde la boca mas cercana (negativo, fuera), "t" la
     * distancia desde la primera boca y "l" lo que se aparta del eje. El suelo esta en y y quedan seis
     * bloques libres.
     */
    private static void tunnel(World world, int y, int p, int t, int l, int x, int z, String axis, Tunnel shape) {
        int side = Math.abs(l);
        // Hacia donde queda el eje visto desde esta columna, y hacia donde la pared
        String outward = shape.dx != 0 ? l * shape.dx > 0 ? "south" : "north" : l * shape.dz > 0 ? "west" : "east";
        String inward = outward.equals("south") ? "north" : outward.equals("north") ? "south"
                : outward.equals("east") ? "west" : "east";
        // Junto a la boca la ladera se abre en talud, para que la fachada quede a la vista
        if (p <= 3 && side > (p < 0 ? 5 : 6)) {
            slope(world, x, z, y + 1 + side - 6);
            return;
        }
        // Los arboles de delante de la boca caen enteros, no se rebanan
        if (p <= 5) {
            clearTrees(world, x, y, z);
            clearTrees(world, x, y + 7, z);
        }
        if (p < 0) {
            porch(world, y, p, l, x, z);
            return;
        }
        // La chimenea, de dos por dos, detras de la fachada
        if (l >= 5 && l <= 6 && p >= 6 && p <= 7) {
            for (int up = 0; up <= 13; up++) {
                world.set(x, y + up, z, mix(x, up, z, 5) < 2 ? "mossy_cobblestone" : "cobblestone");
            }
            world.set(x, y + 14, z, "spruce_planks");
            if (l == 5 && p == 6) world.set(x, y + 15, z, "campfire");
            return;
        }
        if (p <= 5) {
            portal(world, y, p, side, x, z, inward);
            if (side >= 4) return;
        }
        if (side == 6) return;
        if (side >= 4) {
            for (int up = 0; up <= 7; up++) {
                if (side == 4) world.set(x, y + up, z, masonry(x, y + up, z));
                else if (!world.firm(x, y + up, z)) world.set(x, y + up, z, "stone");
            }
            return;
        }
        // El pasillo
        int mix = mix(x, 0, z, 12);
        world.set(x, y, z, side == 3 ? mix < 5 ? "moss_block" : mix < 9 ? "mossy_cobblestone" : "cobblestone"
                : mix < 6 ? "cobblestone" : mix < 8 ? "andesite" : mix < 10 ? "gravel" : "mossy_cobblestone");
        if (!world.firm(x, y - 1, z)) world.set(x, y - 1, z, "stone");
        int clear = p % 2 == 0 && p <= 5 && side == 3 ? 5 : 6;
        for (int up = 1; up <= clear; up++) world.set(x, y + up, z, "air");
        if (p > 5) {
            world.set(x, y + 7, z, masonry(x, y + 7, z));
            if (!world.firm(x, y + 8, z)) world.set(x, y + 8, z, "stone");
        }
        // Faroles bajo las esquinas del arco y bajo el segundo cuerpo
        if (p == 0 && side == 3 || p == 2 && side == 1) {
            world.set(x, y + (side == 3 ? 4 : 6), z, "lantern[hanging=true]");
            if (side == 3) world.set(x, y + 5, z, "stone_brick_slab[type=top]");
        }
        if (p < 6) return;
        int step = t % 5;
        if (step == 2) {
            // Arco de madera: pilares, viga, tornapuntas y faroles
            if (side == 3) {
                for (int up = 1; up <= 5; up++) world.set(x, y + up, z, "stripped_spruce_log[axis=y]");
                world.set(x, y + 6, z, "spruce_planks");
            } else {
                world.set(x, y + 6, z, "stripped_spruce_log[axis=" + (axis.equals("x") ? "z" : "x") + "]");
                if (side == 2) world.set(x, y + 5, z, "spruce_stairs[half=top,facing=" + outward + "]");
                if (side == 1) world.set(x, y + 5, z, "lantern[hanging=true]");
            }
        } else if (side == 3) {
            if (step == 0 && t % 10 == 0) {
                String[] plants = {"flowering_azalea_leaves[persistent=true]", "potted_cornflower",
                        "potted_allium", "potted_oxeye_daisy", "potted_fern"};
                world.set(x, y + 1, z, "barrel[facing=up]");
                world.set(x, y + 2, z, plants[mix(x, 1, z, plants.length)]);
            } else if (mix(x, 2, z, 4) == 0) {
                world.set(x, y + 6, z, "azalea_leaves[persistent=true]");
            }
        }
    }

    /**
     * La boca: una galeria que sale de la ladera en tres cuerpos de dos bloques, cada uno un bloque mas alto
     * que el de delante, con pilares de madera a los lados, costillas de piedra, arco de esquinas redondeadas
     * y remate de escaleras y losas.
     */
    private static void portal(World world, int y, int p, int side, int x, int z, String inward) {
        int tier = p / 2;
        boolean rib = p % 2 == 0;
        // Los contrafuertes solo en el primer cuerpo; detras, roca
        if (side == 6 || side == 5 && p > 1) {
            if (p <= 3) slope(world, x, z, y + 2 + tier);
            return;
        }
        int top = FACADE[side] + tier;
        int from = side <= 2 ? 7 : side == 3 ? rib ? 6 : 7 : side == 4 ? 5 : 1;
        if (side >= 4) world.set(x, y, z, "cobblestone");
        if (side == 4) {
            // La columnata de los lados: tronco y valla alternos, con hueco como en un soportal
            for (int up = 1; up <= 4; up++) {
                world.set(x, y + up, z, rib || p == 5 ? "stripped_spruce_log[axis=y]"
                        : up == 4 ? "spruce_stairs[half=top,facing=" + inward + "]" : "spruce_fence");
            }
        }
        for (int up = from; up < top; up++) world.set(x, y + up, z, frame(x, y + up, z));
        // El remate: escalera en cada salto, losa en lo llano
        boolean step = side >= 2 && side < 5 && FACADE[side] > FACADE[side + 1] || side == 5;
        world.set(x, y + top, z, step ? "stone_brick_stairs[facing=" + inward + "]"
                : mix(x, p, z, 3) == 0 ? "cobbled_deepslate_slab" : "stone_brick_slab");
        // Que el escalonado se vea: se quita la ladera justo encima de los dos primeros cuerpos
        if (p <= 3) {
            for (int up = top + 1; up <= top + 12; up++) world.set(x, y + up, z, "air");
        }
    }

    /** Rebaja el terreno de una columna si pasa de esa altura. */
    private static void slope(World world, int x, int z, int limit) {
        int ground = world.surface(x, z);
        if (ground > limit && ground - limit <= 24 && !world.water(x, ground, z)) {
            clearTrees(world, x, limit, z);
            world.lower(x, z, ground, limit);
        }
    }

    /** La explanada ante la boca: losas de piedra que se van perdiendo en la tierra, y dos faroles. */
    private static void porch(World world, int y, int p, int l, int x, int z) {
        int side = Math.abs(l);
        if (side > 5) return;
        if (side <= 3) {
            int mix = mix(x, 0, z, 10), far = -p;
            if (mix >= far - 1) {
                world.set(x, y, z, mix < 4 ? "cobblestone" : mix < 6 ? "stone_bricks" : mix < 8 ? "andesite"
                        : "mossy_cobblestone");
            } else {
                world.set(x, y, z, l == 0 ? "dirt_path" : "coarse_dirt");
            }
            if (!world.firm(x, y - 1, z)) world.set(x, y - 1, z, "dirt");
            for (int up = 1; up <= 9; up++) world.set(x, y + up, z, "air");
        } else {
            slope(world, x, z, y);
            for (int up = 1; up <= 9; up++) world.set(x, y + up, z, "air");
        }
        if (p == -1 && (side == 4 || side == 5)) {
            world.set(x, y, z, "cobblestone");
            if (side == 4) {
                world.set(x, y + 1, z, "stripped_spruce_log[axis=y]");
                world.set(x, y + 2, z, "stripped_spruce_log[axis=y]");
                world.set(x, y + 3, z, "lantern");
            } else {
                world.set(x, y + 1, z, frame(x, y + 1, z));
                world.set(x, y + 2, z, "stone_brick_slab");
            }
        }
    }

    /** Dos pilares con farol a los lados de la calzada y un dintel con almenas por encima. */
    private static void arch(World world, Arch a, int x, int z) {
        double t = (x - a.x) * a.dx + (z - a.z) * a.dz, l = Math.abs((z - a.z) * a.dx - (x - a.x) * a.dz);
        double inner = a.half + 0.6D, outer = inner + 3.1D;
        if (Math.abs(t) > 1.6D || l > outer) return;
        int ground = world.surface(x, z);
        if (l > inner) {
            clearTrees(world, x, Math.min(a.y, ground), z);
            for (int y = Math.min(a.y, ground); y > Math.min(a.y, ground) - 40 && !world.firm(x, y, z); y--) world.set(x, y, z, a.palette.base());
            for (int y = Math.min(a.y, ground); y <= a.y + 9; y++) world.set(x, y, z, y <= a.y + 1 ? a.palette.base() : a.palette.stone());
            world.set(x, a.y + 10, z, roll(x, z, 3) < 55 ? a.palette.stone() : a.palette.stoneWall());
            if (Math.abs(l - inner) < 0.75D && Math.abs(t) < 0.5D) world.set(x, a.y + 4, z, "sea_lantern");
        } else {
            for (int y = a.y + 1; y <= a.y + 6; y++) if (world.leaves(x, y, z) || world.log(x, y, z)) world.set(x, y, z, "air");
            if (l > inner - 1.3D) world.set(x, a.y + 6, z, a.palette.stone());
            world.set(x, a.y + 7, z, a.palette.stone());
            world.set(x, a.y + 8, z, a.palette.planks());
            if (Math.abs(t) > 0.9D) world.set(x, a.y + 9, z, a.palette.stoneWall());
        }
    }

    /** Un farol cada tantos bloques, a un lado del camino; en las grandes rutas, a los dos. */
    private static void lamp(World world, Segment segment, int x0, int z0, List<Segment> segments,
                             List<Tunnel> tunnels) {
        if (segment.look == null) {
            lamp(world, segment, x0, z0, segments, tunnels, 28, 1);
            return;
        }
        switch (segment.look.grade) {
            case IMPERIAL -> {
                lamp(world, segment, x0, z0, segments, tunnels, 24, 1);
                lamp(world, segment, x0, z0, segments, tunnels, 24, -1);
            }
            case MAIN -> lamp(world, segment, x0, z0, segments, tunnels, 28, 1);
            case SECONDARY -> lamp(world, segment, x0, z0, segments, tunnels, 44, 1);
            default -> {}
        }
    }

    private static void lamp(World world, Segment segment, int x0, int z0, List<Segment> segments, List<Tunnel> tunnels, double every, int side) {
        Node a = segment.a, b = segment.b;
        if (a.bridge() || b.bridge() || a.tunnel() || b.tunnel()
                || Math.floor(a.along() / every) == Math.floor(b.along() / every)) return;
        double dx = b.x() - a.x(), dz = b.z() - a.z(), length = Math.max(0.1D, Math.hypot(dx, dz)), off = (segment.half + 1.0D) * side;
        int x = (int) Math.round(a.x() - dz / length * off), z = (int) Math.round(a.z() + dx / length * off);
        if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16 || world.protect(x, z) || road(segments, x, z) != null
                || bored(tunnels, x, z)) {
            return;
        }
        int y = world.surface(x, z);
        if (world.water(x, y, z) || Math.abs(y - a.y()) > 3) return;
        clearTrees(world, x, y, z);
        boolean fine = segment.look != null && segment.look.grade.ordinal() < 2;
        world.set(x, y, z, fine ? segment.look.palette.stone() : "cobblestone");
        world.set(x, y + 1, z, fine ? segment.look.palette.stoneWall() : "cobblestone_wall");
        // De las vias abandonadas ya no cuelga nada
        if (segment.look != null && roll(x, z, 4) < segment.look.wear * 110 - 20) return;
        world.set(x, y + 2, z, fine ? segment.look.palette.stoneWall() : "spruce_fence");
        world.set(x, y + 3, z, "lantern");
    }
}
