package com.miejercito.mundo.terreno;

import java.util.ArrayList;
import java.util.List;

import static com.miejercito.mundo.terreno.Caverns.*;
import static com.miejercito.mundo.terreno.Noise.*;

/**
 * Formas en tres dimensiones hechas de miembros: tramos redondos que se afinan de un extremo al otro. Con
 * ellos se arman arcos, anillos, esqueletos y arboles enormes. Cada chunk escribe solo su parte.
 */
final class Limbs {
    /** Quita lo puesto hasta ahora en vez de anadir. */
    static final byte ERASE = -1;

    /**
     * @param rough lo que sobresale o se hunde la superficie, y grain el tamano de esos bultos
     * @param flute numero de nervios verticales (0 si es liso)
     * @param flat  cuanto se aplasta en vertical (1 es redondo)
     */
    private record Limb(double x0, double y0, double z0, double r0, double x1, double y1, double z1, double r1, byte block,
                        double rough, double grain, int flute, double flat, double minX, double maxX, double minZ, double maxZ,
                        double minY, double maxY) {}

    private final List<Limb> limbs = new ArrayList<>();
    final int id;
    double top = -999;
    double rough = 0, grain = 7, flat = 1;
    int flute = 0;
    /** Bloques que se escribe tambien bajo el suelo, y lo comida que esta la superficie (0 a 1). */
    int embed = 0;
    double pits = 0;

    Limbs(int id) { this.id = id; }

    Limbs style(double rough, double grain) {
        this.rough = rough;
        this.grain = grain;
        return this;
    }

    void add(double x0, double y0, double z0, double r0, double x1, double y1, double z1, double r1, byte block) {
        double r = Math.max(r0, r1) * (flute > 0 ? 1.3 : 1) + rough + 0.5, up = r / flat;
        limbs.add(new Limb(x0, y0, z0, r0, x1, y1, z1, r1, block, rough, grain, flute, flat, Math.min(x0, x1) - r,
                Math.max(x0, x1) + r, Math.min(z0, z1) - r, Math.max(z0, z1) + r, Math.min(y0, y1) - up, Math.max(y0, y1) + up));
        if (block != ERASE) top = Math.max(top, Math.max(y0, y1) + up);
    }

    void ball(double x, double y, double z, double r, byte block) { add(x, y, z, r, x, y, z, r, block); }

    boolean isEmpty() { return limbs.isEmpty(); }

    double reach(double x, double z) {
        double far = 0;
        for (Limb l : limbs) {
            far = Math.max(far, Math.hypot(Math.max(Math.abs(l.minX - x), Math.abs(l.maxX - x)),
                    Math.max(Math.abs(l.minZ - z), Math.abs(l.maxZ - z))));
        }
        return far;
    }

    /** Si en ese punto hay algo que toque el suelo o pase cerca de el. */
    boolean stands(double x, double z, double ground, double margin) {
        for (Limb l : limbs) {
            if (l.block != ERASE && l.minY < ground + 6 && x > l.minX - margin && x < l.maxX + margin && z > l.minZ - margin
                    && z < l.maxZ + margin) return true;
        }
        return false;
    }

