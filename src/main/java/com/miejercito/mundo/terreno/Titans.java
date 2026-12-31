package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static com.miejercito.mundo.terreno.Caverns.*;
import static com.miejercito.mundo.terreno.Noise.*;

/**
 * Los esqueletos de los titanes. Cada casilla de su cordillera puede tener uno: el terreno decide de que tipo
 * (caido en un valle, enterrado en una ladera, fosil en una pared...) y la semilla la especie, el tamano, la
 * postura y lo que ha quedado de el. El cuerpo se arma con modulos: columna, costillas, pelvis, miembros,
 * manos y craneo.
 */
public final class Titans {
    private static final double CELL = 880;
    private static final int TRIES = 40, CHOOSY = 30;

    /** Como han llegado los restos hasta hoy. */
    public enum Rest {
        FALLEN("titan caido"), BURIED("titan enterrado"), FOSSIL("titan fosilizado"), SKULL("craneo ancestral"),
        CAGE("caja toracica"), LIMB("brazo de titan");

        public final String label;

        Rest(String label) { this.label = label; }
    }

    /** Un gigante de dos piernas, una bestia de cuatro patas y cola, o una sierpe. */
    private enum Species { GIANT, BEAST, WYRM }

    /** Unos restos: su tipo, donde estan y lo que media el titan entero. */
    public record Remains(Rest rest, int x, int y, int z, int length) {}

    private record Spot(Rest rest, Species species, double x, double z, double angle, double length, boolean whole, int id, double reach) {}

    private record Body(Spot spot, Limbs limbs, double reach) {}

    private final int seed;
    private final GeoConfig.Titans config;
    private final Geography geo;
    private final Forms forms;
    private final Cache<Optional<Spot>> spots = new Cache<>(2000, this::spot);
    private final Cache<Optional<Body>> bodies = new Cache<>(600, this::body);

    Titans(int seed, GeoConfig.Titans config, Geography geo, Forms forms) {
        this.seed = seed + 37000;
        this.config = config;
        this.geo = geo;
        this.forms = forms;
    }

    private Column at(double x, double z) { return geo.plain(floor(x), floor(z)); }

    private double roll(Spot s, int a, int b) { return rand(s.id, a, b, 0); }

    // ---------- Donde ----------

    private Optional<Spot> spot(long key) {
        int i = Cache.x(key), j = Cache.z(key), s = seed;
        if (rand(s, i, j, 0) > config.remains()) return Optional.empty();
        double cx = (i + 0.5) * CELL, cz = (j + 0.5) * CELL;
        if (geo.climate(floor(cx), floor(cz), Geography.TITAN) <= 0 && geo.climate(floor(cx + 300), floor(cz + 300), Geography.TITAN) <= 0
                && geo.climate(floor(cx - 300), floor(cz - 300), Geography.TITAN) <= 0) return Optional.empty();
        // Los mayores son contados
        double size = rand(s, i, j, 1), small = config.smallest(), large = Math.max(small, config.largest());
        double length = small + (large - small) * (size < 0.4 ? 0.02 + 0.45 * size : size < 0.78 ? 0.2 + 1.0 * (size - 0.4) : 0.6 + 1.8 * (size - 0.78));
        length = Math.min(length, large);
        int id = mix(s, i, j);
        Species species = Species.values()[(int) (rand(s, i, j, 2) * 2.99)];
        boolean whole = rand(s, i, j, 3) < config.whole();
        // Primero se busca un sitio para el tipo que ha tocado; si no aparece, lo que pida el terreno
        double pick = rand(s, i, j, 4) * (0.8 + config.buried() * 0.45), under = config.buried() * 0.45;
        Rest want = pick < under ? Rest.BURIED : (pick -= under) < 0.27 ? Rest.FALLEN : pick < 0.44 ? Rest.CAGE : pick < 0.65 ? Rest.SKULL
                : pick < 0.72 ? Rest.LIMB : Rest.FOSSIL;
        for (int n = 0; n < TRIES; n++) {
            double x = cx + (rand(s, i, j, 10 + n * 3) - 0.5) * CELL * 0.68, z = cz + (rand(s, i, j, 11 + n * 3) - 0.5) * CELL * 0.68;
            if (geo.climate(floor(x), floor(z), Geography.TITAN) < 0.75) continue;
            // Un titan grande que no cabe se cambia por otro menor
            double long1 = Math.max(small, length * (1 - 0.018 * n)), angle = rand(s, i, j, 12 + n * 3) * Math.PI * 2;
            Spot found = suit(x, z, angle, long1, species, whole, id, rand(s, i, j, 140 + n), n < CHOOSY ? want : null);
            if (found == null || geo.built(floor(x), floor(z), (int) found.reach + 20) || forms.cave(x, z, found.reach * 0.8)) continue;
            return Optional.of(found);
        }
        return Optional.empty();
    }

