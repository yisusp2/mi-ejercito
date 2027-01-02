package com.miejercito.mundo.atlas;

import com.miejercito.mundo.atlas.Region.Env;
import com.miejercito.mundo.atlas.Settlement.Kind;
import com.miejercito.mundo.terreno.Geography;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Un continente con todo lo que hay en el: reinos, dominios, regiones y asentamientos. Se levanta entero de una vez
 * a partir de la geografia, en sectores de 128 bloques, y ya no cambia. No depende de sus vecinos.
 */
public final class Continent {
    private static final int[] DX = {1, 0, -1, 0, 1, -1, -1, 1}, DZ = {0, 1, 0, -1, 1, 1, -1, -1};

    public final int ci, cj;
    /** Donde empieza su cuadricula, en sectores, y cuantos tiene por lado. */
    public final int x0, z0, w;
    public String name = "";
    /** Las islas, si es un continente del cielo. */
    public Heaven heaven;
    public final double cx, cz, radius;
    /** Sectores de tierra y medidas de la tierra principal, en bloques. */
    public int land, width, depth;
    final boolean[] own;
    final float[] coast, mountain;
    final byte[] kind;
    final boolean[] river, lake;
    final short[] realm, domain, region, water;
    public final List<Realm> realms = new ArrayList<>();
    public final List<Domain> domains = new ArrayList<>();
    public final List<House> houses = new ArrayList<>();
    public final List<Region> regions = new ArrayList<>();
    public final List<Settlement> settlements = new ArrayList<>();
    /** Nombres de rios y lagos, por el numero guardado en cada sector. */
    public final List<String> waters = new ArrayList<>();

    private final Atlas atlas;
    private final Land view;
    private final long seed;
    private final int tag;

    Continent(Atlas atlas, int ci, int cj) {
        this.atlas = atlas;
        this.ci = ci;
        this.cj = cj;
        view = atlas.land;
        seed = view.seed() * 31 + 17;
        tag = ci * 4099 + cj;
        double[] c = atlas.center(ci, cj);
        cx = c[0];
        cz = c[1];
        radius = c[2];
        int half = (int) Math.ceil(view.cell() * 1.05 / Atlas.SECTOR);
        x0 = (int) Math.floor(cx / Atlas.SECTOR) - half;
        z0 = (int) Math.floor(cz / Atlas.SECTOR) - half;
        w = half * 2 + 1;
        int n = w * w;
        own = new boolean[n];
        coast = new float[n];
        mountain = new float[n];
        kind = new byte[n];
        river = new boolean[n];
        lake = new boolean[n];
        realm = new short[n];
        domain = new short[n];
        region = new short[n];
        water = new short[n];
        for (short[] a : new short[][] {realm, domain, region, water}) Arrays.fill(a, (short) -1);
        name = radius == 0 ? Lexicon.named(Dice.roll(seed, ci, cj, 60) < 0.5 ? "Archipiélago" : "Islas", Peoples.HUMAN, seed, ci, cj, 61) : Lexicon.continent(seed, ci, cj, false);
        look();
        sites();
        found();
        name();
        divide();
        empires();
        // Una aldea son unas casas sueltas en torno al pozo, sin recinto viejo, salvo que alli mande alguien o haya guarnicion
        for (Settlement s : settlements) {
            boolean seat = s.kind == Kind.ROYAL || s.kind == Kind.IMPERIAL || s.kind == Kind.DUCAL || s.kind == Kind.MILITARY || s.kind == Kind.BORDER;
            if (s.parent < 0 && s.extent < (seat ? 250 : 500)) s.reach = 0;
        }
        regions();
        finish();
    }

    /** Un continente del cielo: las mismas reglas, pero la tierra son las islas. */
    Continent(Atlas atlas, Heaven heaven) {
        this.atlas = atlas;
        this.heaven = heaven;
        ci = heaven.ci;
        cj = heaven.cj;
        view = atlas.land;
        seed = view.seed() * 31 + 7177;
        tag = ci * 4099 + cj;
        cx = heaven.x;
        cz = heaven.z;
        radius = 1200;
        int half = 13;
        x0 = (int) Math.floor(cx / Atlas.SECTOR) - half;
        z0 = (int) Math.floor(cz / Atlas.SECTOR) - half;
        w = half * 2 + 1;
        int n = w * w;
        own = new boolean[n];
        coast = new float[n];
        mountain = new float[n];
        kind = new byte[n];
        river = new boolean[n];
        lake = new boolean[n];
        realm = new short[n];
        domain = new short[n];
        region = new short[n];
        water = new short[n];
        for (short[] a : new short[][] {realm, domain, region, water}) Arrays.fill(a, (short) -1);
        name = Lexicon.continent(seed, ci, cj, true);
        for (int g = 0; g < heaven.groups; g++) realms.add(new Realm(ci, cj, g, true));
        for (int k = 0; k < n; k++) {
            double near = 230;
            for (Heaven.Isle i : heaven.isles) {
                double d = Math.hypot(i.x() - blockX(k), i.z() - blockZ(k)) - i.r();
                if (d >= near) continue;
                near = d;
                own[k] = true;
                kind[k] = (byte) Land.Kind.MEADOW.ordinal();
                realm[k] = (short) i.group();
            }
            if (!own[k]) continue;
            land++;
            realms.get(realm[k]).sectors++;
        }
        width = depth = (int) (w * 0.7) * Atlas.SECTOR;
        for (Heaven.Isle i : heaven.isles) {
            if (i.town() < 0) continue;
            Settlement s = new Settlement(settlements.size(), ci * 1000 + i.town(), cj, i.x(), i.y(), i.z(), 0);
            s.sky = true;
            s.realm = i.group();
            s.extent = (int) (i.r() * 2);
            s.style = Dice.pick(seed, tag, i.group(), 5, 1 << 20);
            s.kind = Kind.CELESTIAL;
            Realm r = realms.get(i.group());
            if (r.capital < 0) r.capital = s.index;
            settlements.add(s);
        }
        for (Realm r : realms) for (Realm o : realms) if (o != r) r.neighbours.put(o.index, 3);
        name();
        for (Realm r : realms) {
            List<Settlement> seats = new ArrayList<>(), open = new ArrayList<>();
            for (Settlement s : settlements) if (s.realm == r.index) open.add(s);
            settlements.get(r.capital).kind = Kind.ROYAL;
            take(r, settlements.get(r.capital), House.Title.KING, seats, open);
            for (int k = 0; !open.isEmpty(); k++) take(r, open.get(0), k == 0 ? House.Title.DUKE : k < 3 ? House.Title.COUNT : House.Title.BARON, seats, open);
            grow(r);
            vassals(r);
            houses(r);
        }
        for (Realm r : realms) for (Settlement s : settlements) if (s.realm == r.index) {
            int size = s.extent;
            Kind was = s.kind;
            trade(r, s);
            s.extent = size;
            s.walled = s.coastal = false;
            s.kind = was == Kind.ROYAL ? was : new Kind[] {Kind.CELESTIAL, Kind.RELIGIOUS, Kind.UNIVERSITY, Kind.MILITARY, Kind.TRADE}[Dice.pick(seed, tag, s.index, 56, 5)];
            s.population = (int) (s.extent * s.extent * (0.007 + 0.004 * dice(s.index, 57)));
            s.wealth = Math.min(10, s.wealth + 2);
        }
        if (realms.size() > 1 && dice(0, 70) < 0.6) {
            Realm first = realms.get(0);
            first.empire = true;
            Settlement s = settlements.get(first.capital);
            s.kind = Kind.IMPERIAL;
            domains.get(s.domain).title = houses.get(first.house).title = House.Title.EMPEROR;
            for (Realm r : realms) if (r != first && dice(r.index, 71) < 0.7) r.suzerain = first.key();
        }
        for (Realm r : realms) r.name = (r.empire ? "Imperio Celeste de " : "Reino Celeste de ") + r.name;
        for (Realm r : realms) {
            Region g = new Region(regions.size(), Env.SKY);
            g.name = Lexicon.named(new String[] {"Islas", "Jardines Colgantes", "Archipiélago", "Altos Cielos"}[Dice.pick(seed, tag, r.index, 74, 4)], Peoples.ANGEL, seed, tag, r.index, 75);
            g.realm = r.index;
            g.sectors = r.sectors;
            g.danger = 1 + Dice.pick(seed, tag, r.index, 76, 4);
            g.x = settlements.get(r.capital).x;
            g.z = settlements.get(r.capital).z;
            regions.add(g);
            r.regions.add(g.index);
            r.danger = g.danger;
            for (int k = 0; k < n; k++) if (realm[k] == r.index) region[k] = (short) g.index;
        }
    }

