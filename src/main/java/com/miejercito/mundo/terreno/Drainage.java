package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Continents.Macro;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * La red de drenaje: una malla irregular de puntos cada 240 bloques en la que cada uno vierte a su vecino
 * mas bajo. Si un punto es un hoyo, se busca la salida mas baja y el agua sale por ahi (queda un lago); si
 * no hay salida razonable es una cuenca cerrada, y el lago es el final del rio.
 *
 * <p>Los niveles bajan siempre a lo largo del recorrido, y como cada punto solo depende de su entorno, sale
 * lo mismo se calcule cuando se calcule.
 */
final class Drainage {
    static final double SPACING = 240;
    private static final int TILE = 32, REACH = 10, PAD = REACH * 2 + 1, GRID = TILE + PAD * 2;
    /** Lo mas alto que puede ser el collado por el que se desagua un hoyo. */
    private static final double SADDLE = 42;

    static final int NONE = 0, SEA = -1;
    /** Vecinos: los cuatro primeros son los rectos. */
    static final int[] DX = {1, 0, -1, 0, 1, -1, -1, 1}, DZ = {0, 1, 0, -1, 1, 1, -1, -1};

    private final int seed;
    private final Relief relief;
    private final Cache<Tile> tiles = new Cache<>(400, this::tile);

    static final class Tile {
        final double[] level = new double[TILE * TILE], height = new double[TILE * TILE];
        /** Vecino al que vierte (1 a 8), NONE si es una cuenca cerrada o SEA si es mar. */
        final byte[] down = new byte[TILE * TILE];
        /** Radio del lago de los hoyos. */
        final float[] lake = new float[TILE * TILE];
        final float[] flow = new float[TILE * TILE];
    }

    Drainage(int seed, Relief relief) {
        this.seed = seed + 7000;
        this.relief = relief;
    }

    double x(int i, int j) { return (i + 0.5 + 0.7 * (Noise.rand(seed, i, j, 0) - 0.5)) * SPACING; }

    double z(int i, int j) { return (j + 0.5 + 0.7 * (Noise.rand(seed, i, j, 1) - 0.5)) * SPACING; }

    private Tile of(int i, int j) { return tiles.get(i >> 5, j >> 5); }

    private static int index(int i, int j) { return (i & 31) * TILE + (j & 31); }

    double level(int i, int j) { return of(i, j).level[index(i, j)]; }

    double height(int i, int j) { return of(i, j).height[index(i, j)]; }

    int down(int i, int j) { return of(i, j).down[index(i, j)]; }

    double lake(int i, int j) { return of(i, j).lake[index(i, j)]; }

    /** Cuanta agua pasa por un punto: el suyo y todos los que vierten en el, rio arriba. */
    double flow(int i, int j) {
        Tile tile = of(i, j);
        int at = index(i, j);
        float known = tile.flow[at];
        if (known > 0) return known;
        // En la montana llueve y se funde mas: los rios nacen arriba
        double sum = 1 + 3 * Noise.smooth(105, 210, height(i, j));
        for (int n = 0; n < 8; n++) {
            int pi = i + DX[n], pj = j + DZ[n];
            int down = down(pi, pj);
            if (down > 0 && pi + DX[down - 1] == i && pj + DZ[down - 1] == j) sum += flow(pi, pj);
        }
        // Se devuelve lo mismo que se guarda: si no, el resultado dependeria de quien pregunte primero
        tile.flow[at] = (float) sum;
        return tile.flow[at];
    }

    private record Open(int at, int from, double cost, double height) {}

