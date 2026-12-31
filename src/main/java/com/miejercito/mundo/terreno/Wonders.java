package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.miejercito.mundo.terreno.Caverns.*;
import static com.miejercito.mundo.terreno.Noise.*;

/**
 * Los paisajes singulares: arcos retorcidos y redes de arcos en la costa, anillos de piedra, arcos sobre los
 * valles, catedrales de roca y esqueletos en el desierto, arboledas gigantes y dragos. El mundo se reparte en
 * casillas y en cada una sale el que le pega al sitio.
 */
final class Wonders {
    static final double CELL = 400;
    private static final int TRIES = 16;

    enum Kind { ARCH, WEB, RING, SPAN, CATHEDRAL, SKELETON, GROVE, DRAGONS }

    private final int seed;
    private final Geography geo;
    private final Forms forms;
    private final Cache<Optional<Spot>> spots = new Cache<>(6000, this::spot);
    private final Cache<Optional<Wonder>> wonders = new Cache<>(3000, this::wonder);

    /** Donde va uno, antes de saber si le estorba el de al lado. */
    private record Spot(Kind kind, double x, double z, int ground, double reach, int id) {}

    /** Una boveda de roca llena de agujeros. */
    private record Dome(double x, double z, int base, double r, double tall, int id) {}

    private record Wonder(Spot spot, Limbs limbs, Dome dome, double reach, double top) {}

    Wonders(int seed, Geography geo, Forms forms) {
        this.seed = seed + 21000;
        this.geo = geo;
        this.forms = forms;
    }

    private Column at(double x, double z) { return geo.plain(floor(x), floor(z)); }

    // ---------- Donde ----------

    private Optional<Spot> spot(long key) {
        int i = Cache.x(key), j = Cache.z(key), s = seed;
        if (rand(s, i, j, 0) > 0.93) return Optional.empty();
        // Los que piden un sitio especial van primero; los demas, donde no quepa ninguno
        Spot other = null;
        for (int n = 0; n < TRIES; n++) {
            double x = (i + 0.08 + 0.84 * rand(s, i, j, 1 + n * 2)) * CELL, z = (j + 0.08 + 0.84 * rand(s, i, j, 2 + n * 2)) * CELL;
            Column c = at(x, z);
            if (c.ground() > 250 || c.fluid() == Geography.LAVA || c.fluid() == Geography.ICE) continue;
            Kind kind = kind(c, x, z, rand(s, i, j, 60 + n));
            boolean plain = kind == Kind.ARCH || kind == Kind.WEB || kind == Kind.RING || kind == Kind.SPAN;
            if (kind == null || plain && other != null) continue;
            double reach = switch (kind) {
                case ARCH -> 60;
                case WEB -> 95;
                case RING -> 80;
                case SPAN -> 62;
                case CATHEDRAL -> 105;
                case SKELETON -> 60;
                case GROVE -> 100;
                case DRAGONS -> 75;
            };
            if (geo.built(floor(x), floor(z), (int) reach + 24) || forms.cave(x, z, reach * 0.7)
                    || kind != Kind.SPAN && c.coast() > 40 && !fits(kind, x, z, reach)) continue;
            Spot found = new Spot(kind, x, z, c.ground(), reach, mix(s, i, j));
            if (!plain) return Optional.of(found);
            other = found;
        }
        return Optional.ofNullable(other);
    }

    /** Lo que pega en ese punto, o null si nada. */
    private Kind kind(Column c, double x, double z, double roll) {
        // La Cordillera de los Titanes tiene los suyos
        if (geo.climate(floor(x), floor(z), Geography.TITAN) > 0.2) return null;
        if (c.wet() && !c.river()) {
            if (c.coast() < -170 || c.ground() < GeoConfig.WATER - 26) return null;
            return roll < 0.6 ? Kind.ARCH : roll < 0.93 ? Kind.WEB : c.ground() > GeoConfig.WATER - 12 ? Kind.RING : null;
        }
        if (c.wet()) return c.fall() < -900 && c.shore() > -24 ? Kind.SPAN : null;
        double heat = geo.heat(x, z), rain = geo.rain(x, z), arid = Climate.arid(heat, rain);
        if (arid > 0.5) return c.coast() < 60 ? null : roll < 0.4 ? Kind.SKELETON : roll < 0.97 ? Kind.CATHEDRAL : Kind.RING;
        if (c.coast() > 14 && geo.limestone(floor(x), floor(z))) return Kind.DRAGONS;
        if (c.coast() < 40) return null;
        if (heat > -0.35 && rain > -0.05 && c.mountain() < 80 && roll < 0.6) return Kind.GROVE;
        if (roll > 0.93) return Kind.RING;
        return roll > 0.5 ? Kind.SPAN : null;
    }

    /** Si el terreno es lo bastante llano y seco para algo tan grande. */
    private boolean fits(Kind kind, double x, double z, double reach) {
        int low = 999, high = -999, wet = 0;
        for (int w = 0; w < 12; w++) {
            double a = w * Math.PI / 6, d = reach * (w % 2 == 0 ? 0.45 : 0.85);
            Column o = at(x + Math.cos(a) * d, z + Math.sin(a) * d);
            if (o.wet()) wet++;
            low = Math.min(low, o.ground());
            high = Math.max(high, o.ground());
        }
        int most = switch (kind) {
            case CATHEDRAL -> 30;
            case SKELETON -> 20;
            case GROVE -> 40;
            case DRAGONS -> 60;
            default -> 75;
        };
        return high - low <= most && wet <= (kind == Kind.GROVE || kind == Kind.DRAGONS ? 3 : kind == Kind.RING ? 5 : 0);
    }

