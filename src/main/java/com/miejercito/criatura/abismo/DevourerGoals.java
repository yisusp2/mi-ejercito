package com.miejercito.criatura.abismo;

import com.miejercito.ModWorld;
import com.miejercito.criatura.abismo.DevoradorAbisal.Mood;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/** Conducta del Devorador Abisal: una meta por cada cosa que sabe hacer, de la mas urgente a la mas tranquila. */
final class DevourerGoals {
    private DevourerGoals() {}

    static final double IDLE = 0.12, CRUISE = 0.23, HURRY = 0.34, CHASE = 0.5;

    abstract static class Swim extends Goal {
        final DevoradorAbisal beast;

        Swim(DevoradorAbisal beast) {
            this.beast = beast;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        double far(Vec3 to) { return to.distanceTo(beast.centre()); }

        /** Un sitio amplio a esa distancia, hacia donde mira si puede ser, a la hondura que le gusta. */
        @Nullable
        Vec3 somewhere(Vec3 from, double min, double max, @Nullable Vec3 towards) {
            var random = beast.getRandom();
            for (int i = 0; i < 12; i++) {
                double a = towards == null ? random.nextDouble() * Math.PI * 2 : Math.atan2(towards.z, towards.x) + (random.nextDouble() - 0.5) * (0.8 + i * 0.35);
                double d = min + random.nextDouble() * (max - min), x = from.x + Math.cos(a) * d, z = from.z + Math.sin(a) * d;
                BlockPos at = BlockPos.containing(x, 0, z);
                if (!beast.level().hasChunkAt(at)) continue;
                int floor = beast.level().getHeight(Heightmap.Types.OCEAN_FLOOR, at.getX(), at.getZ());
                double low = floor + 11, high = beast.ceiling() - 8;
                if (low > high) continue;
                // Cambia de hondura poco a poco, y mejor cerca del fondo que en mitad del agua
                double y = Math.max(low, Math.min(high, beast.getY() + (random.nextDouble() - 0.55) * d * 0.7));
                if (y > floor + 90) y -= random.nextDouble() * (y - floor - 60);
                Vec3 p = new Vec3(x, y, z);
                if (Waters.fits(beast.level(), new BlockPos.MutableBlockPos(), p, new Vec3(1, 0, 0), 6)) return p;
            }
            return null;
        }
    }

    /** Muy malherido, se va a lo hondo y lejos. */
    static final class Retreat extends Swim {
        private Vec3 to;
        private int time;

        Retreat(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() { return beast.getHealth() < beast.getMaxHealth() * 0.22F && beast.retreatRest == 0 && beast.getLastHurtByMob() != null && !beast.getAct().attack(); }

        @Override
        public boolean canContinueToUse() { return time < 500; }

        @Override
        public void start() {
            time = 0;
            to = null;
            beast.setMood(Mood.RETREATING);
            beast.setTarget(null);
            beast.voice(AbyssCreatures.CHAT.get(), 3);
        }

        @Override
        public void tick() {
            time++;
            LivingEntity from = beast.getLastHurtByMob();
            if (to == null || far(to) < 14 || beast.swim.trapped()) {
                to = somewhere(beast.centre(), 40, 70, from == null ? beast.forward() : beast.position().subtract(from.position()).multiply(1, 0, 1));
                if (to == null) to = beast.centre().add(beast.forward().scale(40)).add(0, -15, 0);
            }
            beast.swim.swim(to, CHASE, 3);
            if (time % 40 == 0) beast.heal(2);
        }

        @Override
        public void stop() {
            beast.retreatRest = 1200;
            beast.calm = 1200;
            beast.settle(beast.blockPosition());
        }
    }

    /** Persecucion y combate: elige golpe segun donde tiene al otro, y entre golpe y golpe se aparta y vuelve. */
    static final class Hunt extends Swim {
        private int time, lost, circle, lastHit;
        private Vec3 away, line;

