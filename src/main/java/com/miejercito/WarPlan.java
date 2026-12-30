package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * La guardia de una ciudad se reparte el trabajo contra un invasor: unos se le echan encima, otros
 * corren a cerrar las puertas mas cercanas y el resto lo rodea, adelantandose a por donde huye.
 * Cada segundo se rehace el reparto.
 */
final class WarPlan {
    private record Key(UUID nation, UUID player, BlockPos city) {}

    private static final class Plan {
        long built = -1000L;
        Vec3 seen, motion = Vec3.ZERO;
        final Map<UUID, Vec3> posts = new HashMap<>();
    }

    /** Uno por mundo cargado: al cerrarlo se olvida solo. */
    private static final Map<ServerLevel, Map<Key, Plan>> PLANS = new WeakHashMap<>();

    /** Los que se lanzan directos, los que van a cada puerta y el radio del cerco. */
    private static final int STRIKERS = 4, PER_GATE = 4;
    private static final double CIRCLE = 6.0D, BOWS = 14.0D, CLOSE = 7.0D;

    private WarPlan() {}

    /** Donde tiene que colocarse ese soldado; null si le toca ir directo a por el invasor. */
    @Nullable
    static Vec3 post(SoldierEntity soldier, Player enemy) {
        BlockPos city = soldier.city();
        if (city == null || !(soldier.level() instanceof ServerLevel level) || soldier.nation() == null) return null;
        Plan plan = PLANS.computeIfAbsent(level, l -> new HashMap<>())
                .computeIfAbsent(new Key(soldier.nation(), enemy.getUUID(), city), k -> new Plan());
        long now = level.getGameTime();
        if (now - plan.built >= 20L) {
            if (plan.seen != null && now - plan.built <= 40L) {
                plan.motion = enemy.position().subtract(plan.seen).scale(1.0D / (now - plan.built));
            } else {
                plan.motion = Vec3.ZERO;
            }
            plan.seen = enemy.position();
            plan.built = now;
            assign(level, plan, soldier, enemy);
        }
        return plan.posts.get(soldier.getUUID());
    }

    private static void assign(ServerLevel level, Plan plan, SoldierEntity any, Player enemy) {
        plan.posts.clear();
        BlockPos city = any.city();
        int radius = any.cityRadius();
        List<SoldierEntity> hunters = level.getEntitiesOfClass(SoldierEntity.class,
                new AABB(city).inflate(radius + 56.0D, 64.0D, radius + 56.0D),
                s -> s.isAlive() && any.nation().equals(s.nation()) && s.getTarget() == enemy);
        hunters.sort(Comparator.comparingDouble(s -> s.distanceToSqr(enemy)));

        List<SoldierEntity> foot = new ArrayList<>(), bows = new ArrayList<>();
        for (SoldierEntity s : hunters) (s.isRanged() ? bows : foot).add(s);
        // Los primeros van a por el
        for (int i = 0; i < STRIKERS && !foot.isEmpty(); i++) foot.remove(0);

        // Las dos puertas que le quedan mas a mano, si todavia esta dentro
        double dx = enemy.getX() - city.getX(), dz = enemy.getZ() - city.getZ();
        if (dx * dx + dz * dz < (double) radius * radius) {
            List<int[]> gates = new ArrayList<>(List.of(new int[] {0, -1}, new int[] {1, 0}, new int[] {0, 1},
                    new int[] {-1, 0}));
            Vec3 ahead = enemy.position().add(plan.motion.scale(40.0D));
            gates.sort(Comparator.comparingDouble(g -> ahead.distanceToSqr(city.getX() + g[0] * radius,
                    ahead.y, city.getZ() + g[1] * radius)));
            for (int[] gate : gates.subList(0, 2)) {
                Vec3 door = new Vec3(city.getX() + 0.5D + gate[0] * (radius - 2), city.getY() + 1,
                        city.getZ() + 0.5D + gate[1] * (radius - 2));
                // Como mucho un tercio de los que quedan a cada puerta: el cerco no puede quedarse vacio
                int send = Math.min(PER_GATE, (foot.size() + 2) / 3);
                foot.sort(Comparator.comparingDouble(s -> s.distanceToSqr(door)));
                for (int i = 0; i < send && !foot.isEmpty(); i++) {
                    SoldierEntity guard = foot.remove(0);
                    double side = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 1.5D;
                    plan.posts.put(guard.getUUID(), door.add(gate[1] != 0 ? side : 0.0D, 0.0D, gate[0] != 0 ? side : 0.0D));
                }
            }
        }

        // El resto lo rodea, apuntando a donde va a estar dentro de un segundo
        Vec3 centre = enemy.position().add(plan.motion.x * 20.0D, 0.0D, plan.motion.z * 20.0D);
        ring(level, plan, foot, enemy, centre, CIRCLE);
        ring(level, plan, bows, enemy, centre, BOWS);
    }

    /** Reparte a esos soldados en circulo, cada uno por el lado por el que ya viene. */
    private static void ring(ServerLevel level, Plan plan, List<SoldierEntity> group, Player enemy, Vec3 centre,
                             double radius) {
        if (group.isEmpty()) return;
        group.sort(Comparator.comparingDouble(s -> Math.atan2(s.getZ() - centre.z, s.getX() - centre.x)));
        double first = Math.atan2(group.get(0).getZ() - centre.z, group.get(0).getX() - centre.x);
        for (int i = 0; i < group.size(); i++) {
            SoldierEntity guard = group.get(i);
            // Ya encima de el: a pelear
            if (guard.distanceToSqr(enemy) < CLOSE * CLOSE) continue;
            double angle = first + Math.PI * 2.0D * i / group.size();
            Vec3 spot = ground(level, centre.x + Math.cos(angle) * radius, enemy.getY(),
                    centre.z + Math.sin(angle) * radius);
            if (spot != null) plan.posts.put(guard.getUUID(), spot);
        }
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    @Nullable
    private static Vec3 ground(ServerLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // El suelo mas alto en el que se puede estar de pie, sin subirse a los tejados
        for (int dy = 1; dy >= -10; dy--) {
            pos.set(x, y + dy, z);
            if (!solid(level, pos) && !solid(level, pos.above()) && solid(level, pos.below())) {
                return new Vec3(x, pos.getY(), z);
            }
        }
        return null;
    }
}
