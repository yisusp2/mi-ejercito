package com.miejercito.criatura;

import com.miejercito.ModWorld;
import com.miejercito.criatura.MountainBeast.Mood;
import com.miejercito.criatura.anim.Act;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/** Conducta de los depredadores de la montania. Cada objetivo fija el animo, y el cliente saca de el la postura. */
final class BeastGoals {
    private BeastGoals() {}

    static final double TERRITORY = 11, SIGHT = 22, TOO_CLOSE = 6;
    /** Hasta donde se aleja de su sitio persiguiendo. */
    static final double LEASH = 60;

    private abstract static class Base extends Goal {
        final MountainBeast beast;

        Base(MountainBeast beast, Flag... flags) {
            this.beast = beast;
            if (flags.length > 0) setFlags(EnumSet.of(flags[0], flags));
        }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        boolean busy() { return beast.committed(); }

        void face(LivingEntity target, float speed) {
            beast.getLookControl().setLookAt(target, 40, 30);
            turn(target.getX() - beast.getX(), target.getZ() - beast.getZ(), speed);
        }

        void turn(double dx, double dz, float speed) {
            float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
            float yaw = beast.getYRot() + Mth.clamp(Mth.wrapDegrees(want - beast.getYRot()), -speed, speed);
            beast.setYRot(yaw);
            beast.yBodyRot = yaw;
        }
    }

    /** Un punto al azar de la superficie, no mas de diez bloques por encima o por debajo. */
    @Nullable
    private static BlockPos surface(MountainBeast beast, int far) {
        BlockPos p = beast.blockPosition().offset(beast.getRandom().nextInt(far * 2 + 1) - far, 0, beast.getRandom().nextInt(far * 2 + 1) - far);
        if (!beast.level().isLoaded(p)) return null;
        p = beast.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
        return Math.abs(p.getY() - beast.getY()) > 10 ? null : p;
    }

    /** Pelea: persigue, embiste de lejos, muerde o da zarpazos de cerca, y siempre descansa entre golpe y golpe. */
    static final class Fight extends Base {
        private int pause, repath, chase, landed, stuck;
        private Vec3 heading = Vec3.ZERO;

        Fight(MountainBeast beast) { super(beast, Flag.MOVE, Flag.LOOK, Flag.JUMP); }

        @Override
        public boolean canUse() {
            LivingEntity target = beast.getTarget();
            return target != null && target.isAlive() && beast.canAttack(target);
        }

        @Override
        public boolean canContinueToUse() { return busy() || canUse(); }

        @Override
        public boolean isInterruptable() { return !busy(); }

        @Override
        public void start() {
            pause = 6;
            repath = chase = landed = stuck = 0;
            beast.setMood(Mood.CHASING);
            beast.setAggressive(true);
        }

        @Override
        public void stop() {
            beast.getNavigation().stop();
            beast.setAggressive(false);
            beast.setMood(Mood.EXPLORING);
        }

        @Override
        public void tick() {
            LivingEntity target = beast.getTarget();
            Act act = beast.getAct();
            if (act == Act.CHARGE) {
                charge();
                return;
            }
            if (busy()) {
                strike(act, target);
                return;
            }
            if (target == null) return;
            chase++;
            double far = beast.distanceTo(target), gap = far - (beast.getBbWidth() + target.getBbWidth()) / 2;
            beast.setMood(gap < 5 ? Mood.FIGHTING : Mood.CHASING);
            // No persigue para siempre: se cansa, o ve que se aleja demasiado de lo suyo
            boolean away = !beast.blockPosition().closerThan(beast.home(), LEASH);
            if (chase > 500 || far > 40 || away && chase > 60 || stuck > 6) {
                beast.setTarget(null);
                beast.calm = 260;
                beast.play(Act.HORNS);
                return;
            }
            if (pause > 0) {
                pause--;
                beast.getNavigation().stop();
                face(target, 9);
                return;
            }
            boolean sees = beast.hasLineOfSight(target);
            double dy = target.getY() - beast.getY();
            if (gap < 1.25 && Math.abs(dy) < 2.2 && sees) {
                beast.getNavigation().stop();
                face(target, 30);
                boolean left = beast.getRandom().nextBoolean();
                beast.play(beast.getRandom().nextInt(5) < 2 ? Act.BITE : left ? Act.SWIPE_LEFT : Act.SWIPE_RIGHT);
                chase = Math.max(0, chase - 80);
                return;
            }
            if (beast.chargePause == 0 && far > 5 && far < 15 && Math.abs(dy) < 2.5 && sees && beast.onGround() && clear(target)) {
                beast.getNavigation().stop();
                beast.play(Act.BRACE);
                return;
            }
            beast.getLookControl().setLookAt(target, 30, 30);
            if (--repath <= 0) {
                repath = 6 + beast.getRandom().nextInt(6) + (far > 16 ? 8 : 0);
                boolean found = beast.getNavigation().moveTo(target, 1.32);
                stuck = found && beast.getNavigation().getPath() != null && (beast.getNavigation().getPath().canReach() || far > 6) ? 0 : stuck + 1;
            }
        }

