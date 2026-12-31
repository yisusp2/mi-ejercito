package com.miejercito.mundo.terreno;

import java.util.ArrayList;
import java.util.List;

import static com.miejercito.mundo.terreno.Noise.*;

/** Los cauces y lagos que salen de la red de drenaje, y como tallan el terreno. */
final class Rivers {
    /** Puntos que tienen que verter en uno para que lleve un rio de verdad. */
    private static final double SOURCE = 4;
    private static final int TILE = 128;
    private static final double REACH = 245;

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
    private static double half(double flow) { return clamp(3.5 * Math.pow(flow, 0.44), 6.5, 46); }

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
                    double r = 38 + 100 * rand(seed, i, j, 2);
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
                if (!fed) curve(found, x, z, (x + mx) / 2, (z + mz) / 2, mx, mz, Math.min(5, half), half, level,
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
        double depth = 2.2 + half1 * 0.23, px = ax, pz = az, pl = la, ph = half0;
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
        double reach = TILE / 2.0 + REACH + 4 + Math.max(p.half0, p.half1) * (p.lake ? 1.75 : 1);
        if (Math.min(p.x0, p.x1) - cx < reach && cx - Math.max(p.x0, p.x1) < reach
                && Math.min(p.z0, p.z1) - cz < reach && cz - Math.max(p.z0, p.z1) < reach) found.add(p);
    }

    /** Remansos y saltos: en vez de una rampa continua, tramos casi llanos separados por cascadas. */
    private static double falls(double level) {
        double from = GeoConfig.WATER + 5;
        if (level <= from) return level;
        // Escalones desiguales: de saltos de diez bloques a cataratas de treinta
        int band = 0;
        double step;
        while (level > from + (step = 15 + 27 * rand(4127, band, 0, 0))) {
            from += step;
            band++;
        }
        double t = (level - from) / step, drop = 0.09 / step;
        return from + step * (t < 1 - drop ? 0.22 * t / (1 - drop) : 0.22 + 0.78 * (t - 1 + drop) / drop);
    }

    private final Cache<List<Burrow>> springs = new Cache<>(6000, this::spring);

    interface Land {
        Geography.Column at(int x, int z);
    }

    /** Terreno ya tallado, para saber si junto al rio hay monte. Lo pone la geografia. */
    Land land;

    /** Aparta los cauces de las ciudades. */
    interface Detour {
        /**
         * Deja en "out" el punto por el que hay que preguntar en lugar de (x, z), por cuanto se multiplican
         * alli las distancias y cuantos bloques faltan para salir de la zona sin agua (negativo fuera).
         */
        void at(double x, double z, double[] out);
    }

    Detour detour;

    /** Donde el rio (o un brazo suyo) se mete en el monte: de ahi arranca su cueva. */
    private List<Burrow> spring(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        if (!river(i, j) || net.lake(i, j) > 0) return List.of();
        boolean head = true;
        for (int n = 0; n < 8 && head; n++) {
            int pi = i + Drainage.DX[n], pj = j + Drainage.DZ[n], d = net.down(pi, pj);
            head = !(d > 0 && pi + Drainage.DX[d - 1] == i && pj + Drainage.DZ[d - 1] == j && river(pi, pj));
        }
        if (!head && rand(seed, i, j, 8) > 0.7) return List.of();
        double nx = net.x(i, j), nz = net.z(i, j), x = nx, z = nz;
        // El cauce se dibuja deformado: se busca donde cae de verdad
        for (int n = 0; n < 5; n++) {
            double ox = 52 * wave(seed + 1, x, z, 310) + 13 * wave(seed + 2, x, z, 90);
            double oz = 52 * wave(seed + 3, x, z, 310) + 13 * wave(seed + 4, x, z, 90);
            x = nx - ox;
            z = nz - oz;
        }
        // Desde el agua, hacia donde la orilla se levanta antes
        double best = 0, bx = 0, bz = 0, fx = 0, fz = 0;
        int level = 0;
        for (int n = 0; n < 16; n++) {
            double a = n * Math.PI / 8, dx = Math.cos(a), dz = Math.sin(a);
            int top = -999, t = 0;
            for (; t < 64; t += 2) {
                Geography.Column c = land.at(floor(x + dx * t), floor(z + dz * t));
                boolean wet = c.wet() && c.river() && c.fluid() == Geography.WATER;
                if (wet) top = c.top();
                else if (top > -900 || t > 24) break;
            }
            if (top < GeoConfig.WATER || t >= 64) continue;
            int near = land.at(floor(x + dx * (t + 18)), floor(z + dz * (t + 18))).ground(),
                    far = land.at(floor(x + dx * (t + 50)), floor(z + dz * (t + 50))).ground();
            double rise = Math.min(near - top, 26) + Math.min(far - top, 26) * 0.6;
            if (near >= top + 12 && far >= top + 13 && rise > best) {
                best = rise;
                bx = dx;
                bz = dz;
                fx = x + dx * (t - 1);
                fz = z + dz * (t - 1);
                level = top;
            }
        }
        return best == 0 ? List.of() : List.of(Burrow.dig(seed + 40, i, j, fx, fz, bx, bz, level, land));
    }

