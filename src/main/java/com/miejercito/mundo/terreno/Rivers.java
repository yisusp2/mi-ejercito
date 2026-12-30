package com.miejercito.mundo.terreno;

import java.util.ArrayList;
import java.util.List;

import static com.miejercito.mundo.terreno.Noise.*;

/** Los cauces y lagos que salen de la red de drenaje, y como tallan el terreno. */
final class Rivers {
    /** Puntos que tienen que verter en uno para que lleve un rio de verdad. */
    private static final double SOURCE = 5;
    private static final int TILE = 128;
    private static final double REACH = 235;

    private final int seed;
    private final Drainage net;
    private final Cache<Piece[]> pieces = new Cache<>(6000, this::gather);

    /** Un tramo de cauce, o un lago si es un punto. */
    record Piece(double x0, double z0, double x1, double z1, double half0, double half1, double level0, double level1,
                 double depth, boolean lake) {}

    Rivers(int seed, Drainage net) {
        this.seed = seed + 8000;
        this.net = net;
    }

    /** Media anchura del cauce segun lo que recoge. */
    private static double half(double flow) { return clamp(1.15 * Math.pow(flow, 0.5), 2.6, 34); }

    /** Nivel del agua: algo por debajo del terreno, y siempre creciente con el. */
    private static double surface(double level) {
        double up = Math.max(0, level - GeoConfig.WATER - 0.5);
        return GeoConfig.WATER + 0.35 + (up < 6 ? up * 0.35 : up - 3.9);
    }

    private boolean river(int i, int j) { return net.down(i, j) > 0 && net.flow(i, j) >= SOURCE; }

    private Piece[] gather(long key) {
        double cx = (Cache.x(key) + 0.5) * TILE, cz = (Cache.z(key) + 0.5) * TILE;
        int ci = floor(cx / Drainage.SPACING), cj = floor(cz / Drainage.SPACING);
        List<Piece> found = new ArrayList<>();
        for (int i = ci - 4; i <= ci + 4; i++) {
            for (int j = cj - 4; j <= cj + 4; j++) {
                int down = net.down(i, j);
                if (down == Drainage.SEA) continue;
                double lake = net.lake(i, j), x = net.x(i, j), z = net.z(i, j), level = surface(net.level(i, j));
                boolean river = river(i, j);
                if (lake > 0) {
                    lake(found, i, j, x, z, lake, level, 5 + lake * (0.05 + 0.1 * rand(seed, i, j, 0)), cx, cz);
                } else if (river && rand(seed, i, j, 1) < 0.06 && net.flow(i, j) > 14) {
                    // Un lago en mitad del curso
                    double r = 34 + 80 * rand(seed, i, j, 2);
                    lake(found, i, j, x, z, r, level, 5 + r * 0.1, cx, cz);
                }
                if (!river) continue;
                int ni = i + Drainage.DX[down - 1], nj = j + Drainage.DZ[down - 1];
                double half = half(net.flow(i, j)), nx = net.x(ni, nj), nz = net.z(ni, nj);
                double nextLevel = surface(net.level(ni, nj));
                boolean mouth = net.down(ni, nj) == Drainage.SEA;
                double mx = (x + nx) / 2, mz = (z + nz) / 2, ml = (level + nextLevel) / 2;
                boolean fed = false;
                for (int n = 0; n < 8; n++) {
                    int pi = i + Drainage.DX[n], pj = j + Drainage.DZ[n], d = net.down(pi, pj);
                    if (d <= 0 || pi + Drainage.DX[d - 1] != i || pj + Drainage.DZ[d - 1] != j || !river(pi, pj)) continue;
                    fed = true;
                    curve(found, (net.x(pi, pj) + x) / 2, (net.z(pi, pj) + z) / 2, x, z, mx, mz,
                            half(net.flow(pi, pj)), half, (surface(net.level(pi, pj)) + level) / 2, level, ml, cx, cz);
                }
                // El manantial o el lago del que nace
                if (!fed) curve(found, x, z, (x + mx) / 2, (z + mz) / 2, mx, mz, Math.min(2, half), half, level,
                        (level + ml) / 2, ml, cx, cz);
                if (mouth) {
                    double ex = mx + (nx - mx) * 2, ez = mz + (nz - mz) * 2;
                    curve(found, mx, mz, nx, nz, ex, ez, half, half * 1.5, ml, nextLevel, nextLevel, cx, cz);
                    // Delta: los rios grandes se abren en brazos
                    if (net.flow(i, j) > 90) {
                        double px = -(nz - z) * 0.55, pz = (nx - x) * 0.55;
                        for (int side = -1; side <= 1; side += 2) {
                            curve(found, mx, mz, (mx + nx) / 2 + px * side * 0.6, (mz + nz) / 2 + pz * side * 0.6,
                                    nx + px * side * 1.4, nz + pz * side * 1.4, half * 0.7, half * 0.5, ml, nextLevel,
                                    nextLevel, cx, cz);
                        }
                    }
                }
            }
        }
        return found.toArray(new Piece[0]);
    }

    /** Lagos alargados, mas anchos por un extremo que por el otro. */
    private void lake(List<Piece> found, int i, int j, double x, double z, double r, double level, double depth,
                      double cx, double cz) {
        double a = rand(seed, i, j, 5) * Math.PI * 2, d = r * (0.2 + 0.9 * rand(seed, i, j, 6));
        double dx = Math.cos(a) * d, dz = Math.sin(a) * d;
        add(found, new Piece(x - dx, z - dz, x + dx, z + dz, r * 0.85, r * (0.35 + 0.4 * rand(seed, i, j, 7)), level, level,
                depth, true), cx, cz);
    }

