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
 * Lo que la guardia de una ciudad sabe de un invasor y como se reparte contra el. Solo cuenta lo que
 * alguien ha visto: mientras lo tienen a la vista unos se le echan encima, otros cierran las puertas y
 * el resto lo rodea; si lo pierden, van a donde se le vio y baten los alrededores.
 */
final class WarPlan {
    private record Key(UUID nation, UUID player, BlockPos city) {}

    private static final class Plan {
        long built = -1000L, seenAt;
        Vec3 seen, motion = Vec3.ZERO;
        final Map<UUID, Vec3> posts = new HashMap<>();
    }

    /** Uno por mundo cargado: al cerrarlo se olvida solo. */
    private static final Map<ServerLevel, Map<Key, Plan>> PLANS = new WeakHashMap<>();

    /** Cuanto se sigue buscando a quien nadie ve. */
    private static final long MEMORY = 90 * 20;
    /** Los que se lanzan directos, los que van a cada puerta y el radio del cerco. */
    private static final int STRIKERS = 4, PER_GATE = 4;
    private static final double CIRCLE = 6.0D, CLOSE = 7.0D;

    private WarPlan() {}

    @Nullable
    private static Plan plan(SoldierEntity soldier, Player enemy, boolean create) {
        BlockPos city = soldier.city();
        if (city == null || !(soldier.level() instanceof ServerLevel level) || soldier.nation() == null) return null;
        Key key = new Key(soldier.nation(), enemy.getUUID(), city);
        if (create) return PLANS.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(key, k -> new Plan());
        Map<Key, Plan> plans = PLANS.get(level);
        return plans == null ? null : plans.get(key);
    }

    /** Alguien lo ha visto (o ha recibido un golpe suyo): se avisa a todos. */
    static void report(SoldierEntity soldier, Player enemy) {
        Plan plan = plan(soldier, enemy, true);
        if (plan == null) return;
        long now = soldier.level().getGameTime(), since = now - plan.seenAt;
        if (plan.seen != null && since < 5L) return;
        boolean lost = plan.seen == null || since > 40L;
        plan.motion = lost ? Vec3.ZERO : enemy.position().subtract(plan.seen).scale(1.0D / since);
        plan.seen = enemy.position();
        plan.seenAt = now;
        // Recien reencontrado: el reparto se rehace ya
        if (lost) plan.built = -1000L;
    }

    /** La alarma sigue mientras no haya pasado demasiado desde la ultima vez que se le vio. */
    static boolean active(SoldierEntity soldier, Player enemy) {
        Plan plan = plan(soldier, enemy, false);
        return plan != null && plan.seen != null && soldier.level().getGameTime() - plan.seenAt < MEMORY;
    }

    /** Donde se le vio por ultima vez; no tiene por que ser donde esta. */
    @Nullable
    static Vec3 lastSeen(SoldierEntity soldier, Player enemy) {
        Plan plan = plan(soldier, enemy, false);
        return plan == null ? null : plan.seen;
    }

    /** Donde tiene que ir ese soldado; null si le toca ir directo a por el invasor. */
    @Nullable
    static Vec3 post(SoldierEntity soldier, Player enemy) {
        Plan plan = plan(soldier, enemy, false);
        if (plan == null || plan.seen == null) return null;
        ServerLevel level = (ServerLevel) soldier.level();
        long now = level.getGameTime();
        if (now - plan.built >= 20L) {
            plan.built = now;
            assign(level, plan, soldier, enemy.getUUID());
        }
        return plan.posts.get(soldier.getUUID());
    }