    void write(Forms.Edit edit, Geography.ChunkGeo chunk) {
        int x0 = edit.x0, z0 = edit.z0;
        for (Limb l : limbs) {
            if (l.maxX < x0 || l.minX > x0 + 16 || l.maxZ < z0 || l.minZ > z0 + 16) continue;
            double dx = l.x1 - l.x0, dy = (l.y1 - l.y0) * l.flat, dz = l.z1 - l.z0, len = dx * dx + dy * dy + dz * dz;
            boolean leaf = l.block == LEAF || l.block == DRAGON_LEAF;
            for (int lx = Math.max(0, floor(l.minX) - x0); lx < 16 && x0 + lx <= l.maxX; lx++) {
                for (int lz = Math.max(0, floor(l.minZ) - z0); lz < 16 && z0 + lz <= l.maxZ; lz++) {
                    int ground = chunk.at(lx, lz).ground();
                    double px = x0 + lx + 0.5 - l.x0, pz = z0 + lz + 0.5 - l.z0;
                    // Si en planta no llega, no hay que recorrer la altura
                    double plan = dx * dx + dz * dz, h = plan == 0 ? 0 : clamp((px * dx + pz * dz) / plan, 0, 1);
                    double ex = px - h * dx, ez = pz - h * dz, most = Math.max(l.r0, l.r1) * (l.flute > 0 ? 1.3 : 1) + l.rough;
                    if (ex * ex + ez * ez > most * most) continue;
                    for (int y = Math.max(ground + 1 - embed, floor(l.minY)); y <= l.maxY; y++) {
                        double py = (y + 0.5 - l.y0) * l.flat, t = len == 0 ? 0 : clamp((px * dx + py * dy + pz * dz) / len, 0, 1);
                        double ax = px - t * dx, ay = py - t * dy, az = pz - t * dz, d = Math.sqrt(ax * ax + ay * ay + az * az);
                        double r = l.r0 + (l.r1 - l.r0) * t, rough = Math.min(l.rough, r * 0.42), slack = rough + (l.flute > 0 ? r * 0.3 : 0);
                        if (d > r + slack) continue;
                        if (d > r - slack) {
                            if (l.flute > 0) r *= 1.02 + 0.24 * Math.cos(Math.atan2(az, ax) * l.flute + y * 0.05 + id % 7);
                            if (rough > 0) r += rough * 1.25 * at3(id, (x0 + lx) / l.grain, y / (l.grain * 1.25), (z0 + lz) / l.grain);
                            if (d > r) continue;
                        }
                        byte was = edit.out.at(lx, y, lz);
                        if (l.block == TITAN_BONE) {
                            byte bone = bone(x0 + lx, y, z0 + lz, y - ground, d / r);
                            if (bone != ERASE) edit.set(lx, y, lz, bone);
                        } else if (l.block == ERASE && embed > 0) {
                            // El hueco de un craneo no vacia el monte en el que esta metido
                            if (was >= TITAN_BONE) edit.set(lx, y, lz, y > ground ? AIR : ROCK);
                        } else if (l.block == ERASE) {
                            if (was != ROCK) edit.set(lx, y, lz, AIR);
                        } else if (!leaf || was == ROCK || was == AIR) {
                            edit.set(lx, y, lz, tone(l.block, x0 + lx, y, z0 + lz));
                        }
                    }
                }
            }
        }
    }

    /**
     * El hueso de un titan: colosal por dentro, agrietado y amarillento por fuera, fosilizado donde lo cubrio la
     * tierra, con piedra y musgo pegados y mordiscos de la erosion.
     */
    private byte bone(int x, int y, int z, int over, double out) {
        double grain = at3(id + 5, x / 5.5, y / 8.0, z / 5.5);
        if (pits > 0 && out > 0.62 && at3(id + 6, x / 4.2, y / 4.2, z / 4.2) > 0.62 - 0.5 * pits) return ERASE;
        if (over < 9 && at3(id + 7, x / 4.0, y / 3.0, z / 4.0) > 0.2 + over * 0.035) return over > 0 && (mix(id, x + y * 57, z) >>> 6 & 3) == 0 ? COBBLE : SOLID;
        if (over < 4 || grain < -0.24 - 0.01 * Math.max(0, over - 14)) return FOSSIL_BONE;
        return grain > 0.1 ? OLD_BONE : TITAN_BONE;
    }

    /** Vetas: la corteza y el hueso no son de un solo color. */
    private byte tone(byte block, int x, int y, int z) {
        if (block == BARK) return at3(id + 5, x / 2.6, y / 15.0, z / 2.6) > 0.16 ? BARK_DARK : BARK;
        if (block == DRAGON) return at3(id + 5, x / 2.4, y / 11.0, z / 2.4) > 0.26 ? DRAGON_RED : DRAGON;
        if (block == BONE) return (mix(id, x + y * 57, z) >>> 7 & 7) == 0 ? CALCITE : BONE;
        return block;
    }
}