    private Optional<Wonder> wonder(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        Spot s = spots.get(i, j).orElse(null);
        if (s == null) return Optional.empty();
        // Dos que se pisarian: se queda uno
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                if (di == 0 && dj == 0) continue;
                Spot o = spots.get(i + di, j + dj).orElse(null);
                if (o != null && o.id > s.id && Math.hypot(o.x - s.x, o.z - s.z) < (o.reach + s.reach) * 0.9) return Optional.empty();
            }
        }
        Limbs limbs = new Limbs(s.id);
        Dome dome = null;
        switch (s.kind) {
            case ARCH -> arch(limbs, s);
            case WEB -> web(limbs, s);
            case RING -> rings(limbs, s);
            case SPAN -> span(limbs, s);
            case CATHEDRAL -> dome = cathedral(limbs, s);
            case SKELETON -> skeleton(limbs, s);
            case GROVE -> grove(limbs, s);
            case DRAGONS -> dragons(limbs, s);
        }
        if (limbs.isEmpty() && dome == null) return Optional.empty();
        double reach = limbs.isEmpty() ? 0 : limbs.reach(s.x, s.z), top = limbs.top;
        if (dome != null) {
            reach = Math.max(reach, dome.r * 1.2);
            top = Math.max(top, dome.base + dome.tall + 12);
        }
        return Optional.of(new Wonder(s, limbs, dome, reach, top));
    }

    private double roll(Spot s, int a, int b) { return rand(s.id, a, b, 0); }

    // ---------- Costa ----------

    /** Un arco curvo de A a B; los pies son gruesos y el lomo mas fino. Devuelve los puntos del recorrido. */
    private double[][] bow(Limbs l, double ax, double ay, double az, double bx, double by, double bz, double tall, double foot,
                           double thin, double sway, int salt) {
        return bow(l, ax, ay, az, bx, by, bz, tall, foot, thin, sway, salt, SOLID);
    }

    private double[][] bow(Limbs l, double ax, double ay, double az, double bx, double by, double bz, double tall, double foot,
                           double thin, double sway, int salt, byte block) {
        int n = 12;
        double[][] p = new double[n + 1][];
        double nx = -(bz - az), nz = bx - ax, len = Math.max(1, Math.hypot(nx, nz)), lean = (rand(l.id, salt, 1, 0) - 0.5) * 0.5;
        for (int k = 0; k <= n; k++) {
            double t = k / (double) n, up = Math.pow(4 * t * (1 - t), 0.62), side = sway * (up * lean * 2
                    + 0.55 * Noise.at(l.id + salt, t * 3.1, 0.5));
            double r = lerp(up, foot, thin) * (0.88 + 0.3 * rand(l.id, salt, k, 1));
            p[k] = new double[] {lerp(t, ax, bx) + nx / len * side, lerp(t, ay, by) + tall * up, lerp(t, az, bz) + nz / len * side, r};
        }
        for (int k = 0; k < n; k++) {
            l.add(p[k][0], p[k][1], p[k][2], p[k][3], p[k + 1][0], p[k + 1][1], p[k + 1][2], p[k + 1][3], block);
        }
        return p;
    }

    /** Un cuerno de roca que sale hacia arriba. */
    private void horn(Limbs l, double[] from, double a, double tall, double out, double r) {
        double x = from[0], y = from[1], z = from[2];
        for (int k = 1; k <= 3; k++) {
            double t = k / 3.0, nx = from[0] + Math.cos(a) * out * Math.sin(t * 1.3), nz = from[2] + Math.sin(a) * out * Math.sin(t * 1.3),
                    ny = from[1] + tall * t;
            l.add(x, y, z, r * (1 - (k - 1) * 0.27), nx, ny, nz, r * (1 - k * 0.27), SOLID);
            x = nx;
            y = ny;
            z = nz;
        }
    }

    /** Penascos amontonados alrededor de un pie. */
    private void rubble(Limbs l, double x, double y, double z, double r, int salt) {
        for (int k = 0; k < 6; k++) {
            double a = rand(l.id, salt, k, 5) * Math.PI * 2, d = r * (0.7 + 0.7 * rand(l.id, salt, k, 6));
            double px = x + Math.cos(a) * d, pz = z + Math.sin(a) * d, big = 2.5 + 3.5 * rand(l.id, salt, k, 7);
            l.ball(px, at(px, pz).ground() + big * 0.3, pz, big, SOLID);
        }
    }

    /** Arcos nudosos con cuernos, en fila o sueltos. */
    private void arch(Limbs l, Spot s) {
        l.style(2.7, 6.5);
        double a = roll(s, 1, 0) * Math.PI * 2, x = s.x, z = s.z;
        int count = 1 + (int) (roll(s, 1, 1) * 2.6);
        for (int k = 0; k < count; k++) {
            double half = 24 + 17 * roll(s, 2, k), turn = a + 1.1 * (roll(s, 3, k) - 0.5), dx = Math.cos(turn), dz = Math.sin(turn);
            double tall = half * (0.95 + 0.6 * roll(s, 4, k)) + 8, foot = 7 + 3.5 * roll(s, 5, k), bx = x + dx * half * 2, bz = z + dz * half * 2;
            if (at(bx, bz).coast() > 60) {
                a += Math.PI * 0.8;
                continue;
            }
            double ay = Math.max(at(x, z).ground(), GeoConfig.WATER - 22) - 2, by = Math.max(at(bx, bz).ground(), GeoConfig.WATER - 22) - 2;
            double sea = GeoConfig.WATER - Math.min(ay, by);
            double[][] p = bow(l, x, ay, z, bx, by, bz, tall + sea, foot, foot * 0.6, 9, 10 + k);
            horn(l, p[2 + (int) (roll(s, 6, k) * 2)], turn + Math.PI + (roll(s, 7, k) - 0.5), 17 + 18 * roll(s, 8, k), 7, foot * 0.82);
            if (roll(s, 9, k) < 0.75) horn(l, p[8 + (int) (roll(s, 10, k) * 2)], turn + (roll(s, 11, k) - 0.5), 12 + 16 * roll(s, 12, k), 8, foot * 0.7);
            rubble(l, x, ay, z, foot + 3, 20 + k);
            rubble(l, bx, by, bz, foot + 3, 30 + k);
            x += dx * (half * 2 + 26 + 30 * roll(s, 13, k)) + dz * 34 * (roll(s, 14, k) - 0.5);
            z += dz * (half * 2 + 26 + 30 * roll(s, 13, k)) - dx * 34 * (roll(s, 14, k) - 0.5);
        }
        // Una torre inclinada que se ensancha arriba
        double tx = s.x + Math.cos(a + 1.9) * 34, tz = s.z + Math.sin(a + 1.9) * 34;
        if (roll(s, 15, 0) < 0.55 && at(tx, tz).coast() < 30) {
            double y = Math.max(at(tx, tz).ground(), GeoConfig.WATER - 22) - 2, h = 34 + 26 * roll(s, 15, 1), lean = 9;
            l.add(tx, y, tz, 11, tx + lean * 0.4, y + h * 0.4, tz, 6.5, SOLID);
            l.add(tx + lean * 0.4, y + h * 0.4, tz, 6.5, tx + lean, y + h, tz + lean * 0.3, 12, SOLID);
            rubble(l, tx, y, tz, 13, 40);
        }
    }

    /** Una red de arcos sobre una laguna: varios pilares unidos entre si. */
    private void web(Limbs l, Spot s) {
        l.style(2.3, 7);
        double turn = roll(s, 1, 0) * Math.PI * 2;
        int hubs = 2 + (int) (roll(s, 1, 1) * 1.99), feet = 6 + (int) (roll(s, 1, 2) * 3);
        double[][] hub = new double[hubs][];
        for (int k = 0; k < hubs; k++) {
            double a = turn + k * Math.PI * 2 / hubs, d = 20 + 9 * roll(s, 2, k), x = s.x + Math.cos(a) * d, z = s.z + Math.sin(a) * d;
            double y = Math.max(at(x, z).ground(), GeoConfig.WATER - 22) - 2, top = GeoConfig.WATER + 26 + 13 * roll(s, 3, k);
            l.add(x, y, z, 8.5, x, GeoConfig.WATER + 9, z, 4.2, SOLID);
            l.add(x, GeoConfig.WATER + 9, z, 4.2, x, top, z, 7, SOLID);
            hub[k] = new double[] {x, top, z};
        }
        for (int k = 0; k < hubs; k++) {
            double[] p = hub[k], q = hub[(k + 1) % hubs];
            if (hubs > 2 || k == 0) bow(l, p[0], p[1], p[2], q[0], q[1], q[2], 9, 6, 4.4, 5, 50 + k);
        }
        for (int k = 0; k < feet; k++) {
            double a = turn + (k + 0.6 * roll(s, 4, k)) * Math.PI * 2 / feet, d = 58 + 26 * roll(s, 5, k);
            double x = s.x + Math.cos(a) * d, z = s.z + Math.sin(a) * d;
            Column c = at(x, z);
            if (c.ground() < GeoConfig.WATER - 32 || c.ground() > GeoConfig.WATER + 26) continue;
            double[] h = hub[k % hubs];
            for (double[] o : hub) if (Math.hypot(o[0] - x, o[2] - z) < Math.hypot(h[0] - x, h[2] - z)) h = o;
            // Medio arco: sale alto del pilar y cae al agua
            int n = 9;
            double px = h[0], py = h[1], pz = h[2], pr = 5.6, side = (roll(s, 6, k) - 0.5) * 22;
            for (int m = 1; m <= n; m++) {
                double t = m / (double) n, nx = lerp(t, h[0], x) - Math.sin(a) * side * Math.sin(t * Math.PI),
                        nz = lerp(t, h[2], z) + Math.cos(a) * side * Math.sin(t * Math.PI),
                        ny = lerp(t * t * t, h[1] + 13 * Math.sin(Math.min(1, t * 1.6) * Math.PI * 0.5) * (1 - t), c.ground() - 2), r = 4.4 + 4.6 * t * t;
                l.add(px, py, pz, pr, nx, ny, nz, r, SOLID);
                // Agujas que cuelgan por debajo
                if (m > 1 && m < n - 1 && roll(s, 7 + k, m) < 0.55) l.add(nx, ny - r * 0.6, nz, 2.2, nx, ny - r - 5 - 6 * roll(s, 20 + k, m), nz, 0.3, SOLID);
                px = nx;
                py = ny;
                pz = nz;
                pr = r;
            }
            rubble(l, x, c.ground(), z, 10, 60 + k);
        }
    }

    // ---------- Tierra ----------

    /** Anillos de piedra enormes, medio hundidos entre picos. */
    private void rings(Limbs l, Spot s) {
        int count = 1 + (int) (roll(s, 1, 0) * 2.3);
        double plane = roll(s, 1, 1) * Math.PI;
        for (int k = 0; k < count; k++) {
            double big = (k == 0 ? 34 + 24 * roll(s, 2, k) : 15 + 13 * roll(s, 2, k)), a = roll(s, 3, k) * Math.PI * 2, d = k == 0 ? 0 : 48;
            double x = s.x + Math.cos(a) * d, z = s.z + Math.sin(a) * d, turn = plane + 0.7 * (roll(s, 4, k) - 0.5);
            double dx = Math.cos(turn), dz = Math.sin(turn), r = big * 0.075 + 1.3;
            double fa = at(x + dx * big * 0.8, z + dz * big * 0.8).top(), fb = at(x - dx * big * 0.8, z - dz * big * 0.8).top();
            double y = Math.max((fa + fb) / 2, GeoConfig.WATER) + big * 0.62;
            l.style(1.2, 4);
            int n = 36;
            for (int m = 0; m < n; m++) {
                double t0 = m * Math.PI * 2 / n, t1 = (m + 1) * Math.PI * 2 / n;
                double y0 = y + Math.sin(t0) * big, y1 = y + Math.sin(t1) * big;
                if (Math.max(y0, y1) < Math.min(fa, fb) - 12) continue;
                double cut = r * (0.9 + 0.3 * roll(s, 5 + k, m));
                l.add(x + dx * Math.cos(t0) * big, y0, z + dz * Math.cos(t0) * big, cut, x + dx * Math.cos(t1) * big, y1,
                        z + dz * Math.cos(t1) * big, r * (0.9 + 0.3 * roll(s, 5 + k, m + 1)), SOLID);
                // Ramas secas y espinas por fuera
                if (y0 > Math.max(fa, fb) + 8 && roll(s, 30 + k, m) < 0.4) {
                    double out = big + 3 + 4 * roll(s, 31 + k, m), up = t0 + 0.12;
                    l.add(x + dx * Math.cos(t0) * big, y0, z + dz * Math.cos(t0) * big, 1.1, x + dx * Math.cos(up) * out,
                            y + Math.sin(up) * out, z + dz * Math.cos(up) * out, 0.6, SOLID);
                }
            }
            // Los picos de los que sale
            l.style(3, 8);
            for (int side = -1; side <= 1; side += 2) {
                double px = x + dx * big * 0.86 * side, pz = z + dz * big * 0.86 * side, g = at(px, pz).ground();
                l.add(px, g - 4, pz, big * 0.34, px + dx * side * 2, g + big * 0.5, pz, big * 0.1, SOLID);
                for (int m = 0; m < 4; m++) {
                    double b = roll(s, 40 + k * 2 + side, m) * Math.PI * 2, o = big * 0.33, qx = px + Math.cos(b) * o, qz = pz + Math.sin(b) * o;
                    double h = at(qx, qz).ground();
                    l.add(qx, h - 3, qz, big * 0.17, qx, h + big * (0.16 + 0.24 * roll(s, 50 + k, m)), qz, 1.2, SOLID);
                }
            }
        }
    }

    /** Un gran arco de roca de un lado a otro de un valle o de un rio, ancho y con hierba encima. */
    private void span(Limbs l, Spot s) {
        double best = -1, ax = 0, az = 0, bx = 0, bz = 0;
        int mid = at(s.x, s.z).top();
        for (int w = 0; w < 8; w++) {
            double a = (w + roll(s, 1, 0)) * Math.PI / 8, dx = Math.cos(a), dz = Math.sin(a);
            for (double half = 30; half <= 48; half += 6) {
                Column p = at(s.x + dx * half, s.z + dz * half), q = at(s.x - dx * half, s.z - dz * half);
                if (p.wet() || q.wet() || p.shore() < 3 || q.shore() < 3) continue;
                // Mejor cuanto mas suben las dos orillas
                double score = Math.min(p.ground(), q.ground()) - mid - Math.abs(p.ground() - q.ground()) * 0.5 - half * 0.15 + 30;
                if (score <= best || Math.abs(p.ground() - q.ground()) > 26) continue;
                best = score;
                ax = s.x + dx * half;
                az = s.z + dz * half;
                bx = s.x - dx * half;
                bz = s.z - dz * half;
            }
        }
        if (best < 0) return;
        double len = Math.hypot(bx - ax, bz - az), nx = -(bz - az) / len, nz = (bx - ax) / len, wide = 3.5 + 4 * roll(s, 1, 1);
        double ya = at(ax, az).ground() - 3, yb = at(bx, bz).ground() - 3;
        double tall = Math.max(len * (0.4 + 0.2 * roll(s, 1, 2)), Math.max(0, mid + 24 - Math.min(ya, yb))) + 4;
        l.style(1.9, 5.5);
        // Varios arcos pegados: asi el lomo sale ancho
        for (int k = -1; k <= 1; k++) {
            double r = 5.6 + 1.6 * roll(s, 2, k + 1), o = k * wide;
            bow(l, ax + nx * o * 1.5, ya, az + nz * o * 1.5, bx + nx * o * 1.5, yb, bz + nz * o * 1.5, tall + (k == 0 ? 1 : 0), r + 3, 4.6, 3, 70);
        }
        // Contrafuertes que lo unen a la ladera
        for (int side = 0; side < 2; side++) {
            double x = side == 0 ? ax : bx, z = side == 0 ? az : bz, y = side == 0 ? ya : yb, dx = (side == 0 ? ax - bx : bx - ax) / len,
                    dz = (side == 0 ? az - bz : bz - az) / len;
            for (int k = 0; k < 3; k++) {
                double o = (k - 1) * 8, d = 11 + 7 * roll(s, 3 + side, k), px = x + dx * d + nx * o, pz = z + dz * d + nz * o;
                l.add(x + nx * o * 0.4, y + tall * 0.42, z + nz * o * 0.4, 6, px, at(px, pz).ground() - 3, pz, 6.5, SOLID);
            }
            rubble(l, x - dx * 6, y + 3, z - dz * 6, 11, 80 + side);
        }
    }

    // ---------- Desierto ----------

    /** Una boveda inmensa con el techo agujereado, sostenida por columnas inclinadas. */
    private Dome cathedral(Limbs l, Spot s) {
        double r = 68 + 24 * roll(s, 1, 0), tall = 54 + 20 * roll(s, 1, 1), turn = roll(s, 1, 2) * Math.PI * 2;
        Dome dome = new Dome(s.x, s.z, s.ground, r, tall, s.id);
        l.style(2.4, 9);
        int n = 5 + (int) (roll(s, 1, 3) * 2);
        for (int k = 0; k < n; k++) {
            double a = turn + (k + 0.4 * roll(s, 2, k)) * Math.PI * 2 / n, d = r * (0.36 + 0.14 * roll(s, 3, k));
            double x = s.x + Math.cos(a) * d, z = s.z + Math.sin(a) * d, lean = r * (0.16 + 0.16 * roll(s, 4, k)), b = a + Math.PI + 1.2 * (roll(s, 5, k) - 0.5);
            double tx = x + Math.cos(b) * lean, tz = z + Math.sin(b) * lean, y = at(x, z).ground() - 3, top = s.ground + tall * 0.86;
            double mx = lerp(0.55, x, tx) + 3, mz = lerp(0.55, z, tz), my = lerp(0.5, y, top);
            l.add(x, y, z, 10.5, mx, my, mz, 4.4, SANDSTONE);
            l.add(mx, my, mz, 4.4, tx, top, tz, 8.5, SANDSTONE);
            // Y un arco hasta la pared
            double wx = s.x + Math.cos(a + 0.5) * r * 0.86, wz = s.z + Math.sin(a + 0.5) * r * 0.86;
            if (k % 2 == 0) bow(l, mx, my + 4, mz, wx, s.ground + 6, wz, 14, 5, 4, 4, 20 + k, SANDSTONE);
        }
        return dome;
    }

    private void vault(Forms.Edit edit, Dome d, Column c, int x, int z, int lx, int lz) {
        double dx = x - d.x, dz = z - d.z, rho = Math.sqrt(dx * dx + dz * dz);
        Rock.Joint j = new Rock.Joint();
        Rock.joint(d.id, x, z, 4.2, j);
        double t = rho * (1 + 0.2 * wave(d.id + 1, x, z, 60) + 0.09 * wave(d.id + 4, x, z, 21)) / d.r + 0.05 * (j.a - 0.5);
        if (t >= 1.02) return;
        double shape = Math.pow(Math.max(0, 1 - Math.pow(t, 4.2)), 0.62);
        // Por fuera, un macizo de rellanos y torreones
        double lift = shape * (0.9 + 0.3 * wave(d.id + 2, x, z, 45)) * 6 + 0.5 * (j.a - 0.5), step = Math.floor(lift);
        double outer = d.base + d.tall * (step + smooth(0, 0.3, lift - step)) / 6 + 6 * (j.b - 0.5) + 5;
        double under = Math.max(0, 1 - Math.pow(t / 0.87, 3.2));
        double inner = under <= 0 ? -999 : d.base + (d.tall - 8) * Math.pow(under, 0.55) + 3 * wave(d.id + 3, x, z, 14);
        // Claraboyas redondas repartidas por el techo
        boolean hole = false;
        double size = 21;
        int ci = floor(x / size), cj = floor(z / size);
        for (int a = ci - 1; a <= ci + 1 && !hole; a++) {
            for (int b = cj - 1; b <= cj + 1; b++) {
                double roll = rand(d.id, a, b, 1), r = roll > 0.86 ? 0 : 4.5 + 8 * rand(d.id, a, b, 2) * rand(d.id, a, b, 3);
                if (r > 0 && Math.hypot(x - (a + 0.2 + 0.6 * rand(d.id, a, b, 4)) * size, z - (b + 0.2 + 0.6 * rand(d.id, a, b, 5)) * size) < r) {
                    hole = true;
                    break;
                }
            }
        }
        hole &= t < 0.8;
        // Portales: arcos altos que atraviesan la pared
        double turn = Math.atan2(dz, dx), gate = -999;
        int n = 6;
        for (int k = 0; k < n; k++) {
            double a = (k + 0.5 * rand(d.id, k, 0, 7)) * Math.PI * 2 / n + d.id % 6, half = 13 + 13 * rand(d.id, k, 0, 8);
            double off = Math.abs(Math.sin(turn - a)) * rho;
            if (Math.cos(turn - a) < 0 || off >= half) continue;
            gate = Math.max(gate, d.base + half * 1.75 * Math.sqrt(1 - off / half * (off / half)) + 2);
        }
        for (int y = c.ground() + 1; y <= outer; y++) {
            boolean open = y < inner || hole && y > d.base + d.tall * 0.4 || y < gate && t > 0.6;
            if (!open) edit.set(lx, y, lz, SANDSTONE);
        }
    }

    /** Los huesos de una bestia inmensa, medio enterrados. */
    private void skeleton(Limbs l, Spot s) {
        l.style(0.5, 3);
        double a = roll(s, 1, 0) * Math.PI * 2, scale = 0.85 + 0.75 * roll(s, 1, 1), curve = (roll(s, 1, 2) - 0.5) * 0.03 / scale;
        int n = 26;
        double[][] spine = new double[n][];
        double x = s.x - Math.cos(a) * 36 * scale, z = s.z - Math.sin(a) * 36 * scale, h = a - curve * n * 1.4;
        double[] way = new double[n];
        for (int k = 0; k < n; k++) {
            double t = k / (n - 1.0);
            // La cola a ras de suelo, el lomo alto y el cuello que vuelve a bajar
            double up = 1.5 + 13.5 * smooth(0.12, 0.5, t) - 6.5 * smooth(0.68, 1, t);
            spine[k] = new double[] {x, at(x, z).ground() + up * scale, z, (0.8 + 1.5 * smooth(0, 0.4, t)) * scale};
            way[k] = h;
            x += Math.cos(h) * 2.9 * scale;
            z += Math.sin(h) * 2.9 * scale;
            h += curve * 2.9 * scale;
        }
        // Que el lomo no copie cada bache del suelo
        for (int pass = 0; pass < 3; pass++) for (int k = 1; k + 1 < n; k++) spine[k][1] = (spine[k - 1][1] + spine[k][1] * 2 + spine[k + 1][1]) / 4;
        for (int k = 0; k + 1 < n; k++) {
            double[] p = spine[k], q = spine[k + 1];
            l.add(p[0], p[1], p[2], p[3], q[0], q[1], q[2], q[3], BONE);
            // Apofisis
            if (k > 2 && k % 2 == 0) {
                double tall = (2 + 5.5 * smooth(0.15, 0.5, k / (double) n)) * scale;
                l.add(p[0], p[1], p[2], 1.1 * scale, p[0] - Math.cos(way[k]) * 1.6, p[1] + tall, p[2] - Math.sin(way[k]) * 1.6, 0.95 * scale, BONE);
            }
        }
        for (int k = 8; k <= 19; k++) {
            if (k % 3 == 1 && k > 9 && roll(s, 2, k) < 0.25) continue;
            double[] p = spine[k];
            double nx = -Math.sin(way[k]), nz = Math.cos(way[k]), wide = (6.5 + 5.5 * Math.sin((k - 7) / 13.0 * Math.PI)) * scale;
            for (int side = -1; side <= 1; side += 2) {
                double g = at(p[0] + nx * wide * side, p[2] + nz * wide * side).ground(), px = p[0], py = p[1], pz = p[2];
                // Algunas se han partido
                int whole = roll(s, 3 + side, k) < 0.18 ? 4 : 7;
                for (int m = 1; m <= whole; m++) {
                    double t = m / 7.0, out = wide * Math.sin(t * 2.3) * 1.12, y = lerp(Math.pow(t, 1.7), p[1] + 1, g - 2), back = -4 * t * t * scale;
                    double qx = p[0] + nx * out * side + Math.cos(way[k]) * back, qz = p[2] + nz * out * side + Math.sin(way[k]) * back;
                    l.add(px, py, pz, (1.45 - 0.09 * m) * scale, qx, y, qz, (1.36 - 0.09 * m) * scale, BONE);
                    px = qx;
                    py = y;
                    pz = qz;
                }
            }
        }
        // El craneo, mirando hacia delante y algo hacia abajo
        double[] p = spine[n - 1];
        double f = way[n - 1], cx = Math.cos(f), cz = Math.sin(f), nx = -cz, nz = cx, g = at(p[0] + cx * 10, p[2] + cz * 10).ground();
        double sy = g + 6.2 * scale, sx = p[0] + cx * 4 * scale, sz = p[2] + cz * 4 * scale;
        l.add(p[0], p[1], p[2], 2.2 * scale, sx, sy, sz, 3.5 * scale, BONE);
        l.add(sx, sy, sz, 6.4 * scale, sx + cx * 6 * scale, sy - 0.6 * scale, sz + cz * 6 * scale, 5 * scale, BONE);
        l.add(sx + cx * 6 * scale, sy - 0.6 * scale, sz + cz * 6 * scale, 4.7 * scale, sx + cx * 17 * scale, sy - 2.3 * scale, sz + cz * 17 * scale, 2.8 * scale, BONE);
        // Hueco por dentro, cuencas y nariz
        l.add(sx, sy - 1.6 * scale, sz, 4.2 * scale, sx + cx * 14 * scale, sy - 3.8 * scale, sz + cz * 14 * scale, 1.9 * scale, Limbs.ERASE);
        for (int side = -1; side <= 1; side += 2) {
            l.ball(sx + cx * 4.5 * scale + nx * 5 * scale * side, sy + 1.2 * scale, sz + cz * 4.5 * scale + nz * 5 * scale * side, 2.6 * scale, Limbs.ERASE);
            l.ball(sx + cx * 14.5 * scale + nx * 2.6 * scale * side, sy + 0.4 * scale, sz + cz * 14.5 * scale + nz * 2.6 * scale * side, 1.3 * scale, Limbs.ERASE);
            // Cuernos
            l.add(sx - cx * 2 * scale + nx * 4 * scale * side, sy + 4 * scale, sz - cz * 2 * scale + nz * 4 * scale * side, 1.7 * scale,
                    sx - cx * 10 * scale + nx * 7 * scale * side, sy + 10 * scale, sz - cz * 10 * scale + nz * 7 * scale * side, 0.7 * scale, BONE);
            l.style(0, 3);
            for (int k = 0; k < 7; k++) {
                double d = (7 + k * 1.6) * scale, o = (4.3 - k * 0.32) * scale * side, tx = sx + cx * d + nx * o, tz = sz + cz * d + nz * o;
                l.add(tx, sy - 3 * scale, tz, 0.75 * scale, tx, sy - 6.4 * scale, tz, 0.5, BONE);
            }
            // La mandibula, caida en la arena
            l.style(0.4, 3);
            l.add(sx + nx * 5 * scale * side, g + 0.6, sz + nz * 5 * scale * side, 1.3 * scale, sx + cx * 16 * scale + nx * 1.5 * scale * side, g + 0.8,
                    sz + cz * 16 * scale + nz * 1.5 * scale * side, 1 * scale, BONE);
        }
        // Huesos sueltos
        for (int k = 0; k < 7; k++) {
            double b = roll(s, 8, k) * Math.PI * 2, d = (16 + 20 * roll(s, 9, k)) * scale, qx = s.x + Math.cos(b) * d, qz = s.z + Math.sin(b) * d, t = roll(s, 10, k) * 3.1;
            double y = at(qx, qz).ground();
            l.add(qx, y, qz, 1.4 * scale, qx + Math.cos(t) * 5 * scale, y + 1 + 4 * roll(s, 11, k), qz + Math.sin(t) * 5 * scale, 0.9 * scale, BONE);
        }
    }

    // ---------- Arboles ----------

    /** Un corro de arboles descomunales, con las ramas unidas entre si como bovedas. */
    private void grove(Limbs l, Spot s) {
        int n = 6 + (int) (roll(s, 1, 0) * 5);
        List<double[]> trees = new ArrayList<>();
        for (int k = 0; k < n * 3 && trees.size() < n; k++) {
            double a = roll(s, 2, k) * Math.PI * 2, d = k == 0 ? 0 : 20 + 56 * Math.sqrt(roll(s, 3, k)), x = s.x + Math.cos(a) * d, z = s.z + Math.sin(a) * d;
            Column c = at(x, z);
            if (c.wet() || c.shore() < 6 || trees.stream().anyMatch(o -> Math.hypot(o[0] - x, o[2] - z) < 21)) continue;
            double tall = 46 + 26 * roll(s, 4, k), r = 4 + 2.4 * roll(s, 5, k);
            trees.add(new double[] {x, c.ground(), z, tall, r});
        }
        for (int k = 0; k < trees.size(); k++) giant(l, s, trees.get(k), k);
        // Las bovedas: de cada arbol a sus vecinos
        for (int i = 0; i < trees.size(); i++) {
            for (int j = i + 1; j < trees.size(); j++) {
                double[] p = trees.get(i), q = trees.get(j);
                double d = Math.hypot(p[0] - q[0], p[2] - q[2]);
                if (d > 40 || roll(s, 100 + i, j) < 0.2) continue;
                double at = 0.36 + 0.24 * roll(s, 120 + i, j), y0 = p[1] + p[3] * at, y1 = q[1] + q[3] * at, up = 5 + d * 0.16, px = p[0], py = y0, pz = p[2];
                l.style(0.8, 4);
                for (int m = 1; m <= 7; m++) {
                    double t = m / 7.0, nx = lerp(t, p[0], q[0]), nz = lerp(t, p[2], q[2]), ny = lerp(t, y0, y1) + up * 4 * t * (1 - t);
                    double r = 2.1 + 1.5 * Math.abs(t * 2 - 1);
                    l.add(px, py, pz, 2.1 + 1.5 * Math.abs((m - 1) / 3.5 - 1), nx, ny, nz, r, BARK);
                    px = nx;
                    py = ny;
                    pz = nz;
                    if (m == 3 || m == 4) leaves(l, nx, ny + 2, nz, 5 + 2.5 * roll(s, 140 + i, j * 8 + m), 0.62);
                }
            }
        }
    }

    private void leaves(Limbs l, double x, double y, double z, double r, double flat) {
        l.style(2.6, 4.2);
        l.flat = 1 / flat;
        l.ball(x, y, z, r, LEAF);
        l.flat = 1;
        l.style(0.8, 4);
    }

    private void giant(Limbs l, Spot s, double[] tree, int k) {
        double x = tree[0], y = tree[1], z = tree[2], tall = tree[3], r = tree[4], a = roll(s, 20, k) * Math.PI * 2;
        double tx = x + Math.cos(a) * 5, tz = z + Math.sin(a) * 5;
        l.style(0.7, 4);
        l.flute = 7;
        l.add(x, y - 3, z, r + 2.6, lerp(0.22, x, tx), y + tall * 0.22, lerp(0.22, z, tz), r, BARK);
        l.add(lerp(0.22, x, tx), y + tall * 0.22, lerp(0.22, z, tz), r, tx, y + tall, tz, r * 0.5, BARK);
        l.flute = 0;
        // Raices como contrafuertes
        int roots = 6;
        for (int m = 0; m < roots; m++) {
            double b = a + (m + 0.5 * roll(s, 21 + k, m)) * Math.PI * 2 / roots, d = r + 5 + 6 * roll(s, 40 + k, m), ex = x + Math.cos(b) * d, ez = z + Math.sin(b) * d;
            double mx = x + Math.cos(b) * (r + 1.5), mz = z + Math.sin(b) * (r + 1.5), g = at(ex, ez).ground();
            l.add(x + Math.cos(b) * r * 0.5, y + 13 + 7 * roll(s, 60 + k, m), z + Math.sin(b) * r * 0.5, 1.5, mx, y + 4.5, mz, 2, BARK);
            l.add(mx, y + 4.5, mz, 2, ex, g - 1, ez, 1.5, BARK);
        }
        // Ramas con su copa
        int arms = 7 + (int) (roll(s, 80, k) * 3);
        for (int m = 0; m < arms; m++) {
            double b = a + m * 2.4 + 0.6 * roll(s, 81 + k, m), up = 0.5 + 0.48 * m / arms, d = (13 + 9 * roll(s, 161 + k, m)) * (1.12 - 0.45 * (up - 0.5) * 2);
            double fx = lerp(up, x, tx), fz = lerp(up, z, tz), fy = y + tall * up, ex = fx + Math.cos(b) * d, ez = fz + Math.sin(b) * d, ey = fy + 5 + 7 * roll(s, 181 + k, m);
            double mx = fx + Math.cos(b) * d * 0.5, mz = fz + Math.sin(b) * d * 0.5, my = fy + 1.5;
            l.add(fx, fy, fz, r * 0.42, mx, my, mz, 1.7, BARK);
            l.add(mx, my, mz, 1.7, ex, ey, ez, 1.1, BARK);
            leaves(l, ex, ey + 1.5, ez, 7 + 3.4 * roll(s, 201 + k, m), 0.6);
            if (m % 2 == 0) leaves(l, mx, my + 3, mz, 5.5, 0.6);
        }
        leaves(l, tx, y + tall + 2, tz, 10.5, 0.62);
    }

    /** Dragos: copa en paraguas sobre un tronco que se abre en cientos de ramas. */
    private void dragons(Limbs l, Spot s) {
        int n = 7 + (int) (roll(s, 1, 0) * 7);
        List<double[]> put = new ArrayList<>();
        for (int k = 0; k < n * 3 && put.size() < n; k++) {
            double a = roll(s, 2, k) * Math.PI * 2, d = k == 0 ? 0 : 68 * Math.sqrt(roll(s, 3, k)), x = s.x + Math.cos(a) * d, z = s.z + Math.sin(a) * d;
            Column c = at(x, z);
            // Uno enorme, un par de grandes y el resto menores
            double size = k == 0 ? 1.45 + 0.5 * roll(s, 4, k) : 0.45 + 0.65 * roll(s, 4, k) * roll(s, 5, k) + 0.15 * roll(s, 6, k);
            double crown = 13 * size;
            if (c.wet() || c.shore() < 4 || c.coast() < 8 || put.stream().anyMatch(o -> Math.hypot(o[0] - x, o[1] - z) < (o[2] + crown) * 0.85)) continue;
            put.add(new double[] {x, z, crown});
            dragon(l, s, k, x, c.ground(), z, size);
        }
    }

    private void dragon(Limbs l, Spot s, int k, double x, double y, double z, double size) {
        double trunk = 8.5 * size + 2, r = 2.3 * size + 0.4, crown = 13 * size, top = y + trunk + 7.5 * size, a = roll(s, 10, k) * 6.28;
        double tx = x + Math.cos(a) * size * 1.5, tz = z + Math.sin(a) * size * 1.5;
        // La copa: un casquete de hojas, hueco por debajo
        l.style(0.9, 3.2);
        l.flat = crown / (5.2 * size + 1.4);
        l.ball(tx, top - 0.5, tz, crown, DRAGON_LEAF);
        l.style(0, 3);
        l.flat = (crown + 3) / (5.2 * size + 1);
        l.ball(tx, top - 1.6 - 1.7 * size, tz, crown + 2.5, Limbs.ERASE);
        l.flat = 1;
        l.style(0.5 * Math.min(1, size), 2.6);
        l.flute = size > 0.9 ? 6 : 0;
        l.add(x, y - 2, z, r * 1.7, lerp(0.3, x, tx), y + trunk * 0.35, lerp(0.3, z, tz), r, DRAGON);
        l.add(lerp(0.3, x, tx), y + trunk * 0.35, lerp(0.3, z, tz), r, tx, y + trunk, tz, r * 0.95, DRAGON);
        l.flute = 0;
        l.style(0, 3);
        int arms = 6 + (int) (size * 2);
        for (int m = 0; m < arms; m++) {
            double b = a + m * 6.283 / arms + 0.3 * roll(s, 11 + k, m);
            branch(l, s, tx, y + trunk - 1, tz, b, 0.3, r * 0.52, tx, tz, top, crown, 0, k * 64 + m);
        }
        l.style(0, 7);
    }

    /** Cada rama sale hacia fuera y se parte en dos o tres, hasta tocar la copa. */
    private void branch(Limbs l, Spot s, double x, double y, double z, double way, double from, double r, double cx, double cz, double top,
                        double crown, int deep, int salt) {
        double to = Math.min(0.93, from + 0.29 + 0.06 * roll(s, 300 + deep, salt)), d = crown * to;
        double ex = cx + Math.cos(way) * d, ez = cz + Math.sin(way) * d, rise = (top - y) * (deep == 2 ? 1 : 0.56);
        double ey = y + rise + (deep == 2 ? 1 - to + 0.11 * crown * to * to : 0);
        l.add(x, y, z, Math.max(0.6, r), ex, ey, ez, Math.max(0.55, r * 0.68), DRAGON);
        if (deep == 2) return;
        int n = deep == 0 ? 2 : crown > 12 ? 3 : 2;
        for (int k = 0; k < n; k++) {
            double off = (k - (n - 1) / 2.0) * (deep == 0 ? 0.44 : 0.3);
            branch(l, s, ex, ey, ez, way + off, k == 1 && n == 3 ? to - 0.12 : to, r * 0.68, cx, cz, top, crown, deep + 1, salt * 3 + k);
        }
    }

    // ---------- Escritura ----------

    private List<Wonder> near(ChunkGeo chunk) {
        double x = chunk.x * 16 + 8, z = chunk.z * 16 + 8;
        int ci = floor(x / CELL), cj = floor(z / CELL);
        List<Wonder> found = new ArrayList<>(2);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Wonder w = wonders.get(i, j).orElse(null);
                if (w != null && Math.hypot(w.spot.x - x, w.spot.z - z) < w.reach + 12) found.add(w);
            }
        }
        return found;
    }

    int top(ChunkGeo chunk) {
        double top = 0;
        for (Wonder w : near(chunk)) top = Math.max(top, w.top + 2);
        return (int) Math.min(top, GeoConfig.MAX_Y - 2);
    }

    void apply(ChunkGeo chunk, Result out) {
        List<Wonder> near = near(chunk);
        if (near.isEmpty()) return;
        Forms.Edit edit = new Forms.Edit(out, chunk.x * 16, chunk.z * 16);
        for (Wonder w : near) {
            if (w.dome != null) {
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) vault(edit, w.dome, chunk.at(lx, lz), edit.x0 + lx, edit.z0 + lz, lx, lz);
                }
            }
            w.limbs.write(edit, chunk);
        }
    }

    /** Si una carretera no deberia pasar por ahi. */
    boolean blocked(int x, int z) {
        Wonder w = find(x, z, 6);
        if (w == null) return false;
        return switch (w.spot.kind) {
            case CATHEDRAL, SKELETON, GROVE -> true;
            default -> w.limbs.stands(x, z, geo.plain(x, z).ground(), 5);
        };
    }

    private Wonder find(int x, int z, double margin) {
        int ci = floor(x / CELL), cj = floor(z / CELL);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Wonder w = wonders.get(i, j).orElse(null);
                if (w != null && Math.hypot(w.spot.x - x, w.spot.z - z) < w.reach * 0.9 + margin) return w;
            }
        }
        return null;
    }

    /** El paisaje singular que hay ahi, o null. */
    Kind kindAt(int x, int z) {
        Wonder w = find(x, z, 0);
        return w == null ? null : w.spot.kind;
    }

    /** Todos los de una casilla, para listarlos. */
    String describe(int i, int j) {
        return wonders.get(i, j).map(w -> w.spot.kind + " " + (int) w.spot.x + " " + w.spot.ground + " " + (int) w.spot.z).orElse(null);
    }
}
