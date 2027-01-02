package com.miejercito.mundo.urbe;

import com.miejercito.mundo.Architecture;
import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.Walls;
import com.miejercito.mundo.atlas.Dice;
import com.miejercito.mundo.atlas.Lexicon;
import com.miejercito.mundo.atlas.Peoples;
import com.miejercito.mundo.atlas.Settlement;
import com.miejercito.mundo.atlas.Settlement.Kind;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * El trazado de una poblacion entera, de la plaza a las ultimas huertas. Se calcula por manzanas segun hacen falta: una
 * capital de miles de bloques no se levanta de golpe. Las calles y las casas siguen el relieve que ya habia.
 */
public final class Town {
    /** El suelo tal como lo dejo el generador. */
    public interface Ground {
        /** Ultimo bloque firme. */
        int height(int x, int z);

        /** Nivel del agua que lo cubre, o -999 si esta seco. */
        int water(int x, int z);

        /** Si por ahi pasa un camino o hay algo que no se debe pisar. */
        boolean busy(int x, int z);

        /** Si en este mundo las ciudades unidas al cielo tienen embarcadero. */
        default boolean docks() { return false; }
    }

    static final byte NONE = 0, LANE = 1, STREET = 2, AVENUE = 3, YARD = 4, PLAZA = 5, HOUSE = 6, FIELD = 7, WALL = 8, CORE = 9, GREEN = 10;

    /** Un edificio. Las coordenadas son del mundo y "lot" guarda la esquina minima y hacia donde mira. */
    public record Building(CityPlan.Lot lot, int y, House.Spec spec, District district, Palette palette, int people) {
        boolean touches(int x1, int z1, int x2, int z2) {
            return lot.x() <= x2 && lot.z() <= z2 && lot.x() + lot.sizeX() > x1 && lot.z() + lot.sizeZ() > z1;
        }
    }

    /** Muelle: donde pisa tierra, hacia donde sale, cuanto y a que altura esta el agua. */
    record Pier(int x, int z, int dx, int dz, int length, int level) {}

    public final Settlement s;
    public final int x, z;
    final long seed;
    public final Ground ground;
    /** Lo que ocupa la ciudad vieja, que pone otra pieza; 0 si no hay. */
    public final int core;
    public final int dense, radius;
    /** Aldea abierta: casas bajas y sueltas entre huertos, con caminos de tierra. */
    final boolean hamlet;
    private final com.miejercito.mundo.Shape shape;
    public final List<District> districts = new ArrayList<>();
    public final List<Building> works = new ArrayList<>();
    /** Plazas: x, z, medio lado y altura. */
    final List<int[]> plazas = new ArrayList<>();
    final Palette[] palettes = new Palette[Peoples.COUNT];
    private final int[] rows, columns0;
    private final ConcurrentHashMap<Integer, int[]> columns = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Tile> tiles = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Float> nodes = new ConcurrentHashMap<>();
    /** Fuentes, puestos y adornos de las plazas. */
    final List<Building> stands = new ArrayList<>();
    /** Torres de la muralla: x, z y altura del adarve. */
    final List<int[]> towers = new ArrayList<>();
    /** Radio y altura de la muralla por angulos; null si no tiene. */
    private double[] ring, crest;
    private static final int ANGLES = 720;

    /** El tamano de la ciudad vieja que le toca a cada poblacion, segun lo que mide y lo que da el llano. */
    public static CityPlan.Size coreSize(Settlement s) {
        if (s.reach < 108 || s.extent < 250) return CityPlan.Size.VILLAGE;
        if (s.extent < 620) return CityPlan.Size.TOWN;
        boolean seat = s.kind == Kind.ROYAL || s.kind == Kind.IMPERIAL;
        return s.reach >= 134 && s.parent < 0 && (seat || s.extent >= 1700) ? CityPlan.Size.CAPITAL : CityPlan.Size.CITY;
    }

    public Town(Settlement s, long worldSeed, Ground ground) {
        this.s = s;
        this.ground = ground;
        x = s.x;
        z = s.z;
        seed = worldSeed * 131 + s.style * 7L + s.si * 92821L + s.sj;
        core = s.reach > 0 ? coreSize(s).radius + Walls.MARGIN + 3 : 0;
        hamlet = core == 0 && s.extent < 500 && !s.sky;
        radius = s.radius() + (hamlet ? 45 : 0);
        dense = Math.max(s.dense(), core > 0 ? core + (s.extent < 250 ? 8 : 24) : 42);
        shape = core > 0 ? new com.miejercito.mundo.Shape(coreSize(s), s.style * 31L + worldSeed) : null;
        for (int i = 0; i < palettes.length; i++) palettes[i] = Palette.ALL[i].local(s.setting).regional(i, s.style);
        rows = lines(0);
        columns0 = lines(1);
        quarters();
        wall();
        landmarks();
        bastions();
        furnish();
    }

    private double roll(int a, int b, int n) { return Dice.roll(seed, a, b, n); }

    private int pick(int a, int b, int n, int sides) { return Dice.pick(seed, a, b, n, sides); }

    // ---------- Cuadricula ----------

    /** Lineas de calle a distancias desiguales, con una en el eje de la ciudad. */
    private int[] lines(int row) {
        int n = radius / 76 + 3;
        int[] out = new int[n * 2 + 1];
        for (int side : new int[] {-1, 1}) {
            int at = 0;
            for (int i = 1; i <= n; i++) {
                at += 76 + pick(row, side * i, 1, 44);
                out[n + side * i] = at * side;
            }
        }
        return out;
    }

    private int[] columns(int row) { return columns.computeIfAbsent(row, r -> lines(1000 + r)); }

    private static int find(int[] lines, int v) {
        int lo = 0, hi = lines.length - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (lines[mid] <= v) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    /** Importancia de una linea: el eje es la avenida mayor. */
    private static int grade(int index, int middle) { return index == middle ? 2 : Math.abs(index - middle) % 3 == 0 ? 1 : 0; }

    private static int half(int grade) { return grade == 2 ? 5 : grade == 1 ? 3 : 2; }

    Tile tile(int wx, int wz) {
        int j = find(rows, wz - z), i = find(columns(j), wx - x);
        return tiles.computeIfAbsent((long) i << 32 | j, k -> new Tile(i, j));
    }

    /** Las manzanas que pueden asomar a un rectangulo. */
    java.util.Set<Tile> near(int x1, int z1, int x2, int z2) {
        java.util.Set<Tile> found = new java.util.LinkedHashSet<>();
        for (int a = x1; ; a = Math.min(x2, a + 70)) {
            for (int b = z1; ; b = Math.min(z2, b + 70)) {
                if (Math.abs(a - x) < radius + 60 && Math.abs(b - z) < radius + 60) found.add(tile(a, b));
                if (b == z2) break;
            }
            if (a == x2) break;
        }
        return found;
    }

    /** Hasta donde llega la ciudad en esa direccion, deformada para que no sea un circulo. */
    double reach(int wx, int wz) {
        double dx = wx - x, dz = wz - z;
        return Math.hypot(dx, dz) * (1 + 0.2 * Dice.wave(seed + 3, wx, wz, Math.max(120, dense * 0.7)));
    }

    // ---------- Alturas ----------

    /** Terreno suavizado, en una malla de 8 bloques. */
    private float node(int i, int j) {
        return nodes.computeIfAbsent((long) i << 32 | j & 0xffffffffL, k -> {
            double sum = 0;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                int px = i * 8 + a * 9, pz = j * 8 + b * 9, w = ground.water(px, pz);
                sum += (w > -900 ? Math.max(w + 2, ground.height(px, pz)) : ground.height(px, pz)) * (a == 0 && b == 0 ? 2 : 1);
            }
            return (float) (sum / 10);
        });
    }