    private static void assign(ServerLevel level, Plan plan, SoldierEntity any, UUID enemy) {
        plan.posts.clear();
        BlockPos city = any.city();
        int radius = any.cityRadius();
        long elapsed = level.getGameTime() - plan.seenAt;
        boolean lost = elapsed > 40L;
        Vec3 known = plan.seen;
        List<SoldierEntity> foot = new ArrayList<>(level.getEntitiesOfClass(SoldierEntity.class,
                new AABB(city).inflate(radius + 56.0D, 64.0D, radius + 56.0D),
                s -> s.isAlive() && any.nation().equals(s.nation()) && enemy.equals(s.alert)
                        // Los de la muralla miran desde arriba; los arqueros eligen ellos su puesto
                        && (lost ? !s.onWall() : !s.isRanged())));
        foot.sort(Comparator.comparingDouble(s -> s.distanceToSqr(known)));

        // Los primeros van a por el (o a donde se le vio, a mirar)
        for (int i = 0; i < STRIKERS && !foot.isEmpty(); i++) {
            SoldierEntity first = foot.remove(0);
            if (lost && elapsed < 200L) plan.posts.put(first.getUUID(), known.add((i % 2) * 2 - 1, 0, (i / 2) * 2 - 1));
            else if (lost) foot.add(first);
        }

        // Las dos puertas que le quedan mas a mano, si todavia estaba dentro
        double dx = known.x - city.getX(), dz = known.z - city.getZ();
        if (dx * dx + dz * dz < (double) radius * radius && elapsed < 600L) {
            List<int[]> gates = new ArrayList<>(List.of(new int[] {0, -1}, new int[] {1, 0}, new int[] {0, 1},
                    new int[] {-1, 0}));
            Vec3 ahead = known.add(plan.motion.scale(40.0D));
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

        // Si esta subido a algo, se le cerca desde la calle y con mas holgura
        boolean high = known.y > city.getY() + 5;
        double street = high ? city.getY() + 2 : known.y;
        if (lost) {
            search(level, plan, foot, city, radius, street, elapsed);
        } else {
            // Se le rodea apuntando a donde va a estar dentro de un segundo
            Vec3 centre = known.add(plan.motion.x * 20.0D, 0.0D, plan.motion.z * 20.0D);
            ring(level, plan, foot, known, centre, street, high ? CIRCLE + 3.0D : CIRCLE);
        }
    }

    /** Reparte a esos soldados en circulo, cada uno por el lado por el que ya viene. */
    private static void ring(ServerLevel level, Plan plan, List<SoldierEntity> group, Vec3 known, Vec3 centre,
                             double street, double radius) {
        if (group.isEmpty()) return;
        group.sort(Comparator.comparingDouble(s -> Math.atan2(s.getZ() - centre.z, s.getX() - centre.x)));
        double first = Math.atan2(group.get(0).getZ() - centre.z, group.get(0).getX() - centre.x);
        for (int i = 0; i < group.size(); i++) {
            SoldierEntity guard = group.get(i);
            // Ya encima de el: a pelear
            if (guard.distanceToSqr(known) < CLOSE * CLOSE && Math.abs(guard.getY() - known.y) < 3.0D) continue;
            double angle = first + Math.PI * 2.0D * i / group.size();
            Vec3 spot = ground(level, centre.x + Math.cos(angle) * radius, street,
                    centre.z + Math.sin(angle) * radius);
            if (spot != null) plan.posts.put(guard.getUUID(), spot);
        }
    }

    /** La batida: cada uno mira en un sitio distinto, cada vez mas lejos de donde se perdio el rastro. */
    private static void search(ServerLevel level, Plan plan, List<SoldierEntity> group, BlockPos city, int radius,
                               double street, long elapsed) {
        // Hacia donde iba
        Vec3 centre = plan.seen.add(plan.motion.x * 40.0D, 0.0D, plan.motion.z * 40.0D);
        double reach = radius + 30.0D;
        long turn = elapsed / 120L;
        for (SoldierEntity guard : group) {
            int id = guard.getId();
            double angle = id * 2.39996D + turn * 1.7D;
            double far = 4.0D + Math.min(turn, 7L) * 4.0D + Math.floorMod(id, 4) * 3.0D;
            double x = Math.max(city.getX() - reach, Math.min(city.getX() + reach, centre.x + Math.cos(angle) * far));
            double z = Math.max(city.getZ() - reach, Math.min(city.getZ() + reach, centre.z + Math.sin(angle) * far));
            Vec3 spot = ground(level, x, street, z);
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