    private static void curve(List<Piece> found, double ax, double az, double bx, double bz, double cx, double cz,
                              double half0, double half1, double la, double lb, double lc, double tx, double tz) {
        int steps = 6;
        double depth = 1.6 + half1 * 0.24, px = ax, pz = az, pl = la, ph = half0;
        for (int s = 1; s <= steps; s++) {
            double t = s / (double) steps, u = 1 - t;
            double x = u * u * ax + 2 * u * t * bx + t * t * cx, z = u * u * az + 2 * u * t * bz + t * t * cz;
            double l = u * u * la + 2 * u * t * lb + t * t * lc, h = half0 + (half1 - half0) * t;
            add(found, new Piece(px, pz, x, z, ph, h, pl, l, depth, false), tx, tz);
            px = x;
            pz = z;
            pl = l;
            ph = h;
        }
    }

    private static void add(List<Piece> found, Piece p, double cx, double cz) {
        double reach = TILE / 2.0 + REACH + 95 + Math.max(p.half0, p.half1) * (p.lake ? 1.75 : 1);
        if (Math.min(p.x0, p.x1) - cx < reach && cx - Math.max(p.x0, p.x1) < reach
                && Math.min(p.z0, p.z1) - cz < reach && cz - Math.max(p.z0, p.z1) < reach) found.add(p);
    }

    /** Remansos y saltos: en vez de una rampa continua, tramos casi llanos separados por cascadas. */
    private static double falls(double level) {
        double from = GeoConfig.WATER + 5, step = 14;
        if (level <= from) return level;
        double t = (level - from) / step, band = Math.floor(t);
        t -= band;
        double drop = 0.006;
        return from + step * (band + (t < 1 - drop ? 0.25 * t / (1 - drop) : 0.25 + 0.75 * (t - 1 + drop) / drop));
    }

    static final class Cut {
        /** Terreno ya tallado. */
        double ground;
        /** Nivel del agua, o -999 si la columna queda seca. */
        double water;
        boolean ice;
        /** Bloques hasta el agua mas cercana (negativo dentro). */
        double shore;
    }

    /**
     * Talla el terreno de una columna.
     *
     * @param canyon    0 a 1: lo encajonados que van aqui los rios
     * @param iceLevel  altura desde la que el agua es glaciar
     * @param c         distancia a la costa
     */
    void cut(double x, double z, double ground, double canyon, double iceLevel, double c, Cut out) {
        out.ground = ground;
        out.water = -999;
        out.ice = false;
        out.shore = 999;
        Piece[] near = pieces.get(floor(x / TILE), floor(z / TILE));
        if (near.length == 0) return;
        double qx = x + 52 * wave(seed + 1, x, z, 310) + 13 * wave(seed + 2, x, z, 90);
        double qz = z + 52 * wave(seed + 3, x, z, 310) + 13 * wave(seed + 4, x, z, 90);
        double lakeShape = Double.NaN, sum = 0, weights = 0, best = 999, bed = 0, wide = 0;
        for (Piece p : near) {
            double dx = p.x1 - p.x0, dz = p.z1 - p.z0, len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : clamp(((qx - p.x0) * dx + (qz - p.z0) * dz) / len, 0, 1);
            double half = p.half0 + (p.half1 - p.half0) * t;
            double ox = qx - p.x0 - t * dx, oz = qz - p.z0 - t * dz, dist = Math.sqrt(ox * ox + oz * oz);
            if (dist > half * (p.lake ? 1.75 : 1) + REACH) continue;
            if (p.lake) {
                if (Double.isNaN(lakeShape)) lakeShape = clamp(fbm(seed + 5, x, z, 210, 4) * 1.6, -0.75, 0.75);
                half *= 1 + lakeShape;
            }
            double edge = dist - half, d = Math.max(0, edge);
            double weight = p.lake ? 40 / ((d * d + 0.01) * (d + 1)) : 1 / ((d + 2) * (d + 2) * (d + 2));
            sum += weight * (p.level0 + (p.level1 - p.level0) * t);
            weights += weight;
            if (edge < best) {
                best = edge;
                wide = half;
            }
            if (edge < 0) bed = Math.max(bed, p.depth * Math.pow(1 - (dist / half) * (dist / half), 0.7));
        }
        if (weights == 0) return;
        double level = falls(sum / weights);
        // Por encima de las nieves el rio es un glaciar, mucho mas ancho que el agua que deja
        double frost = level - iceLevel;
        if (frost > 0) {
            double more = 26 * smooth(0, 45, frost);
            best -= more;
            wide += more;
            bed = Math.max(bed, smooth(0, -wide * 0.7, best) * (4 + more * 0.7));
        }
        out.shore = best;
        if (c <= 0 && ground < GeoConfig.WATER && level < GeoConfig.WATER + 3) {
            // En el mar el rio solo sigue como un canal en el fondo
            if (best < 0) out.ground = Math.min(ground, GeoConfig.WATER - bed * 0.8);
            return;
        }
        double top = Math.floor(level);
        if (best < 0) {
            out.water = top;
            out.ice = frost > 0;
            out.ground = top - Math.max(1, bed);
            return;
        }
        double above = Math.max(0, ground - level);
        double open = clamp(48 + above * 0.85 + wide, 48, REACH - 10), gorge = clamp(13 + above * 0.16, 13, 60);
        double width = lerp(canyon, open, gorge);
        double u = best / width;
        if (u >= 1) return;
        double floor = level + 0.9 + 0.035 * best;
        double g = lerp(Math.pow(smooth(0, 1, u), lerp(canyon, 1.0, 1.7)), floor, ground);
        // Orillas siempre por encima del agua
        if (best < 5) g = Math.max(g, top + 1);
        out.ground = g;
    }
}
