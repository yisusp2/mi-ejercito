package com.miejercito.mundo.atlas;

import java.util.ArrayList;
import java.util.List;

/**
 * Un archipielago celeste: islas de roca suspendidas muy por encima de un continente, unidas por puentes, con sus propias
 * ciudades. Es una capa aparte: el terreno de abajo no sabe que existe.
 */
public final class Heaven {
    /**
     * Una isla.
     *
     * @param y     altura del suelo
     * @param group reino al que pertenece
     * @param town  asentamiento que la ocupa, o -1 si esta sin poblar
     */
    public record Isle(int index, int x, int z, int y, double r, int group, int town) {}

    /** Puente entre dos islas: de borde a borde, en linea recta. "style" 0 de piedra, 1 de cristal y amatista, 2 de madera. */
    public record Span(double ax, double az, double ay, double bx, double bz, double by, int half, int style) {}

    /** Un bloque de la isla mirado desde arriba: suelo, hasta donde baja la roca y lo cerca que esta del borde (1 en el borde). */
    public record Column(Isle isle, int top, int bottom, double edge) {}

    public final int ci, cj;
    public final int x, z;
    public final List<Isle> isles = new ArrayList<>();
    public final List<Span> spans = new ArrayList<>();
    /** Centros de los reinos celestes. */
    public final int groups;
    private final long seed;
    private int minX = Integer.MAX_VALUE, minZ = minX, maxX = Integer.MIN_VALUE, maxZ = maxX;

