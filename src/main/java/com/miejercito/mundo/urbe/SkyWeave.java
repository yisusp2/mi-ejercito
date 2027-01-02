package com.miejercito.mundo.urbe;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.atlas.Dice;
import com.miejercito.mundo.atlas.Heaven;
import com.miejercito.mundo.atlas.Heaven.Column;
import com.miejercito.mundo.atlas.Heaven.Isle;

/** Pone en bloques las islas del cielo que caen en un chunk: roca, prados, arboles, cascadas, cristales y puentes. */
public final class SkyWeave {
    private SkyWeave() {}

    private static int hash(int x, int y, int z) {
        int h = x * 73428767 ^ y * 912931 ^ z * 42317861;
        return (h ^ h >>> 13) * 0x5bd1e995 >>> 9 & 1023;
    }

    /** "town" dice si en esa columna mandan las calles de una ciudad. */
    public static boolean build(Heaven h, int x0, int z0, Weave.Out out) {
        if (!h.near(x0 + 8, z0 + 8, 60)) return false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                Column c = h.at(x, z);
                if (c != null) column(h, c, x, z, out);
                double[] b = h.bridge(x, z);
                if (b != null) bridge(b, c, x, z, out);
            }
        }
        for (Isle i : h.isles) {
            if (Math.abs(i.x() - x0 - 8) > i.r() * 1.3 + 30 || Math.abs(i.z() - z0 - 8) > i.r() * 1.3 + 30) continue;
            falls(h, i, x0, z0, out);
            if (i.town() < 0) wild(h, i, x0, z0, out);
        }
        crystals(h, x0, z0, out);
        return true;
    }

    private static boolean chalk(Isle i) { return i.index() % 3 != 1; }

    private static String rock(Isle i, int x, int y, int z) {
        int r = hash(x >> 1, y / 3, z >> 1);
        if (chalk(i)) return r < 420 ? "calcite" : r < 700 ? "diorite" : r < 880 ? "stone" : r < 1000 ? "andesite" : "amethyst_block";
        return r < 560 ? "stone" : r < 760 ? "andesite" : r < 880 ? "mossy_cobblestone" : r < 1000 ? "tuff" : "amethyst_block";
    }

    private static void column(Heaven h, Column c, int x, int z, Weave.Out out) {
        Isle i = c.isle();
        for (int y = c.bottom(); y < c.top(); y++) out.set(x, y, z, y >= c.top() - 3 && y > c.bottom() ? "dirt" : rock(i, x, y, z));
        out.set(x, c.top(), z, "grass_block");
        int r = hash(x, 7, z);
        // Carambanos de cristal bajo la roca
        if (c.edge() < 0.75 && hash(x >> 1, 3, z >> 1) < 26) {
            int length = 3 + hash(x >> 1, 4, z >> 1) % 8;
            for (int k = 1; k <= length - (x + z & 1) * 2; k++) out.set(x, c.bottom() - k, z, k == length ? "amethyst_block" : "light_blue_stained_glass");
        }
        if (c.edge() > 0.965 && r < 300) {
            // El borde se descuelga en matas
            for (int k = 0; k < 1 + r % 5; k++) out.set(x, c.top() - k, z, (r % 3 == 0 ? "flowering_azalea_leaves" : "azalea_leaves") + "[persistent=true]");
        } else if (c.isle().town() < 0 || c.edge() > 0.95) {
            if (r < 330) out.set(x, c.top() + 1, z, new String[] {"grass", "grass", "grass", "allium", "blue_orchid", "oxeye_daisy", "pink_tulip", "lily_of_the_valley", "fern", "cornflower", "azalea"}[r % 11]);
        }
    }

    /** Arroyos que llegan al borde y caen hasta deshacerse en el aire. */
    private static void falls(Heaven h, Isle i, int x0, int z0, Weave.Out out) {
        if (i.r() < 30) return;
        int n = i.r() > 120 ? 6 : 2;
        for (int k = 0; k < n; k++) {
            double a = (k + 0.7 * Dice.roll(i.index() * 31L + h.x, k, 0, 1)) * 6.283 / n, ux = Math.cos(a), uz = Math.sin(a);
            double edge = i.r() * 0.7;
            while (edge < i.r() * 1.4 && h.at((int) Math.floor(i.x() + ux * edge), (int) Math.floor(i.z() + uz * edge)) != null) edge += 0.5;
            int length = 26 + Dice.pick(i.index() * 31L + h.x, k, 0, 2, 40);
            // En las ciudades el agua solo asoma al final
            double from = i.town() >= 0 ? edge - 7 : edge * 0.45;
            for (double t = from; t < edge + 1.6; t += 0.5) for (double w = -1; w <= 1; w += 0.5) {
                double bend = i.town() >= 0 ? 0 : Math.sin(t * 0.16 + k) * 2.4 * Math.min(1, (edge - t) / 9);
                int x = (int) Math.floor(i.x() + ux * t - uz * (w + bend)), z = (int) Math.floor(i.z() + uz * t + ux * (w + bend));
                if (x < x0 || z < z0 || x > x0 + 15 || z > z0 + 15) continue;
                Column c = h.at(x, z);
                if (c != null) {
                    out.set(x, c.top() + 1, z, "air");
                    out.set(x, c.top(), z, "water");
                } else if (h.bridge(x, z) == null) for (int y = i.y(); y > i.y() - length + hash(x, 1, z) % 12; y--) out.set(x, y, z, "water[level=8]");
            }
        }
    }

    private static void wild(Heaven h, Isle i, int x0, int z0, Weave.Out out) {
        if (i.r() >= 32 && i.index() % 5 < 3) {
            // Un templete entre los prados
            Palette p = Palette.ALL[6];
            CityPlan.Lot lot = new CityPlan.Lot("santuario", i.x() - 10, i.z() - 10, i.index() % 4, i.index(), 21, 21);
            Column c = h.at(i.x(), i.z());
            if (c != null) Weave.stamp(new Town.Building(lot, c.top(), null, null, p, i.index() % 5 == 1 ? 1 : 6), x0, z0, out);
        }
        for (int a = Math.floorDiv(x0 - 5, 7); a <= Math.floorDiv(x0 + 20, 7); a++) for (int b = Math.floorDiv(z0 - 5, 7); b <= Math.floorDiv(z0 + 20, 7); b++) {
            int r = hash(a, 11, b);
            if (r > 360) continue;
            int x = a * 7 + r % 5, z = b * 7 + r / 7 % 5;
            Column c = h.at(x, z);
            if (c == null || c.isle() != i || c.edge() > 0.85 || h.bridge(x, z) != null || i.r() >= 32 && Math.hypot(x - i.x(), z - i.z()) < 14) continue;
            tree(x, c.top() + 1, z, r, out);
        }
    }

    private static void tree(int x, int y, int z, int r, Weave.Out out) {
        String[] kind = r % 3 == 0 ? new String[] {"cherry_log[axis=y]", "cherry_leaves[persistent=true]"} : r % 3 == 1 ? new String[] {"birch_log[axis=y]", "birch_leaves[persistent=true]"}
                : new String[] {"oak_log[axis=y]", "flowering_azalea_leaves[persistent=true]"};
        int tall = 4 + r % 4;
        for (int k = 0; k < tall; k++) out.set(x, y + k, z, kind[0]);
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) for (int k = -2; k <= 2; k++) {
            if (a * a + b * b + k * k * 2.3 > 9.5 + hash(x + a, k, z + b) % 3 || a == 0 && b == 0 && k < 0) continue;
            out.set(x + a, y + tall + k, z + b, kind[1]);
        }
    }

    /** Cristales azules suspendidos entre las islas. */
    private static void crystals(Heaven h, int x0, int z0, Weave.Out out) {
        for (int a = Math.floorDiv(x0 - 5, 44); a <= Math.floorDiv(x0 + 20, 44); a++) for (int b = Math.floorDiv(z0 - 5, 44); b <= Math.floorDiv(z0 + 20, 44); b++) {
            int r = hash(a, 21, b);
            if (r > 250) continue;
            int x = a * 44 + 6 + r % 32, z = b * 44 + 6 + r / 3 % 32;
            if (h.at(x, z) != null || h.at(x + 5, z) != null || h.at(x - 5, z) != null || h.at(x, z + 5) != null || h.at(x, z - 5) != null || h.bridge(x, z) != null || h.bridge(x + 4, z + 4) != null) continue;
            Isle near = null;
            double d = 90;
            for (Isle i : h.isles) {
                double q = Math.hypot(i.x() - x, i.z() - z) - i.r();
                if (q < d) {
                    d = q;
                    near = i;
                }
            }
            if (near == null) continue;
            int y = near.y() - 14 + r % 40, tall = 4 + r % 5;
            double wide = 1.2 + r % 3 * 0.6;
            for (int k = -tall; k <= tall; k++) {
                double w = wide * (1 - Math.abs(k) / (tall + 0.5));
                for (int p = -3; p <= 3; p++) for (int q = -3; q <= 3; q++) if (Math.abs(p) + Math.abs(q) <= w + 0.2) out.set(x + p, y + k, z + q, p == 0 && q == 0 && Math.abs(k) < tall - 1 ? "sea_lantern" : "light_blue_stained_glass");
            }
        }
    }

    private static void bridge(double[] b, Column under, int x, int z, Weave.Out out) {
        double y = b[0], off = Math.abs(b[1]), u = b[4];
        int style = (int) b[3], deck = (int) Math.floor(y + 0.25), half = (int) b[2];
        boolean slab = y + 0.25 - deck > 0.5, rail = off > half - 0.6;
        double span = (2 * u - 1) * (2 * u - 1);
        if (under != null && under.edge() < 0.93) return;
        String floor = style == 1 ? off < 1 ? "light_blue_stained_glass" : hash(x, 2, z) < 200 ? "amethyst_block" : "white_stained_glass" : style == 2 ? "spruce_planks" : hash(x, 2, z) < 160 ? "calcite" : "polished_diorite";
        out.set(x, deck, z, rail && style != 2 ? "quartz_bricks" : floor);
        if (slab && !rail) out.set(x, deck + 1, z, style == 2 ? "spruce_slab" : style == 1 ? "smooth_quartz_slab" : "polished_diorite_slab");
        if (style == 2) {
            if (rail) {
                out.set(x, deck + 1, z, "spruce_fence");
                if (Math.floorMod(x + z, 9) == 0) out.set(x, deck + 2, z, "lantern");
            } else if (Math.floorMod(x + z, 5) == 0) out.set(x, deck - 1, z, "stripped_spruce_log");
            return;
        }
        // Boveda: mas gruesa hacia los estribos
        int thick = (int) Math.round(1 + 7 * span * (style == 1 ? 0.5 : 1));
        for (int k = 1; k <= thick; k++) if (off < half - 0.2 * k) out.set(x, deck - k, z, style == 1 ? hash(x, k, z) < 300 ? "amethyst_block" : "calcite" : hash(x, k, z) < 250 ? "calcite" : "quartz_bricks");
        if (!rail) return;
        boolean post = Math.floorMod((int) Math.round(u * b[5]), 8) == 0;
        out.set(x, deck + 1, z, post ? "quartz_pillar[axis=y]" : style == 1 ? "light_blue_stained_glass_pane" : "diorite_wall");
        if (post) {
            out.set(x, deck + 2, z, "quartz_pillar[axis=y]");
            out.set(x, deck + 3, z, "sea_lantern");
        }
    }
}