        Hunt(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() { return beast.getTarget() != null && beast.getTarget().isAlive(); }

        @Override
        public boolean canContinueToUse() { return canUse() || beast.getAct().attack(); }

        @Override
        public void start() {
            time = lost = circle = 0;
            lastHit = beast.tickCount;
            beast.setMood(Mood.CHASING);
        }

        @Override
        public void stop() {
            if (beast.getAct() == DevourerAct.RAM || beast.getAct() == DevourerAct.BRACE) beast.play(DevourerAct.NONE);
            if (beast.getTarget() != null && !beast.getTarget().isAlive()) beast.setTarget(null);
        }

        private void giveUp(int calm) {
            beast.setTarget(null);
            beast.senses.prey = null;
            beast.senses.intrusion = 0;
            beast.calm = calm;
            beast.swim.drift();
        }

        @Override
        public void tick() {
            LivingEntity target = beast.getTarget();
            DevourerAct act = beast.getAct();
            if (act.attack()) {
                attack(act, target);
                return;
            }
            if (target == null) return;
            time++;
            double far = target.distanceTo(beast);
            boolean sees = beast.hasLineOfSight(target);
            // Lo pierde de vista, sale del agua, sube demasiado o la caza se alarga sin fruto
            lost = !target.isInWater() || target.getY() > beast.ceiling() + 14 || !sees && far > 12 || far > 62 ? lost + 1 : Math.max(0, lost - 2);
            if (lost > 130) {
                giveUp(500);
                return;
            }
            if (time > 1300 && beast.tickCount - Math.max(lastHit, beast.getLastHurtByMobTimestamp()) > 700) {
                giveUp(1400);
                return;
            }
            if (beast.landed) lastHit = beast.tickCount;
            Vec3 at = target.getBoundingBox().getCenter(), to = at.subtract(beast.centre()), facing = beast.forward();
            double ahead = to.dot(facing), line = ahead / Math.max(0.1, to.length());
            beast.getLookControl().setLookAt(target);
            if (sees && act == DevourerAct.NONE || act == DevourerAct.HURT) if (choose(target, at, to, facing, line)) return;
            if (circle > 0) {
                circle--;
                if (away == null || far(away) < 12 || beast.swim.trapped()) away = somewhere(at, 26, 44, facing);
                if (away != null) {
                    beast.setMood(Mood.REPOSITIONING);
                    beast.swim.swim(away, HURRY, 2.6F);
                    return;
                }
                circle = 0;
            }
            beast.setMood(Mood.CHASING);
            Vec3 lead = at.add(target.getDeltaMovement().multiply(1, target.isInWater() ? 1 : 0, 1).scale(Math.min(18, far * 0.5)));
            // Demasiado cerca y de lado no puede morder: pasa de largo para volver de frente
            if (to.length() < 9 && line < 0.5) {
                circle = 50;
                away = null;
            }
            beast.swim.swim(lead, CHASE, 3.1F);
        }

        private boolean choose(LivingEntity target, Vec3 at, Vec3 to, Vec3 facing, double line) {
            double mouth = target.getBoundingBox().distanceToSqr(beast.mouth()), far = to.length();
            if (beast.tailRest == 0) {
                double tail = 1e9;
                for (DevourerPart part : new DevourerPart[] {beast.tail1, beast.tail2, beast.tail3, beast.fin}) tail = Math.min(tail, target.getBoundingBox().distanceToSqr(part.centre()));
                if (tail < 7 * 7) {
                    boolean right = facing.cross(new Vec3(0, 1, 0)).dot(to) > 0;
                    beast.tailRest = 110 + beast.getRandom().nextInt(60);
                    begin(right ? DevourerAct.TAIL_RIGHT : DevourerAct.TAIL_LEFT);
                    return true;
                }
            }
            if (mouth < 4.6 * 4.6 && line > 0.72 && beast.biteRest == 0) {
                beast.biteRest = 45;
                begin(DevourerAct.BITE);
                return true;
            }
            if (far > 15 && far < 48 && line > 0.93 && beast.ramRest == 0 && Waters.clear(beast.level(), beast.centre(), to.scale(1 / far), far - 4, 3) >= far - 8) {
                beast.ramRest = 260 + beast.getRandom().nextInt(160);
                begin(DevourerAct.BRACE);
                return true;
            }
            return false;
        }

        private void begin(DevourerAct act) {
            beast.setMood(Mood.ATTACKING);
            beast.play(act);
        }

        private void attack(DevourerAct act, @Nullable LivingEntity target) {
            int t = beast.getActTime();
            Vec3 at = target == null ? beast.centre().add(beast.forward().scale(30)) : target.getBoundingBox().getCenter();
            switch (act) {
                case BRACE -> {
                    beast.swim.swim(at, 0.04, 2.6F);
                    if (t >= 23) {
                        line = at.add(at.subtract(beast.centre()).normalize().scale(14));
                        beast.play(DevourerAct.RAM);
                    }
                }
                case RAM -> {
                    // Corrige un poco el rumbo mientras no lo tenga encima; despues sigue recto
                    Vec3 to = at.subtract(beast.centre());
                    if (target != null && to.dot(beast.forward()) > 9) line = at.add(to.normalize().scale(14));
                    if (line == null) line = at;
                    beast.swim.rush(line, 0.98, 1.3F);
                    boolean wall = Waters.clear(beast.level(), beast.centre(), beast.forward(), 15, 1.5) < 15;
                    if (wall || beast.landed && t > 4 || t > 42 || line.subtract(beast.centre()).dot(beast.forward()) < 2) {
                        beast.play(DevourerAct.RECOVER);
                        circle = 70;
                        away = null;
                        line = null;
                        beast.swim.swim(beast.centre().add(beast.forward().scale(24)), CRUISE, 2);
                    }
                }
                case BITE -> {
                    beast.swim.swim(at, t < 12 ? 0.52 : 0.16, 4);
                    if (t == act.length - 2) {
                        circle = beast.landed ? 55 : 20;
                        away = null;
                    }
                }
                default -> {
                    beast.swim.swim(at, 0.12, 2.4F);
                    if (t == act.length - 2) circle = 30;
                }
            }
        }
    }