    /** Los rios subterraneos que pueden pasar por ese chunk. */
    List<Burrow> burrows(int x, int z) {
        int ci = floor(x / Drainage.SPACING), cj = floor(z / Drainage.SPACING);
        int span = (int) Math.ceil(Burrow.LONGEST / Drainage.SPACING);
        List<Burrow> found = new ArrayList<>();
        for (int i = ci - span; i <= ci + span; i++) {
            for (int j = cj - span; j <= cj + span; j++) {
                for (Burrow b : springs.get(i, j)) if (b.near(x, z)) found.add(b);
            }
        }
        return found;
    }

    static final class Cut {
        /** Terreno ya tallado. */
        double ground;
        /** Nivel del agua, o -999 si la columna queda seca. */
        double water;
        boolean ice;
        /** Bloques hasta el agua mas cercana (negativo dentro). */
        double shore;
        /** Nivel del rio cercano, y su media anchura. */
        double level, wide;
        final double[] off = new double[4];
    }

    /**
     * Talla el terreno de una columna.
     *
     * @param canyon    0 a 1: lo encajonados que van aqui los rios
     * @param iceLevel  altura desde la que el agua es glaciar
     * @param c         distancia a la costa
     * @param detoured  si los cauces se apartan de las ciudades
     */
    void cut(double x, double z, double ground, double canyon, double iceLevel, double c, boolean detoured, Cut out) {
        out.ground = ground;
        out.water = -999;
        out.ice = false;
        out.shore = 999;
        out.level = -999;
        double[] off = out.off;
        off[0] = x;
        off[1] = z;
        off[2] = 1;
        off[3] = -999;
        if (detoured) detour.at(x, z, off);
        double qx = off[0] + 52 * wave(seed + 1, x, z, 310) + 13 * wave(seed + 2, x, z, 90);
        double qz = off[1] + 52 * wave(seed + 3, x, z, 310) + 13 * wave(seed + 4, x, z, 90);
        double scale = off[2], gap = off[3];
        Piece[] near = pieces.get(floor(qx / TILE), floor(qz / TILE));
        if (near.length == 0) return;
        double lakeShape = Double.NaN, sum = 0, weights = 0, best = 999, bed = 0, wide = 0;
        for (Piece p : near) {
            double dx = p.x1 - p.x0, dz = p.z1 - p.z0, len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : clamp(((qx - p.x0) * dx + (qz - p.z0) * dz) / len, 0, 1);
            double half = p.half0 + (p.half1 - p.half0) * t;
            double ox = qx - p.x0 - t * dx, oz = qz - p.z0 - t * dz, dist = Math.sqrt(ox * ox + oz * oz) * scale;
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
        // El escalon de cada salto se pierde al alejarse del rio: no deja cicatrices en el valle
        double calm = sum / weights;
        // Un glaciar no cae a saltos: es una lengua de hielo que baja con la ladera
        double level = lerp(smooth(-12, 14, calm - iceLevel), falls(calm), calm);
        if (best > 12) level = lerp(smooth(12, 70, best), level, calm - 0.35 * Math.min(12, calm - GeoConfig.WATER));
        // La orilla del lado de la ciudad
        if (gap > best) {
            best = gap;
            if (gap < 0) bed = Math.min(bed, 1.2 - gap * 0.7);
        }
        out.level = level;
        out.wide = wide;
        if (best < 0) {
            // Pozas hondas y vados, y barras de grava
            double pool = wave(seed + 6, x, z, 190) + 0.5 * wave(seed + 7, x, z, 70);
            bed = Math.max(1.2, bed * clamp(0.95 + 1.15 * pool, 0.22, 2.3));
        }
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
        double open = clamp(44 + above * 0.85 + wide * 0.7, 44, REACH - 10), gorge = clamp(13 + above * 0.16, 13, 60);
        double width = lerp(canyon, open, gorge);
        // Donde el terreno queda mas bajo que el rio, una loma ancha y no un muro
        double below = level - ground;
        if (below > 4) width = Math.max(width, Math.min(REACH - 10, 18 + below * 1.7));
        double u = best / width;
        if (u >= 1) return;
        double floor = level + 0.9 + 0.035 * best;
        double g = lerp(Math.pow(smooth(0, 1, u), below > 4 ? 1 : lerp(canyon, 1.0, 1.7)), floor, ground);
        // Orillas siempre por encima del agua
        if (best < 5) g = Math.max(g, top + 1);
        out.ground = g;
    }
}