    /** Que restos pegan en ese terreno, si es que pega alguno. */
    private Spot suit(double x, double z, double angle, double length, Species species, boolean whole, int id, double roll, Rest want) {
        Column c = at(x, z);
        if (c.wet() || c.ground() > config.highest() - 90) return null;
        double near = length * 0.16, sx = 0, sz = 0;
        int low = 9999, high = -9999, wet = 0;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            Column o = at(x + Math.cos(a) * near, z + Math.sin(a) * near);
            low = Math.min(low, o.ground());
            high = Math.max(high, o.ground());
            sx += Math.cos(a) * o.ground();
            sz += Math.sin(a) * o.ground();
            if (o.wet()) wet++;
        }
        double steep = (high - low) / (near * 2), down = Math.atan2(-sz, -sx);
        Rest rest;
        if (want != null) {
            boolean good = switch (want) {
                case FALLEN -> steep < 0.5 && wet == 0;
                case CAGE -> steep < 0.6;
                case BURIED -> steep < 1.1 && wet == 0;
                case SKULL -> steep > 0.35 && steep < 2;
                case LIMB -> steep < 1.2;
                case FOSSIL -> steep > 1.2 && steep < 4;
            };
            rest = good ? want : null;
        } else if (steep < 0.42) {
            rest = wet > 0 ? Rest.CAGE : roll < config.buried() * 0.6 ? Rest.BURIED : roll < 0.78 ? Rest.FALLEN : roll < 0.9 ? Rest.CAGE : Rest.LIMB;
        } else if (steep < 1.15) {
            rest = roll < 0.4 ? Rest.SKULL : roll < 0.4 + config.buried() * 0.8 ? Rest.BURIED : roll < 0.82 ? Rest.LIMB : Rest.FOSSIL;
        } else {
            rest = steep < 4 && roll < 0.35 ? Rest.FOSSIL : steep < 2.2 && roll > 0.6 ? Rest.SKULL : null;
        }
        if (rest == null) return null;
        if (rest == Rest.SKULL || rest == Rest.LIMB) {
            // Tiene que salir de un monte, no coronar una cumbre
            double back = length * (rest == Rest.SKULL ? 0.2 : 0.14);
            if (at(x - Math.cos(down) * back, z - Math.sin(down) * back).ground() < c.ground() + back * 0.3) {
                if (rest != Rest.LIMB || steep > 0.42) return null;
            }
        }
        // Los cuerpos tendidos siguen la ladera a lo largo, no cuesta abajo
        if (rest == Rest.BURIED || rest == Rest.FALLEN) angle = steep > 0.2 ? down + Math.PI / 2 : angle;
        if (rest == Rest.FOSSIL) angle = down + Math.PI / 2;
        if (rest == Rest.SKULL || rest == Rest.LIMB) angle = down + (rand(id, 5, 5, 0) - 0.5) * 0.6;
        if (rest == Rest.CAGE) length = Math.min(config.largest() * 1.05, length * 1.25);
        double reach = switch (rest) {
            case FALLEN, BURIED, FOSSIL -> length * 0.56 + 12;
            case SKULL -> length * 0.24 + 10;
            case CAGE -> length * 0.3 + 12;
            case LIMB -> length * 0.26 + 10;
        };
        if (rest == Rest.FALLEN || rest == Rest.BURIED) {
            // Que el eje no salte de un monte a otro
            int least = 9999, most = -9999;
            for (int k = -4; k <= 4; k++) {
                Column o = at(x + Math.cos(angle) * length * 0.11 * k, z + Math.sin(angle) * length * 0.11 * k);
                if (o.wet() && o.top() - o.ground() > 5) return null;
                least = Math.min(least, o.ground());
                most = Math.max(most, o.ground());
            }
            if (most - least > length * 0.24) return null;
        }
        return new Spot(rest, species, x, z, angle, length, whole, id, reach);
    }

    private Optional<Body> body(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        Spot s = spots.get(i, j).orElse(null);
        if (s == null) return Optional.empty();
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                if (di == 0 && dj == 0) continue;
                Spot o = spots.get(i + di, j + dj).orElse(null);
                if (o != null && o.id > s.id && Math.hypot(o.x - s.x, o.z - s.z) < o.reach + s.reach) return Optional.empty();
            }
        }
        Limbs l = new Limbs(s.id);
        l.pits = config.erosion() * (s.whole ? 0.45 : 0.75) * (0.6 + 0.6 * roll(s, 0, 1));
        l.embed = s.rest == Rest.FOSSIL ? 26 : 14;
        new Builder(l, s).build();
        return l.isEmpty() ? Optional.empty() : Optional.of(new Body(s, l, l.reach(s.x, s.z)));
    }

    // ---------- El cuerpo ----------

    /** Arma unos restos. Las medidas van en partes del largo total ("u" es la centesima parte). */
    private final class Builder {
        final Limbs l;
        final Spot s;
        final double u, cos, sin;
        /** Altura del suelo a lo largo del eje, alisada, cada cincuentavo del cuerpo. */
        final double[] line = new double[71];
        /** Lo que se ha hundido el cuerpo. */
        double sunk;
        /** Altura del eje de los fosiles de pared. */
        double middle;

        Builder(Limbs l, Spot s) {
            this.l = l;
            this.s = s;
            u = s.length / 100;
            cos = Math.cos(s.angle);
            sin = Math.sin(s.angle);
            middle = at(s.x, s.z).ground();
            for (int k = 0; k < line.length; k++) line[k] = ground((k - 35) * 2, 0);
            for (int pass = 0; pass < 14; pass++) {
                double[] was = line.clone();
                for (int k = 1; k + 1 < line.length; k++) line[k] = (was[k - 1] + was[k] * 2 + was[k + 1]) / 4;
            }
        }

        double ground(double along, double side) {
            return at(s.x + (along * cos - side * sin) * u, s.z + (along * sin + side * cos) * u).ground();
        }

        /** Un punto del cuerpo: "along" y "side" desde el centro, "up" sobre el suelo. */
        double[] p(double along, double side, double up) {
            double x = s.x + (along * cos - side * sin) * u, z = s.z + (along * sin + side * cos) * u, y;
            if (s.rest == Rest.FOSSIL) {
                // Estampado en la pared: lo que era ancho es alto, y cada hueso busca la roca a su altura
                double nx = sin, nz = -cos;
                x = s.x + along * cos * u;
                z = s.z + along * sin * u;
                y = middle + side * u;
                double out = 70;
                while (out > -70 && at(x + nx * out, z + nz * out).ground() < y) out -= 2;
                if (out <= -70 || out >= 70) return null;
                out += 0.5 + Math.min(up, 6) * u * 0.22;
                x += nx * out;
                z += nz * out;
            } else {
                double k = clamp(along / 2 + 35, 0, line.length - 1.001);
                y = lerp(k - Math.floor(k), line[(int) k], line[(int) k + 1]) + up * u - sunk;
            }
            return new double[] {x, y, z};
        }

        /** El mismo punto, pero apoyado en el suelo de ahi. */
        double[] lying(double along, double side, double up) {
            double[] q = p(along, side, up);
            if (q != null && s.rest != Rest.FOSSIL) q[1] = Math.max(q[1], at(q[0], q[2]).ground() + up * u * 0.5 - sunk);
            return q;
        }

        void tube(double[] a, double[] b, double r0, double r1) {
            // Un fosil se corta donde se acaba la pared, o donde esta hace un entrante
            if (a == null || b == null || s.rest == Rest.FOSSIL && a != b && Math.hypot(a[0] - b[0], a[2] - b[2]) > 26 * u) return;
            l.style(Math.min(1.6, r0 * u * 0.22), 4.5);
            l.add(a[0], a[1], a[2], Math.max(0.8, r0 * u), b[0], b[1], b[2], Math.max(0.7, r1 * u), TITAN_BONE);
        }

        void ball(double[] a, double r) { tube(a, a, r, r); }

        /** Un hueso largo, con sus dos cabezas. */
        void bone(double[] a, double[] b, double r) {
            if (a == null || b == null) return;
            double[] m = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
            tube(a, m, r * 1.15, r * 0.8);
            tube(m, b, r * 0.8, r * 1.1);
            ball(a, r * 1.55);
            ball(b, r * 1.45);
        }

        boolean lost(int part, int which, double chance) { return !s.whole && roll(s, part, which) < chance; }

        void build() {
            switch (s.rest) {
                case SKULL -> {
                    double size = s.length * 0.23;
                    double[] at = {s.x - cos * size * 0.12, at(s.x, s.z).ground() + size * (0.16 - 0.14 * roll(s, 1, 0)), s.z - sin * size * 0.12};
                    skull(at, s.angle, 0.16 * (roll(s, 1, 1) - 0.5), size, s.species, roll(s, 1, 2) < 0.7);
                    // Unas vertebras del cuello, si asoman
                    for (int k = 1; k < 5; k++) {
                        if (lost(2, k, 0.4)) continue;
                        double d = size * (0.5 + 0.2 * k), x = s.x - cos * d, z = s.z - sin * d;
                        vertebra(new double[] {x, at(x, z).ground() + size * 0.04, z}, s.angle, size * 0.075, 1.6);
                    }
                }
                case CAGE -> cage();
                case LIMB -> arm();
                default -> whole();
            }
        }

        /** Una vertebra: cuerpo, apofisis hacia arriba y dos alas. */
        void vertebra(double[] c, double way, double r, double tall) {
            if (c == null) return;
            if (s.rest == Rest.FOSSIL) {
                // De lado: la apofisis va por la pared
                l.style(Math.min(1.4, r * 0.2), 4);
                l.add(c[0], c[1], c[2], r, c[0], c[1], c[2], r, TITAN_BONE);
                l.add(c[0], c[1], c[2], r * 0.55, c[0] - Math.cos(way) * r, c[1] + r * tall, c[2] - Math.sin(way) * r, r * 0.35, TITAN_BONE);
                return;
            }
            double dx = Math.cos(way) * r * 0.55, dz = Math.sin(way) * r * 0.55, nx = -Math.sin(way), nz = Math.cos(way);
            l.style(Math.min(1.4, r * 0.2), 4);
            l.add(c[0] - dx, c[1], c[2] - dz, r, c[0] + dx, c[1], c[2] + dz, r, TITAN_BONE);
            l.add(c[0], c[1], c[2], r * 0.55, c[0] - dx * 1.6, c[1] + r * tall, c[2] - dz * 1.6, r * 0.34, TITAN_BONE);
            for (int side = -1; side <= 1; side += 2) {
                l.add(c[0], c[1] + r * 0.2, c[2], r * 0.45, c[0] + nx * side * r * 1.9, c[1] + r * 0.45, c[2] + nz * side * r * 1.9, r * 0.28, TITAN_BONE);
            }
        }

        /** El cuerpo entero (o lo que quede de el), tendido. */
        void whole() {
            boolean giant = s.species == Species.GIANT, wyrm = s.species == Species.WYRM, up = giant && roll(s, 1, 0) < 0.65;
            double chest = giant ? 13 : wyrm ? 5.5 : 12, deep = giant ? 12.5 : wyrm ? 6.5 : 15;
            if (s.rest == Rest.BURIED) sunk = u * deep * (0.3 + 0.35 * roll(s, 1, 1));
            else if (s.rest == Rest.FALLEN) sunk = u * (up ? 0.4 : 1.2) * (0.5 + roll(s, 1, 1));
            double curve = (roll(s, 1, 2) - 0.5) * (wyrm ? 1.5 : 0.35), phase = roll(s, 1, 3) * 6.28;
            // De donde a donde va cada parte, contando desde el centro
            double head = giant ? 38 : 34, neck = giant ? 33 : 24, ribs = giant ? 8 : wyrm ? -28 : 0, hips = giant ? -2 : wyrm ? -34 : -12, tail = giant ? -5 : -50;
            double high = up ? 1.6 : deep;
            double step = giant ? 2.5 : 2.7;
            int count = 0;
            for (double a = tail; a <= head; a += step, count++) {
                double thick = giant ? 1.35 : a < hips ? lerp((a - tail) / (hips - tail), 0.4, 1.35) : 1.4;
                double h = a < hips ? lerp(Math.pow((a - tail) / Math.max(1, hips - tail), 1.3), 0.8, high) : a > neck ? lerp((a - neck) / (head - neck), high, 4) : high;
                if (wyrm) h = high * (0.75 + 0.25 * Math.cos(a * 0.16 + phase));
                if (lost(3, count, a < hips ? 0.3 : 0.1) || a < hips && !s.whole && a < tail + (hips - tail) * roll(s, 3, 99) * 0.8) continue;
                vertebra(p(a, sway(a, curve, phase, wyrm), h), s.angle, thick * u, up ? 0.8 : a > hips && a < neck ? 2.7 : 1.6);
            }
            double first = ribs, last = giant ? neck - 4 : neck - 1;
            int pairs = giant ? 10 : wyrm ? 19 : 12;
            for (int k = 0; k < pairs; k++) {
                double t = k / (pairs - 1.0), a = lerp(t, first, last), size = 0.62 + 0.38 * Math.sin((0.12 + 0.8 * t) * Math.PI);
                for (int side = -1; side <= 1; side += 2) {
                    if (lost(4 + side, k, 0.2)) continue;
                    double kept = s.whole || roll(s, 7 + side, k) > 0.4 ? 1 : 0.4 + 0.5 * roll(s, 10 + side, k);
                    double[] mid = {a, sway(a, curve, phase, wyrm)};
                    double shift = mid[1];
                    ribAt(mid[0], shift, side, chest * size, (up ? deep : wyrm ? high * (0.75 + 0.25 * Math.cos(a * 0.16 + phase)) : deep) * (up ? size : 1), wyrm ? 0.55 : 0.85, up, kept);
                }
            }
            if (!wyrm) {
                pelvis(hips, sway(hips, curve, phase, false), high, giant ? 7.5 : 6, up);
                for (int side = -1; side <= 1; side += 2) {
                    if (!lost(13, side + 1, 0.3)) leg(side, hips, high, giant);
                    if (!lost(14, side + 1, 0.3)) foreleg(side, giant ? neck - 4 : neck - 2, up ? 3 : high * 0.8, giant);
                }
                // Los omoplatos
                for (int side = -1; side <= 1; side += 2) {
                    if (lost(15, side + 1, 0.35)) continue;
                    double a = giant ? neck - 5 : neck - 3;
                    tube(p(a + 2, side * 8, up ? 1.5 : high * 0.92), p(a - 6, side * 6, up ? 1.5 : high * 0.98), 1.5, 0.7);
                    tube(p(a + 2, side * 8, up ? 1.5 : high * 0.92), p(a - 3, side * 10, up ? 2.5 : high * 0.75), 1.4, 0.6);
                }
            }
            if (!lost(16, 0, 0.22)) {
                double size = (giant ? 14 : wyrm ? 13 : 19) * u, a = head + (giant ? 6 : 5);
                double[] c = lying(a, sway(head, curve, phase, wyrm), giant ? 4.5 : 4);
                if (c != null) skull(c, s.angle + 0.7 * (roll(s, 16, 1) - 0.5), giant && up ? 0.25 : -0.1, size, s.species, roll(s, 16, 2) < 0.75);
            }
        }

        double sway(double a, double curve, double phase, boolean wyrm) {
            return wyrm ? 9 * Math.sin(a * 0.075 + phase) : curve * a * a * 0.02;
        }

        /** Una costilla: sale de la columna, se abre y vuelve a cerrarse. "up" si el titan esta boca arriba. */
        void ribAt(double along, double shift, int side, double wide, double tall, double r, boolean up, double kept) {
            int n = 9;
            double[] was = null;
            for (int k = 0; k <= n * kept; k++) {
                double t = k / (double) n, a = t * 2.5;
                double out = wide * Math.sin(a) * (1 - 0.08 * t) + 0.5;
                double h = up ? tall * (1 - Math.cos(a)) / 1.8 + 1.4 : tall * (1 - Math.pow(t, 1.8));
                double[] q = p(along - 3.2 * t, shift + side * out, h);
                if (!up && k == n && s.rest != Rest.FOSSIL) q[1] = Math.min(q[1], at(q[0], q[2]).ground() - 1.0);
                if (was != null) tube(was, q, r * (1.12 - 0.05 * k), r * (1.08 - 0.05 * k));
                was = q;
            }
        }

        void pelvis(double along, double shift, double high, double wide, boolean up) {
            if (lost(17, 0, 0.2)) return;
            for (int side = -1; side <= 1; side += 2) {
                double[] mid = p(along, shift + side * 1.5, high), wing = p(along + 4.5, shift + side * wide, high + (up ? 3.5 : 0.5)), low = p(along - 3, shift + side * wide * 0.75, high - (up ? -1 : 3));
                tube(mid, wing, 2.1, 1.3);
                tube(wing, p(along + 1, shift + side * (wide + 1.2), high), 1.3, 1.5);
                tube(mid, low, 1.7, 1.1);
                tube(low, p(along - 4.5, shift + side * 1.2, high - (up ? -2 : 3.5)), 1.1, 0.9);
            }
            ball(p(along, shift, high), 2.3);
        }

        void leg(int side, double hips, double high, boolean giant) {
            double bend = roll(s, 18, side + 1), splay = 6 + 5 * roll(s, 19, side + 1);
            if (giant) {
                // Tendidas: muslo, tibia y pie
                double[] hip = p(hips - 1, side * 7, 2.6), knee = lying(hips - 20, side * (7 + splay * bend), 2.2 + 7 * bend * bend), foot = lying(hips - 39, side * (7 + splay * 0.4), 1.4);
                bone(hip, knee, 1.25);
                ball(knee, 2.1);
                double[] a = lying(hips - 21, side * (7 + splay * bend) + 1.3, 2 + 6 * bend * bend), b = lying(hips - 38, side * (7 + splay * 0.4) + 1.2, 1.2);
                if (lost(20, side + 1, 0.3)) return;
                bone(knee, foot, 1.0);
                tube(a, b, 0.55, 0.5);
                foot(foot, s.angle + Math.PI + 0.5 * side * roll(s, 21, side + 1), 9);
            } else {
                double[] hip = p(hips - 1, side * 5.5, high - 1.5), knee = lying(hips + 5, side * (9 + splay), high * 0.42), ankle = lying(hips - 6, side * (11 + splay), 3), foot = lying(hips - 1, side * (12 + splay), 0.8);
                bone(hip, knee, 1.35);
                if (lost(20, side + 1, 0.3)) return;
                bone(knee, ankle, 1.05);
                bone(ankle, foot, 0.8);
                foot(foot, s.angle + 0.4 * side, 8);
            }
        }

        void foreleg(int side, double along, double high, boolean giant) {
            double reach = roll(s, 22, side + 1), open = giant ? 13 + 9 * reach : 11 + 5 * reach;
            double[] shoulder = p(along, side * (giant ? 11.5 : 7.5), high), elbow, wrist;
            if (giant) {
                double lift = 14 * (reach - 0.35);
                elbow = lying(along - 12 * (1 - reach * 0.8), side * (11 + open * 0.75), 1.8);
                wrist = lying(along - 12 + lift, side * (11 + open * 1.45), 1.2);
            } else {
                elbow = lying(along - 5, side * (8 + open * 0.5), high * 0.45);
                wrist = lying(along + 2, side * (8 + open * 0.8), 1.5);
            }
            bone(shoulder, elbow, giant ? 1.05 : 1.2);
            if (lost(23, side + 1, 0.3)) return;
            bone(elbow, wrist, 0.8);
            if (elbow == null || wrist == null) return;
            double[] a = {elbow[0] + cos * 1.8 * u, elbow[1], elbow[2] + sin * 1.8 * u}, b = {wrist[0] + cos * 1.3 * u, wrist[1], wrist[2] + sin * 1.3 * u};
            tube(a, b, 0.6, 0.55);
            if (lost(24, side + 1, 0.3)) return;
            hand(wrist, Math.atan2(wrist[2] - elbow[2], wrist[0] - elbow[0]), giant ? 9.5 : 7.5, false);
        }

        /** Los huesos del pie: planta y dedos sobre el suelo. */
        void foot(double[] from, double way, double size) { hand(from, way, size, false); }

        /** Una mano de cinco dedos: tendida en el suelo o en alto y crispada. */
        void hand(double[] wrist, double way, double size, boolean raised) {
            if (wrist == null || s.rest == Rest.FOSSIL) return;
            for (int f = 0; f < 5; f++) {
                if (lost(25 + f, (int) (Math.abs(way) * 7), 0.2)) continue;
                double a = way + (f - 2) * 0.27 + (f == 0 ? -0.35 : 0), len = size * u * (f == 0 ? 0.62 : 0.86 + 0.14 * Math.sin(f * 0.9)), r = size * 0.075;
                double[] was = wrist;
                for (int k = 1; k <= 4; k++) {
                    double d = len * (k == 1 ? 0.42 : k == 2 ? 0.68 : k == 3 ? 0.87 : 1), x, z, y;
                    if (raised) {
                        // Los dedos se abren hacia arriba y se doblan en la punta
                        double lean = k == 1 ? 0.35 : k == 2 ? 0.62 : k == 3 ? 0.95 : 1.2;
                        double fan = (f - 2) * (0.26 + 0.05 * k) * Math.max(d, len * 0.5);
                        x = wrist[0] + Math.cos(way) * lean * len * 0.42 - Math.sin(way) * fan * 1.6;
                        z = wrist[2] + Math.sin(way) * lean * len * 0.42 + Math.cos(way) * fan * 1.6;
                        y = wrist[1] + len * (k == 1 ? 0.42 : k == 2 ? 0.74 : k == 3 ? 0.9 : 0.84) * (f == 0 ? 0.7 : 1);
                    } else {
                        x = wrist[0] + Math.cos(a) * d;
                        z = wrist[2] + Math.sin(a) * d;
                        y = at(x, z).ground() + (k == 2 ? 0.16 : k == 3 ? 0.12 : 0.03) * len * (1 - 0.4 * (sunk > 0 ? 1 : 0));
                    }
                    double[] q = {x, y, z};
                    bone(was, q, r * (1.12 - 0.13 * k));
                    was = q;
                }
            }
        }

        /** Un costillar inmenso en pie, como un arco de lado a lado del valle. */
        void cage() {
            double wide = 14.5, tall = 19;
            // Que la columna quede bien alta aunque el fondo del valle baje
            double lowest = 9999;
            for (double k : line) lowest = Math.min(lowest, k);
            Arrays.fill(line, Math.max(line[35], lowest));
            sunk = u * 1.5;
            int pairs = 9 + (int) (roll(s, 1, 0) * 4);
            double half = 23, from = -half;
            for (int k = 0; k < pairs; k++) {
                double t = k / (pairs - 1.0), a = lerp(t, from, half), size = 0.68 + 0.32 * Math.sin((0.15 + 0.75 * t) * Math.PI);
                for (int side = -1; side <= 1; side += 2) {
                    if (lost(2 + side, k, 0.16)) continue;
                    double kept = roll(s, 5 + side, k) > 0.3 || s.whole ? 1 : 0.45 + 0.4 * roll(s, 8 + side, k);
                    ribAt(a, 0, side, wide * size, tall * (0.86 + 0.14 * size), 1.05, false, kept);
                }
            }
            int n = 0;
            for (double a = from - 5; a <= half + 5; a += 2.8, n++) {
                double end = Math.max(0, Math.max(from - a, a - half));
                if (end > 0 && lost(11, n, 0.45)) continue;
                vertebra(p(a, 0, tall - end * 0.7), s.angle, 1.65 * u, 2.6);
            }
            // El esternon, caido en medio
            if (roll(s, 12, 0) < 0.6) tube(lying(-10, 2, 0.8), lying(9, -2, 0.8), 1.6, 1.0);
        }

        /** Un brazo que sale del monte con la mano abierta. */
        void arm() {
            double h = s.length * (0.2 + 0.06 * roll(s, 1, 0)), lean = 0.12 + 0.3 * roll(s, 1, 1), g = at(s.x, s.z).ground();
            double[] low = {s.x - cos * h * lean * 0.3, g - 6, s.z - sin * h * lean * 0.3}, wrist = {s.x + cos * h * lean, g + h * 0.62, s.z + sin * h * lean};
            double r = 1.35;
            bone(low, wrist, r);
            // Cubito y radio
            double nx = -sin * r * 2.3 * u, nz = cos * r * 2.3 * u;
            tube(new double[] {low[0] + nx, low[1], low[2] + nz}, new double[] {wrist[0] + nx * 0.7, wrist[1] - u, wrist[2] + nz * 0.7}, r * 0.75, r * 0.7);
            tube(wrist, new double[] {wrist[0] + nx * 0.7, wrist[1], wrist[2] + nz * 0.7}, r * 1.3, r * 1.2);
            for (int side = -2; side <= 2; side++) ball(new double[] {wrist[0] - sin * side * 1.5 * u, wrist[1] + 0.8 * u, wrist[2] + cos * side * 1.5 * u}, 1.35);
            hand(wrist, s.angle, 15, true);
            for (int k = 0; k < 5; k++) {
                double b = roll(s, 30, k) * 6.283, d = h * (0.25 + 0.35 * roll(s, 31, k)), x = s.x + Math.cos(b) * d, z = s.z + Math.sin(b) * d, a = roll(s, 32, k) * 3.1;
                double y = at(x, z).ground();
                double[] e = {x + Math.cos(a) * h * 0.13, 0, z + Math.sin(a) * h * 0.13};
                e[1] = at(e[0], e[2]).ground() + 0.4 * u;
                bone(new double[] {x, y + 0.3 * u, z}, e, 0.55);
            }
        }

        /** Un craneo de "size" bloques de largo. "c" es su centro, y "tilt" lo que mira hacia arriba. */
        void skull(double[] c, double way, double tilt, double size, Species kind, boolean jaw) {
            double cx = Math.cos(way), cz = Math.sin(way), ct = Math.cos(tilt), st = Math.sin(tilt);
            // f hacia la cara, r hacia un lado, h hacia arriba; en partes del craneo
            Frame q = (f, r, h) -> new double[] {c[0] + (cx * (f * ct - h * st) - cz * r) * size, c[1] + (f * st + h * ct) * size,
                    c[2] + (cz * (f * ct - h * st) + cx * r) * size};
            boolean giant = kind == Species.GIANT;
            double k = size / u;
            if (giant) {
                part(q.at(-0.18, 0, 0.22), q.at(0.06, 0, 0.25), 0.36 * k, 0.33 * k);
                part(q.at(0.1, -0.13, 0.12), q.at(0.1, 0.13, 0.12), 0.27 * k, 0.27 * k);
                part(q.at(0.16, -0.05, -0.04), q.at(0.2, -0.06, -0.13), 0.17 * k, 0.14 * k);
                part(q.at(0.16, 0.05, -0.04), q.at(0.2, 0.06, -0.13), 0.17 * k, 0.14 * k);
            } else {
                part(q.at(-0.3, 0, 0.1), q.at(-0.05, 0, 0.12), 0.24 * k, 0.24 * k);
                part(q.at(-0.05, 0, 0.1), q.at(0.42, 0, -0.02), 0.22 * k, 0.12 * k);
            }
            double brow = giant ? 0.33 : 0.08, eye = giant ? 0.16 : 0.17, eyeH = giant ? 0.13 : 0.17, er = giant ? 0.105 : 0.085;
            for (int side = -1; side <= 1; side += 2) {
                // Arco de la ceja y pomulo
                part(q.at(brow, side * 0.05, eyeH + er * 1.25), q.at(brow - 0.12, side * (eye + er * 1.15), eyeH + er * 1.05), 0.055 * k, 0.05 * k);
                part(q.at(brow - 0.02, side * (eye + er * 0.6), eyeH - er * 1.5), q.at(-0.18, side * (eye + er * 1.5), eyeH - er * 1.35), 0.05 * k, 0.04 * k);
            }
            // El hueco de dentro, las cuencas y la nariz
            l.style(0.4, 4);
            if (giant) {
                hole(q.at(-0.16, 0, 0.2), q.at(0.04, 0, 0.22), 0.27 * k, 0.24 * k);
                hole(q.at(0.05, 0, 0.0), q.at(0.2, 0, -0.1), 0.15 * k, 0.09 * k);
            } else {
                hole(q.at(-0.28, 0, 0.09), q.at(-0.04, 0, 0.1), 0.165 * k, 0.16 * k);
                hole(q.at(-0.05, 0, 0.0), q.at(0.32, 0, -0.08), 0.13 * k, 0.05 * k);
            }
            for (int side = -1; side <= 1; side += 2) {
                hole(q.at(brow + 0.1, side * (eye + (giant ? 0.02 : 0.1)), eyeH), q.at(brow - 0.2, side * eye * 0.6, eyeH - 0.02), er * k, er * 0.8 * k);
                if (giant) hole(q.at(0.42, side * 0.022, -0.01), q.at(0.2, side * 0.04, 0.02), 0.045 * k, 0.045 * k);
                else hole(q.at(0.45, side * 0.09, 0.07), q.at(0.33, side * 0.02, 0.03), 0.035 * k, 0.03 * k);
            }
            teeth(q, giant, k, giant ? -0.21 : -0.1, -1);
            if (kind != Species.WYRM || roll(s, 40, 0) < 0.5) {
                int horns = kind == Species.BEAST ? 2 : roll(s, 40, 1) < 0.4 ? 1 : 0;
                for (int n = 0; n < horns; n++) {
                    for (int side = -1; side <= 1; side += 2) {
                        if (lost(41 + n, side + 1, 0.25)) continue;
                        double[] was = q.at(-0.16 - 0.13 * n, side * 0.17, 0.3 - 0.06 * n);
                        double len = (0.55 - 0.17 * n) * (0.8 + 0.4 * roll(s, 43, n));
                        for (int m = 1; m <= 5; m++) {
                            double t = m / 5.0;
                            double[] to = q.at(-0.16 - 0.13 * n - len * t * (1 - 0.35 * t), side * (0.17 + 0.2 * Math.sin(t * 2)), 0.3 - 0.06 * n + len * 0.62 * t * t + 0.05 * t);
                            tube(was, to, 0.07 * k * (1.1 - (m - 1) * 0.2), 0.07 * k * (1.1 - m * 0.2));
                            was = to;
                        }
                    }
                }
            }
            if (!jaw) return;
            // La mandibula, abierta
            double open = 0.1 + 0.14 * roll(s, 44, 0), chin = giant ? 0.29 : 0.4;
            for (int side = -1; side <= 1; side += 2) {
                double[] hinge = q.at(giant ? -0.02 : -0.22, side * 0.24, -0.02), corner = q.at(giant ? 0.0 : -0.14, side * 0.23, -0.22 - open * 0.6), front = q.at(chin, side * 0.07, -0.32 - open);
                part(hinge, corner, 0.06 * k, 0.07 * k);
                part(corner, front, 0.075 * k, 0.065 * k);
            }
            part(q.at(chin, -0.08, -0.32 - open), q.at(chin, 0.08, -0.32 - open), 0.075 * k, 0.075 * k);
            teeth(q, giant, k, -0.27 - open, 1);
        }

        void part(double[] a, double[] b, double r0, double r1) { tube(a, b, r0, r1); }

        void hole(double[] a, double[] b, double r0, double r1) { l.add(a[0], a[1], a[2], r0 * u, b[0], b[1], b[2], r1 * u, Limbs.ERASE); }

        void teeth(Frame q, boolean giant, double k, double h, int way) {
            int n = giant ? 6 : 8;
            for (int side = -1; side <= 1; side += 2) {
                for (int t = 0; t < n; t++) {
                    if (lost(50 + way * 2 + side, t, 0.25)) continue;
                    double f = giant ? 0.345 - 0.04 * t * (0.4 + 0.12 * t) : 0.5 - 0.062 * t, r = giant ? 0.02 + 0.03 * t : 0.05 + 0.017 * t;
                    double big = (giant ? 0.075 : t == 1 || t == 2 ? 0.13 : 0.08) * (0.8 + 0.4 * roll(s, 60 + way, t));
                    double[] a = q.at(f, side * r, h - way * 0.03), b = q.at(f, side * r, h + way * big);
                    l.style(0, 4);
                    l.add(a[0], a[1], a[2], Math.max(0.75, 0.026 * k * u), b[0], b[1], b[2], giant ? Math.max(0.7, 0.022 * k * u) : 0.6, TITAN_BONE);
                }
            }
        }
    }

    private interface Frame {
        double[] at(double forward, double side, double up);
    }

    // ---------- Escritura ----------

    int top(ChunkGeo chunk) {
        double top = 0;
        for (Body b : near(chunk)) top = Math.max(top, b.limbs.top + 2);
        return (int) Math.min(top, GeoConfig.MAX_Y - 2);
    }

    private List<Body> near(ChunkGeo chunk) {
        // Casi todo el mundo esta fuera de la cordillera
        double x = chunk.x * 16 + 8, z = chunk.z * 16 + 8;
        int ci = floor(x / CELL), cj = floor(z / CELL);
        List<Body> found = new ArrayList<>(1);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Body b = bodies.get(i, j).orElse(null);
                if (b != null && Math.hypot(b.spot.x - x, b.spot.z - z) < b.reach + 12) found.add(b);
            }
        }
        return found;
    }

    void apply(ChunkGeo chunk, Result out) {
        List<Body> near = near(chunk);
        if (near.isEmpty()) return;
        Forms.Edit edit = new Forms.Edit(out, chunk.x * 16, chunk.z * 16);
        for (Body b : near) b.limbs.write(edit, chunk);
    }

    boolean blocked(int x, int z) {
        int ci = floor(x / CELL), cj = floor(z / CELL);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Body b = bodies.get(i, j).orElse(null);
                if (b != null && Math.hypot(b.spot.x - x, b.spot.z - z) < b.reach) return true;
            }
        }
        return false;
    }

    List<Remains> around(int x, int z, int distance) {
        List<Remains> found = new ArrayList<>();
        int reach = (int) Math.ceil(distance / CELL), ci = floor(x / CELL), cj = floor(z / CELL);
        for (int i = ci - reach; i <= ci + reach; i++) {
            for (int j = cj - reach; j <= cj + reach; j++) {
                Body b = bodies.get(i, j).orElse(null);
                if (b == null || Math.hypot(b.spot.x - x, b.spot.z - z) > distance) continue;
                found.add(new Remains(b.spot.rest, (int) b.spot.x, at(b.spot.x, b.spot.z).ground(), (int) b.spot.z, (int) b.spot.length));
            }
        }
        found.sort(java.util.Comparator.comparingDouble(r -> Math.hypot(r.x - x, r.z - z)));
        return found;
    }
}