    public int at(int sx, int sz) { return sx < x0 || sz < z0 || sx >= x0 + w || sz >= z0 + w ? -1 : (sx - x0) * w + sz - z0; }

    private int step(int at, int d) {
        int i = at / w + DX[d], j = at % w + DZ[d];
        return i < 0 || j < 0 || i >= w || j >= w || !own[i * w + j] ? -1 : i * w + j;
    }

    private int blockX(int at) { return (x0 + at / w) * Atlas.SECTOR + Atlas.SECTOR / 2; }

    private int blockZ(int at) { return (z0 + at % w) * Atlas.SECTOR + Atlas.SECTOR / 2; }

    private final java.util.Set<String> taken = new java.util.HashSet<>();

    /** El primer nombre que no se haya usado ya en este continente. */
    private String unique(java.util.function.IntFunction<String> names) {
        String name = "";
        for (int k = 0; k < 30; k++) if (taken.add(name = names.apply(k))) return name;
        return name;
    }

    private double dice(int id, int n) { return Dice.roll(seed, tag, id, n); }

    // ---------- Reconocer el terreno ----------

    private void look() {
        int lowX = Integer.MAX_VALUE, highX = Integer.MIN_VALUE, lowZ = lowX, highZ = highX;
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < w; j++) {
                int k = i * w + j;
                if (atlas.owner(x0 + i, z0 + j) != Atlas.cell(ci, cj)) continue;
                own[k] = true;
                int x = blockX(k), z = blockZ(k);
                Land.Spot s = view.spot(x, z);
                coast[k] = (float) s.coast();
                mountain[k] = (float) s.mountain();
                if (s.abyss() > 0.25) {
                    kind[k] = -2;
                    continue;
                }
                if (!s.dry()) {
                    kind[k] = -1;
                    continue;
                }
                river[k] = s.river();
                lake[k] = s.lake();
                kind[k] = (byte) view.kind(x, z).ordinal();
                land++;
                lowX = Math.min(lowX, x);
                highX = Math.max(highX, x);
                lowZ = Math.min(lowZ, z);
                highZ = Math.max(highZ, z);
            }
        }
        width = land == 0 ? 0 : highX - lowX + Atlas.SECTOR;
        depth = land == 0 ? 0 : highZ - lowZ + Atlas.SECTOR;
        // Un sector suelto de otro paisaje no hace comarca
        for (int pass = 0; pass < 2; pass++) {
            byte[] old = kind.clone();
            for (int k = 0; k < old.length; k++) {
                if (!own[k] || old[k] < 0) continue;
                int[] count = new int[Land.Kind.values().length];
                count[old[k]] = 2;
                for (int d = 0; d < 8; d++) {
                    int o = step(k, d);
                    if (o >= 0 && old[o] >= 0) count[old[o]]++;
                }
                for (int b = 0; b < count.length; b++) if (count[b] > count[kind[k]]) kind[k] = (byte) b;
            }
        }
    }

    private boolean dry(int k) { return own[k] && kind[k] >= 0; }

    private void sites() {
        int cell = Geography.CITY_SPACING * 16;
        for (int i = Math.floorDiv(x0 * Atlas.SECTOR, cell); i <= Math.floorDiv((x0 + w) * Atlas.SECTOR, cell); i++) {
            for (int j = Math.floorDiv(z0 * Atlas.SECTOR, cell); j <= Math.floorDiv((z0 + w) * Atlas.SECTOR, cell); j++) {
                Geography.Site s = view.site(i, j);
                // Donde el terreno no da para un llano tambien vive gente: en laderas, canones y valles altos
                if (s == null) s = rough(i, j, cell);
                if (s == null) continue;
                int k = at(Math.floorDiv(s.x(), Atlas.SECTOR), Math.floorDiv(s.z(), Atlas.SECTOR));
                if (k < 0 || !own[k]) continue;
                // La orilla engania: el sector puede ser casi todo mar
                if (kind[k] < 0) {
                    if (kind[k] == -2) continue;
                    kind[k] = (byte) view.kind(s.x(), s.z()).ordinal();
                    coast[k] = Math.max(coast[k], 20);
                    land++;
                }
                Settlement t = new Settlement(settlements.size(), i, j, s.x(), s.y(), s.z(), s.reach());
                t.setting = view.setting(s.x(), s.z());
                t.coastal = coast[k] < 420;
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                    int o = at(x0 + k / w + a, z0 + k % w + b);
                    if (o >= 0 && own[o] && river[o]) t.riverside = true;
                }
                t.style = Dice.pick(seed, i, j, 5, 1 << 20);
                settlements.add(t);
            }
        }
    }

    /** Un sitio sin allanar: el mejor de unos cuantos puntos de la casilla. El "reach" cero dice que ahi no hay ciudad vieja. */
    private Geography.Site rough(int i, int j, int cell) {
        if (Dice.roll(seed, i, j, 6) > 0.62) return null;
        // Primero se descarta de lejos, y los dos mejores se miran de cerca
        List<double[]> found = new ArrayList<>();
        for (int n = 0; n < 7; n++) {
            int x = (int) ((i + 0.22 + 0.56 * Dice.roll(seed, i, j, 7 + n * 2)) * cell), z = (int) ((j + 0.22 + 0.56 * Dice.roll(seed, i, j, 8 + n * 2)) * cell);
            int k = at(Math.floorDiv(x, Atlas.SECTOR), Math.floorDiv(z, Atlas.SECTOR));
            if (k < 0 || !own[k] || kind[k] < 0 || kind[k] == Land.Kind.TITANS.ordinal() || kind[k] == Land.Kind.VOLCANO.ordinal()) continue;
            Land.Spot c = view.spot(x, z);
            if (c.coast() < 45 || c.river() || c.abyss() > 0 || c.height() > 300) continue;
            double low = c.height(), high = low;
            for (int d = 0; d < 4; d++) {
                Land.Spot o = view.spot(x + DX[d] * 40, z + DZ[d] * 40);
                low = Math.min(low, o.height());
                high = Math.max(high, o.height());
            }
            if (high - low < 46) found.add(new double[] {high - low, x, z});
        }
        found.sort(Comparator.comparingDouble((double[] f) -> f[0]).thenComparingDouble(f -> f[1]));
        Geography.Site best = null;
        double least = 30;
        for (double[] f : found.subList(0, Math.min(2, found.size()))) {
            int x = (int) f[1], z = (int) f[2], low = 9999, high = -9999;
            for (int d = 0; d < 8; d++) {
                int g = view.ground(x + DX[d] * 36, z + DZ[d] * 36);
                low = Math.min(low, g);
                high = Math.max(high, g);
            }
            if (high - low < least) {
                least = high - low;
                best = new Geography.Site(x, z, view.ground(x, z), 0);
            }
        }
        return best;
    }

    private int sector(Settlement s) { return at(Math.floorDiv(s.x, Atlas.SECTOR), Math.floorDiv(s.z, Atlas.SECTOR)); }

    // ---------- Reinos ----------

    private record Open(int at, int owner, double cost) {}

    /** Lo que cuesta extenderse de un sector a otro: las montanas y los rios son fronteras naturales. */
    private double toll(int from, int to, int d) {
        double c = d < 4 ? 1 : 1.42;
        double climb = Math.max(mountain[from], mountain[to]);
        c *= 1 + Math.min(4.5, Math.max(0, climb - 40) / 32);
        if (river[to] && !river[from]) c += 2.2;
        if (kind[from] != kind[to]) c += 0.5;
        return c * (0.8 + 0.5 * Dice.roll(seed, to, 3, 2));
    }

    private void found() {
        if (land == 0 || settlements.isEmpty()) return;
        // Cuantos caben: los grandes solo donde hay sitio de verdad, y nunca apretados
        List<Double> targets = new ArrayList<>();
        double left = land * 0.94, unit = Atlas.SECTOR * Atlas.SECTOR;
        double[] weight = {16, 38, 34, 7, 2};
        for (int n = 0; left > 45 && targets.size() < 16; n++) {
            double total = 0;
            double[] w = new double[5];
            for (int s = 0; s < 5; s++) {
                double side = Realm.Size.values()[s].side;
                w[s] = side * side * 0.7 / unit > left ? 0 : weight[s];
                total += w[s];
            }
            if (total == 0) {
                targets.add(left);
                break;
            }
            double roll = dice(n, 10) * total;
            int s = 0;
            while (roll >= w[s]) roll -= w[s++];
            double side = Realm.Size.values()[s].side * (0.8 + 0.5 * dice(n, 11));
            double area = Math.min(left, side * side / unit);
            // Un resto pequenio se suma al ultimo en vez de hacer un reino de relleno
            if (left - area < 45) area = left;
            targets.add(area);
            left -= area;
        }
        targets.sort(Comparator.reverseOrder());

        int[] owner = new int[own.length];
        Arrays.fill(owner, -1);
        List<Integer> capitals = new ArrayList<>();
        for (double target : targets) {
            Settlement best = null;
            double most = -1e9;
            for (Settlement s : settlements) {
                if (capitals.contains(s.index)) continue;
                double near = 1e9;
                for (int i = 0; i < capitals.size(); i++) {
                    Settlement o = settlements.get(capitals.get(i));
                    near = Math.min(near, Math.hypot(o.x - s.x, o.z - s.z) / (Math.sqrt(targets.get(i) * unit) + Math.sqrt(target * unit)));
                }
                if (near < 0.3) continue;
                // Las capitales buscan llano, agua y el centro de su tierra
                int k = sector(s), around = 0, span = (int) Math.max(3, Math.sqrt(target) * 0.35);
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                    int o = at(x0 + k / w + a * span / 2, z0 + k % w + b * span / 2);
                    if (o >= 0 && dry(o)) around++;
                }
                double score = Math.min(near, 0.62) * 9 + around * 0.13 + (s.reach >= 134 ? 2.2 : s.reach == 0 ? -4.5 : s.reach < 108 ? -3 : 0) + (s.coastal ? 0.9 : 0) + (s.riverside ? 0.6 : 0)
                        - mountain[k] / 60.0 + dice(s.index, 12 + capitals.size());
                if (score > most) {
                    most = score;
                    best = s;
                }
            }
            if (best == null) break;
            capitals.add(best.index);
        }
        targets = new ArrayList<>(targets.subList(0, capitals.size()));
        int[] count = new int[capitals.size()];
        PriorityQueue<Open> open = new PriorityQueue<>(Comparator.comparingDouble(Open::cost).thenComparingInt(Open::at));
        for (int i = 0; i < capitals.size(); i++) open.add(new Open(sector(settlements.get(capitals.get(i))), i, 0));
        List<Open> waiting = new ArrayList<>();
        while (!open.isEmpty()) {
            Open o = open.poll();
            if (owner[o.at] >= 0) continue;
            if (count[o.owner] >= targets.get(o.owner) * 1.05) {
                waiting.add(o);
                continue;
            }
            owner[o.at] = o.owner;
            count[o.owner]++;
            spread(open, owner, o, Math.sqrt(targets.get(o.owner)));
        }
        // Lo que queda entre medias: los huecos pequenios se reparten; los grandes son tierra de nadie
        int[] gap = components(k -> dry(k) && owner[k] < 0);
        int[] size = new int[own.length + 1];
        for (int g : gap) if (g >= 0) size[g]++;
        for (Open o : waiting) if (owner[o.at] < 0 && size[gap[o.at]] < 70) open.add(o);
        while (!open.isEmpty()) {
            Open o = open.poll();
            if (owner[o.at] >= 0) continue;
            owner[o.at] = o.owner;
            spread(open, owner, o, Math.sqrt(targets.get(o.owner)));
        }
        islands(owner, capitals);
        for (int pass = 0; pass < 2; pass++) soften(owner, capitals);

        for (int i = 0; i < capitals.size(); i++) {
            Realm r = new Realm(ci, cj, i, false);
            r.capital = capitals.get(i);
            realms.add(r);
        }
        for (int k = 0; k < owner.length; k++) {
            realm[k] = (short) owner[k];
            if (owner[k] >= 0) realms.get(owner[k]).sectors++;
        }
        for (Settlement s : settlements) s.realm = realm[sector(s)];
        for (int k = 0; k < owner.length; k++) {
            if (owner[k] < 0) continue;
            for (int d = 0; d < 4; d++) {
                int o = step(k, d);
                if (o >= 0 && owner[o] >= 0 && owner[o] != owner[k]) realms.get(owner[k]).neighbours.merge(owner[o], 1, Integer::sum);
            }
        }
        coasts(realm);
    }

    private void spread(PriorityQueue<Open> open, int[] owner, Open o, double speed) {
        for (int d = 0; d < 8; d++) {
            int n = step(o.at, d);
            if (n >= 0 && dry(n) && owner[n] < 0) open.add(new Open(n, o.owner, o.cost + toll(o.at, n, d) / speed));
        }
    }

    /** Las islas sin corona son del reino de la costa mas cercana, o de nadie si quedan lejos; alguna se gobierna sola. */
    private void islands(int[] owner, List<Integer> capitals) {
        int[] isle = components(k -> dry(k) && owner[k] < 0);
        java.util.Map<Integer, List<Integer>> all = new java.util.TreeMap<>();
        for (int k = 0; k < isle.length; k++) if (isle[k] >= 0) all.computeIfAbsent(isle[k], i -> new ArrayList<>()).add(k);
        for (List<Integer> cells : all.values()) {
            List<Settlement> towns = settlements.stream().filter(s -> cells.contains(sector(s))).toList();
            boolean free = !towns.isEmpty() && cells.size() > 36 && capitals.size() < 24 && dice(cells.get(0), 20) < 0.6;
            int to = -1;
            if (free) {
                to = capitals.size();
                capitals.add(towns.stream().max(Comparator.comparingInt((Settlement s) -> s.reach).thenComparingInt(s -> s.index)).get().index);
            } else {
                double near = 20;
                for (int k : cells) {
                    for (int a = -18; a <= 18; a++) for (int b = -18; b <= 18; b++) {
                        int o = at(x0 + k / w + a, z0 + k % w + b);
                        if (o < 0 || !own[o] || owner[o] < 0) continue;
                        double d = Math.hypot(a, b);
                        if (d < near) {
                            near = d;
                            to = owner[o];
                        }
                    }
                    if (cells.size() > 60 && k % 4 != 0) continue;
                    if (near < 3) break;
                }
            }
            if (to >= 0) for (int k : cells) owner[k] = to;
        }
    }

    private void soften(int[] owner, List<Integer> capitals) {
        int[] old = owner.clone();
        java.util.Set<Integer> seats = new java.util.HashSet<>();
        for (int c : capitals) seats.add(sector(settlements.get(c)));
        for (int k = 0; k < old.length; k++) {
            if (!dry(k)) continue;
            int same = 0, other = -1, best = 0;
            for (int d = 0; d < 8; d++) {
                int n = step(k, d);
                if (n < 0 || !dry(n)) {
                    same++;
                    continue;
                }
                if (old[n] == old[k]) {
                    same++;
                    continue;
                }
                int c = 0;
                for (int e = 0; e < 8; e++) {
                    int m = step(k, e);
                    if (m >= 0 && dry(m) && old[m] == old[n]) c++;
                }
                if (c > best) {
                    best = c;
                    other = old[n];
                }
            }
            if (same < 3 && best >= 4 && other >= 0 && !seats.contains(k)) owner[k] = other;
        }
    }

    /** Las aguas de la orilla son de quien tiene la tierra. */
    private void coasts(short[] owner) {
        for (int pass = 0; pass < 2; pass++) {
            short[] old = owner.clone();
            for (int k = 0; k < old.length; k++) {
                if (!own[k] || old[k] >= 0 || kind[k] >= 0) continue;
                for (int d = 0; d < 8 && owner[k] < 0; d++) {
                    int n = step(k, d);
                    if (n >= 0) owner[k] = old[n];
                }
            }
        }
    }

    private interface Test { boolean ok(int k); }

    private int[] components(Test test) {
        int[] mark = new int[own.length];
        Arrays.fill(mark, -1);
        int id = 0;
        for (int k = 0; k < mark.length; k++) {
            if (!own[k] || mark[k] >= 0 || !test.ok(k)) continue;
            ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(k));
            mark[k] = id;
            while (!queue.isEmpty()) {
                int a = queue.poll();
                for (int d = 0; d < 8; d++) {
                    int n = step(a, d);
                    if (n < 0 || mark[n] >= 0 || !test.ok(n)) continue;
                    mark[n] = id;
                    queue.add(n);
                }
            }
            id++;
        }
        return mark;
    }

    private void name() {
        for (Realm r : realms) {
            int[] kinds = new int[Land.Kind.values().length];
            for (int k = 0; k < own.length; k++) if (realm[k] == r.index && kind[k] >= 0) kinds[kind[k]]++;
            r.size = Realm.Size.of(r.side());
            r.percent = Peoples.of(seed, tag, r.index, kinds, heaven != null);
            // Casi siempre reina alguien del pueblo mas numeroso, pero no por ley
            r.rulerRace = dice(r.index, 30) < 0.78 ? r.people() : Peoples.draw(r.percent, dice(r.index, 31));
            r.government = Peoples.government(seed, tag, r.index, r.people());
            r.customs = Peoples.customs(seed, tag, r.index, r.percent);
            r.wealth = 2 + (int) (6 * dice(r.index, 32));
            r.style = Dice.pick(seed, tag, r.index, 33, 1 << 20);
            r.name = unique(k -> Lexicon.word(r.people(), seed, tag, r.index, 34 + k * 1000));
            r.color = tint(r.index);
        }
    }

    /** Colores bien separados entre vecinos: se reparten por la rueda con el angulo de oro. */
    private int tint(int index) {
        double h = (dice(0, 35) + index * 0.61803) % 1;
        return java.awt.Color.HSBtoRGB((float) h, 0.62F + 0.2F * (index % 2), 0.92F - 0.12F * (index % 3)) & 0xffffff;
    }

    // ---------- Dominios y nobleza ----------

    private void divide() {
        for (Realm r : realms) {
            List<Settlement> open = new ArrayList<>();
            for (Settlement s : settlements) if (s.realm == r.index) open.add(s);
            Settlement capital = settlements.get(r.capital);
            double side = r.side();
            capital.extent = (int) Math.max(420, Math.min(6900, side * (0.36 + 0.14 * dice(r.index, 40))));
            capital.kind = Kind.ROYAL;
            List<Settlement> seats = new ArrayList<>();
            take(r, capital, House.Title.KING, seats, open);
            int dukes = (int) Math.round(r.sectors / 430.0), counts = (int) Math.round(r.sectors / 130.0);
            for (int n = 0; !open.isEmpty(); n++) {
                // Siempre el que quede mas lejos de los ya nombrados: los grandes senores se reparten el mapa
                Settlement best = null;
                double most = -1e18;
                for (Settlement s : open) {
                    double near = 1e9;
                    for (Settlement o : seats) near = Math.min(near, Math.hypot(o.x - s.x, o.z - s.z) - o.radius());
                    near *= (s.reach >= 134 ? 1.25 : s.reach < 108 ? 0.6 : 1) * (0.85 + 0.3 * dice(s.index, 41));
                    if (near > most) {
                        most = near;
                        best = s;
                    }
                }
                boolean border = nearBorder(best, 9);
                House.Title t = n < dukes ? border ? House.Title.MARQUIS : House.Title.DUKE : n < dukes + counts ? House.Title.COUNT
                        : new House.Title[] {House.Title.VISCOUNT, House.Title.BARON, House.Title.BARON, House.Title.LORD, House.Title.LORD}[Dice.pick(seed, tag, best.index, 42, 5)];
                double roll = dice(best.index, 43);
                int size = switch (t) {
                    case DUKE -> (int) Math.min(2400, Math.max(600, capital.extent * (0.3 + 0.25 * roll)));
                    case MARQUIS -> (int) Math.min(1800, Math.max(500, capital.extent * (0.25 + 0.2 * roll)));
                    case COUNT -> (int) Math.min(1300, 420 + 520 * roll);
                    case VISCOUNT -> (int) (300 + 420 * roll * roll);
                    case BARON -> (int) (180 + 380 * roll * roll);
                    default -> (int) (120 + 190 * roll * roll);
                };
                // De vez en cuando crece un gran mercado donde menos se espera
                if (t.ordinal() >= House.Title.COUNT.ordinal() && dice(best.index, 44) < 0.07) size = (int) Math.min(capital.extent * 0.6, 900 + 900 * roll);
                // Las demas ciudades que ya estan limitan lo que puede crecer
                for (Settlement o : seats) size = (int) Math.min(size, 2 * Math.max(70, (Math.hypot(o.x - best.x, o.z - best.z) - o.radius()) * 0.92));
                best.extent = Math.max(140, size);
                take(r, best, t, seats, open);
            }
            grow(r);
            vassals(r);
            houses(r);
        }
        for (Realm r : realms) for (Settlement s : settlements) if (s.realm == r.index && s.parent < 0) trade(r, s);
    }

    private void take(Realm r, Settlement s, House.Title title, List<Settlement> seats, List<Settlement> open) {
        open.remove(s);
        seats.add(s);
        Domain d = new Domain(domains.size(), r.index, s.index, title);
        d.border = nearBorder(s, 6);
        s.domain = d.index;
        domains.add(d);
        r.domains.add(d.index);
        open.removeIf(o -> {
            if (Math.hypot(o.x - s.x, o.z - s.z) > s.radius() * 0.8 + 60) return false;
            o.parent = s.index;
            o.domain = d.index;
            return true;
        });
    }

    private boolean nearBorder(Settlement s, int reach) {
        int k = sector(s);
        for (int a = -reach; a <= reach; a++) for (int b = -reach; b <= reach; b++) {
            int o = at(x0 + k / w + a, z0 + k % w + b);
            if (o >= 0 && own[o] && realm[o] >= 0 && realm[o] != s.realm && kind[o] >= 0) return true;
        }
        return false;
    }

    private void grow(Realm r) {
        PriorityQueue<Open> open = new PriorityQueue<>(Comparator.comparingDouble(Open::cost).thenComparingInt(Open::at));
        int[] owner = new int[own.length];
        Arrays.fill(owner, -1);
        for (int id : r.domains) {
            Domain d = domains.get(id);
            open.add(new Open(sector(settlements.get(d.settlement)), id, 0));
        }
        while (!open.isEmpty()) {
            Open o = open.poll();
            if (owner[o.at] >= 0) continue;
            owner[o.at] = o.owner;
            House.Title t = domains.get(o.owner).title;
            double speed = t.ordinal() <= 1 ? 1.5 : t.ordinal() <= 3 ? 1.35 : t == House.Title.COUNT ? 1.15 : t == House.Title.LORD ? 0.8 : 1;
            for (int d = 0; d < 8; d++) {
                int n = step(o.at, d);
                if (n >= 0 && realm[n] == r.index && owner[n] < 0) open.add(new Open(n, o.owner, o.cost + (kind[n] < 0 ? 3 : toll(o.at, n, d)) / speed));
            }
        }
        for (int k = 0; k < owner.length; k++) {
            if (realm[k] != r.index) continue;
            if (owner[k] < 0) {
                // Una isla suelta: la del dominio mas cercano
                double near = 1e18;
                for (int id : r.domains) {
                    Settlement s = settlements.get(domains.get(id).settlement);
                    double d = Math.hypot(s.x - blockX(k), s.z - blockZ(k));
                    if (d < near) {
                        near = d;
                        owner[k] = id;
                    }
                }
            }
            domain[k] = (short) owner[k];
            if (kind[k] >= 0) domains.get(owner[k]).sectors++;
        }
    }

    /** Cada uno rinde cuentas al superior mas cercano: al ser siempre de mayor rango, no puede haber circulos. */
    private void vassals(Realm r) {
        for (int id : r.domains) {
            Domain d = domains.get(id);
            if (d.title.ordinal() <= House.Title.MARQUIS.ordinal()) continue;
            Settlement s = settlements.get(d.settlement);
            double near = 1e18;
            for (int other : r.domains) {
                Domain o = domains.get(other);
                boolean above = d.title == House.Title.COUNT ? o.title.ordinal() <= 3 : o.title.ordinal() <= 4;
                if (!above || other == id) continue;
                Settlement p = settlements.get(o.settlement);
                double dist = Math.hypot(p.x - s.x, p.z - s.z) * (o.title.ordinal() <= 1 ? 1.1 : 1);
                if (dist < near) {
                    near = dist;
                    d.liege = o.title.ordinal() <= 1 ? -1 : other;
                }
            }
        }
    }

    private House raise(Realm r, int race) {
        House h = new House(houses.size(), r.index, race, seed, tag, 1, false);
        houses.add(h);
        r.houses.add(h.index);
        return h;
    }

    private void houses(Realm r) {
        House royal = raise(r, r.rulerRace);
        royal.title = House.Title.KING;
        r.house = royal.index;
        for (int id : r.domains) {
            Domain d = domains.get(id);
            double roll = dice(id, 50);
            if (d.title == House.Title.KING) {
                d.house = royal.index;
                royal.seat = id;
                continue;
            }
            boolean minor = d.title.ordinal() >= House.Title.COUNT.ordinal();
            if (minor && roll < 0.14) {
                // Tierra de la corona, con un corregidor
                d.title = House.Title.CROWN;
                d.house = royal.index;
                continue;
            }
            House h = null;
            if (minor && roll < 0.34 && r.houses.size() > 2) {
                h = houses.get(r.houses.get(1 + Dice.pick(seed, tag, id, 51, r.houses.size() - 1)));
                if (h.title.ordinal() >= d.title.ordinal()) h = null;
            }
            if (h == null) {
                h = raise(r, dice(id, 52) < 0.6 ? r.people() : Peoples.draw(r.percent, dice(id, 53)));
                h.title = d.title;
                h.seat = id;
            }
            d.house = h.index;
        }
        // Un senor de tierra de la corona no puede tener vasallos propios: los hereda su superior
        for (int id : r.domains) {
            Domain d = domains.get(id);
            while (d.liege >= 0 && domains.get(d.liege).title == House.Title.CROWN) d.liege = domains.get(d.liege).liege;
        }
    }

    /** A que se dedica cada sitio, segun lo que da su tierra, y como le va. */
    private void trade(Realm r, Settlement s) {
        Domain d = domains.get(s.domain);
        int k = sector(s), wood = 0, field = 0, rock = 0, sea = 0, grass = 0, red = 0;
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
            int o = at(x0 + k / w + a, z0 + k % w + b);
            if (o < 0 || !own[o]) continue;
            if (kind[o] < 0) {
                sea++;
                continue;
            }
            switch (Land.Kind.values()[kind[o]]) {
                case FOREST, DENSE, JUNGLE, TAIGA, CHERRY -> wood++;
                case PLAINS, SWAMP -> field++;
                case MEADOW, SAVANNA, TUNDRA -> grass++;
                case MOUNTAINS, TITANS, VOLCANO -> rock++;
                default -> red++;
            }
        }
        double roll = dice(s.index, 55);
        boolean big = s.extent >= 900;
        if (d.title == House.Title.KING) s.kind = Kind.ROYAL;
        else if (d.title == House.Title.DUKE) s.kind = Kind.DUCAL;
        else if (d.title == House.Title.MARQUIS) s.kind = roll < 0.65 ? Kind.MILITARY : Kind.BORDER;
        else if (big) s.kind = s.coastal ? Kind.PORT : rock > 14 ? Kind.INDUSTRIAL : s.riverside && roll < 0.5 ? Kind.RIVER : roll < 0.3 ? Kind.TRADE : roll < 0.45 ? Kind.UNIVERSITY : roll < 0.6 ? Kind.RELIGIOUS : Kind.CITY;
        else if (s.extent >= 500) s.kind = s.coastal && roll < 0.8 ? Kind.PORT : rock > 20 ? Kind.MINING : d.border && roll < 0.4 ? Kind.BORDER : s.riverside && roll < 0.55 ? Kind.RIVER
                    : roll < 0.62 ? Kind.RELIGIOUS : roll < 0.7 ? Kind.UNIVERSITY : roll < 0.82 ? Kind.TRADE : Kind.TOWN;
        else if (s.coastal && roll < 0.75) s.kind = Kind.FISHING;
        else if (rock > 24) s.kind = roll < 0.65 ? Kind.MINING : Kind.MOUNTAIN;
        else if (d.border && roll < 0.22) s.kind = Kind.BORDER;
        else if (wood > field + grass) s.kind = Kind.FOREST;
        else s.kind = grass > field || red > 30 ? Kind.RANCH : Kind.FARMING;
        // Una isla lejana del reino es una colonia
        if (Math.hypot(s.x - settlements.get(r.capital).x, s.z - settlements.get(r.capital).z) > r.side() * 1.1 + 1500 && s.kind != Kind.ROYAL) s.kind = Kind.COLONY;
        double rank = switch (d.title) {
            case EMPEROR, KING -> 2.6;
            case DUKE -> 1.8;
            case MARQUIS, COUNT -> 1;
            case LORD -> -1.2;
            default -> 0;
        };
        double job = switch (s.kind) {
            case TRADE, PORT -> 1.5;
            case UNIVERSITY, RIVER, RELIGIOUS -> 0.9;
            case MINING, INDUSTRIAL -> 0.5;
            case COLONY, BORDER -> -0.8;
            case FISHING, FOREST, MOUNTAIN -> -0.5;
            default -> 0;
        };
        s.wealth = (int) Math.max(1, Math.min(10, Math.round(r.wealth * 0.75 + 0.6 + rank + job + 3.4 * (dice(s.index, 56) - 0.5))));
        double dense = s.dense() * 2.0;
        s.population = (int) (Math.max(45, dense * dense * (0.0046 + 0.0026 * dice(s.index, 57)) * (s.extent > 900 ? 1.35 : 1)));
        s.walled = s.extent >= 900 || d.title.ordinal() <= 4 || s.kind == Kind.MILITARY || s.kind == Kind.BORDER;
        // Hay pueblos de una minoria dentro de reinos de otra raza
        int favoured = s.kind != Kind.ROYAL && dice(s.index, 58) < 0.2 ? Peoples.draw(r.percent, dice(s.index, 59)) : -1;
        s.percent = Peoples.vary(r.percent, seed, tag, s.index, s.kind == Kind.ROYAL || s.kind == Kind.PORT || s.kind == Kind.TRADE ? 1.1 : 0.7, favoured);
        // Las capitales y los grandes mercados atraen a gente de todas partes
        if (s.extent >= 1500 && dice(s.index, 60) < 0.5) for (int i = 0; i < Peoples.COUNT; i++) if (s.percent[i] == 0 && s.percent[s.people()] > 30) {
            s.percent[i]++;
            s.percent[s.people()]--;
        }
        s.name = unique(n -> Lexicon.word(s.people(), seed, tag, s.index, 62 + n * 1000));
        for (Settlement o : settlements) {
            if (o.parent != s.index) continue;
            o.kind = s.kind;
            o.wealth = s.wealth;
            o.percent = s.percent;
            o.style = s.style;
            o.extent = 232;
            o.walled = false;
            o.name = s.name;
        }
    }

    // ---------- Imperios ----------

    private void empires() {
        if (realms.isEmpty()) return;
        Realm first = realms.get(0);
        for (Realm r : realms) if (r.sectors > first.sectors) first = r;
        String seat = atlas.overlord(ci, cj);
        boolean here = seat != null && seat.equals(ci + ":" + cj);
        if (here || seat == null && realms.size() >= 3 && first.sectors > 220 && dice(0, 70) < 0.42) {
            crown(first);
            for (Realm r : realms) {
                if (r == first) continue;
                // Los imperios de un solo continente mandan sobre sus vecinos; los de ultramar, sobre quien alcanzan
                boolean near = first.neighbours.containsKey(r.index);
                if (dice(r.index, 71) < (here ? 0.72 : near ? 0.6 : 0.1)) r.suzerain = first.key();
            }
        } else if (seat != null) {
            for (Realm r : realms) if (dice(r.index, 72) < 0.5) r.suzerain = "@" + seat;
        }
        for (Realm r : realms) r.name = (r.empire ? "Imperio de " : "Reino de ") + r.name;
    }

    private void crown(Realm r) {
        r.empire = true;
        Settlement s = settlements.get(r.capital);
        s.kind = Kind.IMPERIAL;
        int old = s.extent;
        s.extent = (int) Math.min(12000, Math.max(old * 1.25, Math.min(r.side() * 0.62, width * 0.5)));
        if (r.side() > 6400) s.extent = Math.max(7000, s.extent);
        // Lo que crece de mas se come las aldeas de alrededor, no a las demas ciudades
        for (Settlement o : settlements) {
            if (o == s || o.realm != r.index || o.parent >= 0) continue;
            double d = Math.hypot(o.x - s.x, o.z - s.z) - o.radius();
            if (d < s.radius()) s.extent = (int) Math.max(old, d * 2);
        }
        s.population = (int) (s.population * Math.pow((double) s.extent / old, 1.6));
        s.wealth = Math.min(10, s.wealth + 1);
        domains.get(s.domain).title = House.Title.EMPEROR;
        houses.get(r.house).title = House.Title.EMPEROR;
    }

    // ---------- Regiones ----------

    private void regions() {
        int[] env = new int[own.length];
        int[] isle = components(this::dry);
        int[] size = new int[own.length + 1];
        for (int c : isle) if (c >= 0) size[c]++;
        for (int k = 0; k < own.length; k++) {
            if (!own[k]) continue;
            env[k] = kind[k] == -2 ? Env.ABYSS.ordinal() : kind[k] < 0 ? coast[k] > -1100 ? Env.SEA.ordinal() : Env.OCEAN.ordinal()
                    : size[isle[k]] <= 45 ? Env.ISLAND.ordinal() : kind[k];
        }
        int[] part = components2(env);
        java.util.Map<Integer, List<Integer>> parts = new java.util.TreeMap<>();
        for (int k = 0; k < part.length; k++) if (part[k] >= 0) parts.computeIfAbsent(part[k], i -> new ArrayList<>()).add(k);
        for (List<Integer> cells : parts.values()) {
            Env e = Env.values()[env[cells.get(0)]];
            int most = e.water() ? 700 : 150, pieces = Math.max(1, Math.round(cells.size() / (float) most));
            if (cells.size() < 5 && e != Env.ISLAND) continue;
            split(cells, pieces, e);
        }
        // Las migajas se suman a la comarca de al lado
        for (int pass = 0; pass < 12; pass++) {
            short[] old = region.clone();
            boolean done = true;
            for (int k = 0; k < old.length; k++) {
                if (!own[k] || old[k] >= 0) continue;
                done = false;
                for (int d = 0; d < 8 && region[k] < 0; d++) {
                    int n = step(k, d);
                    if (n >= 0 && old[n] >= 0 && (regions.get(old[n]).env.water() == kind[k] < 0 || pass > 5)) region[k] = old[n];
                }
            }
            if (done) break;
        }
        long[][] sum = new long[regions.size()][3];
        int[][] who = new int[regions.size()][realms.size() + 1];
        double[] wild = new double[regions.size()];
        for (int k = 0; k < own.length; k++) {
            if (!own[k] || region[k] < 0) continue;
            long[] s = sum[region[k]];
            s[0]++;
            s[1] += blockX(k);
            s[2] += blockZ(k);
            who[region[k]][realm[k] + 1]++;
            wild[region[k]] += mountain[k];
        }
        for (Region r : regions) {
            long[] s = sum[r.index];
            if (s[0] == 0) continue;
            r.sectors = (int) s[0];
            r.x = (int) (s[1] / s[0]);
            r.z = (int) (s[2] / s[0]);
            int best = 0;
            for (int i = 1; i < who[r.index].length; i++) if (who[r.index][i] > who[r.index][best]) best = i;
            r.realm = best - 1;
            int race = r.realm >= 0 ? realms.get(r.realm).people() : Dice.pick(seed, tag, r.index, 73, 9);
            r.name = unique(k -> switch (r.env) {
                case SEA -> Lexicon.named(new String[] {"Mar", "Golfo", "Bahía", "Estrecho", "Mar Menor"}[Dice.pick(seed, tag, r.index, 74, 5)], race, seed, tag, r.index, 75 + k * 1000);
                case OCEAN -> Lexicon.named("Océano", race, seed, tag, r.index, 75 + k * 1000);
                case ABYSS -> "Abismo Eterno";
                case ISLAND -> Lexicon.named(r.sectors < 6 ? "Islote" : "Isla", race, seed, tag, r.index, 75 + k * 1000);
                default -> Lexicon.region(Land.Kind.values()[r.env.ordinal()], race, seed + k * 7919L, tag, r.index);
            });
            r.danger = danger(r, wild[r.index] / s[0]);
            if (r.realm >= 0) realms.get(r.realm).regions.add(r.index);
        }
        for (Realm r : realms) {
            double d = 0;
            int n = 0;
            for (int i : r.regions) if (!regions.get(i).env.water()) {
                d += regions.get(i).danger * regions.get(i).sectors;
                n += regions.get(i).sectors;
            }
            r.danger = n == 0 ? 3 : d / n;
        }
        waters(river, lake);
    }

    private int danger(Region r, double wild) {
        double base = switch (r.env) {
            case PLAINS, MEADOW -> 2;
            case CHERRY -> 1.5;
            case FOREST, SAVANNA, SEA -> 3.4;
            case ISLAND -> 3;
            case DESERT, TAIGA -> 4.4;
            case TUNDRA -> 4.8;
            case JUNGLE, BADLANDS -> 5.4;
            case MOUNTAINS, OCEAN -> 5.8;
            case DENSE -> 6.2;
            case SWAMP -> 6.6;
            case VOLCANO -> 8.2;
            case TITANS -> 9.2;
            case ABYSS -> 10;
            case SKY -> 3;
        };
        if (r.env == Env.ABYSS) return 10;
        double near = 1e9;
        for (Settlement s : settlements) if (s.parent < 0) near = Math.min(near, (Math.hypot(s.x - r.x, s.z - r.z) - s.radius()) / (1 + s.extent / 1500.0));
        // Cerca de la autoridad se vive tranquilo; lejos de todo, no
        base += 1.6 * Dice.smooth(400, 1700, near) - 1.3 * (1 - Dice.smooth(0, 500, near)) + (r.realm < 0 && !r.env.water() ? 2 : 0) + 4.2 * (dice(r.index, 76) - 0.45);
        if (dice(r.index, 77) < 0.05) base += 3;
        return (int) Math.max(1, Math.min(10, Math.round(base)));
    }

    private int[] components2(int[] env) {
        int[] mark = new int[own.length];
        Arrays.fill(mark, -1);
        int id = 0;
        for (int k = 0; k < mark.length; k++) {
            if (!own[k] || mark[k] >= 0) continue;
            ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(k));
            mark[k] = id;
            while (!queue.isEmpty()) {
                int a = queue.poll();
                for (int d = 0; d < 4; d++) {
                    int n = step(a, d);
                    if (n < 0 || mark[n] >= 0 || env[n] != env[k]) continue;
                    mark[n] = id;
                    queue.add(n);
                }
            }
            id++;
        }
        return mark;
    }

    private void split(List<Integer> cells, int pieces, Env env) {
        if (pieces > 1) {
            // Semillas repartidas y crecimiento a la vez
            List<Integer> seeds = new ArrayList<>(List.of(cells.get((int) (dice(cells.get(0), 78) * cells.size()))));
            while (seeds.size() < pieces) {
                int best = -1;
                double most = -1e18;
                for (int k : cells) {
                    double near = 1e9;
                    for (int s : seeds) near = Math.min(near, Math.hypot(s / w - k / w, s % w - k % w));
                    near *= 0.7 + 0.3 * Dice.roll(seed, k, 9, 79);
                    if (near > most) {
                        most = near;
                        best = k;
                    }
                }
                seeds.add(best);
            }
            java.util.Set<Integer> in = new java.util.HashSet<>(cells);
            PriorityQueue<Open> open = new PriorityQueue<>(Comparator.comparingDouble(Open::cost).thenComparingInt(Open::at));
            for (int s : seeds) {
                open.add(new Open(s, regions.size(), 0));
                regions.add(new Region(regions.size(), env));
            }
            while (!open.isEmpty()) {
                Open o = open.poll();
                if (region[o.at] >= 0) continue;
                region[o.at] = (short) o.owner;
                for (int d = 0; d < 4; d++) {
                    int n = step(o.at, d);
                    if (n >= 0 && region[n] < 0 && in.contains(n)) open.add(new Open(n, o.owner, o.cost + 0.6 + 0.8 * Dice.roll(seed, n, 8, 79) + (river[n] ? 1 : 0)));
                }
            }
            return;
        }
        for (int k : cells) region[k] = (short) regions.size();
        regions.add(new Region(regions.size(), env));
    }

    /** Un nombre por cada rio y cada lago: se siguen los sectores con agua que se tocan. */
    private void waters(boolean[] river, boolean[] lake) {
        for (int k = 0; k < own.length; k++) {
            if (!own[k] || !river[k] || water[k] >= 0) continue;
            boolean still = lake[k];
            int id = waters.size(), most = still ? 30 : 46, n = 0;
            ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(k));
            water[k] = (short) id;
            while (!queue.isEmpty() && n < most) {
                int a = queue.poll();
                n++;
                for (int d = 0; d < 8; d++) {
                    int o = step(a, d);
                    if (o < 0 || !river[o] || lake[o] != still || water[o] >= 0) continue;
                    water[o] = (short) id;
                    queue.add(o);
                }
            }
            int race = realm[k] >= 0 ? realms.get(realm[k]).people() : 0;
            waters.add(Lexicon.named(still ? "Lago" : n < 4 ? "Arroyo" : "Río", race, seed, tag, id, 120));
        }
    }

    private void finish() {
        for (Domain d : domains) {
            Settlement s = settlements.get(d.settlement);
            // En tierra peligrosa se vive peor, salvo que haya de que sacar
            int k = sector(s);
            if (region[k] >= 0 && regions.get(region[k]).danger >= 7 && s.wealth > 2 && s.kind != Kind.MINING) s.wealth--;
        }
    }
}