    /** Alguien ronda demasiado tiempo por su zona: avisa, y si no se aleja, va a por el. */
    static final class Defend extends Swim {
        private int time;

        Defend(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() { return beast.calm == 0 && beast.senses.intruder != null && beast.senses.intrusion > 240 && beast.getTarget() == null && DevoradorAbisal.RULES.prey(beast.senses.intruder); }

        @Override
        public boolean canContinueToUse() { return beast.senses.intruder != null && beast.getTarget() == null && time < 260; }

        @Override
        public void start() {
            time = 0;
            beast.setMood(Mood.TERRITORIAL);
            beast.play(DevourerAct.ALERT);
        }

        @Override
        public void tick() {
            LivingEntity who = beast.senses.intruder;
            if (who == null) return;
            time++;
            beast.getLookControl().setLookAt(who);
            double far = who.distanceTo(beast);
            // Da vueltas a su alrededor, cada vez mas cerca
            double a = Math.atan2(beast.getZ() - who.getZ(), beast.getX() - who.getX()) + 0.7, r = Math.max(17, 27 - time * 0.05);
            beast.swim.swim(new Vec3(who.getX() + Math.cos(a) * r, who.getY(), who.getZ() + Math.sin(a) * r), CRUISE, 2);
            if (far < 11 || time > 180 && far < 26) beast.setTarget(who);
        }

        @Override
        public void stop() {
            if (beast.getTarget() != null) return;
            beast.senses.intrusion = 0;
            beast.calm = 400;
        }
    }

