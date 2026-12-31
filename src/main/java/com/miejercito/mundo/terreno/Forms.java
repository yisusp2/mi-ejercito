package com.miejercito.mundo.terreno;

import com.miejercito.mundo.terreno.Caverns.Result;
import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.miejercito.mundo.terreno.Caverns.*;
import static com.miejercito.mundo.terreno.Noise.*;

/**
 * Las formas que no caben en un mapa de alturas: arcos y agujas en la costa, puentes naturales sobre las
 * gargantas, paredes con salientes, cuevas con claraboya y rios subterraneos. Se escriben sobre
 * los bloques del chunk, y como cada una se define por su sitio en el mundo, casan entre chunks.
 */
final class Forms {
    private static final double COAST = 470, GORGE = 260, SKYLIGHT = 560;

    private final int seed;
    private final Geography geo;
    private final Rivers rivers;
    private final Cache<Shore> shores = new Cache<>(4000, this::shore);
    private final Cache<Optional<Bridge>> bridges = new Cache<>(6000, this::bridge);
    private final Cache<Optional<Skylight>> skylights = new Cache<>(4000, this::skylight);

    private record Stack(double x, double z, double r, double tall) {}

    /** Un arco entre dos pies: centro, direccion, media luz, altura y anchura. */
    private record Arch(double x, double z, double dx, double dz, double half, double tall, double wide) {}

    private record Shore(List<Stack> stacks, List<Arch> arches) {}

    /** Un puente natural: va de una pared a otra a la altura "deck". */
    private record Bridge(double x, double z, double dx, double dz, double half, double deck, double thick, double wide) {}

    private record Skylight(double x, double z, int top, double r, double exit, int id, boolean ember) {}

    Forms(int seed, Geography geo, Rivers rivers) {
        this.seed = seed + 17000;
        this.geo = geo;
        this.rivers = rivers;
    }

    // ---------- Donde ----------

    private Shore shore(long key) {
        int i = Cache.x(key), j = Cache.z(key);
        List<Stack> stacks = new ArrayList<>();
        List<Arch> arches = new ArrayList<>();
        Shore none = new Shore(stacks, arches);
        if (rand(seed, i, j, 0) > 0.72) return none;
        for (int n = 0; n < 5; n++) {
            double x = (i + 0.15 + 0.7 * rand(seed, i, j, 1 + n * 2)) * COAST, z = (j + 0.15 + 0.7 * rand(seed, i, j, 2 + n * 2)) * COAST;
            Column c = geo.plain(floor(x), floor(z));
            if (c.coast() < -150 || c.coast() > 12 || c.ground() < GeoConfig.WATER - 24 || c.river() || geo.built(floor(x), floor(z), 90)
                    || nearAbyss(x, z)) {
                continue;
            }
            double angle = rand(seed, i, j, 20) * Math.PI * 2;
            // Una cadena de arcos que comparten pilares, y agujas sueltas alrededor
            int chain = rand(seed, i, j, 21) < 0.6 ? 1 + (int) (rand(seed, i, j, 22) * 2.4) : 0;
            double px = x, pz = z;
            for (int k = 0; k < chain; k++) {
                double half = 21 + 20 * rand(seed, i, j, 23 + k), turned = angle + 0.9 * (rand(seed, i, j, 26 + k) - 0.5);
                double dx = Math.cos(turned), dz = Math.sin(turned);
                arches.add(new Arch(px + dx * half, pz + dz * half, dx, dz, half, half * (0.85 + 0.5 * rand(seed, i, j, 29 + k)) + 14,
                        8 + 7 * rand(seed, i, j, 32 + k)));
                px += dx * half * 2;
                pz += dz * half * 2;
            }
            int count = 2 + (int) (rand(seed, i, j, 35) * 6);
            for (int k = 0; k < count; k++) {
                double a = rand(seed, i, j, 40 + k) * Math.PI * 2, d = 26 + 115 * rand(seed, i, j, 50 + k), big = rand(seed, i, j, 60 + k);
                double sx = x + Math.cos(a) * d, sz = z + Math.sin(a) * d;
                if (geo.plain(floor(sx), floor(sz)).coast() > 6) continue;
                stacks.add(new Stack(sx, sz, 7 + 15 * big, 16 + 58 * big * (0.6 + 0.6 * rand(seed, i, j, 70 + k))));
            }
            return none;
        }
        return none;
    }