    /** Altura de la calle en ese punto. */
    public double level(int wx, int wz) {
        double px = wx / 8.0, pz = wz / 8.0;
        int i = (int) Math.floor(px), j = (int) Math.floor(pz);
        double u = px - i, v = pz - j;
        return (node(i, j) * (1 - u) + node(i + 1, j) * u) * (1 - v) + (node(i, j + 1) * (1 - u) + node(i + 1, j + 1) * u) * v;
    }

    private boolean wet(int wx, int wz) { return ground.water(wx, wz) > -900; }

    /** Si ahi cabe una casa: seco, sin caminos y sin demasiado desnivel. Devuelve la altura o -999. */
    private int seat(int x1, int z1, int w, int d, int most) {
        int low = 9999, high = -9999;
        int sx = Math.max(4, w / 3), sz = Math.max(4, d / 3);
        for (int a = x1; ; a = Math.min(x1 + w - 1, a + sx)) {
            for (int b = z1; ; b = Math.min(z1 + d - 1, b + sz)) {
                if (wet(a, b) || ground.busy(a, b)) return -999;
                int h = ground.height(a, b);
                low = Math.min(low, h);
                high = Math.max(high, h);
                if (b == z1 + d - 1) break;
            }
            if (a == x1 + w - 1) break;
        }
        if (high - low > most) return -999;
        return (int) Math.round(level(x1 + w / 2, z1 + d / 2));
    }

    // ---------- Barrios ----------

    private void quarters() {
        int n = (int) Math.max(1, Math.min(44, Math.round(Math.pow(dense / 150.0, 2) * 1.15)));
        District.Kind[] first = switch (s.kind) {
            case IMPERIAL, ROYAL -> new District.Kind[] {District.Kind.NOBLE, District.Kind.ADMIN, District.Kind.MARKET, District.Kind.TEMPLE, District.Kind.RESIDENTIAL, District.Kind.ARTISAN, District.Kind.MILITARY, District.Kind.NOBLE, District.Kind.SCHOOL};
            case DUCAL -> new District.Kind[] {District.Kind.NOBLE, District.Kind.MARKET, District.Kind.RESIDENTIAL, District.Kind.TEMPLE, District.Kind.ARTISAN, District.Kind.MILITARY};
            case TRADE, PORT, RIVER -> new District.Kind[] {District.Kind.MARKET, District.Kind.RESIDENTIAL, District.Kind.ARTISAN, District.Kind.MARKET, District.Kind.TEMPLE, District.Kind.NOBLE};
            case MINING, INDUSTRIAL -> new District.Kind[] {District.Kind.INDUSTRIAL, District.Kind.RESIDENTIAL, District.Kind.MARKET, District.Kind.ARTISAN, District.Kind.INDUSTRIAL, District.Kind.SLUM};
            case MILITARY, BORDER -> new District.Kind[] {District.Kind.MILITARY, District.Kind.RESIDENTIAL, District.Kind.MARKET, District.Kind.ARTISAN, District.Kind.MILITARY};
            case RELIGIOUS -> new District.Kind[] {District.Kind.TEMPLE, District.Kind.RESIDENTIAL, District.Kind.MARKET, District.Kind.TEMPLE, District.Kind.SCHOOL};
            case UNIVERSITY -> new District.Kind[] {District.Kind.SCHOOL, District.Kind.RESIDENTIAL, District.Kind.MARKET, District.Kind.TEMPLE, District.Kind.NOBLE};
            default -> new District.Kind[] {District.Kind.RESIDENTIAL, District.Kind.MARKET, District.Kind.ARTISAN, District.Kind.TEMPLE, District.Kind.RESIDENTIAL};
        };
        double turn = roll(0, 0, 10) * 6.283;
        int ports = 0;
        for (int k = 0; k < n; k++) {
            // Espiral de girasol: bien repartidos desde la ciudad vieja hacia fuera
            double r = core * 0.7 + (dense * 1.04 - core * 0.7) * Math.sqrt((k + 0.6) / n), a = turn + k * 2.39996 + (roll(k, 1, 11) - 0.5) * 0.5;
            int px = x + (int) (Math.cos(a) * r), pz = z + (int) (Math.sin(a) * r);
            District.Kind kind;
            double out = (double) k / n, d = roll(k, 2, 12);
            if ((s.coastal || s.riverside) && ports < Math.max(1, n / (s.kind == Kind.PORT ? 3 : 6)) && water(px, pz, 80)) {
                kind = District.Kind.PORT;
                ports++;
            }
            else if (k < first.length) kind = first[k];
            else if (out > 0.55 && d < 0.1 + 0.03 * (6 - s.wealth)) kind = District.Kind.SLUM;
            else kind = new District.Kind[] {District.Kind.RESIDENTIAL, District.Kind.RESIDENTIAL, District.Kind.RESIDENTIAL, District.Kind.ARTISAN, District.Kind.ARTISAN, District.Kind.MARKET, out < 0.5 ? District.Kind.NOBLE : District.Kind.INDUSTRIAL,
                        District.Kind.TEMPLE, District.Kind.MILITARY}[pick(k, 3, 13, 9)];
            District q = new District(k, px, pz, kind);
            describe(q);
            districts.add(q);
        }
        if (radius > dense + 60) {
            // Los arrabales de fuera van por vientos
            int m = Math.max(3, Math.min(12, radius / 260));
            for (int k = 0; k < m; k++) {
                double a = turn + k * 6.283 / m, r = (dense + radius) * 0.56;
                District q = new District(districts.size(), x + (int) (Math.cos(a) * r), z + (int) (Math.sin(a) * r), District.Kind.SUBURB);
                describe(q);
                districts.add(q);
            }
        }
    }

