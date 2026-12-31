package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Geography.Column;

import static com.miejercito.mundo.terreno.Caverns.*;
import static com.miejercito.mundo.terreno.Noise.*;

/**
 * Un rio que se mete en el monte y sigue por dentro: llano, en rapidos cuesta abajo o despenandose en una
 * gran sala. Nunca se corta: siempre acaba en un lago subterraneo.
 */
final class Burrow {
    /** Lo mas lejos que llega de su boca, contando la ultima sala. */
    static final double LONGEST = 330;
    private static final double STEP = 5;
    private static final int BEFORE = 2;

    private final int id, n;
    private final double[] x, z;
    /** Nivel del agua en el tramo que empieza en cada punto. */
    private final int[] level;
    private final double wide;
    /** Salas: x, z, radio, nivel, techo y, si cae agua, desde donde. */
    private final double[][] rooms;
    private final double minX, maxX, minZ, maxZ;

    private Burrow(int id, double[] x, double[] z, int[] level, int n, double wide, double[][] rooms) {
        this.id = id;
        this.x = x;
        this.z = z;
        this.level = level;
        this.n = n;
        this.wide = wide;
        this.rooms = rooms;
        double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
        for (int i = 0; i < n; i++) {
            x0 = Math.min(x0, x[i]);
            x1 = Math.max(x1, x[i]);
            z0 = Math.min(z0, z[i]);
            z1 = Math.max(z1, z[i]);
        }
        minX = x0;
        maxX = x1;
        minZ = z0;
        maxZ = z1;
    }

    boolean near(double px, double pz) {
        return px > minX - 48 && px < maxX + 48 && pz > minZ - 48 && pz < maxZ + 48;
    }

    /** Traza el curso desde la boca, hacia dentro del monte. */
    static Burrow dig(int seed, int i, int j, double x0, double z0, double dx, double dz, int from, Rivers.Land land) {
        int id = mix(seed, i, j), kind = (int) (rand(seed, i, j, 0) * 3), count = 26 + (int) (24 * rand(seed, i, j, 1));
        double[] x = new double[count + BEFORE], z = new double[count + BEFORE];
        int[] level = new int[count + BEFORE];
        double heading = Math.atan2(dz, dx), px = x0, pz = z0;
        int now = from, plunge = kind == 2 ? 8 + (int) (4 * rand(seed, i, j, 2)) : -1, since = 0;
        double[] hall = null;
        for (int k = 0; k < BEFORE; k++) {
            x[k] = x0 - dx * STEP * (BEFORE - k) * 0.7;
            z[k] = z0 - dz * STEP * (BEFORE - k) * 0.7;
            level[k] = from;
        }
        for (int k = BEFORE; k < x.length; k++) {
            int s = k - BEFORE;
            x[k] = px;
            z[k] = pz;
            since++;
            // El techo de monte que tiene encima, mirando tambien a los lados
            if (s > 4) {
                int cover = Math.min(land.at(floor(px), floor(pz)).ground(), Math.min(land.at(floor(px + 9), floor(pz + 9)).ground(),
                        land.at(floor(px - 9), floor(pz - 9)).ground()));
                int want = now;
                if (s == plunge) want = now - 18 - (int) (26 * rand(seed, i, j, 3));
                else if (kind == 1 && s > 6 && since >= 2) want = now - (rand(id, k, 0, 0) < 0.2 ? 5 : 1);
                else if (kind != 1 && since >= 9) want = now - 1;
                want = Math.max(Math.min(want, cover - 17), -44);
                if (want < now) {
                    if (s == plunge) hall = new double[] {px + Math.cos(heading) * 11, pz + Math.sin(heading) * 11,
                            21 + 8 * rand(seed, i, j, 4), want, now + 11, now};
                    now = want;
                    since = 0;
                }
            }
            level[k] = now;
            double turn = 0.75 * wave(id, k * STEP, 0, 62) + 0.35 * wave(id + 1, k * STEP, 0, 24);
            double a = heading + (s < 5 ? 0 : turn);
            px += Math.cos(a) * STEP;
            pz += Math.sin(a) * STEP;
        }
        int last = x.length - 1;
        double r = 19 + 13 * rand(seed, i, j, 5);
        double[] lake = {x[last], z[last], r, now, now + r * 0.85, -999};
        return new Burrow(id, x, z, level, x.length, 4.2 + 1.9 * rand(seed, i, j, 6),
                hall == null ? new double[][] {lake} : new double[][] {lake, hall});
    }