        /** Mientras dura un golpe el cuerpo obedece al gesto. */
        private void strike(Act act, @Nullable LivingEntity target) {
            int time = beast.getActTime();
            beast.getNavigation().stop();
            boolean aiming = act == Act.BRACE || act.hit > 0 && time <= act.hit;
            if (target != null && aiming) face(target, act == Act.BRACE ? 7 : 14);
            if (act == Act.BRACE && time >= act.length() - 1) {
                Vec3 to = target == null ? Vec3.directionFromRotation(0, beast.getYRot())
                        : target.position().add(target.getDeltaMovement().multiply(5, 0, 5)).subtract(beast.position());
                heading = to.multiply(1, 0, 1).normalize();
                beast.chargePause = 150 + beast.getRandom().nextInt(90);
                beast.play(Act.CHARGE);
                return;
            }
            if (act == Act.BITE && time == 5 || (act == Act.SWIPE_LEFT || act == Act.SWIPE_RIGHT) && time == 7) lunge(0.24, target);
            if (act == Act.BACKSTEP && time == 3 && target != null) {
                Vec3 back = beast.position().subtract(target.position()).multiply(1, 0, 1).normalize();
                if (!beast.cliffAhead(back, 2.6)) beast.setDeltaMovement(back.x * 0.5, 0.24, back.z * 0.5);
            }
            if (time >= act.length() - 1) recover(act);
        }

        private void lunge(double push, @Nullable LivingEntity target) {
            Vec3 look = Vec3.directionFromRotation(0, beast.yBodyRot);
            if (target != null && beast.onGround() && !beast.cliffAhead(look, 1.6)) beast.setDeltaMovement(beast.getDeltaMovement().add(look.scale(push)));
        }

        /** Pausa despues de cada golpe; tras dos o tres seguidos, a veces se aparta para coger carrerilla. */
        private void recover(Act act) {
            switch (act) {
                case GORE, SKID -> pause = 16 + beast.getRandom().nextInt(10);
                case BACKSTEP -> {
                    pause = 4;
                    beast.chargePause = Math.min(beast.chargePause, 20);
                }
                default -> {
                    pause = 13 + beast.getRandom().nextInt(12);
                    if (++landed >= 2 && beast.getRandom().nextInt(3) == 0) {
                        landed = 0;
                        beast.play(Act.BACKSTEP);
                    }
                }
            }
        }

        private void charge() {
            int time = beast.getActTime();
            turn(heading.x, heading.z, 25);
            Vec3 v = beast.getDeltaMovement();
            double speed = Math.min(0.46, 0.18 + time * 0.05);
            if (beast.cliffAhead(heading, 1.9) || time > 34) {
                end(Act.SKID);
                return;
            }
            if (beast.horizontalCollision && time > 3) {
                // Se ha estampado contra la roca: queda aturdido un momento
                beast.playSound(Creatures.IMPACT.get(), 1.3F, 0.85F);
                end(Act.SKID);
                pause = 30;
                return;
            }
            beast.setDeltaMovement(heading.x * speed, v.y, heading.z * speed);
            beast.hasImpulse = true;
            AABB front = beast.getBoundingBox().move(heading.scale(0.7)).inflate(0.35, 0.2, 0.35);
            if (!beast.level().getEntitiesOfClass(LivingEntity.class, front, beast::canAttack).isEmpty()) end(Act.GORE);
        }

        private void end(Act act) {
            beast.play(act);
            beast.setDeltaMovement(beast.getDeltaMovement().multiply(0.45, 1, 0.45));
        }