    private void describe(District q) {
        int k = q.index;
        q.wealth = (int) Math.max(1, Math.min(10, Math.round(s.wealth + q.kind.wealth + 2.2 * (roll(k, 4, 14) - 0.5))));
        int main = s.people();
        if (q.kind == District.Kind.RESIDENTIAL || q.kind == District.Kind.ARTISAN || q.kind == District.Kind.MARKET || q.kind == District.Kind.SUBURB) {
            // Las comunidades numerosas acaban teniendo su barrio; las demas viven repartidas
            int[] others = s.percent.clone();
            others[main] = 0;
            int race = Peoples.draw(others, roll(k, 5, 15));
            if (others[race] >= 6 && roll(k, 6, 16) < 0.16 + others[race] / 120.0) q.community = race;
        }
        q.percent = Peoples.vary(s.percent, seed, k, 7, 0.6, q.community);
        q.name = Lexicon.quarter(q.kind.ordinal(), q.community >= 0 ? q.community : main, seed, k, 8);
        if (q.community >= 0) q.name += " (comunidad: " + Peoples.NAMES[q.community].toLowerCase() + ")";
        if (q.rough()) q.dive = Lexicon.dive(seed, k, 9);
    }

    private boolean water(int px, int pz, int most) {
        for (int a = 0; a < 8; a++) for (int r = 20; r <= most; r += 30) if (wet(px + (int) (Math.cos(a * 0.785) * r), pz + (int) (Math.sin(a * 0.785) * r))) return true;
        return false;
    }

    /** El barrio de un punto; siempre hay alguno. */
    public District district(int wx, int wz) {
        boolean out = reach(wx, wz) > dense * 1.03 + 12;
        District best = districts.get(0);
        double near = 1e18;
        double px = wx + 26 * Dice.wave(seed + 21, wx, wz, 130), pz = wz + 26 * Dice.wave(seed + 22, wx, wz, 130);
        for (District q : districts) {
            if (radius > dense + 60 && (q.kind == District.Kind.SUBURB) != out) continue;
            double d = (q.x - px) * (q.x - px) + (q.z - pz) * (q.z - pz);
            if (d < near) {
                near = d;
                best = q;
            }
        }
        return best;
    }

    public int towersCount() { return towers.size(); }

    /** Una plaza: centro, medio lado y altura; o null. */
    public int[] plaza(int k) { return k < plazas.size() ? plazas.get(k) : null; }

    /** Los muelles: {x, z, hacia donde salen en x y en z, largo, nivel del agua}. */
    public List<int[]> berths() {
        List<int[]> out = new ArrayList<>();
        // Solo las manzanas que tocan el agua: levantar las demas aqui no hace falta
        java.util.Set<Tile> seen = new java.util.LinkedHashSet<>();
        int span = radius + 40;
        for (int a = -span; a <= span; a += 24) for (int b = -span; b <= span; b += 24) if (wet(x + a, z + b)) seen.add(tile(x + a, z + b));
        for (Tile t : seen) for (Pier p : t.piers) out.add(new int[] {p.x, p.z, p.dx, p.dz, p.length, p.level});
        return out;
    }

    /** Las casas que hay a menos de "reach" bloques de un punto. */
    public List<Building> houses(int wx, int wz, int reach) {
        List<Building> found = new ArrayList<>();
        for (Tile t : near(wx - reach, wz - reach, wx + reach, wz + reach)) for (Building b : t.buildings) if (b.spec != null && b.touches(wx - reach, wz - reach, wx + reach, wz + reach)) found.add(b);
        return found;
    }

    /** Si ese punto esta dentro de las calles o de las huertas de la poblacion. */
    public boolean covers(int wx, int wz) { return Math.hypot(wx - x, wz - z) <= radius + 20; }

    public boolean urban(int wx, int wz) { return reach(wx, wz) <= dense + 10; }

    // ---------- Muralla ----------

    private void wall() {
        if (!s.walled || dense < core + 46) return;
        ring = new double[ANGLES];
        crest = new double[ANGLES];
        double p1 = roll(1, 1, 30) * 6.28, p2 = roll(1, 2, 30) * 6.28, p3 = roll(1, 3, 30) * 6.28;
        for (int k = 0; k < ANGLES; k++) {
            double a = k * Math.PI * 2 / ANGLES;
            ring[k] = dense * (1 + 0.06 * Math.sin(2 * a + p1) + 0.05 * Math.sin(3 * a + p2) + 0.025 * Math.sin(7 * a + p3));
        }
        int step = Math.max(2, (int) Math.round(14 / (dense * Math.PI * 2 / ANGLES)));
        double[] raw = new double[ANGLES / step + 1];
        for (int k = 0; k < raw.length; k++) {
            int i = k * step % ANGLES;
            double a = i * Math.PI * 2 / ANGLES;
            raw[k] = level(x + (int) (Math.cos(a) * ring[i]), z + (int) (Math.sin(a) * ring[i]));
        }
        int n = raw.length - 1;
        for (int k = 0; k < ANGLES; k++) {
            int i = Math.min(k / step, n);
            double u = Math.min(1, (k - i * step) / (double) step), a = raw[i], b = raw[i >= n ? 0 : i + 1];
            crest[k] = a + (b - a) * u;
        }
    }

    private void bastions() {
        if (ring == null) return;
        int n = (int) Math.max(12, dense * Math.PI * 2 / 54);
        for (int q = 0; q < 4; q++) for (int k : new int[] {-1, 1}) {
            // Dos torres a los lados de cada puerta mayor
            double a = q * Math.PI / 2;
            for (int i = 0; i < 3; i++) a = q * Math.PI / 2 + k * 11.5 / ringAt(a);
            bastion(a);
        }
        double turn = roll(1, 4, 30) * 6.28;
        for (int k = 0; k < n; k++) bastion(turn + k * Math.PI * 2 / n);
    }

    private void bastion(double a) {
        double r = ringAt(a);
        int tx = x + (int) Math.round(Math.cos(a) * r), tz = z + (int) Math.round(Math.sin(a) * r);
        int i = Math.floorMod((int) Math.round(a * ANGLES / (Math.PI * 2)), ANGLES);
        for (int[] o : towers) if (Math.hypot(o[0] - tx, o[1] - tz) < 24 && towers.size() > 7) return;
        if (towers.size() > 7 && (Math.abs(tx - x) < 12 || Math.abs(tz - z) < 12)) return;
        if (ground.busy(tx, tz) || wet(tx, tz) && ground.water(tx, tz) - ground.height(tx, tz) > 14) return;
        towers.add(new int[] {tx, tz, (int) Math.round(crest[i]) + wallHeight()});
    }

    public boolean walled() { return ring != null; }

    int wallHeight() { return s.extent >= 2500 ? 15 : s.extent >= 1300 ? 12 : 9; }

    private static int angle(double dx, double dz) { return Math.floorMod((int) Math.round(Math.atan2(dz, dx) * ANGLES / (Math.PI * 2)), ANGLES); }

    /** Bloques hasta la muralla: negativo dentro. */
    double toWall(int wx, int wz) {
        if (ring == null) return -999;
        double dx = wx - x, dz = wz - z, q = Math.hypot(dx, dz);
        if (q < dense * 0.8) return q - dense;
        return q - ring[angle(dx, dz)];
    }