    private Heaven(Land land, int ci, int cj, int x, int z) {
        this.ci = ci;
        this.cj = cj;
        this.x = x;
        this.z = z;
        seed = land.seed() * 77 + ci * 31L + cj * 1009L;
        int n = 1 + (int) (3 * Dice.roll(seed, 0, 0, 1)), town = 0;
        double turn = Dice.roll(seed, 0, 0, 2) * 6.28;
        int lowest = 330;
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) lowest = Math.max(lowest, (int) land.spot(x + a * 360, z + b * 360).height() + 150);
        for (int g = 0; g < n; g++) {
            double far = n == 1 ? 0 : 600 + 120 * Dice.roll(seed, g, 0, 3), a = turn + g * 6.283 / n;
            int gx = x + (int) (Math.cos(a) * far), gz = z + (int) (Math.sin(a) * far), gy = Math.min(560, lowest + (int) (44 * Dice.roll(seed, g, 0, 4)));
            double r = g == 0 ? 205 + 45 * Dice.roll(seed, g, 0, 5) : 150 + 50 * Dice.roll(seed, g, 0, 5);
            Isle main = add(gx, gz, gy, r, g, town++);
            int around = 4 + (int) (3 * Dice.roll(seed, g, 0, 6));
            double spin = Dice.roll(seed, g, 0, 7) * 6.28;
            for (int k = 0; k < around; k++) {
                double rr = k % 2 == 0 ? 66 + 34 * Dice.roll(seed, g, k, 8) : 34 + 22 * Dice.roll(seed, g, k, 8);
                double q = spin + k * 6.283 / around + (Dice.roll(seed, g, k, 9) - 0.5) * 0.3, d = (r + rr) * 1.16 + 18 + 30 * Dice.roll(seed, g, k, 10);
                int ix = gx + (int) (Math.cos(q) * d), iz = gz + (int) (Math.sin(q) * d), iy = gy + (int) (30 * (Dice.roll(seed, g, k, 11) - 0.55));
                if (!room(ix, iz, rr, 16)) continue;
                boolean lived = rr > 62;
                Isle isle = add(ix, iz, iy, rr, g, lived ? town++ : -1);
                join(main, isle, lived ? 4 : 2, lived ? Dice.pick(seed, g, k, 12, 2) : 1 + Dice.pick(seed, g, k, 12, 2));
            }
            // Islotes sueltos alrededor, a distintas alturas
            for (int k = 0; k < 14; k++) {
                double q = Dice.roll(seed, g, k, 13) * 6.28, d = r + 60 + 260 * Dice.roll(seed, g, k, 14), rr = 9 + 20 * Math.pow(Dice.roll(seed, g, k, 15), 2);
                int ix = gx + (int) (Math.cos(q) * d), iz = gz + (int) (Math.sin(q) * d);
                if (room(ix, iz, rr, 12)) add(ix, iz, gy + (int) (70 * (Dice.roll(seed, g, k, 16) - 0.5)), rr, g, -1);
            }
        }
        groups = n;
        // Los reinos del mismo cielo se comunican entre si por sus islas mas proximas
        for (int g = 1; g < n; g++) {
            Isle a = null, b = null;
            double near = 420;
            for (Isle p : isles) for (Isle q : isles) {
                if (p.group != 0 || q.group != g || p.town < 0 || q.town < 0) continue;
                double d = Math.hypot(p.x - q.x, p.z - q.z) - p.r - q.r;
                if (d < near && d > 10) {
                    near = d;
                    a = p;
                    b = q;
                }
            }
            if (a != null && near < 230) join(a, b, 4, 0);
        }
    }

    /** El cielo de esa casilla de continente, o null si ahi no hay. Sobre el continente de partida siempre hay uno. */
    static Heaven of(Atlas atlas, int ci, int cj) {
        Land land = atlas.land;
        long s = land.seed() + 9091;
        boolean home = ci == 0 && cj == 0;
        if (!home && Dice.roll(s, ci, cj, 0) > 0.4) return null;
        double[] c = atlas.center(ci, cj);
        for (int k = 0; k < 9; k++) {
            double a = Dice.roll(s, ci, cj, 10 + k) * 6.28, d = land.cell() * (home ? 0.1 + 0.16 * Dice.roll(s, ci, cj, 30 + k) : 0.3 * Dice.roll(s, ci, cj, 30 + k));
            int x = (int) (c[0] + Math.cos(a) * d), z = (int) (c[1] + Math.sin(a) * d);
            // Lejos de las cumbres de los Titanes, que llegan tan arriba como ellas
            boolean ok = true;
            for (int i = -4; i <= 4 && ok; i++) for (int j = -4; j <= 4 && ok; j++) ok = land.spot(x + i * 330, z + j * 330).height() < 330;
            if (ok) return new Heaven(land, ci, cj, x, z);
        }
        return null;
    }

    private boolean room(int px, int pz, double r, int gap) {
        for (Isle o : isles) if (Math.hypot(o.x - px, o.z - pz) < (o.r + r) * 1.16 + gap) return false;
        for (Span s : spans) {
            double dx = s.bx - s.ax, dz = s.bz - s.az, t = Math.max(0, Math.min(1, ((px - s.ax) * dx + (pz - s.az) * dz) / (dx * dx + dz * dz)));
            if (Math.hypot(s.ax + dx * t - px, s.az + dz * t - pz) < r * 1.2 + 10) return false;
        }
        return true;
    }

    private Isle add(int px, int pz, int py, double r, int group, int town) {
        Isle isle = new Isle(isles.size(), px, pz, Math.max(300, Math.min(620, py)), r, group, town);
        isles.add(isle);
        int m = (int) (r * 1.3) + 4;
        minX = Math.min(minX, px - m);
        maxX = Math.max(maxX, px + m);
        minZ = Math.min(minZ, pz - m);
        maxZ = Math.max(maxZ, pz + m);
        return isle;
    }

    private void join(Isle a, Isle b, int half, int style) {
        double d = Math.hypot(b.x - a.x, b.z - a.z), ux = (b.x - a.x) / d, uz = (b.z - a.z) / d;
        double ra = edge(a, Math.atan2(uz, ux)) * 0.95 - 3, rb = edge(b, Math.atan2(-uz, -ux)) * 0.95 - 3;
        spans.add(new Span(a.x + ux * ra, a.z + uz * ra, a.y, b.x - ux * rb, b.z - uz * rb, b.y, half, style));
    }

    /** Radio de la isla en esa direccion. */
    private double edge(Isle i, double a) {
        long s = seed + i.index * 97L;
        double p = Dice.roll(s, 1, 0, 20) * 6.28, q = Dice.roll(s, 2, 0, 20) * 6.28, r = Dice.roll(s, 3, 0, 20) * 6.28;
        return i.r * (1 + 0.1 * Math.sin(2 * a + p) + 0.07 * Math.sin(3 * a + q) + 0.045 * Math.sin(7 * a + r) + 0.02 * Math.sin(17 * a + p));
    }

    public boolean near(int px, int pz, int margin) { return px >= minX - margin && px <= maxX + margin && pz >= minZ - margin && pz <= maxZ + margin; }

    /** La isla que hay en esa columna, o null. */
    public Column at(int px, int pz) {
        if (!near(px, pz, 0)) return null;
        for (Isle i : isles) {
            double dx = px - i.x, dz = pz - i.z;
            if (Math.abs(dx) > i.r * 1.3 || Math.abs(dz) > i.r * 1.3) continue;
            double q = Math.hypot(dx, dz) / edge(i, Math.atan2(dz, dx));
            if (q >= 1) continue;
            double roll = Dice.wave(seed + 5, px, pz, 46) * 2.2 * Math.min(1, (1 - q) * 4);
            // Las islas sin poblar tienen mas relieve
            double hill = i.town < 0 && i.r > 20 ? i.r * 0.16 * Math.pow(1 - q, 1.5) * (1 + Dice.wave(seed + 6, px, pz, 17)) : 0;
            double rough = 0.72 + 0.34 * Dice.wave(seed + 7, px, pz, 15) + 0.22 * Dice.wave(seed + 8, px, pz, 6);
            double deep = Math.min(i.r * 0.95, 130) * Math.pow(1 - q, 0.85) * rough + 2 + 3 * (1 - q);
            return new Column(i, i.y + (int) Math.round(roll + hill), i.y - (int) Math.max(2, deep), q);
        }
        return null;
    }

    /** El puente que pasa por esa columna: {altura del tablero, distancia al eje, mitad del ancho, estilo, avance de 0 a 1, largo}, o null. */
    public double[] bridge(int px, int pz) {
        for (Span s : spans) {
            double dx = s.bx - s.ax, dz = s.bz - s.az, len = Math.hypot(dx, dz), t = ((px + 0.5 - s.ax) * dx + (pz + 0.5 - s.az) * dz) / (len * len);
            if (t < -0.02 || t > 1.02) continue;
            double off = ((px + 0.5 - s.ax) * dz - (pz + 0.5 - s.az) * dx) / len;
            if (Math.abs(off) > s.half + 0.5) continue;
            double rise = Math.min(9, len * 0.09), u = Math.max(0, Math.min(1, t));
            return new double[] {s.ay + (s.by - s.ay) * Dice.smooth(0, 1, u) + rise * Math.sin(Math.PI * u), off, s.half, s.style, u, len};
        }
        return null;
    }
}