    private Tile tile(long key) {
        int i0 = Cache.x(key) * TILE - PAD, j0 = Cache.z(key) * TILE - PAD;
        double[] e = new double[GRID * GRID];
        Macro m = new Macro();
        for (int a = 0; a < GRID; a++) {
            for (int b = 0; b < GRID; b++) e[a * GRID + b] = relief.base(x(i0 + a, j0 + b), z(i0 + a, j0 + b), m);
        }
        double[] level = new double[GRID * GRID];
        byte[] path = new byte[GRID * GRID];
        float[] lake = new float[GRID * GRID];
        Arrays.fill(level, Double.MAX_VALUE);
        double sea = GeoConfig.WATER + 0.5;
        // Hoyos que pueden desaguar cruzando esta losa
        for (int a = REACH + 1; a < GRID - REACH - 1; a++) {
            for (int b = REACH + 1; b < GRID - REACH - 1; b++) {
                int at = a * GRID + b;
                if (e[at] <= sea) continue;
                boolean pit = true;
                for (int n = 0; n < 8 && pit; n++) pit = e[at + DX[n] * GRID + DZ[n]] > e[at];
                if (!pit) continue;
                List<Integer> way = escape(e, a, b);
                double size = Noise.rand(seed, i0 + a, j0 + b, 2);
                double radius = 42 + 310 * size * size;
                if (way == null) {
                    lake[at] = (float) Math.min(260, radius * 1.3 + 25);
                    continue;
                }
                lake[at] = (float) Math.min(radius, (way.size() - 1) * SPACING * 0.42);
                double end = e[way.get(way.size() - 1)];
                for (int s = 0; s + 1 < way.size(); s++) {
                    int p = way.get(s), q = way.get(s + 1);
                    double l = e[at] + (end - e[at]) * s / (way.size() - 1);
                    if (l < level[p]) {
                        level[p] = l;
                        path[p] = (byte) direction(p, q);
                    }
                }
            }
        }
        Tile tile = new Tile();
        for (int i = 0; i < TILE; i++) {
            for (int j = 0; j < TILE; j++) {
                int at = (i + PAD) * GRID + j + PAD, to = i * TILE + j;
                tile.height[to] = e[at];
                tile.lake[to] = lake[at];
                if (e[at] <= sea) {
                    tile.down[to] = SEA;
                    tile.level[to] = sea;
                } else if (path[at] != 0) {
                    tile.down[to] = path[at];
                    tile.level[to] = level[at];
                } else {
                    int best = NONE;
                    double low = e[at];
                    for (int n = 0; n < 8; n++) {
                        double h = e[at + DX[n] * GRID + DZ[n]];
                        if (h < low) {
                            low = h;
                            best = n + 1;
                        }
                    }
                    tile.down[to] = (byte) best;
                    tile.level[to] = e[at];
                }
            }
        }
        return tile;
    }

    private static int direction(int p, int q) {
        int d = q - p;
        return d == GRID ? 1 : d == 1 ? 2 : d == -GRID ? 3 : 4;
    }

    /** El camino por el collado mas bajo desde un hoyo hasta el primer punto mas bajo que el. */
    private static List<Integer> escape(double[] e, int a, int b) {
        int start = a * GRID + b;
        double pit = e[start];
        PriorityQueue<Open> open = new PriorityQueue<>((p, q) -> {
            int c = Double.compare(p.cost, q.cost);
            return c != 0 ? c : Double.compare(p.height, q.height);
        });
        int side = REACH * 2 + 1;
        int[] from = new int[side * side];
        Arrays.fill(from, -2);
        open.add(new Open(start, -1, pit, pit));
        while (!open.isEmpty()) {
            Open at = open.poll();
            int i = at.at / GRID - a + REACH, j = at.at % GRID - b + REACH;
            if (from[i * side + j] != -2) continue;
            from[i * side + j] = at.from;
            if (at.cost > pit + SADDLE) return null;
            if (at.height < pit) {
                List<Integer> way = new ArrayList<>();
                for (int p = at.at; p != -1; p = from[(p / GRID - a + REACH) * side + p % GRID - b + REACH]) way.add(0, p);
                return way;
            }
            for (int n = 0; n < 4; n++) {
                int ni = i + DX[n], nj = j + DZ[n];
                if (ni < 0 || nj < 0 || ni >= side || nj >= side || from[ni * side + nj] != -2) continue;
                int next = at.at + DX[n] * GRID + DZ[n];
                open.add(new Open(next, at.at, Math.max(at.cost, e[next]), e[next]));
            }
        }
        return null;
    }
}
