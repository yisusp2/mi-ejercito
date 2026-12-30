package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Puestos de tiro: en alto, lejos del objetivo y sin estorbarse unos arqueros a otros. */
final class Perch {
    /** Separacion minima entre dos puestos. */
    private static final double APART = 4.0D;

    private record Spot(BlockPos pos, double score) {}

    private Perch() {}

    static double flat(BlockPos a, LivingEntity b) {
        return Math.hypot(a.getX() + 0.5D - b.getX(), a.getZ() + 0.5D - b.getZ());
    }

    /** Cuanto vale un puesto: la altura es lo que mas pesa, luego la distancia; andar resta. */
    static double score(SoldierEntity soldier, LivingEntity target, BlockPos pos) {
        double high = Math.max(-4.0D, Math.min(12.0D, pos.getY() - target.getY()));
        double far = flat(pos, target);
        double distance = far <= 34.0D ? far * 0.6D : 20.4D - (far - 34.0D) * 1.5D;
        return high * 2.5D + distance - 0.25D * Math.sqrt(pos.distSqr(soldier.blockPosition()));
    }

    /** Que no haya otro arquero ahi ni lo haya pedido antes. */
    static boolean free(SoldierEntity soldier, BlockPos pos) {
        Vec3 centre = Vec3.atBottomCenterOf(pos);
        for (SoldierEntity other : soldier.level().getEntitiesOfClass(SoldierEntity.class,
                new AABB(pos).inflate(40.0D, 16.0D, 40.0D), o -> o != soldier && o.isAlive() && o.isRanged())) {
            // Si los dos quieren lo mismo, cede el ultimo en llegar al mundo
            if (other.perch != null) {
                if (other.getId() < soldier.getId() && other.perch.distSqr(pos) < APART * APART) return false;
            } else if (other.position().distanceToSqr(centre) < APART * APART) {
                return false;
            }
        }
        return true;
    }

    /**
     * El mejor puesto desde el que hay tiro y al que se puede llegar andando.
     *
     * @param wall si es un centinela que sigue en su adarve: no se baja de el
     */
    @Nullable
    static BlockPos find(SoldierEntity soldier, LivingEntity target, boolean wall) {
        var random = soldier.getRandom();
        BlockPos from = soldier.blockPosition(), at = target.blockPosition(), post = soldier.getGuardPos();
        // Los del ejercito propio no se van lejos de donde estan
        boolean guard = soldier.nation() != null;
        double nearest = 9.0D, farthest = soldier.attackRange() - 4.0D;
        List<BlockPos> found = new ArrayList<>();
        if (SoldierGoals.walkable(soldier, from)) found.add(from);
        for (int i = 0; i < 48; i++) {
            if (wall) {
                BlockPos pos = new BlockPos(from.getX() + random.nextInt(33) - 16, post.getY(),
                        from.getZ() + random.nextInt(33) - 16);
                if (pos.distSqr(post) < 22 * 22 && SoldierGoals.walkable(soldier, pos)) found.add(pos);
                continue;
            }
            int x, z;
            if (i % 2 == 0 || !guard) {
                int reach = guard ? 14 : 10;
                x = from.getX() + random.nextInt(reach * 2 + 1) - reach;
                z = from.getZ() + random.nextInt(reach * 2 + 1) - reach;
            } else {
                // Alrededor del objetivo, por el lado en el que ya esta
                double angle = Math.atan2(from.getZ() - at.getZ(), from.getX() - at.getX())
                        + (random.nextDouble() - 0.5D) * 3.2D;
                double far = 14.0D + random.nextDouble() * 20.0D;
                x = at.getX() + (int) Math.round(Math.cos(angle) * far);
                z = at.getZ() + (int) Math.round(Math.sin(angle) * far);
            }
            // Los dos suelos mas altos de esa columna
            int floors = 0, low = Math.min(at.getY(), from.getY()) - 4;
            for (int y = Math.max(at.getY(), from.getY()) + 12; y >= low && floors < 2; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (SoldierGoals.walkable(soldier, pos)) {
                    found.add(pos);
                    floors++;
                }
            }
        }
        List<Spot> spots = new ArrayList<>();
        for (BlockPos pos : found) {
            double far = flat(pos, target);
            if (far >= nearest && far <= farthest) spots.add(new Spot(pos, score(soldier, target, pos)));
        }
        spots.sort(Comparator.comparingDouble(Spot::score).reversed());
        int shots = 0, paths = 0;
        // Fallos por altura: una azotea sin tiro no debe gastar todos los intentos
        Map<Integer, Integer> blind = new HashMap<>();
        for (Spot spot : spots) {
            BlockPos pos = spot.pos();
            if (blind.getOrDefault(pos.getY(), 0) >= 8 || !free(soldier, pos)) continue;
            if (++shots > 32) break;
            Vec3 eye = new Vec3(pos.getX() + 0.5D, pos.getY() + soldier.getEyeHeight(), pos.getZ() + 0.5D);
            if (soldier.aim(target, eye, Vec3.ZERO) == null) {
                blind.merge(pos.getY(), 1, Integer::sum);
                continue;
            }
            if (pos.equals(from)) return pos;
            Path path = SoldierGoals.longPath(soldier, pos);
            if (path != null && path.canReach()) return pos;
            if (++paths >= 4) break;
        }
        return null;
    }
}
