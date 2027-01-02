package com.miejercito.mundo.via;

import com.miejercito.mundo.terreno.GeoConfig;
import com.miejercito.mundo.terreno.Geography;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Por donde se puede navegar de verdad: agua honda, a nivel del mar y con sitio a los lados. Los rios que llegan asi al mar tambien valen. */
public final class Seas {
    private static final int CELL = 56, CLEAR = 17, DRAFT = 4;

    private final Geography geography;
    private final ConcurrentHashMap<Long, Boolean> cells = new ConcurrentHashMap<>();

    public Seas(Geography geography) { this.geography = geography; }

    public boolean sail(double x, double z) {
        Geography.Column c = geography.column((int) Math.round(x), (int) Math.round(z));
        return c.wet() && c.fluid() == Geography.WATER && c.top() == GeoConfig.WATER && c.top() - c.ground() >= DRAFT;
    }

    private boolean open(int i, int j) {
        return cells.computeIfAbsent((long) i << 32 | j & 0xffffffffL, k -> {
            double x = (i + 0.5) * CELL, z = (j + 0.5) * CELL;
            return sail(x, z) && sail(x + CLEAR, z) && sail(x - CLEAR, z) && sail(x, z + CLEAR) && sail(x, z - CLEAR);
        });
    }

    /** Si se va en linea recta sin tocar fondo. */
    private boolean straight(double ax, double az, double bx, double bz, double side) {
        double d = Math.hypot(bx - ax, bz - az), ux = (bx - ax) / Math.max(1, d), uz = (bz - az) / Math.max(1, d);
        for (double t = 0; t <= d; t += 12) {
            double x = ax + ux * t, z = az + uz * t;
            if (!sail(x, z) || side > 0 && (!sail(x - uz * side, z + ux * side) || !sail(x + uz * side, z - ux * side))) return false;
        }
        return true;
    }

    /** La celda navegable mas cercana a la que se sale de frente desde un muelle. */
    private int[] leave(double x, double z) {
        int ci = (int) Math.floor(x / CELL), cj = (int) Math.floor(z / CELL);
        int[] best = null;
        double near = 1e9;
        for (int i = ci - 5; i <= ci + 5; i++) for (int j = cj - 5; j <= cj + 5; j++) {
            double px = (i + 0.5) * CELL, pz = (j + 0.5) * CELL, d = Math.hypot(px - x, pz - z);
            if (d >= near || !open(i, j) || !straight(x, z, px, pz, 5)) continue;
            near = d;
            best = new int[] {i, j};
        }
        return best;
    }

    /** Si desde ahi un barco llega a mar abierto. */
    public boolean berth(double x, double z) { return sail(x, z) && leave(x, z) != null; }

    /** El rumbo entre dos muelles, punto a punto cada pocos bloques; null si no hay agua que los una. */
    public List<double[]> route(double ax, double az, double bx, double bz) {
        int[] from = leave(ax, az), to = leave(bx, bz);
        if (from == null || to == null) return null;
        record Step(int i, int j, double cost) {}
        Map<Long, Double> best = new HashMap<>();
        Map<Long, int[]> by = new HashMap<>();
        PriorityQueue<Step> queue = new PriorityQueue<>(Comparator.comparingDouble(Step::cost));
        long goal = key(to[0], to[1]);
        best.put(key(from[0], from[1]), 0.0);
        queue.add(new Step(from[0], from[1], 0));
        int looked = 0, most = 60000;
        boolean found = false;
        while (!queue.isEmpty() && looked++ < most) {
            Step s = queue.poll();
            long k = key(s.i, s.j);
            if (k == goal) {
                found = true;
                break;
            }
            double g = best.get(k);
            if (s.cost > g + guess(s.i, s.j, to) + 1e-6) continue;
            for (int di = -1; di <= 1; di++) for (int dj = -1; dj <= 1; dj++) {
                if (di == 0 && dj == 0 || !open(s.i + di, s.j + dj)) continue;
                if (di != 0 && dj != 0 && (!open(s.i + di, s.j) || !open(s.i, s.j + dj))) continue;
                // Mejor sin ir pegado a la costa
                int shore = 0;
                for (int[] q : new int[][] {{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) if (!open(s.i + di + q[0], s.j + dj + q[1])) shore++;
                double c = g + Math.hypot(di, dj) * (1 + shore * 0.3);
                long o = key(s.i + di, s.j + dj);
                if (c >= best.getOrDefault(o, 1e18)) continue;
                best.put(o, c);
                by.put(o, new int[] {s.i, s.j});
                queue.add(new Step(s.i + di, s.j + dj, c + guess(s.i + di, s.j + dj, to)));
            }
        }
        if (!found) return null;
        List<double[]> way = new ArrayList<>();
        way.add(new double[] {bx, bz});
        for (int[] c = to; c != null; c = by.get(key(c[0], c[1]))) way.add(new double[] {(c[0] + 0.5) * CELL, (c[1] + 0.5) * CELL});
        way.add(new double[] {ax, az});
        Collections.reverse(way);
        return smooth(tighten(way));
    }

    private static long key(int i, int j) { return (long) i << 32 | j & 0xffffffffL; }

    private static double guess(int i, int j, int[] to) {
        int a = Math.abs(i - to[0]), b = Math.abs(j - to[1]);
        return Math.max(a, b) + 0.4142 * Math.min(a, b);
    }

    /** Quita las vueltas que solo son cosa de la cuadricula. */
    private List<double[]> tighten(List<double[]> way) {
        List<double[]> out = new ArrayList<>();
        out.add(way.get(0));
        int at = 1;
        out.add(way.get(1));
        while (at < way.size() - 2) {
            int next = at + 1;
            for (int k = Math.min(way.size() - 2, at + 40); k > at + 1; k--) {
                if (!straight(way.get(at)[0], way.get(at)[1], way.get(k)[0], way.get(k)[1], CLEAR)) continue;
                next = k;
                break;
            }
            at = next;
            out.add(way.get(at));
        }
        out.add(way.get(way.size() - 1));
        return out;
    }

    /** Redondea las esquinas y lo deja en pasos cortos. */
    static List<double[]> smooth(List<double[]> way) {
        for (int pass = 0; pass < 3; pass++) {
            List<double[]> next = new ArrayList<>();
            next.add(way.get(0));
            for (int i = 0; i + 1 < way.size(); i++) {
                double[] a = way.get(i), b = way.get(i + 1);
                double d = Math.hypot(b[0] - a[0], b[1] - a[1]), cut = d < 1 ? 0.5 : Math.min(0.25, 60 / d);
                if (i > 0) next.add(new double[] {a[0] + (b[0] - a[0]) * cut, a[1] + (b[1] - a[1]) * cut});
                if (i + 2 < way.size()) next.add(new double[] {b[0] + (a[0] - b[0]) * cut, b[1] + (a[1] - b[1]) * cut});
            }
            next.add(way.get(way.size() - 1));
            way = next;
        }
        return way;
    }
}