    /** Al borde del Abismo no hay farallones: el fondo esta demasiado lejos. */
    private boolean nearAbyss(double x, double z) {
        for (int a = 0; a < 9; a++) {
            double r = a == 8 ? 0 : 190;
            if (geo.abyss(x + Math.cos(a * 0.7854) * r, z + Math.sin(a * 0.7854) * r) > 0) return true;
        }
        return false;
    }

    private Optional<Bridge> bridge(long key) {
        int i = Cache.x(key), j = Cache.z(key), s = seed + 1;
        for (int n = 0; n < 14; n++) {
            double x = (i + rand(s, i, j, n * 2)) * GORGE, z = (j + rand(s, i, j, n * 2 + 1)) * GORGE;
            Column c = geo.plain(floor(x), floor(z));
            if (c.crag() < 2.5 || c.coast() < 20 || geo.built(floor(x), floor(z), 70)) continue;
            Bridge best = null;
            for (int w = 0; w < 6; w++) {
                double a = w * Math.PI / 6, dx = Math.cos(a), dz = Math.sin(a);
                double left = reach(x, z, dx, dz, c.top() + 20), right = reach(x, z, -dx, -dz, c.top() + 20);
                if (left < 0 || right < 0 || left + right < 16) continue;
                double half = (left + right) / 2;
                if (best != null && best.half <= half) continue;
                double mx = x + dx * (left - right) / 2, mz = z + dz * (left - right) / 2;
                double deck = Math.min(high(mx, mz, dx, dz, half), high(mx, mz, -dx, -dz, half));
                if (deck < c.top() + 20) continue;
                best = new Bridge(mx, mz, dx, dz, half, deck, 6 + 5 * rand(s, i, j, 40), 5 + 6 * rand(s, i, j, 41));
            }
            if (best != null) return Optional.of(best);
        }
        return Optional.empty();
    }

    private double reach(double x, double z, double dx, double dz, int height) {
        for (int t = 6; t <= 40; t += 2) if (geo.plain(floor(x + dx * t), floor(z + dz * t)).ground() >= height) return t;
        return -1;
    }

    /** Lo alta que es la pared justo pasado el borde. */
    private double high(double x, double z, double dx, double dz, double half) {
        double top = 0;
        for (int t = 2; t <= 8; t += 2) top = Math.max(top, geo.plain(floor(x + dx * (half + t)), floor(z + dz * (half + t))).ground());
        return top;
    }

    private Optional<Skylight> skylight(long key) {
        int i = Cache.x(key), j = Cache.z(key), s = seed + 2;
        if (rand(s, i, j, 0) > 0.85) return Optional.empty();
        for (int n = 0; n < 14; n++) {
            double x = (i + 0.2 + 0.6 * rand(s, i, j, 1 + n * 2)) * SKYLIGHT, z = (j + 0.2 + 0.6 * rand(s, i, j, 2 + n * 2)) * SKYLIGHT;
            Column c = geo.plain(floor(x), floor(z));
            double r = 34 + 24 * rand(s, i, j, 20);
            if (c.wet() || c.coast() < 110 || c.shore() < r + 26 || c.mountain() > 110 || geo.built(floor(x), floor(z), (int) r + 40)
                    || geo.heat(x, z) < -0.45) continue;
            int low = c.ground(), high = c.ground();
            boolean dry = true;
            for (int w = 0; w < 12; w++) {
                double a = w * Math.PI / 6, d = w % 2 == 0 ? 20 : r;
                Column o = geo.plain(floor(x + Math.cos(a) * d), floor(z + Math.sin(a) * d));
                low = Math.min(low, o.ground());
                high = Math.max(high, o.ground());
                dry &= !o.wet();
            }
            if (!dry || high - low > 21) continue;
            return Optional.of(new Skylight(x, z, low, r, rand(s, i, j, 21) * Math.PI * 2, mix(s, i, j), rand(s, i, j, 22) < 0.3));
        }
        return Optional.empty();
    }

