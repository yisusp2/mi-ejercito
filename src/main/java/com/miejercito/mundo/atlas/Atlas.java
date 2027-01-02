package com.miejercito.mundo.atlas;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * La geografia politica del mundo: de quien es cada tierra, como se llama y que hay en ella. Es la unica fuente de la que
 * beben las ciudades, los mapas, las guerras y las criaturas. Sale de la semilla y del terreno que ya existe, sin tocarlo.
 */
public final class Atlas {
    /** Lado de la casilla con la que se reparte el mundo. */
    public static final int SECTOR = 128;

    public final Land land;
    private final ConcurrentHashMap<Long, Continent> continents = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, double[]> centers = new ConcurrentHashMap<>();
    private final ThreadLocal<Continent> last = new ThreadLocal<>();

    public Atlas(Land land) { this.land = land; }

    static long cell(int i, int j) { return (long) i << 32 | j & 0xffffffffL; }

    double[] center(int i, int j) { return centers.computeIfAbsent(cell(i, j), k -> land.continent(i, j)); }

    /** El continente al que pertenece un sector: el que tenga mas cerca, contando lo grande que es cada uno. */
    long owner(int sx, int sz) {
        double x = (sx + 0.5) * SECTOR, z = (sz + 0.5) * SECTOR, cell = land.cell(), best = 1e18;
        int ci = (int) Math.round(x / cell), cj = (int) Math.round(z / cell);
        long who = 0;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                double[] c = center(i, j);
                double d = Math.hypot(c[0] - x, c[1] - z) / Math.max(c[2], cell * 0.17);
                if (d < best) {
                    best = d;
                    who = cell(i, j);
                }
            }
        }
        return who;
    }

    public Continent continent(int i, int j) {
        Continent c = continents.get(cell(i, j));
        if (c != null) return c;
        synchronized (this) {
            return continents.computeIfAbsent(cell(i, j), k -> new Continent(this, i, j));
        }
    }

    /** El continente, solo si ya se conoce; levantarlo cuesta unas decimas de segundo. */
    public Continent known(int i, int j) { return continents.get(cell(i, j)); }

    public Continent ofSector(int sx, int sz) {
        Continent c = last.get();
        long who = owner(sx, sz);
        if (c == null || cell(c.ci, c.cj) != who) last.set(c = continent((int) (who >> 32), (int) who));
        return c;
    }

    public Continent continentAt(int x, int z) { return ofSector(Math.floorDiv(x, SECTOR), Math.floorDiv(z, SECTOR)); }

    /** Si el continente de ese punto ya esta levantado. */
    public boolean ready(int x, int z) {
        long who = owner(Math.floorDiv(x, SECTOR), Math.floorDiv(z, SECTOR));
        return continents.containsKey(who);
    }

    /** La sede del imperio de ultramar que domina esa parte del mundo, o null. Son rarisimos. */
    String overlord(int ci, int cj) {
        int bi = Math.floorDiv(ci + 1, 3), bj = Math.floorDiv(cj + 1, 3);
        if (Dice.roll(land.seed(), bi, bj, 300) > 0.16) return null;
        int i = bi * 3 - 1 + Dice.pick(land.seed(), bi, bj, 301, 3), j = bj * 3 - 1 + Dice.pick(land.seed(), bi, bj, 302, 3);
        if (center(i, j)[2] < land.cell() * 0.26) return null;
        // El imperio colosal llega a los nueve continentes; el gran imperio, solo a los que tocan el suyo
        boolean colossal = Dice.roll(land.seed(), bi, bj, 303) < 0.35;
        return colossal || Math.abs(ci - i) + Math.abs(cj - j) <= 1 ? i + ":" + j : null;
    }

    /** Lo que hay en un punto. */
    public record Place(Continent continent, int realm, int domain, int region, int water) {
        public Realm realmOrNull() { return realm < 0 ? null : continent.realms.get(realm); }

        public Domain domainOrNull() { return domain < 0 ? null : continent.domains.get(domain); }

        public Region regionOrNull() { return region < 0 ? null : continent.regions.get(region); }
    }

    /**
     * Lo que hay en un bloque. Los sectores son cuadrados, pero las fronteras no: cada punto mira los cuatro centros
     * mas cercanos y se queda con quien mas pesa, con una ondulacion fija que las hace irregulares.
     */
    public Place at(int x, int z) {
        long s = land.seed();
        double px = (x + 34 * Dice.wave(s + 5, x, z, 210) + 13 * Dice.wave(s + 6, x, z, 61)) / SECTOR - 0.5;
        double pz = (z + 34 * Dice.wave(s + 7, x, z, 210) + 13 * Dice.wave(s + 8, x, z, 61)) / SECTOR - 0.5;
        int i = (int) Math.floor(px), j = (int) Math.floor(pz);
        double u = px - i, v = pz - j;
        double[] weight = {(1 - u) * (1 - v), u * (1 - v), (1 - u) * v, u * v};
        Continent[] c = new Continent[4];
        int[] at = new int[4];
        int main = 0;
        for (int k = 0; k < 4; k++) {
            c[k] = ofSector(i + (k & 1), j + (k >> 1));
            at[k] = c[k].at(i + (k & 1), j + (k >> 1));
            if (weight[k] > weight[main]) main = k;
        }
        // Manda el dominio con mas peso; el reino es el suyo
        int a = vote(c, at, weight, 0), b = vote(c, at, weight, 1);
        int wet = -1;
        for (int k = 0; k < 4; k++) if (wet < 0 && at[k] >= 0 && c[k].water[at[k]] >= 0 && weight[k] > 0.1 && c[k] == c[a]) wet = c[k].water[at[k]];
        int domain = at[a] < 0 ? -1 : c[a].domain[at[a]];
        return new Place(c[a], at[a] < 0 ? -1 : c[a].realm[at[a]], domain, c[b] == c[a] && at[b] >= 0 ? c[b].region[at[b]] : at[a] < 0 ? -1 : c[a].region[at[a]], wet);
    }

    private static int vote(Continent[] c, int[] at, double[] weight, int what) {
        int best = 0;
        double most = -1;
        for (int k = 0; k < 4; k++) {
            if (at[k] < 0) continue;
            double w = 0;
            for (int o = 0; o < 4; o++) {
                if (at[o] >= 0 && c[o] == c[k] && (what == 0 ? c[o].domain[at[o]] == c[k].domain[at[k]] : c[o].region[at[o]] == c[k].region[at[k]])) w += weight[o];
            }
            if (w > most + 1e-9) {
                most = w;
                best = k;
            }
        }
        return best;
    }

    /** El asentamiento de la ciudad vieja de esa casilla, o null si ahi no cabe ninguna. */
    public Settlement settlement(int si, int sj) {
        com.miejercito.mundo.terreno.Geography.Site site = land.site(si, sj);
        if (site == null) return null;
        for (Settlement s : continentAt(site.x(), site.z()).settlements) if (s.si == si && s.sj == sj) return s;
        return null;
    }

    // ---------- El cielo ----------

    private final ConcurrentHashMap<Long, java.util.Optional<Continent>> heavens = new ConcurrentHashMap<>();

    /** El continente celeste de esa casilla, o null. */
    public Continent heaven(int i, int j) {
        java.util.Optional<Continent> c = heavens.get(cell(i, j));
        if (c == null) {
            synchronized (this) {
                c = heavens.computeIfAbsent(cell(i, j), k -> {
                    Heaven h = Heaven.of(this, i, j);
                    return java.util.Optional.ofNullable(h == null ? null : new Continent(this, h));
                });
            }
            c.ifPresent(this::gates);
        }
        return c.orElse(null);
    }

    /** El mundo celeste que hay sobre ese punto, o null. */
    public Continent sky(int x, int z) {
        int ci = (int) Math.round(x / land.cell()), cj = (int) Math.round(z / land.cell());
        for (int i = ci - 1; i <= ci + 1; i++) for (int j = cj - 1; j <= cj + 1; j++) {
            double[] c = center(i, j);
            if (Math.abs(c[0] - x) > land.cell() * 0.3 + 1700 || Math.abs(c[1] - z) > land.cell() * 0.3 + 1700) continue;
            Continent h = heaven(i, j);
            if (h != null && h.heaven.near(x, z, 90)) return h;
        }
        return null;
    }

    /** Cada capital del cielo tiene un paso a la ciudad de abajo que le queda mas cerca. */
    private void gates(Continent h) {
        for (Realm r : h.realms) {
            Settlement up = h.settlements.get(r.capital), best = null;
            double near = 1e18;
            for (Settlement s : continentAt(up.x, up.z).settlements) {
                if (s.parent >= 0 || s.realm < 0 || s.gate != null || s.extent < 300) continue;
                double d = Math.hypot(s.x - up.x, s.z - up.z);
                if (d < near) {
                    near = d;
                    best = s;
                }
            }
            if (best == null) continue;
            best.gate = up;
            up.gate = best;
        }
    }

    /** Lo que hay en el cielo en ese punto. */
    public Place atSky(int x, int z) {
        Continent c = sky(x, z);
        if (c == null) return null;
        int k = c.at(Math.floorDiv(x, SECTOR), Math.floorDiv(z, SECTOR));
        return k < 0 || c.realm[k] < 0 ? null : new Place(c, c.realm[k], c.domain[k], c.region[k], -1);
    }

    /** Un reino por su clave, o null si no existe. */
    public Realm realm(String key) {
        if (key == null || key.startsWith("@")) return key == null ? null : seat(key.substring(1));
        String[] p = key.substring(1).split(":");
        Continent c = key.startsWith("c") ? heaven(Integer.parseInt(p[0]), Integer.parseInt(p[1])) : continent(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
        int n = Integer.parseInt(p[2]);
        return c != null && n < c.realms.size() ? c.realms.get(n) : null;
    }

    private Realm seat(String cell) {
        String[] p = cell.split(":");
        for (Realm r : continent(Integer.parseInt(p[0]), Integer.parseInt(p[1])).realms) if (r.empire) return r;
        return null;
    }

    /** Las ciudades cuyo casco, arrabales o huertas pueden llegar a menos de "margin" bloques de un punto. */
    public List<Settlement> near(int x, int z, int margin) {
        List<Settlement> found = new ArrayList<>();
        Continent[] seen = new Continent[4];
        int n = 0;
        int reach = 6000 + margin;
        for (int k = 0; k < 4; k++) {
            Continent c = continentAt(x + (k % 2 * 2 - 1) * reach / 2, z + (k / 2 * 2 - 1) * reach / 2);
            boolean old = false;
            for (int i = 0; i < n; i++) old |= seen[i] == c;
            if (old) continue;
            seen[n++] = c;
            for (Settlement s : c.settlements) {
                if (s.realm < 0 && s.parent < 0) continue;
                int r = s.radius() + margin;
                if (Math.abs(s.x - x) <= r && Math.abs(s.z - z) <= r) found.add(s);
            }
        }
        return found;
    }
}
