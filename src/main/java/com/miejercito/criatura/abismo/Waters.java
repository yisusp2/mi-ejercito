package com.miejercito.criatura.abismo;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Lo que el animal nota del terreno: cuanta agua libre hay en una direccion y por donde cabe. */
public final class Waters {
    private Waters() {}

    /** Medio ancho del cuerpo con las aletas recogidas. */
    static final double GIRTH = 3.6;
    private static final int STEP = 3;

    static boolean open(Level level, BlockPos.MutableBlockPos at, double x, double y, double z) {
        at.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        return level.hasChunk(at.getX() >> 4, at.getZ() >> 4) && level.getFluidState(at).is(FluidTags.WATER);
    }

    /** Hay sitio para el cuerpo alrededor de ese punto: el centro y cuatro puntos en cruz. */
    static boolean fits(Level level, BlockPos.MutableBlockPos at, Vec3 p, Vec3 dir, double girth) {
        if (!open(level, at, p.x, p.y, p.z)) return false;
        double flat = Math.max(1e-3, dir.horizontalDistance()), sx = -dir.z / flat * girth, sz = dir.x / flat * girth;
        return open(level, at, p.x + sx, p.y, p.z + sz) && open(level, at, p.x - sx, p.y, p.z - sz)
                && open(level, at, p.x, p.y + girth, p.z) && open(level, at, p.x, p.y - girth, p.z);
    }

    /** Bloques que puede avanzar en esa direccion antes de no caber. */
    static double clear(Level level, Vec3 from, Vec3 dir, double max, double girth) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (double d = STEP; d <= max; d += STEP) if (!fits(level, at, from.add(dir.scale(d)), dir, girth)) return d - STEP;
        return max;
    }

    /**
     * Rumbo para ir hacia donde quiere sin meterse en la roca. Si el camino recto esta libre no mira nada mas; si no, prueba rumbos
     * cada vez mas abiertos y se queda con el mejor trato entre espacio y desvio.
     */
    static Vec3 course(Level level, Vec3 from, Vec3 facing, Vec3 wish, double need, double ceiling) {
        if (clear(level, from, wish, need, GIRTH) >= need && from.y + wish.y * need < ceiling) return wish;
        Vec3 side = Math.abs(wish.y) > 0.95 ? new Vec3(1, 0, 0) : wish.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(wish);
        Vec3 best = wish;
        double top = -1e9;
        for (int ring = 0; ring < 5; ring++) {
            double open = Math.toRadians(new double[] {0, 24, 50, 85, 130}[ring]), sin = Math.sin(open), cos = Math.cos(open);
            for (int i = 0; i < (ring == 0 ? 1 : 8); i++) {
                double a = i * Math.PI / 4 + ring * 0.4;
                Vec3 dir = wish.scale(cos).add(side.scale(sin * Math.cos(a))).add(up.scale(sin * Math.sin(a)));
                if (Math.abs(dir.y) > 0.9) continue;
                double free = clear(level, from, dir, need, GIRTH);
                double score = free / need * 2.2 + dir.dot(wish) + 0.35 * dir.dot(facing) - (from.y + dir.y * need > ceiling ? 1.5 : 0);
                if (free < 15) score -= (15 - free) * 0.14;
                if (score > top) {
                    top = score;
                    best = dir;
                }
            }
            // Con un desvio pequenio que deje paso de sobra basta
            if (ring > 0 && ring < 4 && top > 2.2 + cos * 1.1) break;
        }
        return best;
    }

    /** Espacio para vivir: un hueco redondo ancho y, a lo largo, sitio para nadar en los dos sentidos. */
    static boolean roomy(Level level, Vec3 p) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            if (!open(level, at, p.x + Math.cos(a) * 9, p.y, p.z + Math.sin(a) * 9)) return false;
        }
        if (!open(level, at, p.x, p.y + 7, p.z) || !open(level, at, p.x, p.y - 7, p.z)) return false;
        for (int i = 0; i < 4; i++) {
            Vec3 dir = new Vec3(Math.cos(i * Math.PI / 4), 0, Math.sin(i * Math.PI / 4));
            if (clear(level, p, dir, 30, 5) >= 30 && clear(level, p, dir.scale(-1), 24, 5) >= 24) return true;
        }
        return false;
    }
}