    /** Si ahi abajo hay una cueva con claraboya: su hierba es de verdad. */
    boolean garden(int x, int z) {
        int ci = floor(x / SKYLIGHT), cj = floor(z / SKYLIGHT);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Optional<Skylight> k = skylights.get(i, j);
                if (k.isPresent() && !k.get().ember && Math.hypot(x - k.get().x, z - k.get().z) < k.get().r + 4) return true;
            }
        }
        return false;
    }

    /** Si hay una de estas cuevas a menos de esa distancia. */
    boolean cave(double x, double z, double margin) {
        int ci = floor(x / SKYLIGHT), cj = floor(z / SKYLIGHT);
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Optional<Skylight> k = skylights.get(i, j);
                if (k.isPresent() && Math.hypot(x - k.get().x, z - k.get().z) < k.get().r + margin) return true;
            }
        }
        return false;
    }

    /** Si hay algo ahi que una carretera no deberia pisar. */
    boolean blocked(int x, int z) {
        if (cave(x, z, 4)) return true;
        Optional<Bridge> b = bridges.get(floor(x / GORGE), floor(z / GORGE));
        return b.isPresent() && Math.hypot(x - b.get().x, z - b.get().z) < 14;
    }

    // ---------- Bloques ----------

    static final class Edit {
        final Result out;
        final int x0, z0;

        Edit(Result out, int x0, int z0) {
            this.out = out;
            this.x0 = x0;
            this.z0 = z0;
        }

        void set(int lx, int y, int lz, byte block) {
            int dy = y - out.bottom;
            if (dy < 6 || dy >= out.height) return;
            int column = lx * 16 + lz;
            out.blocks[column * out.height + dy] = block;
            if (out.from[column] == 0 && out.to[column] == 0) out.from[column] = out.to[column] = (short) y;
            out.from[column] = (short) Math.min(out.from[column], y);
            out.to[column] = (short) Math.max(out.to[column], y);
        }
    }

    /** Lo mas alto que puede llegar algo de esto en el chunk. */
    int top(ChunkGeo chunk) {
        int x = chunk.x * 16 + 8, z = chunk.z * 16 + 8, top = 0;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                Shore s = shores.get(floor(x / COAST) + i, floor(z / COAST) + j);
                for (Stack k : s.stacks) if (Math.hypot(k.x - x, k.z - z) < k.r + 24) top = Math.max(top, 74 + (int) k.tall);
                for (Arch a : s.arches) if (Math.hypot(a.x - x, a.z - z) < a.half * 1.6 + 36) top = Math.max(top, 78 + (int) a.tall);
                Optional<Bridge> b = bridges.get(floor(x / GORGE) + i, floor(z / GORGE) + j);
                if (b.isPresent() && Math.hypot(b.get().x - x, b.get().z - z) < b.get().half + 40) {
                    top = Math.max(top, (int) b.get().deck + 14);
                }
            }
        }
        for (int lx = 0; lx < 16; lx += 5) {
            for (int lz = 0; lz < 16; lz += 5) {
                if (chunk.at(lx, lz).crag() > 1) return Math.max(top, highest(chunk) + 1);
            }
        }
        return top;
    }

    private int highest(ChunkGeo chunk) {
        int high = 0, x0 = chunk.x * 16, z0 = chunk.z * 16;
        for (int x = -12; x <= 28; x += 4) for (int z = -12; z <= 28; z += 4) high = Math.max(high, geo.surface(x0 + x, z0 + z));
        return high + 8;
    }

    void apply(ChunkGeo chunk, Result out) {
        int x0 = chunk.x * 16, z0 = chunk.z * 16;
        Edit edit = new Edit(out, x0, z0);
        List<Shore> near = new ArrayList<>();
        List<Bridge> spans = new ArrayList<>();
        List<Skylight> holes = new ArrayList<>();
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                Shore s = shores.get(floor((x0 + 8) / COAST) + i, floor((z0 + 8) / COAST) + j);
                if (!s.stacks.isEmpty() || !s.arches.isEmpty()) near.add(s);
                bridges.get(floor((x0 + 8) / GORGE) + i, floor((z0 + 8) / GORGE) + j)
                        .filter(b -> Math.hypot(b.x - x0 - 8, b.z - z0 - 8) < b.half + 36).ifPresent(spans::add);
                skylights.get(floor((x0 + 8) / SKYLIGHT) + i, floor((z0 + 8) / SKYLIGHT) + j)
                        .filter(k -> Math.hypot(k.x - x0 - 8, k.z - z0 - 8) < k.r + 175).ifPresent(holes::add);
            }
        }
        List<Burrow> burrows = rivers.burrows(x0 + 8, z0 + 8);
        Rock.Joint j = new Rock.Joint();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                Column c = chunk.at(lx, lz);
                int x = x0 + lx, z = z0 + lz;
                if (c.crag() > 1) overhang(edit, c, x, z, lx, lz);
                if (!near.isEmpty() || !spans.isEmpty()) Rock.joint(seed + 3, x, z, 4.2, j);
                for (Shore s : near) coast(edit, s, c, j, x, z, lx, lz);
                for (Bridge b : spans) span(edit, b, c, j, x, z, lx, lz);
                for (Skylight k : holes) hollow(edit, k, c, x, z, lx, lz);
                for (Burrow b : burrows) b.write(edit, c, x, z, lx, lz);
            }
        }
    }

    /**
     * Paredes con salientes: cada altura mira el terreno un poco desplazado, asi que la pared entra y sale
     * sin dejar nada flotando.
     */
    private void overhang(Edit edit, Column c, int x, int z, int lx, int lz) {
        if (c.wet() && c.river() || c.shore() < 4 || c.fall() > -900) return;
        double reach = c.crag();
        int g = c.ground(), low = g, high = g, r = (int) Math.ceil(reach);
        for (int k = 0; k < 8; k++) {
            int h = geo.surface(x + (int) Math.round(Math.cos(k * 0.7854) * r), z + (int) Math.round(Math.sin(k * 0.7854) * r));
            low = Math.min(low, h);
            high = Math.max(high, h);
        }
        double steep = smooth(9, 24, high - low);
        if (steep <= 0) return;
        for (int y = Math.max(low, GeoConfig.WATER - 20) + 1; y <= high + 3; y++) {
            double wx = at3(seed + 4, x / 27.0, y / 16.0, z / 27.0), wz = at3(seed + 5, x / 27.0, y / 16.0, z / 27.0);
            int other = geo.surface(x + (int) Math.round(wx * reach * 0.95 * steep), z + (int) Math.round(wz * reach * 0.95 * steep));
            if (y <= g && y > other) {
                edit.set(lx, y, lz, y <= GeoConfig.WATER && c.coast() < 70 ? WATER : AIR);
            } else if (y > g && y <= other) {
                edit.set(lx, y, lz, SOLID);
            }
        }
    }

    private void coast(Edit edit, Shore s, Column c, Rock.Joint j, int x, int z, int lx, int lz) {
        int base = c.ground();
        double top = 0;
        for (Stack k : s.stacks) {
            double d = Math.hypot(j.x - k.x, j.z - k.z) * (1 + 0.18 * wave(seed + 6, x, z, 21)) / k.r;
            if (d >= 1) continue;
            // Ancha abajo, y casi vertical hasta la cima
            double t = Math.min(1, Math.pow((1 - d) / 0.5, 0.75));
            top = Math.max(top, GeoConfig.WATER - 3 + k.tall * t + 9 * (j.b - 0.5) * Math.min(1, t * 2));
        }
        double hole = -1;
        for (Arch a : s.arches) {
            double dx = j.x - a.x, dz = j.z - a.z, u = (dx * a.dx + dz * a.dz) / a.half, v = dz * a.dx - dx * a.dz;
            double wide = a.wide * (0.9 + 0.55 * u * u) + 3.2 * wave(seed + 7, x, z, 17);
            if (Math.abs(u) > 1.45 || Math.abs(v) > wide) continue;
            double across = Math.abs(v) / wide, up = 1 - (u / 1.46) * (u / 1.46);
            double roof = GeoConfig.WATER - 3 + (a.tall + 9) * Math.pow(up, 0.42) - 9 * across * across * across + 7 * (j.b - 0.5);
            if (roof <= top) continue;
            top = roof;
            // El hueco se mide con la posicion exacta: queda curvo y no a saltos
            double w = ((x - a.x) * a.dx + (z - a.z) * a.dz) / a.half / 0.86;
            hole = Math.abs(w) < 1 ? GeoConfig.WATER - 2 + (a.tall - 4) * Math.sqrt(1 - w * w) + 1.6 * wave(seed + 8, x, z, 6) : -1;
        }
        for (int y = base + 1; y <= top; y++) if (y >= hole) edit.set(lx, y, lz, SOLID);
    }

    private void span(Edit edit, Bridge b, Column c, Rock.Joint j, int x, int z, int lx, int lz) {
        double u = ((x - b.x) * b.dx + (z - b.z) * b.dz) / b.half, v = (z - b.z) * b.dx - (x - b.x) * b.dz;
        double wide = b.wide * (0.85 + 0.5 * u * u) + 2.6 * wave(seed + 9, x, z, 13);
        if (Math.abs(u) > 1.3 || Math.abs(v) > wide) return;
        double across = Math.abs(v) / wide;
        double deck = b.deck + 3 * (1 - u * u) - 4 * across * across * across + 3 * (j.b - 0.5);
        double under = b.deck - b.thick * (0.75 + 0.9 * u * u) + 4 * across * across + 3 * wave(seed + 10, x, z, 7);
        for (int y = Math.max(c.top() + 1, (int) under); y <= deck; y++) edit.set(lx, y, lz, SOLID);
        // Enredaderas que cuelgan del arco
        if (rand(seed + 11, x, z, 0) > 0.17 || across > 0.95) return;
        vine(edit, lx, lz, (int) under - 1, c.top() + 3, 4 + (int) (13 * rand(seed + 11, x, z, 1)), x, z, seed + 12);
    }

    static void vine(Edit edit, int lx, int lz, int from, int floor, int length, int x, int z, int seed) {
        byte above = edit.out.at(lx, from + 1, lz);
        if (above == AIR || above == WATER) return;
        for (int k = 0; k < length; k++) {
            int y = from - k;
            if (y <= floor) return;
            boolean last = k == length - 1 || y == floor + 1;
            edit.set(lx, y, lz, last ? VINE_TIP : (mix(seed, x + y * 7, z) >>> 6 & 7) == 0 ? VINE_LIT : VINE);
        }
    }

    /** Una gran cueva con un agujero en el techo, un jardin debajo y una rampa por la que entrar. */
    private void hollow(Edit edit, Skylight k, Column c, int x, int z, int lx, int lz) {
        double dx = x - k.x, dz = z - k.z, d = Math.sqrt(dx * dx + dz * dz);
        int water = k.top - 57;
        // La rampa
        double s = dx * Math.cos(k.exit) + dz * Math.sin(k.exit) - k.r * 0.72, v = dz * Math.cos(k.exit) - dx * Math.sin(k.exit)
                - 9 * Math.sin(s / 26.0);
        if (s > 0 && s < 150 && Math.abs(v) < 3.7 && !c.wet() && c.shore() > 13) {
            int floor = water + 3 + (int) (s * 0.5);
            if (floor < c.ground() + 1) {
                for (int y = floor + 1; y <= floor + 5 - (Math.abs(v) > 2.6 ? 1 : 0); y++) edit.set(lx, y, lz, AIR);
                if (edit.out.at(lx, floor, lz) != ROCK) edit.set(lx, floor, lz, ROCK);
            }
        }
        if (k.ember) {
            ember(edit, k, c, x, z, lx, lz);
            return;
        }
        double rough = 1 + 0.16 * wave(k.id, x, z, 24), t = d * rough / k.r;
        if (t >= 1) return;
        double bulge = Math.sqrt(1 - t * t);
        double roof = k.top - 40 + 25 * bulge + 3 * wave(k.id + 1, x, z, 11);
        double floor = water + 2 + 24 * t * t * t * t + 3.4 * wave(k.id + 2, x, z, 17) * Math.min(1, t * 2);
        // La charca, a un lado
        double px = x - k.x - k.r * 0.24 * Math.cos(k.exit + 2.2), pz = z - k.z - k.r * 0.24 * Math.sin(k.exit + 2.2);
        double pool = Math.hypot(px, pz) * (1 + 0.2 * wave(k.id + 3, x, z, 12)) / (k.r * 0.27);
        if (pool < 1) floor = Math.min(floor, water - 1 - 4 * (1 - pool));
        else if (pool < 1.35) floor = Math.max(floor, water + 0.5);
        else floor = Math.max(floor, water + 1);
        // Columnas que sostienen el techo
        boolean pillar = false;
        for (int n = 0; n < 6; n++) {
            double a = k.exit + 0.55 + n * 1.0472, near = Math.hypot(dx - Math.cos(a) * k.r * 0.74, dz - Math.sin(a) * k.r * 0.74);
            pillar |= near < 2.6 + 2.6 * rand(k.id, n, 0, 0) + 1.2 * wave(k.id + 4, x, z, 6);
        }
        double mouth = k.r * 0.36 * (1 + 0.32 * wave(k.id + 5, x, z, 19));
        boolean open = d < mouth;
        int f = floor(floor), ceiling = open ? c.ground() + 1 : Math.min(floor(roof), c.ground() - 7);
        if (pillar && !open) return;
        for (int y = Math.min(f, water) + 1; y <= ceiling; y++) edit.set(lx, y, lz, y <= water && y > f ? WATER : AIR);
        edit.set(lx, f, lz, f < water ? DIRT : t > 0.86 ? MOSS : GRASS);
        for (int y = f - 1; y > f - 4; y--) edit.set(lx, y, lz, DIRT);
        for (int y = f - 4; y > f - 7; y--) if (edit.out.at(lx, y, lz) != ROCK) edit.set(lx, y, lz, ROCK);
        if (f < water) return;
        double roll = rand(k.id + 6, x, z, 0);
        if (roll < 0.34) edit.set(lx, f + 1, lz, PLANT);
        else if (roll < 0.42) edit.set(lx, f + 1, lz, FLOWER);
        // Enredaderas del techo y del borde de la claraboya
        double hang = d < mouth + 5 ? 0.22 : 0.06;
        if (!open && rand(k.id + 7, x, z, 0) < hang) vine(edit, lx, lz, ceiling, f + 4, 3 + (int) (14 * rand(k.id + 7, x, z, 1)), x, z, seed + 12);
    }

    /** Una sima de lava: un rio que baja a escalones entre bloques de basalto, y chorros que caen del techo. */
    private void ember(Edit edit, Skylight k, Column c, int x, int z, int lx, int lz) {
        double cos = Math.cos(k.exit), sin = Math.sin(k.exit), dx = x - k.x, dz = z - k.z;
        // "s" va de la charca (hacia la salida) a lo alto del rio
        double s = -(dx * cos + dz * sin), v = dz * cos - dx * sin, half = k.r * 0.98, wide = k.r * 0.62;
        double e = Math.sqrt(s * s / (half * half) + v * v / (wide * wide)) * (1 + 0.2 * wave(k.id, x, z, 22) + 0.07 * wave(k.id + 1, x, z, 8));
        if (e >= 1) return;
        int low = k.top - 57;
        Rock.Joint j = new Rock.Joint();
        Rock.joint(k.id, x, z, 3.4, j);
        double js = -((j.x - k.x) * cos + (j.z - k.z) * sin), jv = (j.z - k.z) * cos - (j.x - k.x) * sin;
        double t = clamp((js + half * 0.35) / (half * 1.25), 0, 1);
        int step = low + (int) (Math.floor(t * 9) * 2.4);
        double bend = wide * 0.3 * Math.sin(s / 13.0 + k.id), off = Math.abs(v - bend), pool = Math.hypot(s + half * 0.55, v) / (wide * 0.62);
        double flow = 2.6 + 1.6 * rand(k.id, floor(t * 9), 0, 0);
        double dome = Math.sqrt(1 - e * e), roof = low + 15 + 24 * Math.pow(dome, 0.8) + 9 * t + 4 * (j.a - 0.5) * 2;
        // La grieta por la que entra la luz
        boolean open = Math.abs(v - bend * 0.5 + 3 * wave(k.id + 2, x, z, 13)) < 3.8 * (1 - Math.abs(s) / (half * 0.62));
        int ceiling = open ? c.ground() + 1 : (int) Math.min(roof, c.ground() - 7);
        boolean lava = pool < 1 || off < flow && s < half * 0.92 && t > 0;
        int floor, level = pool < 1 ? low : step;
        if (lava) {
            floor = level - 2;
        } else {
            // Bloques amontonados: cada vez mas altos hacia las paredes
            double bank = Math.min(pool < 1.4 ? 1 : 9, 1 + Math.max(0, Math.abs(jv - bend) - 3) * 0.3);
            floor = step + (int) Math.round(bank * (0.3 + 1.1 * j.b) + 13 * Math.pow(e, 7));
            floor = Math.max(floor, level + 1);
        }
        for (int y = low - 6; y <= floor; y++) edit.set(lx, y, lz, y == floor && lava ? MAGMA : EMBER);
        for (int y = floor + 1; y <= ceiling; y++) edit.set(lx, y, lz, lava && y <= level ? LAVA : AIR);
        // El borde de cada escalon del rio
        if (lava && pool >= 1) {
            double ahead = clamp((js + 3.4 + half * 0.35) / (half * 1.25), 0, 1);
            int upper = low + (int) (Math.floor(ahead * 9) * 2.4);
            for (int y = level + 1; y <= upper; y++) edit.set(lx, y, lz, LAVA_FALL);
        }
        for (int n = 0; n < 7 && !open; n++) {
            double fs = half * (-0.62 + 1.3 * rand(k.id, n, 1, 0)), fv = wide * (0.18 + 0.5 * rand(k.id, n, 1, 1)) * (n % 2 == 0 ? 1 : -1);
            if (Math.max(Math.abs(s - fs), Math.abs(v - fv)) > 0.6 + 1.1 * rand(k.id, n, 1, 2)) continue;
            for (int y = floor + 1; y <= ceiling; y++) edit.set(lx, y, lz, LAVA_FALL);
            edit.set(lx, floor, lz, MAGMA);
        }
        if (!open) for (int y = ceiling + 1; y <= Math.min(ceiling + 4, c.ground() - 3); y++) edit.set(lx, y, lz, EMBER);
    }
}