    double crest(int wx, int wz) { return crest[angle(wx - x, wz - z)]; }

    double ringAt(double a) { return ring[Math.floorMod((int) Math.round(a * ANGLES / (Math.PI * 2)), ANGLES)]; }

    // ---------- Grandes obras ----------

    private boolean clear(int x1, int z1, int w, int d, int margin) {
        int a = x1 - margin, b = z1 - margin, c = x1 + w + margin, e = z1 + d + margin;
        if (core > 0 && a < x + core && c > x - core && b < z + core && e > z - core) return false;
        for (Building o : works) if (o.touches(a, b, c, e)) return false;
        for (int[] p : plazas) if (p[0] - p[2] <= c && p[0] + p[2] >= a && p[1] - p[2] <= e && p[1] + p[2] >= b) return false;
        // Las dos avenidas mayores quedan libres
        if (a < x + 6 && c > x - 6 || b < z + 6 && e > z - 6) return false;
        for (int[] q : new int[][] {{a, b}, {c, b}, {a, e}, {c, e}}) if (ring != null && Math.hypot(q[0] - x, q[1] - z) > ring[angle(q[0] - x, q[1] - z)] - 9 && Math.hypot(q[0] - x, q[1] - z) < ring[angle(q[0] - x, q[1] - z)] + 12) return false;
        return true;
    }

    /** Busca sitio para una obra cerca de un punto. "hill" prefiere lo mas alto. */
    private Building raise(String type, int people, District q, int px, int pz, int spread, int most, boolean hill, int n) {
        long own = Dice.mix(seed, n, 40) & 0xffffffffL;
        int[] size = Works.size(type, own);
        Building best = null;
        double score = -1e9;
        for (int k = 0; k < 26; k++) {
            double a = k * 2.39996 + roll(n, k, 41), r = spread * Math.sqrt(k / 26.0);
            int cx = px + (int) (Math.cos(a) * r), cz = pz + (int) (Math.sin(a) * r);
            // La fachada mira al centro de la ciudad
            int side = Math.abs(x - cx) > Math.abs(z - cz) ? x > cx ? 1 : 3 : z > cz ? 2 : 0;
            int w = side % 2 == 0 ? size[0] : size[1], d = side % 2 == 0 ? size[1] : size[0], x1 = cx - w / 2, z1 = cz - d / 2;
            if (!clear(x1, z1, w, d, 4)) continue;
            int y = seat(x1, z1, w, d, most);
            if (y < -900) continue;
            int low = Math.min(Math.min(ground.height(x1, z1), ground.height(x1 + w, z1)), Math.min(ground.height(x1, z1 + d), ground.height(x1 + w, z1 + d)));
            double v = (hill ? y * 1.1 : 0) - r * 0.05 - (y - low) * 0.9;
            if (v > score) {
                score = v;
                int rise = hill ? 2 : 0;
                best = new Building(new CityPlan.Lot(type, x1, z1, side, own, size[0], size[1]), y + rise, null, q, palettes[people], people);
            }
        }
        if (best != null) works.add(best);
        return best;
    }

    private void landmarks() {
        int main = s.people(), n = 0;
        boolean seat = s.kind == Kind.ROYAL || s.kind == Kind.IMPERIAL || s.kind == Kind.DUCAL && s.extent > 1100;
        District centre = districts.get(0);
        if (seat && dense > (s.sky ? 150 : 260)) raise("palacio", main, centre, x, z, (int) Math.min(520, dense * 0.72), 30, true, n++);
        n = 10;
        for (District q : districts) {
            n += 12;
            boolean suburb = q.kind == District.Kind.SUBURB;
            int spread = (int) Math.min(110, 30 + dense * 0.2);
            if (!suburb && dense > 150) square(q, n);
            switch (q.kind) {
                case TEMPLE -> {
                    raise(dense > 300 ? "cathedral" : "temple", main, q, q.x, q.z, spread, 16, true, n);
                    if (dense > 420) raise("claustro", main, q, q.x, q.z, spread + 30, 14, false, n + 1);
                }
                case SCHOOL -> raise("claustro", main, q, q.x, q.z, spread, 14, false, n);
                case MARKET -> raise("lonja", main, q, q.x, q.z, spread, 12, false, n);
                case ADMIN -> {
                    raise("guild", main, q, q.x, q.z, spread, 12, false, n);
                    raise("mansion", main, q, q.x, q.z, spread, 15, false, n + 1);
                }
                case MILITARY -> {
                    raise("arsenal", main, q, q.x, q.z, spread, 13, false, n);
                    raise("barracks", main, q, q.x, q.z, spread, 12, false, n + 1);
                    raise("torre", main, q, q.x, q.z, spread, 12, true, n + 2);
                }
                case NOBLE -> {
                    raise("mansion", main, q, q.x, q.z, spread, 16, true, n);
                    raise("manor", main, q, q.x, q.z, spread, 15, true, n + 1);
                    if (dense > 300) raise("manor", Peoples.draw(s.percent, roll(n, 1, 44)), q, q.x, q.z, spread + 20, 15, false, n + 2);
                }
                case INDUSTRIAL -> {
                    boolean mine = s.kind == Kind.MINING || s.kind == Kind.INDUSTRIAL;
                    if (mine) raise("mina", main, q, q.x, q.z, spread, 16, false, n);
                    raise("fundicion", main, q, q.x, q.z, spread, 13, false, n + 1);
                    if (mine) raise("fundicion", main, q, q.x, q.z, spread + 20, 13, false, n + 2);
                }
                case ARTISAN -> {
                    if (dense > 220) raise("guild", main, q, q.x, q.z, spread, 12, false, n);
                }
                case SUBURB -> {
                    if (roll(n, 2, 45) < 0.5) raise("temple", main, q, q.x, q.z, spread + 30, 13, false, n);
                }
                default -> {}
            }
            // Las comunidades con barrio propio levantan su santuario
            if (q.community >= 0 && !suburb) raise("santuario", q.community, q, q.x, q.z, spread, 12, false, n + 5);
        }
        if (dense > 110) raise("santuario", main, centre, x, z, (int) (dense * 0.8), 12, true, 5);
        if (s.coastal) for (int k = 0; k < 2 && coast(k); k++) if (s.extent < 900) break;
        if (s.kind == Kind.MINING && districts.size() < 3) raise("mina", main, centre, x, z, radius, 18, false, 6);
        if (hamlet && s.kind == Kind.FARMING) {
            raise("molino", main, centre, x, z, dense + 30, 12, true, 20);
            raise("granero", main, centre, x, z, dense, 10, false, 21);
        }
        // El embarcadero de las naves celestes: necesita sitio, asi que busca antes que nadie mas
        if (ground.docks() && (s.gate != null || s.sky)) {
            int around = Math.max(Math.max(70, (int) (dense * 0.6)), core > 0 ? core + 50 : 0);
            for (int k = 0; k < 4 && raise("embarcadero", s.sky ? main : Peoples.ANGEL, centre, x, z, around + k * 35, 12 + k * 6, false, 31 + k * 200) == null; k++) ;
        }
        // El paso entre el cielo y la tierra, junto al centro
        if (s.gate != null) {
            int around = Math.max(Math.max(60, dense / 2), core > 0 ? core + 45 : 0);
            for (int k = 0; k < 4 && raise("portal", Peoples.ANGEL, centre, x + (k == 0 ? 20 : 0), z + (k == 0 ? 20 : 0), around + k * 30, 12 + k * 7, false, 9 + k * 200) == null; k++) ;
        }
        if (core == 0) {
            plazas.add(new int[] {x, z, s.sky && dense > 120 ? 14 : 9, (int) Math.round(level(x, z))});
            if (s.kind == Kind.MILITARY || s.kind == Kind.BORDER) raise("torre", main, centre, x, z, dense, 14, true, 7);
        }
    }