    /** Ha encontrado una presa: la sigue sin ruido, desde abajo y por detras, hasta tenerla a tiro. */
    static final class Stalk extends Swim {
        private LivingEntity prey;
        private int time, close;

        Stalk(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() {
            prey = beast.senses.prey;
            return prey != null && beast.hunger < 600 && beast.calm == 0 && beast.getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() { return prey.isAlive() && prey.isInWater() && beast.getTarget() == null && time < 700 && prey.distanceTo(beast) < 60 && DevoradorAbisal.RULES.prey(prey); }

        @Override
        public void start() {
            time = 0;
            close = 90 + beast.getRandom().nextInt(140);
            beast.setMood(Mood.NOTICING);
            beast.voice(AbyssCreatures.DETECT.get(), 2.2F);
        }

        @Override
        public void tick() {
            time++;
            beast.getLookControl().setLookAt(prey);
            if (time < 30) {
                beast.swim.swim(prey.position(), 0.05, 1.4F);
                return;
            }
            beast.setMood(Mood.STALKING);
            Vec3 behind = prey.getViewVector(1).multiply(-1, 0, -1).scale(14), to = prey.position().add(behind).add(0, -9, 0);
            double far = prey.distanceTo(beast);
            if (time > close || far < 17 || far > 40 && time > 200) {
                beast.setTarget(prey);
                return;
            }
            beast.swim.swim(far > 24 ? to : prey.position(), far > 30 ? CRUISE : 0.13, 1.8F);
        }

        @Override
        public void stop() { if (beast.getTarget() == null) beast.calm = 200; }
    }

    /** Se ha alejado mucho, ha subido demasiado o se ha salido del Abismo: vuelve. */
    static final class GoHome extends Swim {
        private int time;

        GoHome(DevoradorAbisal beast) { super(beast); }

        private boolean astray() {
            BlockPos home = beast.home();
            double dx = beast.getX() - home.getX(), dz = beast.getZ() - home.getZ();
            return dx * dx + dz * dz > (beast.roam + 60) * (beast.roam + 60) || beast.getY() > beast.ceiling() + 4;
        }

        @Override
        public boolean canUse() { return beast.getRandom().nextInt(10) == 0 && (astray() || beast.getRandom().nextInt(10) == 0 && !beast.level().getBiome(beast.blockPosition()).is(ModWorld.ABYSS) && beast.level().getBiome(beast.home()).is(ModWorld.ABYSS)); }

        @Override
        public boolean canContinueToUse() { return time < 1200 && far(Vec3.atCenterOf(beast.home())) > 60; }

        @Override
        public void start() {
            time = 0;
            beast.setMood(Mood.RETURNING);
        }

        @Override
        public void tick() {
            time++;
            beast.swim.swim(Vec3.atCenterOf(beast.home()).add(0, 3, 0), CRUISE, 1.8F);
        }

        @Override
        public void stop() {
            // Si no hay manera de llegar, esta es su casa nueva
            if (time >= 1200) beast.settle(beast.blockPosition());
        }
    }

    /** Ha notado algo que no ve: se acerca a mirar. */
    static final class Investigate extends Swim {
        private Vec3 at;
        private int time, there;

        Investigate(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() {
            at = beast.senses.stir;
            return at != null && beast.calm == 0 && beast.getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() { return time < 500 && there < 130; }

        @Override
        public void start() {
            time = there = 0;
            beast.setMood(Mood.INVESTIGATING);
            if (beast.getRandom().nextInt(3) == 0) beast.voice(AbyssCreatures.DETECT.get(), 1.8F);
        }

        @Override
        public void tick() {
            time++;
            beast.getLookControl().setLookAt(at);
            if (far(at) < 22 || there > 0) {
                there++;
                double a = there * 0.02 + beast.getId();
                beast.swim.swim(at.add(Math.cos(a) * 20, 2, Math.sin(a) * 20), IDLE, 1.5F);
            } else beast.swim.swim(at, 0.16, 1.7F);
        }

        @Override
        public void stop() {
            beast.senses.stir = null;
            if (beast.getTarget() == null && beast.senses.prey == null) beast.calm = Math.max(beast.calm, 260);
        }
    }

    /** Harto o cansado, se queda cerca del fondo casi sin moverse. */
    static final class Rest extends Swim {
        private Vec3 bed;
        private int time, lasts;

        Rest(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() {
            if (beast.hunger < 2400 || beast.getTarget() != null || beast.getRandom().nextInt(900) != 0) return false;
            bed = somewhere(beast.centre(), 10, 40, null);
            if (bed == null) return false;
            bed = new Vec3(bed.x, beast.level().getHeight(Heightmap.Types.OCEAN_FLOOR, (int) bed.x, (int) bed.z) + 7.5, bed.z);
            return true;
        }

        @Override
        public boolean canContinueToUse() { return time < lasts && beast.getTarget() == null && beast.tickCount - beast.getLastHurtByMobTimestamp() > 100; }

        @Override
        public void start() {
            time = 0;
            lasts = 1200 + beast.getRandom().nextInt(1800);
        }

        @Override
        public void tick() {
            time++;
            if (time < 500 && far(bed) > 9) {
                beast.setMood(Mood.PATROLLING);
                beast.swim.swim(bed, IDLE, 1.3F);
            } else {
                beast.setMood(Mood.RESTING);
                beast.swim.drift();
                if (time % 100 == 0) beast.heal(3);
            }
        }
    }

    /** Lleva mucho sin comer: deja la zona y prueba suerte en otra. */
    static final class Explore extends Swim {
        private Vec3 way, to;
        private int legs, time;

        Explore(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() { return beast.fruitless > 3600; }

        @Override
        public boolean canContinueToUse() { return legs > 0 && beast.getTarget() == null; }

        @Override
        public void start() {
            legs = 4;
            time = 0;
            to = null;
            way = Vec3.directionFromRotation(0, beast.getRandom().nextFloat() * 360);
            beast.setMood(Mood.EXPLORING);
        }

        @Override
        public void tick() {
            if (to == null || far(to) < 15 || ++time > 700) {
                if (to != null) legs--;
                time = 0;
                to = somewhere(beast.centre(), 45, 75, way);
                if (to == null) way = way.yRot(1.3F);
                // La zona de siempre se muda con el
                beast.settle(beast.blockPosition());
            }
            if (to != null) beast.swim.swim(to, CRUISE, 1.7F);
        }

        @Override
        public void stop() { beast.fruitless = 1200; }
    }

    /** Lo que hace casi siempre: rondar su zona sin prisa, con alguna pausa. */
    static final class Patrol extends Swim {
        private Vec3 to;
        private int time, pause;

        Patrol(DevoradorAbisal beast) { super(beast); }

        @Override
        public boolean canUse() { return true; }

        @Override
        public void start() {
            to = null;
            beast.setMood(Mood.PATROLLING);
        }

        @Override
        public void tick() {
            if (pause > 0) {
                pause--;
                beast.swim.drift();
                return;
            }
            if (to == null || far(to) < 14 || ++time > 800 || beast.swim.trapped() && time > 60) {
                if (to != null && beast.getRandom().nextInt(7) == 0) pause = 80 + beast.getRandom().nextInt(120);
                time = 0;
                Vec3 home = Vec3.atCenterOf(beast.home());
                boolean wide = home.subtract(beast.position()).horizontalDistance() > beast.roam;
                to = somewhere(beast.centre(), 35, 72, wide ? home.subtract(beast.position()) : beast.swim.trapped() ? beast.forward().scale(-1) : beast.forward());
            }
            if (to != null) beast.swim.swim(to, beast.hunger == 0 ? CRUISE * 0.95 : 0.18, 1.5F);
            else beast.swim.swim(beast.centre().add(beast.forward().yRot(1).scale(30)), IDLE, 1.5F);
        }
    }
}