        /** Terreno practicable en linea recta: sin muros ni cortados por medio. */
        private boolean clear(LivingEntity target) {
            Vec3 a = beast.position(), b = target.position();
            int steps = (int) (a.distanceTo(b) * 1.5);
            double y = a.y;
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int i = 1; i < steps; i++) {
                double t = i / (double) steps;
                int x = Mth.floor(Mth.lerp(t, a.x, b.x)), z = Mth.floor(Mth.lerp(t, a.z, b.z)), floor = Mth.floor(y + 0.01), d = 2;
                while (d >= -3 && !beast.level().getBlockState(at.set(x, floor + d - 1, z)).blocksMotion()) d--;
                if (d > 1 || d < -2) return false;
                y = floor + d;
            }
            return true;
        }
    }

    /** Alguien se acerca: levanta la cabeza, grunie, ruge si entra en lo suyo, y solo ataca si no hace caso. */
    static final class Warn extends Base {
        @Nullable
        private LivingEntity intruder;
        private int time, inside, lost;
        private boolean roared;

        Warn(MountainBeast beast) { super(beast, Flag.MOVE, Flag.LOOK, Flag.JUMP); }

        @Override
        public boolean canUse() {
            if (beast.getTarget() != null || beast.calm > 0 || beast.getRandom().nextInt(4) != 0) return false;
            intruder = null;
            double best = SIGHT * SIGHT;
            for (LivingEntity e : beast.level().getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(SIGHT, 12, SIGHT),
                    e -> beast.rules().intruder(e) && beast.canAttack(e))) {
                double d = beast.distanceToSqr(e), reach = beast.notice(e, SIGHT);
                if (d < best && d < reach * reach && beast.hasLineOfSight(e)) {
                    best = d;
                    intruder = e;
                }
            }
            return intruder != null;
        }

        @Override
        public boolean canContinueToUse() {
            return beast.getTarget() == null && intruder != null && intruder.isAlive() && beast.canAttack(intruder) && lost < 70;
        }

        @Override
        public void start() {
            time = inside = lost = 0;
            roared = false;
            beast.getNavigation().stop();
            beast.setMood(Mood.ALERT);
            beast.play(Act.ALERT);
        }

        @Override
        public void stop() {
            if (beast.getTarget() == null) {
                beast.setMood(Mood.EXPLORING);
                beast.calm = 30;
            }
            intruder = null;
        }

        @Override
        public void tick() {
            if (intruder == null) return;
            time++;
            double far = beast.distanceTo(intruder);
            boolean sees = beast.hasLineOfSight(intruder);
            lost = far > SIGHT + 3 || !sees ? lost + 1 : 0;
            if (time > 8) face(intruder, 6);
            else beast.getLookControl().setLookAt(intruder, 30, 30);
            if (far < TERRITORY) {
                beast.setMood(Mood.TERRITORIAL);
                inside++;
                if (!roared && time > 12) {
                    roared = true;
                    beast.play(Act.ROAR);
                }
            } else {
                inside = Math.max(0, inside - 1);
                if (roared && inside == 0) {
                    roared = false;
                    beast.setMood(Mood.ALERT);
                }
                if (time % 130 == 100) beast.play(Act.HORNS);
            }
            // Encima de el no avisa dos veces; un poco mas lejos deja tiempo para irse
            boolean ready = roared && beast.getAct() != Act.ROAR;
            if (far < TOO_CLOSE - 2.5 && time > 10 || far < TOO_CLOSE && roared && beast.getActTime() > 28 || ready && inside > 105) beast.setTarget(intruder);
        }
    }

    /** Malherido se retira, y a salvo recupera el aliento. Acorralado, planta cara. */
    static final class Flee extends Base {
        private int time;
        private boolean safe;
        private LivingEntity from;

        Flee(MountainBeast beast) { super(beast, Flag.MOVE, Flag.LOOK, Flag.JUMP); }

        @Override
        public boolean canUse() {
            if (beast.fleePause > 0 || beast.getHealth() > beast.getMaxHealth() * 0.28F || busy()) return false;
            from = beast.getTarget() != null ? beast.getTarget() : beast.getLastHurtByMob();
            return from != null && from.isAlive() && beast.distanceTo(from) < 20 && run();
        }

        private boolean run() {
            for (int i = 0; i < 6; i++) {
                Vec3 to = DefaultRandomPos.getPosAway(beast, 18, 9, from.position());
                if (to != null && from.distanceToSqr(to) > from.distanceToSqr(beast) && beast.getNavigation().moveTo(to.x, to.y, to.z, 1.38)) return true;
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() { return safe ? time < 260 && beast.hurtTime == 0 && beast.getHealth() < beast.getMaxHealth() * 0.65F : time < 220; }

        @Override
        public void start() {
            time = 0;
            safe = false;
            beast.setMood(Mood.FLEEING);
            beast.setTarget(null);
        }

        @Override
        public void stop() {
            beast.fleePause = 1500;
            beast.calm = safe && beast.hurtTime == 0 ? 200 : 0;
            beast.getNavigation().stop();
            beast.setMood(Mood.EXPLORING);
            if (!safe && from != null && beast.canAttack(from) && beast.distanceTo(from) < 10) beast.setTarget(from);
        }

        @Override
        public void tick() {
            time++;
            if (safe) {
                if (time % 60 == 1) beast.play(Act.PANT);
                if (time % 14 == 0) beast.heal(1);
                return;
            }
            boolean away = from == null || !from.isAlive() || beast.distanceTo(from) > 22;
            if (away) {
                safe = true;
                time = 0;
                beast.getNavigation().stop();
                beast.setMood(Mood.RECOVERING);
            } else if (beast.getNavigation().isDone() && !run()) time = 220;
        }
    }

    /** Busca una repisa con vistas y se tumba; de noche, o si le vence el suenio, duerme. */
    static final class Rest extends Base {
        @Nullable
        private BlockPos spot;
        private int time, length, walk, nap;
        @Nullable
        private net.minecraft.world.level.pathfinder.Path route;

        Rest(MountainBeast beast) { super(beast, Flag.MOVE, Flag.LOOK, Flag.JUMP); }

        @Override
        public boolean canUse() {
            if (beast.getTarget() != null || !beast.onGround() || beast.isInWater()) return false;
            boolean now = beast.sleepy;
            if (!now && beast.getRandom().nextInt(beast.level().isNight() ? 260 : 620) != 0) return false;
            beast.sleepy = false;
            route = null;
            spot = now && score(beast.blockPosition()) > 0 ? beast.blockPosition() : lookout();
            return spot != null;
        }

        /** La mejor plataforma de los alrededores a la que se pueda llegar: llana, de roca, alta y con caida cerca. */
        @Nullable
        private BlockPos lookout() {
            java.util.TreeMap<Double, BlockPos> found = new java.util.TreeMap<>(java.util.Comparator.reverseOrder());
            for (int i = 0; i < 28; i++) {
                BlockPos p = surface(beast, 14);
                if (p == null || !p.closerThan(beast.home(), 48)) continue;
                double s = score(p);
                if (s > 0) found.put(s + i * 1e-6, p);
            }
            int tries = 0;
            for (BlockPos p : found.values()) {
                route = beast.getNavigation().createPath(p, 0);
                if (route != null && route.canReach()) return p;
                if (++tries >= 4) break;
            }
            return null;
        }

        private double score(BlockPos p) {
            if (!Creatures.rocky(beast.level(), p) || !beast.level().getFluidState(p).isEmpty()) return 0;
            int drop = 0;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                if (Math.abs(height(p, x, z) - p.getY()) > (x == 0 || z == 0 ? 0 : 1)) return 0;
            }
            for (int[] d : new int[][]{{5, 0}, {-5, 0}, {0, 5}, {0, -5}}) drop = Math.max(drop, p.getY() - height(p, d[0], d[1]));
            return 4 + Math.min(12, drop) + Mth.clamp((p.getY() - beast.getY()) * 0.6, -4, 6);
        }

        private int height(BlockPos p, int dx, int dz) {
            return beast.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX() + dx, p.getZ() + dz);
        }

        @Override
        public boolean canContinueToUse() { return spot != null && beast.getTarget() == null && time < length && beast.hurtTime == 0 && !beast.isInWater(); }

        @Override
        public void start() {
            time = walk = 0;
            length = 700 + beast.getRandom().nextInt(1100);
            nap = beast.level().isNight() || beast.getRandom().nextInt(4) == 0 ? 160 + beast.getRandom().nextInt(200) : length;
            if (!near()) {
                beast.setMood(Mood.TRAVELLING);
                beast.getNavigation().moveTo(route != null ? route : beast.getNavigation().createPath(spot, 0), 0.64);
            }
        }

        private boolean near() { return beast.distanceToSqr(Vec3.atBottomCenterOf(spot)) < 2.2; }

        @Override
        public void stop() {
            boolean slept = beast.getMood() == Mood.SLEEPING;
            beast.getNavigation().stop();
            beast.setMood(Mood.EXPLORING);
            if (slept && beast.getTarget() == null && beast.hurtTime == 0) beast.play(Act.WAKE);
            spot = null;
        }

        @Override
        public void tick() {
            // Entre dos revisiones del objetivo puede quedarse sin sitio
            if (spot == null) return;
            if (!beast.isLying()) {
                if (near() || beast.getNavigation().isDone() && walk > 10 && score(beast.blockPosition()) > 0) {
                    beast.getNavigation().stop();
                    beast.setMood(Mood.RESTING);
                } else if (++walk > 300 || beast.getNavigation().isDone() && walk > 10) spot = null;
                return;
            }
            time++;
            if (time == nap) beast.setMood(Mood.SLEEPING);
            else if (time < nap && time % 150 == 90) {
                // Tumbado, vigila el valle
                double a = beast.getRandom().nextDouble() * 2 - 1;
                Vec3 look = Vec3.directionFromRotation(4, beast.yBodyRot + (float) a * 45).scale(16);
                beast.getLookControl().setLookAt(beast.getX() + look.x, beast.getEyeY() + look.y, beast.getZ() + look.z, 5, 5);
            }
        }
    }

    /** Recorre lo suyo por crestas y laderas, casi siempre al paso. */
    static final class Roam extends Base {
        Roam(MountainBeast beast) { super(beast, Flag.MOVE, Flag.JUMP); }

        @Override
        public boolean canUse() {
            if (beast.getTarget() != null || beast.getAct() != Act.NONE || beast.getRandom().nextInt(70) != 0) return false;
            Vec3 best = null;
            double top = -99;
            boolean far = !beast.blockPosition().closerThan(beast.home(), 40);
            for (int i = 0; i < 8; i++) {
                BlockPos at = surface(beast, 18);
                Vec3 p = at != null ? Vec3.atBottomCenterOf(at) : LandRandomPos.getPos(beast, 16, 9);
                if (p == null) continue;
                at = BlockPos.containing(p);
                if (!beast.level().getFluidState(at).isEmpty() || far && !at.closerThan(beast.home(), beast.position().distanceTo(Vec3.atCenterOf(beast.home())))) continue;
                double s = beast.getRandom().nextDouble() * 4 + (Creatures.rocky(beast.level(), at) ? 3 : 0) + Mth.clamp(p.y - beast.getY(), -3, 4) * 0.4
                        + (beast.level().getBiome(at).is(ModWorld.TITANS) ? 3 : 0);
                if (s > top) {
                    top = s;
                    best = p;
                }
            }
            return best != null && beast.getNavigation().moveTo(best.x, best.y, best.z, beast.getRandom().nextInt(4) == 0 ? 0.96 : 0.62);
        }

        @Override
        public boolean canContinueToUse() { return !beast.getNavigation().isDone() && beast.getTarget() == null; }

        @Override
        public void start() { beast.setMood(Mood.TRAVELLING); }

        @Override
        public void stop() {
            beast.getNavigation().stop();
            beast.setMood(Mood.EXPLORING);
        }
    }

    /** Pequenios gestos cuando no pasa nada. */
    static final class Idle extends Base {
        private Act act = Act.WATCH;

        Idle(MountainBeast beast) { super(beast, Flag.MOVE, Flag.LOOK); }

        @Override
        public boolean canUse() {
            if (beast.getTarget() != null || beast.getAct() != Act.NONE || !beast.onGround() || beast.getRandom().nextInt(60) != 0) return false;
            act = switch (beast.getRandom().nextInt(9)) {
                case 0, 1, 2 -> Act.WATCH;
                case 3, 4 -> Act.SNIFF;
                case 5 -> Act.SHAKE;
                case 6 -> Act.HORNS;
                default -> Creatures.rocky(beast.level(), beast.blockPosition()) ? Act.SCRATCH : Act.SNIFF;
            };
            return true;
        }

        @Override
        public boolean canContinueToUse() { return beast.getAct() == act && beast.getTarget() == null; }

        @Override
        public void start() {
            beast.getNavigation().stop();
            beast.setMood(act == Act.WATCH ? Mood.WATCHING : Mood.EXPLORING);
            beast.play(act);
        }

        @Override
        public void stop() {
            if (beast.getMood() == Mood.WATCHING) beast.setMood(Mood.EXPLORING);
        }
    }

    /** Solo caza cuando tiene hambre, y una presa le dura unos minutos. */
    static final class Hunger extends Base {
        Hunger(MountainBeast beast) { super(beast, Flag.TARGET); }

        @Override
        public boolean canUse() {
            if (beast.hunger > 0 || beast.calm > 0 || beast.isLying() || beast.getTarget() != null || beast.getRandom().nextInt(20) != 0) return false;
            LivingEntity prey = null;
            double best = 20 * 20;
            for (LivingEntity e : beast.level().getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(20, 8, 20), e -> beast.rules().food(e) && beast.canAttack(e))) {
                double d = beast.distanceToSqr(e);
                if (d < best && beast.hasLineOfSight(e)) {
                    best = d;
                    prey = e;
                }
            }
            if (prey != null) beast.setTarget(prey);
            return false;
        }
    }
}