    private void square(District q, int n) {
        int half = Math.min(19, 11 + q.wealth);
        for (int k = 0; k < 14; k++) {
            double a = k * 2.4 + roll(n, k, 46), r = 10 * Math.sqrt(k * 3);
            int cx = q.x + (int) (Math.cos(a) * r), cz = q.z + (int) (Math.sin(a) * r);
            if (!clear(cx - half, cz - half, half * 2, half * 2, 2)) continue;
            int y = seat(cx - half, cz - half, half * 2, half * 2, 11);
            if (y < -900) continue;
            plazas.add(new int[] {cx, cz, half, y});
            q.square = plazas.size() - 1;
            return;
        }
    }

    /** Lo que llena las plazas: fuente o pozo en medio, puestos si hay mercado, bancos, carros y arboles. */
    private void furnish() {
        for (int k = 0; k < plazas.size(); k++) {
            int[] p = plazas.get(k);
            District q = district(p[0], p[1]);
            for (District o : districts) if (o.square == k) q = o;
            int main = s.people(), half = p[2];
            boolean market = q.kind == District.Kind.MARKET || q.kind == District.Kind.PORT || q.kind == District.Kind.RESIDENTIAL && q.wealth < 8;
            stand(half >= 13 && q.wealth > 3 ? "fountain" : "well", p, 0, 0, 0, q, main, k);
            int ring = half - 5;
            int n = 0;
            for (int a = -ring; a <= ring; a += 9) for (int b = -ring; b <= ring; b += 9) {
                if (Math.max(Math.abs(a), Math.abs(b)) < 10) continue;
                n++;
                double d = roll(k * 50 + n, 1, 47);
                String what = market ? d < 0.68 ? "stall" : d < 0.78 ? "cart" : d < 0.86 ? "crates" : "" : d < 0.3 ? "tree" : d < 0.5 ? "flowerbed" : d < 0.7 ? "bench" : d < 0.78 ? "statue" : "";
                if (!what.isEmpty()) stand(what, p, a, b, pick(k, n, 48, 4), q, main, k * 50 + n);
            }
        }
    }

    private void stand(String type, int[] p, int a, int b, int side, District q, int people, int n) {
        long own = Dice.mix(seed, n, 49) & 0xffffffffL;
        int[] size = Works.size(type, own);
        int w = side % 2 == 0 ? size[0] : size[1], d = side % 2 == 0 ? size[1] : size[0];
        stands.add(new Building(new CityPlan.Lot(type, p[0] + a - w / 2, p[1] + b - d / 2, side, own, size[0], size[1]), p[3], null, q, palettes[people], people));
    }

    /** Un faro en la punta que mas se mete en el mar. */
    private boolean coast(int n) {
        int bx = 0, bz = 0;
        double most = 0;
        for (int k = 0; k < 48; k++) {
            double a = k * 0.1309 + n;
            boolean sea = false;
            int lx = 0, lz = 0;
            for (int r = core + 20; r < dense + 160; r += 8) {
                int px = x + (int) (Math.cos(a) * r), pz = z + (int) (Math.sin(a) * r);
                if (wet(px, pz)) {
                    sea = true;
                    break;
                }
                lx = px;
                lz = pz;
            }
            if (!sea || lx == 0) continue;
            int around = 0;
            for (int d = 0; d < 12; d++) if (wet(lx + (int) (Math.cos(d * 0.52) * 34), lz + (int) (Math.sin(d * 0.52) * 34))) around++;
            if (around > most) {
                most = around;
                bx = lx;
                bz = lz;
            }
        }
        return most > 4 && raise("faro", s.people(), district(bx, bz), bx, bz, 22, 12, true, 8 + n) != null;
    }

    // ---------- Manzanas ----------

    /** Una manzana grande, con sus callejas y sus casas. */
    final class Tile {
        final int x1, z1, x2, z2;
        private final int i, j;
        final byte[] mask;
        final List<Building> buildings = new ArrayList<>();
        final List<Pier> piers = new ArrayList<>();
        final District district;
        /** Casas apretadas, arrabal, campo o nada. */
        final int mode;

        Tile(int i, int j) {
            this.i = i;
            this.j = j;
            int[] cols = columns(j);
            x1 = x + cols[i];
            x2 = x + cols[i + 1] - 1;
            z1 = z + rows[j];
            z2 = z + rows[j + 1] - 1;
            mask = new byte[(x2 - x1 + 1) * (z2 - z1 + 1)];
            int mx = (x1 + x2) / 2, mz = (z1 + z2) / 2;
            district = district(mx, mz);
            double far = reach(mx, mz);
            int tilt = s.reach == 0 ? 80 : 56;
            boolean flat = Math.abs(level(x1, z1) - level(x2, z2)) < tilt && Math.abs(level(x1, z2) - level(x2, z1)) < tilt;
            double edge = dense + 26, spread = Dice.wave(seed + 4, mx, mz, 260);
            boolean inside = ring != null ? toWall(mx, mz) < 14 : far < edge;
            if (inside && flat) mode = 3;
            else if (!inside && far < dense + (radius - dense) * (0.28 + 0.3 * spread) && flat && s.extent >= 500) mode = 2;
            else if (Math.hypot(mx - x, mz - z) < radius) mode = 1;
            else mode = 0;
            reserve();
            if (mode >= 2) streets();
            else if (mode == 1) country();
            if (mode >= 2 && (district.kind == District.Kind.PORT || (s.coastal || s.riverside) && roll(i, j, 62) < 0.22)) harbour();
        }

        private byte get(int a, int b) { return a < x1 || b < z1 || a > x2 || b > z2 ? CORE : mask[(a - x1) * (z2 - z1 + 1) + b - z1]; }

        byte at(int a, int b) { return mask[(a - x1) * (z2 - z1 + 1) + b - z1]; }