    void write(Forms.Edit edit, Column c, int px, int pz, int lx, int lz) {
        if (c.wet() || px < minX - 40 || px > maxX + 40 || pz < minZ - 40 || pz > maxZ + 40) return;
        // El tramo mas cercano
        double best = 1e9, along = 0;
        int at = 0;
        for (int i = 0; i + 1 < n; i++) {
            double dx = x[i + 1] - x[i], dz = z[i + 1] - z[i], ex = px - x[i], ez = pz - z[i];
            if (Math.abs(ex) + Math.abs(ez) > 40) continue;
            double t = clamp((ex * dx + ez * dz) / (dx * dx + dz * dz), 0, 1), d = Math.hypot(ex - t * dx, ez - t * dz);
            if (d < best) {
                best = d;
                along = t;
                at = i;
            }
        }
        double r = wide + 1.8 + 1.5 * wave(id + 2, px, pz, 15);
        int here = level[at], ground = c.ground();
        boolean mouth = at < BEFORE + 2;
        double[] in = null;
        double deep = 1;
        for (double[] m : rooms) {
            double d = Math.hypot(px - m[0], pz - m[1]) * (1 + 0.16 * wave(id + 3, px, pz, 21)) / m[2];
            if (d < deep) {
                deep = d;
                in = m;
            }
        }
        double roof = in == null ? -999 : dome(in, deep, px, pz, ground);
        if (best < r && ground > here) {
            channel(edit, c, px, pz, lx, lz, best, r, at, along, mouth, roof);
            return;
        }
        if (in != null) {
            if (best < r + 2.2 && here > in[3] + 1) {
                // El espolon por el que llega el rio antes de caer
                wall(edit, c, lx, lz, (int) in[3] - 5, here + 1);
                for (int y = here + 2; y <= roof; y++) edit.set(lx, y, lz, AIR);
            } else {
                room(edit, px, pz, lx, lz, deep, in, (int) roof);
            }
            return;
        }
        // Paredes macizas, para que el agua no se vaya por otra cueva
        if (best < r + 3.2) {
            int high = at > 0 ? Math.max(here, Math.min(level[at - 1], here + 60)) : here;
            wall(edit, c, lx, lz, here - 6, high + 1);
            if (mouth) {
                for (int y = here - 1; y <= Math.min(here + 11, ground); y++) {
                    if (edit.out.at(lx, y, lz) != AIR) edit.set(lx, y, lz, COBBLE);
                }
            }
        }
        for (double[] m : rooms) {
            double d = Math.hypot(px - m[0], pz - m[1]) * (1 + 0.16 * wave(id + 3, px, pz, 21));
            if (d < m[2] + 4) wall(edit, c, lx, lz, (int) m[3] - 9, (int) m[3] + 1);
        }
    }

    private static void wall(Forms.Edit edit, Column c, int lx, int lz, int from, int to) {
        for (int y = from; y <= Math.min(to, c.ground()); y++) {
            byte was = edit.out.at(lx, y, lz);
            if (was == AIR || was == WATER) edit.set(lx, y, lz, ROCK);
        }
    }

    private void channel(Forms.Edit edit, Column c, int px, int pz, int lx, int lz, double side, double r, int at,
                         double along, boolean mouth, double least) {
        int here = level[at], before = at > 0 ? level[at - 1] : here, ground = c.ground();
        double bow = Math.sqrt(1 - side / r * (side / r)), from = along * STEP;
        // Al pie de un salto la galeria baja desde el techo de arriba
        double lift = 4 + 7.5 * bow + 1.5 * wave(id + 4, px, pz, 11);
        double roof = here + lift;
        if (before > here) roof = Math.max(roof, before + lift - from * (before - here > 8 ? 1.2 : 2.5));
        double calm = side / (wide + 0.4);
        // Junto a las paredes queda una orilla por la que se puede andar
        boolean bank = calm >= 1 && !mouth;
        int bed = bank ? here + 1 : here - 1 - (int) (2.8 * (1 - calm * calm) * (before - here > 8 && from < 5 ? 1.8 : 1));
        int fall = before > here && from < 1.6 && !bank ? before : -999, top = Math.min((int) Math.max(roof, least), ground);
        for (int y = Math.min(bed, here) - 4; y <= bed; y++) {
            byte was = edit.out.at(lx, y, lz);
            if (y == bed) edit.set(lx, y, lz, bank ? (rand(id + 5, px, pz, 0) < 0.4 ? MOSS : ROCK) : COBBLE);
            else if (was == AIR || was == WATER) edit.set(lx, y, lz, ROCK);
        }
        for (int y = bed + 1; y <= top; y++) edit.set(lx, y, lz, y <= here ? WATER : y <= fall ? FALL : AIR);
        if (top < ground) {
            if (mouth) for (int y = top + 1; y <= Math.min(top + 3, ground); y++) edit.set(lx, y, lz, COBBLE);
            if (fall < 0 && rand(id + 6, px, pz, 0) < (mouth ? 0.16 : 0.07)) {
                Forms.vine(edit, lx, lz, top, here + 2, 1 + (int) (6 * rand(id + 6, px, pz, 1)), px, pz, id + 7);
            }
        }
    }

    private double dome(double[] m, double d, int px, int pz, int ground) {
        return Math.min(m[3] + 3 + (m[4] - m[3] - 3) * Math.pow(Math.sqrt(1 - d * d), 0.7) + 2 * wave(id + 8, px, pz, 9), ground - 8);
    }

    private void room(Forms.Edit edit, int px, int pz, int lx, int lz, double d, double[] m, int roof) {
        int here = (int) m[3];
        double shore = 0.74 + 0.12 * wave(id + 9, px, pz, 17);
        int bed = d < shore ? here - 1 - (int) (6 * (1 - d / shore)) : here + 1 + (int) ((d - shore) * 11);
        for (int y = Math.min(bed, here) - 5; y < bed; y++) {
            byte was = edit.out.at(lx, y, lz);
            if (was == AIR || was == WATER) edit.set(lx, y, lz, ROCK);
        }
        edit.set(lx, bed, lz, bed < here ? COBBLE : rand(id + 5, px, pz, 0) < 0.7 ? MOSS : ROCK);
        for (int y = bed + 1; y <= roof; y++) edit.set(lx, y, lz, y <= here ? WATER : AIR);
        if (bed > here && roof > bed + 2 && rand(id + 10, px, pz, 0) < 0.2) edit.set(lx, bed + 1, lz, PLANT);
        if (roof > here + 4 && rand(id + 6, px, pz, 0) < 0.07) {
            Forms.vine(edit, lx, lz, roof, here + 3, 2 + (int) (9 * rand(id + 6, px, pz, 1)), px, pz, id + 7);
        }
    }
}
