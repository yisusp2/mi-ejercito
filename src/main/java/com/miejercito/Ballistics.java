package com.miejercito;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * La trayectoria real de una flecha: con que direccion hay que soltarla para que llegue, y si por
 * el camino choca con algun bloque. Asi no se dispara contra la propia almena ni contra el techo.
 */
final class Ballistics {
    private Ballistics() {}

    /** Lo que pierde una flecha en cada tick. */
    private static final double DRAG = 0.99D, GRAVITY = 0.05D;

    /**
     * Direccion de tiro desde {@code from} para alcanzar al objetivo con esa velocidad, probando
     * pecho, cabeza y piernas; null si todo esta tapado o no se llega.
     *
     * @param motion lo que se mueve el objetivo por tick, para adelantarse a el
     */
    @Nullable
    static Vec3 aim(Level level, LivingEntity shooter, Vec3 from, LivingEntity target, Vec3 motion, double speed) {
        double height = target.getBbHeight();
        double flight = Math.min(30.0D, from.distanceTo(target.position()) / speed);
        Vec3 lead = new Vec3(motion.x * flight, 0.0D, motion.z * flight);
        for (double part : new double[] {0.55D, 0.9D, 0.2D}) {
            Vec3 point = target.position().add(0.0D, height * part, 0.0D);
            Vec3 shot = lead.lengthSqr() > 0.04D ? solve(level, shooter, from, point.add(lead), speed) : null;
            if (shot == null) shot = solve(level, shooter, from, point, speed);
            if (shot != null) return shot;
        }
        // Si solo asoma un hombro tras una esquina, tambien vale
        Vec3 across = new Vec3(from.z - target.getZ(), 0.0D, target.getX() - from.x).normalize()
                .scale(target.getBbWidth() * 0.45D);
        for (int side : new int[] {-1, 1}) {
            Vec3 point = target.position().add(0.0D, height * 0.7D, 0.0D).add(across.scale(side));
            Vec3 shot = solve(level, shooter, from, point, speed);
            if (shot != null) return shot;
        }
        return null;
    }

    @Nullable
    private static Vec3 solve(Level level, LivingEntity shooter, Vec3 from, Vec3 to, double speed) {
        double flat = Math.hypot(to.x - from.x, to.z - from.z);
        double raise = 0.0D;
        List<Vec3> path = new ArrayList<>();
        // Se corrige la punteria hasta que la flecha pase por el punto buscado
        for (int tries = 0; tries < 8; tries++) {
            Vec3 direction = to.add(0.0D, raise, 0.0D).subtract(from).normalize();
            Vec3 motion = direction.scale(speed), at = from;
            double miss = Double.NaN;
            path.clear();
            path.add(at);
            for (int tick = 0; tick < 100; tick++) {
                Vec3 next = at.add(motion);
                double gone = Math.hypot(next.x - from.x, next.z - from.z);
                if (gone >= flat) {
                    double before = Math.hypot(at.x - from.x, at.z - from.z);
                    double part = gone - before < 1.0E-6D ? 1.0D : (flat - before) / (gone - before);
                    Vec3 end = at.lerp(next, part);
                    path.add(end);
                    miss = to.y - end.y;
                    break;
                }
                path.add(next);
                at = next;
                motion = motion.scale(DRAG).add(0.0D, -GRAVITY, 0.0D);
            }
            if (Double.isNaN(miss)) return null;
            if (Math.abs(miss) < 0.15D) return clear(level, shooter, path) ? direction : null;
            raise += miss;
        }
        return null;
    }

    private static boolean clear(Level level, LivingEntity shooter, List<Vec3> path) {
        for (int i = 1; i < path.size(); i++) {
            if (level.clip(new ClipContext(path.get(i - 1), path.get(i), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, shooter)).getType() != HitResult.Type.MISS) return false;
        }
        return true;
    }
}