        private void fill(int a1, int b1, int a2, int b2, byte what, boolean over) {
            boolean loose = hamlet && mode == 3 && (what == STREET || what == LANE);
            for (int a = Math.max(a1, x1); a <= Math.min(a2, x2); a++) {
                for (int b = Math.max(b1, z1); b <= Math.min(b2, z2); b++) {
                    if (loose && reach(a, b) > dense + 10) continue;
                    int k = (a - x1) * (z2 - z1 + 1) + b - z1;
                    if (over || mask[k] == NONE) mask[k] = what;
                }
            }
        }

        /** Lo que ya esta dado: ciudad vieja, muralla, grandes obras y plazas. */
        private void reserve() {
            if (core > 0) {
                fill(x - core, z - core, x + core, z + core, CORE, true);
                // Las esquinas que quedan fuera de sus murallas son prado
                for (int a = Math.max(x1, x - core); a <= Math.min(x2, x + core); a++) for (int b = Math.max(z1, z - core); b <= Math.min(z2, z + core); b++) {
                    if (shape.distance(a - x, b - z) > 7) mask[(a - x1) * (z2 - z1 + 1) + b - z1] = GREEN;
                }
            }
            for (Building o : works) {
                CityPlan.Lot l = o.lot;
                if (!o.touches(x1 - 5, z1 - 5, x2 + 5, z2 + 5)) continue;
                fill(l.x(), l.z(), l.x() + l.sizeX() - 1, l.z() + l.sizeZ() - 1, HOUSE, true);
                if (mode >= 2) fill(l.x() - 3, l.z() - 3, l.x() + l.sizeX() + 2, l.z() + l.sizeZ() + 2, STREET, false);
            }
            for (int[] p : plazas) fill(p[0] - p[2], p[1] - p[2], p[0] + p[2], p[1] + p[2], PLAZA, true);
            if (ring == null) return;
            for (int a = x1; a <= x2; a++) for (int b = z1; b <= z2; b++) {
                double w = toWall(a, b);
                if (w < -7.5 || w > 11) continue;
                int k = (a - x1) * (z2 - z1 + 1) + b - z1;
                mask[k] = Math.abs(w) <= 2.6 ? WALL : w < 0 ? LANE : GREEN;
            }
        }

        private void streets() {
            int gz1 = half(grade(j, rows.length / 2)), gz2 = half(grade(j + 1, rows.length / 2)), gx1 = half(grade(i, rows.length / 2)), gx2 = half(grade(i + 1, rows.length / 2));
            if (hamlet) {
                gz1 = Math.min(gz1, 3);
                gz2 = Math.min(gz2, 3);
                gx1 = Math.min(gx1, 3);
                gx2 = Math.min(gx2, 3);
            }
            band(x1, z1, x2, z1 + gz1 - 1, gz1);
            band(x1, z2 - gz2 + 2, x2, z2, gz2);
            band(x1, z1, x1 + gx1 - 1, z2, gx1);
            band(x2 - gx2 + 2, z1, x2, z2, gx2);
            split(x1 + gx1, z1 + gz1, x2 - gx2 + 1, z2 - gz2 + 1, 0, 1);
            boolean sown = roll(i, j, 76) < 0.6;
            for (int k = 0; k < mask.length; k++) {
                if (mask[k] != NONE) continue;
                // En una aldea, pasadas las ultimas casas hay sembrados o campo abierto
                if (!hamlet || reach(x1 + k / (z2 - z1 + 1), z1 + k % (z2 - z1 + 1)) < dense + 8) mask[k] = YARD;
                else if (sown) mask[k] = FIELD;
            }
        }

        private void band(int a1, int b1, int a2, int b2, int half) {
            byte what = half >= 5 ? AVENUE : half >= 3 ? STREET : STREET;
            for (int a = Math.max(a1, x1); a <= Math.min(a2, x2); a++) for (int b = Math.max(b1, z1); b <= Math.min(b2, z2); b++) {
                if (hamlet && reach(a, b) > dense + 10) continue;
                int k = (a - x1) * (z2 - z1 + 1) + b - z1;
                // La avenida cruza la muralla por una puerta
                if (mask[k] == NONE || mask[k] == LANE || mask[k] == GREEN || mask[k] == WALL && half >= 3) mask[k] = mask[k] == WALL ? (byte) -what : what;
            }
        }

        /** Parte la manzana con callejas hasta que solo caben casas a los lados. */
        private void split(int a1, int b1, int a2, int b2, int deep, int id) {
            int w = a2 - a1 + 1, d = b2 - b1 + 1, rank = district.rank();
            int most = mode == 2 ? 52 : rank == 0 ? 27 : rank == 1 ? 33 : 44;
            if (district.kind == District.Kind.NOBLE || hamlet) most = 52;
            if (Math.max(w, d) <= most || Math.max(w, d) < 30) {
                block(a1, b1, a2, b2, id);
                return;
            }
            boolean cutX = w >= d;
            int length = cutX ? w : d, lane = deep == 0 ? 4 : 3, at = (int) (length * (0.36 + 0.28 * roll(i * 64 + id, j, 50)));
            byte what = deep == 0 ? STREET : LANE;
            if (cutX) {
                fill(a1 + at, b1, a1 + at + lane - 1, b2, what, false);
                split(a1, b1, a1 + at - 1, b2, deep + 1, id * 2);
                split(a1 + at + lane, b1, a2, b2, deep + 1, id * 2 + 1);
            } else {
                fill(a1, b1 + at, a2, b1 + at + lane - 1, what, false);
                split(a1, b1, a2, b1 + at - 1, deep + 1, id * 2);
                split(a1, b1 + at + lane, a2, b2, deep + 1, id * 2 + 1);
            }
        }

        private void block(int a1, int b1, int a2, int b2, int id) {
            int w = a2 - a1 + 1, d = b2 - b1 + 1, rank = district.rank(), deep = depth(rank);
            if (w < 7 || d < 7) return;
            // Filas al norte y al sur, y columnas en lo que queda al este y al oeste
            boolean both = d >= deep * 2 + 1;
            row(a1, a2, b1, 0, deep, id, d);
            if (both) row(a1, a2, b2, 2, deep, id + 300, d);
            int from = b1 + deep + 1, to = both ? b2 - deep - 1 : b2;
            if (to - from >= 8 && w >= deep * 2 + 1) {
                row(from, to, a1, 3, deep, id + 600, w);
                row(from, to, a2, 1, deep, id + 900, w);
            }
            if (hamlet && roll(i * 64 + id, j, 77) < 0.55) fill(a1 + deep + 2, b1 + deep + 2, a2 - deep - 2, b2 - deep - 2, FIELD, false);
        }

        private int depth(int rank) {
            return switch (district.kind) {
                case NOBLE -> 19;
                case INDUSTRIAL, PORT, MILITARY -> 15;
                default -> rank == 0 ? 10 : rank == 1 ? 12 : 15;
            };
        }

        /** Casas a lo largo de una calle. "side" es hacia donde miran y "line" la fila de la fachada. */
        private void row(int from, int to, int line, int side, int deep, int id, int room) {
            int at = from;
            double empty = hamlet ? 0.36 : mode == 2 ? 0.42 : district.kind == District.Kind.NOBLE ? 0.1 : 0.03;
            for (int n = 0; at + 6 <= to && n < 60; n++) {
                int key = Dice.mix(seed, i * 977 + id * 31 + n, j);
                House.Spec spec = choose(key);
                // Donde no cabe lo que tocaba se hace una casa corriente
                if (!fits(spec, at, to, line, side, deep, room, key)) spec = new House.Spec("casa", Math.min(1, spec.rank()), spec.rank() == 0 ? 1 : 2, spec.people(), spec.style(), spec.worn());
                int w = width(spec, key), left = to - at + 1;
                if (left < w + 7) w = Math.min(left, w + 6);
                if (w < 7) break;
                int d = Math.min(room, Math.max(8, Math.min(deep, deep - (key >>> 9 & 1))));
                if (spec.rank() == 1 && spec.use().equals("casa")) d = Math.min(d, 12);
                if (spec.rank() == 0) d = Math.min(d, 9 + (key >>> 7 & 1));
                int a = side == 0 || side == 2 ? at : side == 3 ? line : line - d + 1, b = side == 0 ? line : side == 2 ? line - d + 1 : at;
                int sx = side % 2 == 0 ? w : d, sz = side % 2 == 0 ? d : w;
                if (!open(a, b, sx, sz)) {
                    // Algo ocupa parte del solar: se prueba un poco mas alla
                    at += 3;
                    continue;
                }
                at += w + (spec.rank() == 2 && district.kind == District.Kind.NOBLE ? 2 : 0);
                if (Dice.roll(seed, key, 1, 52) < empty || hamlet && reach(a + sx / 2, b + sz / 2) > dense + 4) continue;
                int y = seat(a, b, sx, sz, s.reach == 0 && !s.sky ? 15 : mode == 2 ? 8 : 12);
                if (y < -900) continue;
                // A la altura de la calle que pasa por la puerta
                int dx = a + (side == 1 ? sx : side == 3 ? -1 : sx / 2), dz = b + (side == 2 ? sz : side == 0 ? -1 : sz / 2);
                y = (int) Math.round(level(dx, dz));
                add(spec, a, b, side, w, d, y, key);
            }
        }

        private boolean fits(House.Spec spec, int at, int to, int line, int side, int deep, int room, int key) {
            int w = width(spec, key);
            if (w < 13) return true;
            int d = Math.min(room, deep);
            if (at + w - 1 > to) return false;
            int a = side == 0 || side == 2 ? at : side == 3 ? line : line - d + 1, b = side == 0 ? line : side == 2 ? line - d + 1 : at, sx = side % 2 == 0 ? w : d, sz = side % 2 == 0 ? d : w;
            return open(a, b, sx, sz) && seat(a, b, sx, sz, mode == 2 ? 8 : 11) > -900;
        }

        private boolean open(int a, int b, int w, int d) {
            for (int p = a; p < a + w; p++) for (int q = b; q < b + d; q++) if (get(p, q) != NONE) return false;
            return true;
        }

        private void add(House.Spec spec, int a, int b, int side, int w, int d, int y, long key) {
            CityPlan.Lot lot = new CityPlan.Lot("casa", a, b, side, key & 0xffffffffL, w, d);
            buildings.add(new Building(lot, y, spec, district, palettes[spec.people()], spec.people()));
            fill(a, b, a + lot.sizeX() - 1, b + lot.sizeZ() - 1, HOUSE, true);
        }

        private int width(House.Spec spec, int key) {
            int r = key >>> 4 & 3;
            return switch (spec.use()) {
                case "palacete" -> 21 + r;
                case "casa" -> spec.rank() == 0 ? 7 + (r & 1) : spec.rank() == 1 ? 9 + r % 3 : 13 + r;
                case "almacen", "banco", "ayuntamiento", "gremio", "termas", "hospital", "cuartel", "escuela", "posada", "aduana" -> 15 + r;
                case "taberna" -> 13 + r;
                default -> 10 + r % 3;
            };
        }

        /** Que hay en cada solar, segun el barrio y lo que da de comer a la ciudad. */
        private House.Spec choose(int key) {
            double d = Dice.roll(seed, key, 2, 53), e = Dice.roll(seed, key, 3, 54);
            // En las casas hay de todo: la riqueza del barrio es una media
            int rank = district.rank();
            if (e < 0.16 && rank > 0) rank--;
            else if (e > 0.9 && rank < 2) rank++;
            int people = Peoples.draw(district.percent, Dice.roll(seed, key, 4, 55));
            // Se construye al modo del lugar, salvo en los barrios de una comunidad o si llegaron con dinero
            int builder = district.community >= 0 && e < 0.8 ? district.community : Dice.roll(seed, key, 5, 56) < 0.84 ? s.people() : people;
            String use = switch (district.kind) {
                case NOBLE -> d < 0.5 ? "palacete" : d < 0.55 ? "banco" : d < 0.6 ? "libros" : d < 0.63 ? "termas" : "casa";
                case MARKET -> d < 0.72 ? trade(key) : d < 0.79 ? "posada" : d < 0.86 ? "taberna" : d < 0.9 ? "banco" : d < 0.95 ? "almacen" : "casa";
                case ADMIN -> d < 0.16 ? "ayuntamiento" : d < 0.25 ? "banco" : d < 0.33 ? "gremio" : d < 0.4 ? "libros" : d < 0.45 ? "mapas" : d < 0.5 ? "hospital" : "casa";
                case ARTISAN -> d < 0.5 ? new String[] {"herreria", "telas", "cueros", "herramientas", "arcos", "armaduras", "piedra"}[Math.floorMod(key >>> 11, 7)] : d < 0.57 ? "almacen" : d < 0.63 ? "taberna" : "casa";
                case INDUSTRIAL -> d < 0.3 ? "almacen" : d < 0.5 ? new String[] {"herreria", "herramientas", "piedra", "armaduras"}[key >>> 11 & 3] : d < 0.56 ? "taberna" : "casa";
                case PORT -> d < 0.28 ? "almacen" : d < 0.45 ? "pescaderia" : d < 0.57 ? "taberna" : d < 0.61 ? "aduana" : d < 0.66 ? "posada" : d < 0.7 ? "mapas" : "casa";
                case MILITARY -> d < 0.3 ? "cuartel" : d < 0.42 ? "armaduras" : d < 0.5 ? "herreria" : d < 0.56 ? "cuadra" : d < 0.62 ? "taberna" : "casa";
                case TEMPLE -> d < 0.1 ? "hospital" : d < 0.18 ? "libros" : d < 0.25 ? "posada" : d < 0.3 ? "botica" : "casa";
                case SCHOOL -> d < 0.14 ? "escuela" : d < 0.32 ? "libros" : d < 0.4 ? "mapas" : d < 0.5 ? "taberna" : d < 0.55 ? "botica" : "casa";
                case SLUM -> d < 0.07 ? "burdel" : d < 0.13 ? "almacen" : d < 0.17 ? "taberna" : "casa";
                case SUBURB -> d < 0.07 ? "taberna" : d < 0.13 ? "cuadra" : d < 0.2 ? trade(key) : "casa";
                default -> d < 0.14 ? trade(key) : d < 0.17 ? "taberna" : "casa";
            };
            if (use.equals("palacete")) rank = 3;
            else if (use.equals("casa")) {
                if (district.kind == District.Kind.NOBLE) rank = 2;
            } else rank = Math.max(district.kind == District.Kind.SLUM ? 0 : 1, Math.min(2, rank));
            int floors = rank == 0 ? 1 + (key >>> 13 & 1) : rank == 3 ? 3 : 2 + (mode == 3 && (key >>> 13 & 3) == 0 ? 1 : 0);
            if (mode == 2 && rank == 1 && floors > 1 && (key >>> 15 & 1) == 0) floors = 1;
            if (hamlet) floors = rank == 0 ? 1 : Math.min(2, 1 + (key >>> 13 & 1));
            if (use.equals("cuadra") || use.equals("termas")) floors = 1;
            boolean worn = district.wealth <= 3 || district.kind == District.Kind.SLUM || (key >>> 17 & 15) == 0;
            return new House.Spec(use, rank, floors, builder, s.style, worn);
        }

        private String trade(int key) {
            return new String[] {"panaderia", "carniceria", "viveres", "telas", "botica", "libros", s.coastal ? "pescaderia" : "cueros", "herramientas", "armaduras", "mapas", "arcos", "panaderia", "viveres"}[Math.floorMod(key >>> 11, 13)];
        }

        // ---------- Puerto ----------

        private void harbour() {
            int mx = (x1 + x2) / 2, mz = (z1 + z2) / 2;
            int[][] ways = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            int ships = 0;
            for (int[] d : ways) for (int off = -30; off <= 30; off += 30) {
                int px = mx + d[1] * off, pz = mz + d[0] * off;
                if (wet(px, pz) || piers.size() > (district.kind == District.Kind.PORT ? 3 : 0)) continue;
                for (int k = 2; k < 74; k += 2) {
                    int a = px + d[0] * k, b = pz + d[1] * k;
                    if (!wet(a, b)) continue;
                    int top = ground.water(a, b), length = 0;
                    if (ground.height(a - d[0] * 3, b - d[1] * 3) - top > 7) break;
                    while (length < 30 && ground.water(a + d[0] * length, b + d[1] * length) == top) length += 2;
                    if (length < 8 || ground.busy(a, b)) break;
                    length = Math.min(length - 1, 12 + pick(a, b, 60, 16));
                    boolean free = true;
                    for (Pier p : piers) if (Math.hypot(p.x - a, p.z - b) < 24) free = false;
                    if (!free) break;
                    piers.add(new Pier(a, b, d[0], d[1], length, top));
                    // Un barco atracado al costado, si hay calado
                    int side = pick(a, b, 61, 2) * 2 - 1, far = length / 2 + 4;
                    boolean big = ships < 2 && s.extent >= 500 && length > 16;
                    int w = big ? 13 : 5, l = big ? 37 : 11;
                    int cx = a + d[0] * far + d[1] * side * (w / 2 + 3), cz = b + d[1] * far + d[0] * side * (w / 2 + 3);
                    int sx = d[0] != 0 ? l : w, sz = d[0] != 0 ? w : l;
                    boolean deep = true;
                    for (int u = -sx / 2; u <= sx / 2 && deep; u += Math.max(1, sx / 4)) for (int v = -sz / 2; v <= sz / 2 && deep; v += Math.max(1, sz / 4)) {
                        deep = ground.water(cx + u, cz + v) == top && ground.height(cx + u, cz + v) <= top - (big ? 3 : 1);
                    }
                    if (deep) {
                        int face = d[0] > 0 ? 1 : d[0] < 0 ? 3 : d[1] > 0 ? 2 : 0;
                        CityPlan.Lot lot = new CityPlan.Lot(big ? "barco" : "barca", cx - sx / 2, cz - sz / 2, face, Dice.mix(seed, a, b) & 0xffffffffL, w, l);
                        buildings.add(new Building(lot, top, null, district, palettes[s.people()], s.people()));
                        if (big) ships++;
                    }
                    break;
                }
            }
        }

        // ---------- Campo ----------

        /** Un cortijo con sus sembrados, un prado o monte sin tocar. */
        private void country() {
            int mx = (x1 + x2) / 2, mz = (z1 + z2) / 2;
            double d = roll(i, j, 70), steep = Math.max(Math.abs(level(x1, z1) - level(x2, z2)), Math.abs(level(x1, z2) - level(x2, z1)));
            if (steep > 30 || wet(mx, mz) || d > (s.extent < 500 ? 0.86 : 0.62)) return;
            int people = Peoples.draw(district.percent, roll(i, j, 71)), rank = district.wealth > 4 ? 1 : 0;
            farm(mx - 20 + pick(i, j, 72, 24), mz - 20 + pick(i, j, 73, 24), people, rank);
            if (d < 0.5) fill(x1 + 4, z1 + 4, x2 - 4, z2 - 4, FIELD, false);
        }

        private void farm(int a, int b, int people, int rank) {
            long key = Dice.mix(seed, a, b);
            int side = pick(a, b, 74, 4);
            String[] what = {"casa", "granero", roll(a, b, 75) < 0.22 ? "molino" : roll(a, b, 75) < 0.6 ? "pajar" : "well"};
            int[][] at = {{0, 0}, {18, 2}, {2, 22}};
            for (int k = 0; k < 3; k++) {
                int w, d;
                if (k == 0) {
                    w = rank == 0 ? 9 : 13;
                    d = rank == 0 ? 10 : 14;
                } else {
                    int[] size = Works.size(what[k], key);
                    w = size[0];
                    d = size[1];
                }
                int sx = side % 2 == 0 ? w : d, sz = side % 2 == 0 ? d : w, px = a + at[k][0], pz = b + at[k][1];
                if (!open(px, pz, sx, sz)) continue;
                int y = seat(px, pz, sx, sz, 7);
                if (y < -900) continue;
                CityPlan.Lot lot = new CityPlan.Lot(what[k], px, pz, side, key + k & 0xffffffffL, w, d);
                House.Spec spec = k == 0 ? new House.Spec("casa", rank, rank + 1, people, s.style, rank == 0) : null;
                buildings.add(new Building(lot, y, spec, district, palettes[people], people));
                fill(px, pz, px + sx - 1, pz + sz - 1, HOUSE, true);
                fill(px - 2, pz - 2, px + sx + 1, pz + sz + 1, LANE, false);
            }
        }
    }
}
