package com.miejercito.criatura.dragon;

import com.miejercito.criatura.dragon.DragonSombrio.Mood;
import com.miejercito.criatura.dragon.DragonSombrio.Order;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

/** Lo que hace por su cuenta. Solo manda un comportamiento a la vez: todos piden el cuerpo entero. */
final class DragonGoals {
    private DragonGoals() {}

    static void add(DragonSombrio d, GoalSelector goals) {
        goals.addGoal(0, new Flee(d));
        goals.addGoal(1, new Fight(d));
        goals.addGoal(2, new Investigate(d));
        goals.addGoal(3, new Return(d));
        goals.addGoal(4, new Brood(d));
        goals.addGoal(4, new Care(d));
        goals.addGoal(5, new Follow(d));
        goals.addGoal(6, new Forage(d));
        goals.addGoal(7, new Sleep(d));
        goals.addGoal(8, new Patrol(d));
        goals.addGoal(9, new Play(d));
        goals.addGoal(10, new Wander(d));
    }

    abstract static class Act extends Goal {
        final DragonSombrio d;
        int time;

        Act(DragonSombrio d) {
            this.d = d;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        abstract boolean wants();

        boolean still() { return wants(); }

        @Override
        public boolean canUse() { return !d.ridden() && d.isAlive() && wants(); }

        @Override
        public boolean canContinueToUse() { return !d.ridden() && d.isAlive() && still(); }

        @Override
        public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() {
            time = 0;
            d.trip.reset();
        }

        @Override
        public void stop() {
            d.getNavigation().stop();
            d.trip.reset();
            if (d.isFlying()) d.motion.rest();
        }

        @Override
        public void tick() {
            time++;
            act();
        }

        abstract void act();

        RandomSource random() { return d.getRandom(); }

        boolean wild() { return d.getOwnerUUID() == null; }

        boolean small() { return d.isBaby() || d.mother != null && wild() && d.getStage() == Stage.YOUNG; }

        boolean urgent() { return d.getTarget() != null || d.noise != null && d.alert > 0; }

        void look(Vec3 at) { d.getLookControl().setLookAt(at.x, at.y, at.z); }

        void look(LivingEntity e) { look(e.getEyePosition()); }

        /** Con quien va la cria salvaje. */
        @Nullable
        DragonSombrio mum() {
            if (d.mother == null || !(d.level() instanceof net.minecraft.server.level.ServerLevel l)) return null;
            return l.getEntity(d.mother) instanceof DragonSombrio m && m.isAlive() && m.distanceToSqr(d) < 80 * 80 ? m : null;
        }

        boolean night() {
            long t = d.level().getDayTime() % 24000;
            return t > 12500 && t < 23300;
        }
    }

    /** La cria huye hacia quien la cuida. */
    static final class Flee extends Act {
        Flee(DragonSombrio d) { super(d); }

        @Override
        boolean wants() { return small() && d.getTarget() == null && d.provoked > 0 && d.getLastHurtByMob() != null && d.getLastHurtByMob().isAlive() && d.distanceTo(d.getLastHurtByMob()) < 14; }

        @Override
        void act() {
            LivingEntity from = d.getLastHurtByMob(), to = mum() != null ? mum() : d.getOwner();
            if (from == null) return;
            d.setMood(Mood.FOLLOWING);
            if (time == 1) d.voice(DragonContent.CUB_HURT.get(), 1);
            Vec3 goal = to != null && d.distanceTo(to) < 40 ? to.position() : d.position().add(d.position().subtract(from.position()).multiply(1, 0, 1).normalize().scale(9));
            d.trip.go(goal, 1.15, 1.5, 999);
        }
    }

    /** El combate: en tierra muerde, arania y barre con la cola; de lejos, veneno y oscuridad; y si no llega o le conviene, desde el aire. */
    static final class Fight extends Act {
        private int pause, pass, aground, wait;
        private boolean warned;
        private double side = 1;
        private Vec3 spot = Vec3.ZERO;
        private int unseen, dry;

        Fight(DragonSombrio d) { super(d); }

        @Override
        boolean wants() { return d.getTarget() != null && d.getTarget().isAlive(); }

        @Override
        public void start() {
            super.start();
            pause = 0;
            pass = 60;
            aground = 0;
            unseen = dry = 0;
            side = random().nextBoolean() ? 1 : -1;
            LivingEntity t = d.getTarget();
            warned = d.provoked > 0 || d.isBaby() || t == null || !(t instanceof Player) && t.getMaxHealth() < 60;
            wait = 0;
            d.noise = null;
        }

        @Override
        public void stop() {
            super.stop();
            d.stopBreath();
            d.calm = Math.max(d.calm, 40);
        }

        private double gap(LivingEntity t) { return Math.max(0, t.position().subtract(d.position()).horizontalDistance() - t.getBbWidth() * 0.5); }

        @Override
        void act() {
            LivingEntity t = d.getTarget();
            if (t == null) return;
            look(t);
            if (pause > 0) pause--;
            double gap = gap(t);
            if (!warned) {
                warn(t, gap);
                return;
            }
            d.setMood(gap < d.getStage().snout * d.size() * 1.6 ? Mood.FIGHTING : Mood.CHASING);
            unseen = d.hasLineOfSight(t) || d.through(d.getEyePosition(), t) ? 0 : unseen + 1;
            // Si lleva mucho sin alcanzarlo con nada, lo deja estar
            dry = t.getLastHurtByMob() == d && t.tickCount - t.getLastHurtByMobTimestamp() < 10 ? 0 : dry + (gap < 12 ? 2 : 1);
            if (dry > 1400) {
                d.spurn(t);
                return;
            }
            DragonAct act = d.getAct();
            if (act == DragonAct.BREATH) {
                if (d.isFlying()) strafe(t, gap);
                else d.motion.face(t.position(), 8);
                if (unseen > 20 || gap > DragonConfig.get(DragonConfig.BREATH_RANGE) * 1.15 || Math.abs(off(t)) > 75) d.stopBreath();
                return;
            }
            if (d.getHealth() < d.getMaxHealth() * 0.4F && d.ready(Power.VEIL) && gap < 24) d.use(Power.VEIL);
            if (d.isFlying()) air(t, gap);
            else ground(t, gap);
        }

        /** Primero avisa: se planta, abre las alas y amenaza. Si no se van, o si se acercan, ataca. */
        private void warn(LivingEntity t, double gap) {
            d.setMood(Mood.THREATENING);
            if (d.isFlying()) {
                warned = true;
                return;
            }
            d.getNavigation().stop();
            if (d.motion.face(t.position(), 20) && wait == 0 && d.getAct().idle()) d.play(DragonAct.THREAT);
            if (d.getAct() == DragonAct.THREAT || wait > 0) wait++;
            double nest = t.position().distanceTo(Vec3.atCenterOf(d.home()));
            if (wait > 62 || d.provoked > 0 || gap < 11 || nest < 14 || time > 120) {
                warned = true;
                pause = 8;
                if (d.ready(Power.ROAR) && gap > 7) d.use(Power.ROAR);
            }
        }

        private float off(LivingEntity t) {
            float want = (float) (Mth.atan2(t.getZ() - d.getZ(), t.getX() - d.getX()) * Mth.RAD_TO_DEG) - 90;
            return Mth.wrapDegrees(want - d.getYRot());
        }

        private void ground(LivingEntity t, double gap) {
            aground++;
            DragonAct act = d.getAct();
            double reach = d.getStage().snout * d.size() + 0.8, high = t.getY() - d.getY();
            float off = off(t);
            if (!act.idle() && act != DragonAct.NONE) {
                if (act == DragonAct.BITE || act == DragonAct.BREATH_IN || act == DragonAct.WAVE && d.getActTime() < 16) d.motion.face(t.position(), 8);
                return;
            }
            // Hasta donde llega la boca, por arriba y por abajo
            boolean deep = high < -2.5 * d.size() - 1, low = !deep && high < d.getStage().head * d.size() + 1.5;
            if (pause == 0 && low && gap < reach + 0.6) {
                if (Math.abs(off) > 105 && !d.isBaby()) {
                    d.getNavigation().stop();
                    strike(DragonAct.TAIL);
                    return;
                }
                if (Math.abs(off) < 32) {
                    d.getNavigation().stop();
                    boolean claw = !d.isBaby() && gap < reach * 0.68 && random().nextInt(5) < 3 && high < d.getBbHeight() * 0.6;
                    strike(claw ? DragonAct.CLAW : DragonAct.BITE);
                    return;
                }
            }
            if (pause == 0 && Math.abs(off) < 24 && unseen == 0) {
                double breath = DragonConfig.get(DragonConfig.BREATH_RANGE) * (0.35 + 0.65 * d.bulk());
                if (gap > reach * 0.9 && gap < breath * 0.85 && d.ready(Power.BREATH) && random().nextInt(12) == 0) {
                    d.getNavigation().stop();
                    d.use(Power.BREATH);
                    return;
                }
                if (gap > reach && gap < DragonConfig.get(DragonConfig.WAVE_RANGE) * 0.85 && d.ready(Power.WAVE) && random().nextInt(22) == 0) {
                    d.getNavigation().stop();
                    d.use(Power.WAVE);
                    return;
                }
            }
            // Arriba si no alcanza, si el otro vuela, o para cambiar de ataque
            boolean wings = d.getStage().ordinal() >= Stage.SUBADULT.ordinal() && (high > d.getStage().head * d.size() + 1.5 && aground > 20 || deep && gap < 12 && aground > 40 || d.trip.lost() || gap > 30 || aground > 420 && gap > 9 && random().nextInt(60) == 0);
            if (wings && d.takeOff()) {
                aground = 0;
                pass = 50;
                return;
            }
            if (gap < reach * 0.75) {
                d.getNavigation().stop();
                d.motion.face(t.position(), 10);
            } else d.trip.go(t.position(), gap > 12 ? 1 : 0.85, reach * 0.55, 34);
        }

        private void strike(DragonAct act) {
            d.play(act);
            pause = act.length + 2 + random().nextInt(9) - (d.temper == DragonSombrio.Temper.FIERCE ? 5 : 0);
        }

        /** Da vueltas alrededor y de vez en cuando entra en pasada echando veneno. */
        private void air(LivingEntity t, double gap) {
            DragonAct act = d.getAct();
            if (act == DragonAct.TAKEOFF || act == DragonAct.LAND) return;
            if (act == DragonAct.BREATH_IN) {
                strafe(t, gap);
                return;
            }
            boolean flies = !t.onGround() && t.getY() - DragonMotion.ridge(d.level(), t.position(), t.position()) > 4;
            if (!flies && (d.aloft > 520 || d.getEnergy() < 12 && d.aloft > 260) && act.idle()) {
                // Abajo, cerca de el
                d.trip.go(t.position(), 1, 2, 0);
                return;
            }
            if (--pass > 0) {
                double a = Math.atan2(d.getZ() - t.getZ(), d.getX() - t.getX()) + side * 0.5, r = 17;
                double top = DragonMotion.ridge(d.level(), d.position(), t.position());
                d.motion.fly(new Vec3(t.getX() + Math.cos(a) * r, Math.max(top + 7, t.getY() + 11), t.getZ() + Math.sin(a) * r), 0.52);
                if (act.idle() && unseen == 0 && gap > 8 && Math.abs(off(t)) < 70 && d.ready(Power.WAVE) && random().nextInt(30) == 0) d.use(Power.WAVE);
                return;
            }
            pass(t, gap);
            if (gap < 26 && gap > 9 && Math.abs(off(t)) < 35 && unseen < 8 && d.ready(Power.BREATH)) d.use(Power.BREATH);
            if (act.idle() && d.mouth().distanceTo(t.getBoundingBox().getCenter()) < 2 + 2.4 * d.size()) d.play(DragonAct.BITE);
            if (pass < -130 || gap < 5) {
                pass = 70 + random().nextInt(60);
                side = -side;
            }
        }

        /** Mientras sopla se acerca despacio y se queda a distancia, batiendo las alas. */
        private void strafe(LivingEntity t, double gap) {
            double top = DragonMotion.ridge(d.level(), d.position(), d.position()), high = Math.max(top + 2, t.getY() + 3) + d.getBbHeight() * 0.5;
            if (gap > 12) d.motion.fly(new Vec3(t.getX(), high, t.getZ()), 0.34);
            else d.motion.hold(new Vec3(d.getX(), high, d.getZ()));
        }

        private void pass(LivingEntity t, double gap) {
            double top = DragonMotion.ridge(d.level(), d.position(), t.position()), high = t.onGround() ? Math.max(t.getY() + 3.2, gap > 12 ? top + 2 : t.getY()) : t.getY() - 1;
            Vec3 to = new Vec3(t.getX(), high + d.getBbHeight() * 0.5, t.getZ());
            if (gap > 9) d.motion.fly(to, 0.68);
            else d.motion.fly(d.centre().add(d.forward().multiply(1, 0, 1).normalize().scale(14)).add(0, 3.5, 0), 0.68);
        }
    }

    /** Va a ver que ha sonado, lo huele y, si no hay nadie, lo deja. */
    static final class Investigate extends Act {
        private int sniff;

        Investigate(DragonSombrio d) { super(d); }

        @Override
        boolean wants() { return d.getTarget() == null && d.noise != null && d.alert > 0 && !d.asleep() && !small() && (wild() || d.obeys() && d.getOrder() == Order.GUARD); }

        @Override
        public void start() {
            super.start();
            sniff = 0;
            d.gesture(DragonAct.ALERT);
        }

        @Override
        public void stop() {
            super.stop();
            d.noise = null;
        }

        @Override
        void act() {
            if (d.noise == null) return;
            d.setMood(Mood.INVESTIGATING);
            look(d.noise);
            if (time < 26) {
                if (!d.isFlying()) d.motion.face(d.noise, 20);
                return;
            }
            d.alert = Math.max(d.alert, 20);
            if (sniff > 0 || d.trip.go(d.noise, 0.6, 3.5) || time > 400 || d.trip.lost()) {
                if (sniff++ == 0) d.gesture(DragonAct.SNIFF);
                if (sniff > 66) d.noise = null;
            }
        }
    }

    /** Lejos del nido (o del sitio que le han dicho que guarde), vuelve. */
    static final class Return extends Act {
        Return(DragonSombrio d) { super(d); }

        private double far() { return Math.sqrt(d.distanceToSqr(Vec3.atCenterOf(d.home()))); }

        private boolean tied() { return wild() && !small() || !wild() && d.obeys() && (d.getOrder() == Order.STAY || d.getOrder() == Order.GUARD); }

        private double leash() { return wild() ? d.egg != null ? 14 : DragonSenses.territory(d) : d.getOrder() == Order.STAY ? 9 : 24; }

        @Override
        boolean wants() { return tied() && !urgent() && far() > leash(); }

        @Override
        boolean still() { return tied() && !urgent() && (d.isFlying() || far() > 5 + d.getBbWidth()); }

        @Override
        void act() {
            d.setMood(Mood.RETURNING);
            Vec3 home = Vec3.atBottomCenterOf(d.home());
            if (d.isFlying() || time > 6) d.trip.go(home, far() > 40 ? 1 : 0.65, 3);
            if (d.trip.lost() && !d.isFlying()) d.trip.reset();
        }
    }

    /** La hembra con huevo no se aparta: duerme sobre el, lo rodea, mira a los lados. */
    static final class Brood extends Act {
        private int next;
        private boolean watch;

        Brood(DragonSombrio d) { super(d); }

        @Override
        boolean wants() { return d.egg != null && !small() && !urgent() && (wild() || d.getOrder() != Order.FOLLOW && d.obeys()); }

        @Override
        public void start() {
            super.start();
            next = 0;
            watch = false;
        }

        @Override
        void act() {
            if (d.egg == null) return;
            Vec3 egg = Vec3.atBottomCenterOf(d.egg);
            if (time >= next) {
                watch = !watch;
                next = time + (watch ? 200 + random().nextInt(200) : 700 + random().nextInt(900));
            }
            double close = 1.6 + d.getBbWidth() * 0.5;
            boolean there = d.position().distanceTo(egg) < close + 2.2;
            if (!there || d.isFlying()) {
                d.setMood(Mood.GUARDING);
                d.trip.go(egg.add(egg.subtract(d.position()).multiply(-1, 0, -1).normalize().scale(close)), 0.5, 1.6);
                return;
            }
            d.getNavigation().stop();
            if (!watch) {
                d.setMood(d.wakeful == 0 && !night() ? Mood.SLEEPING : Mood.BROODING);
                look(egg);
                return;
            }
            d.setMood(Mood.GUARDING);
            d.motion.face(egg, 40);
            if (time % 120 == 40 && random().nextInt(2) == 0) d.gesture(random().nextBoolean() ? DragonAct.NUZZLE : DragonAct.SNIFF);
        }
    }

    /** La madre atiende a su cria: la acaricia y le da de comer. */
    static final class Care extends Act {
        @Nullable
        private DragonSombrio cub;
        private int rest;
        private boolean feeding;

        Care(DragonSombrio d) { super(d); }

        @Override
        boolean wants() {
            if (rest > 0) rest--;
            if (small() || urgent() || d.isFlying() || d.asleep() || rest > 0) return false;
            if (d.tickCount % 20 > 1) return false;
            List<DragonSombrio> cubs = d.level().getEntitiesOfClass(DragonSombrio.class, d.getBoundingBox().inflate(18), c -> c.isAlive() && d.getUUID().equals(c.mother) && c.getStage().ordinal() < 2);
            if (cubs.isEmpty()) return false;
            cub = cubs.get(0);
            return true;
        }

        @Override
        boolean still() { return cub != null && cub.isAlive() && !urgent() && time < 300 && rest == 0; }

        @Override
        public void start() {
            super.start();
            feeding = cub != null && cub.hungry();
        }

        @Override
        public void stop() {
            super.stop();
            rest = 30 + random().nextInt(30);
            cub = null;
        }

        @Override
        void act() {
            if (cub == null) return;
            d.setMood(Mood.GUARDING);
            look(cub);
            DragonAct act = d.getAct();
            if (act == DragonAct.NUZZLE || act == DragonAct.FEED) {
                if (act == DragonAct.FEED && d.getActTime() == 40) cub.feed(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ROTTEN_FLESH), null);
                if (d.getActTime() == 24 && act == DragonAct.NUZZLE) cub.gesture(DragonAct.PET);
                if (d.getActTime() > act.length - 2) rest = 30 + random().nextInt(40);
                return;
            }
            double close = d.getStage().snout * d.size() * 0.8;
            if (d.distanceTo(cub) > close + 1.5) d.trip.go(cub.position(), 0.5, close * 0.8, 999);
            else {
                d.getNavigation().stop();
                if (d.motion.face(cub.position(), 12)) d.gesture(feeding ? DragonAct.FEED : DragonAct.NUZZLE);
            }
        }
    }

    /** Sigue a su cuidador, o a su madre si es salvaje. De mayor, tambien por el aire. */
    static final class Follow extends Act {
        @Nullable
        private LivingEntity who;

        Follow(DragonSombrio d) { super(d); }

        @Nullable
        private LivingEntity leader() {
            if (wild()) return small() ? mum() : null;
            if (d.obeys() && d.getOrder() != Order.FOLLOW) return null;
            LivingEntity o = d.getOwner();
            // Aun sin confianza, la cria va detras de quien la cuida; los demas, solo si obedecen
            return o == null || o.isSpectator() || !d.obeys() && !d.isBaby() ? null : o;
        }

        private double slack() { return (d.isBaby() ? 3.5 : 6 + 6 * d.bulk()) + (d.temper == DragonSombrio.Temper.CURIOUS ? 2 : 0); }

        @Override
        boolean wants() {
            if (urgent()) return false;
            who = leader();
            return who != null && who.level() == d.level() && (d.distanceTo(who) > slack() + 3 + (d.asleep() ? 8 : 0) || d.isFlying()) && d.distanceTo(who) < 128;
        }

        @Override
        boolean still() { return who != null && who.isAlive() && !urgent() && leader() == who && (d.isFlying() || d.distanceTo(who) > slack() * 0.7) && d.distanceTo(who) < 160; }

        @Override
        void act() {
            if (who == null) return;
            d.setMood(Mood.FOLLOWING);
            look(who);
            double far = d.distanceTo(who);
            boolean air = d.getStage().flies() && (who.isFallFlying() || who instanceof Player p && p.getAbilities().flying || who.getVehicle() instanceof DragonSombrio v && v.isFlying());
            if (d.isFlying() && air) {
                Vec3 back = who.position().subtract(Vec3.directionFromRotation(0, who.getYRot()).scale(9)).add(0, 3, 0);
                d.motion.fly(back.add(0, d.getBbHeight() * 0.5, 0), Mth.clamp(0.3 + far * 0.02, 0.35, 1.0));
                return;
            }
            d.trip.go(who.position(), far > 14 ? 1 : d.isBaby() ? 0.8 : 0.6, d.isBaby() ? 2 : 4, air ? 0 : 26);
            // Una cria perdida detras de un muro: aparece al lado, como las demas mascotas
            if (d.isBaby() && !wild() && (far > 26 || d.trip.lost()) && who.onGround()) {
                Vec3 p = d.trip.pad(who.position(), 3);
                if (p != null && Math.abs(p.y - who.getY()) < 3) {
                    d.moveTo(p.x, p.y, p.z, d.getYRot(), 0);
                    d.getNavigation().stop();
                    d.trip.reset();
                }
            }
        }
    }

    /** Con hambre, busca comida por el suelo; y si no la hay, la pide. */
    static final class Forage extends Act {
        @Nullable
        private ItemEntity food;

        Forage(DragonSombrio d) { super(d); }

        @Override
        boolean wants() {
            if (!d.hungry() || urgent() || d.asleep() || d.isFlying() || (d.tickCount + d.getId()) % 20 > 1) return false;
            List<ItemEntity> items = d.level().getEntitiesOfClass(ItemEntity.class, d.getBoundingBox().inflate(d.isBaby() ? 8 : 14, 4, d.isBaby() ? 8 : 14), i -> i.getItem().is(DragonContent.FOOD) && i.onGround());
            food = null;
            for (ItemEntity i : items) if (food == null || i.distanceToSqr(d) < food.distanceToSqr(d)) food = i;
            if (food == null && !wild() && d.getOwner() != null && d.distanceTo(d.getOwner()) < 10 && d.getAct() == DragonAct.NONE && random().nextInt(5) == 0) {
                look(d.getOwner());
                d.gesture(DragonAct.CALL);
            }
            return food != null;
        }

        @Override
        boolean still() { return food != null && food.isAlive() && !urgent() && time < 240 && !d.trip.lost(); }

        @Override
        void act() {
            if (food == null) return;
            d.setMood(Mood.EXPLORING);
            look(food.position());
            if (d.trip.go(food.position(), 0.7, d.getStage().snout * d.size() * 0.5, 999) && d.getAct().idle()) {
                d.feed(food.getItem(), null);
                food.getItem().shrink(1);
                if (food.getItem().isEmpty()) food.discard();
                food = null;
            }
        }
    }

    /** Duerme de dia en su nido (o donde le dejen). Cualquier susto lo desvela. */
    static final class Sleep extends Act {
        private boolean down;

        Sleep(DragonSombrio d) { super(d); }

        private boolean drowsy() { return d.wakeful == 0 && !urgent() && d.provoked == 0 && d.alert == 0; }

        @Override
        boolean wants() {
            if (!drowsy() || (d.tickCount + d.getId()) % 40 > 1) return false;
            if (!wild() && d.getOrder() == Order.FOLLOW && d.getOwner() != null && d.getOwner().isSleeping()) return true;
            return !night() ? random().nextInt(wild() ? 4 : 30) == 0 : small() && random().nextInt(20) == 0;
        }

        @Override
        boolean still() { return drowsy() && time < (small() ? 1800 : 6000) && (down || time < 600) && (!night() || small() || time < 1200); }

        @Override
        public void start() {
            super.start();
            down = false;
        }

        @Override
        public void stop() {
            super.stop();
            if (down && !urgent()) d.gesture(random().nextBoolean() ? DragonAct.YAWN : DragonAct.SHAKE);
            d.setMood(Mood.RESTING);
            d.wakeful = Math.max(d.wakeful, 900 + random().nextInt(1600));
        }

        @Override
        void act() {
            boolean bed = d.nested && !small() || !wild() && d.obeys() && d.getOrder() != Order.FOLLOW;
            if (!down) {
                d.setMood(Mood.RETURNING);
                if (bed ? !d.trip.go(Vec3.atBottomCenterOf(d.home()), 0.5, 1.6) && !d.trip.lost() : d.isFlying()) {
                    if (!bed) d.trip.land();
                    return;
                }
                down = true;
                d.gesture(DragonAct.YAWN);
            }
            d.getNavigation().stop();
            d.setMood(d.getAct() == DragonAct.YAWN ? Mood.LYING : Mood.SLEEPING);
        }
    }

    /** Ronda por el aire: una vuelta amplia alrededor de su territorio y a casa. */
    static final class Patrol extends Act {
        private double angle, turned;
        private int dir = 1, rest = 600;
        private double high;

        Patrol(DragonSombrio d) { super(d); }

        private boolean free() { return d.getStage().ordinal() >= Stage.SUBADULT.ordinal() && !urgent() && d.egg == null && (wild() || d.obeys() && d.getOrder() == Order.ROAM); }

        @Override
        boolean wants() {
            if (rest > 0) rest--;
            return free() && rest == 0 && d.getAct() == DragonAct.NONE && (d.isFlying() || d.canTakeOff()) && random().nextInt(night() ? 60 : 200) == 0;
        }

        @Override
        boolean still() { return free() && (turned < Math.PI * 2.2 || d.isFlying()) && time < 2400; }

        @Override
        public void start() {
            super.start();
            Vec3 h = Vec3.atCenterOf(d.home());
            angle = Math.atan2(d.getZ() - h.z, d.getX() - h.x);
            turned = 0;
            dir = random().nextBoolean() ? 1 : -1;
            high = 16 + random().nextInt(14);
        }

        @Override
        public void stop() {
            super.stop();
            rest = 1200 + random().nextInt(2400);
        }

        @Override
        void act() {
            d.setMood(Mood.PATROLLING);
            if (!d.isFlying()) {
                if (turned > 1) return;
                if (d.getAct() == DragonAct.NONE && !d.takeOff() && time > 60) time = 9999;
                return;
            }
            Vec3 h = Vec3.atCenterOf(d.home());
            if (turned >= Math.PI * 2.1) {
                d.setMood(Mood.RETURNING);
                d.trip.go(h.add(0, -0.5, 0), 0.7, 3, 0);
                return;
            }
            double r = Math.min(40, DragonSenses.territory(d) * 0.8), now = Math.atan2(d.getZ() - h.z, d.getX() - h.x), step = Mth.wrapDegrees((now - angle) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * dir;
            if (step > 0) turned += Math.min(step, 0.3);
            angle = now;
            double a = now + dir * 0.55;
            Vec3 to = new Vec3(h.x + Math.cos(a) * r, 0, h.z + Math.sin(a) * r);
            double top = DragonMotion.ridge(d.level(), d.position(), to);
            d.motion.fly(new Vec3(to.x, Math.max(top + 7, h.y + high), to.z), 0.46);
            look(d.centre().add(d.forward().scale(20)).add(0, -7, 0));
        }
    }

    /** La cria juega: con su cuidador, con su cola o con nada. */
    static final class Play extends Act {
        private int most;

        Play(DragonSombrio d) { super(d); }

        private boolean lively() { return d.getStage().ordinal() < 2 && !urgent() && d.provoked == 0 && !d.starving() && !d.isFlying(); }

        @Override
        boolean wants() { return lively() && d.getAct() == DragonAct.NONE && random().nextInt(d.temper == DragonSombrio.Temper.PLAYFUL ? 160 : 420) == 0; }

        @Override
        boolean still() { return lively() && time < most; }

        @Override
        public void start() {
            super.start();
            most = 120 + random().nextInt(160);
        }

        @Override
        void act() {
            d.setMood(Mood.PLAYING);
            LivingEntity with = wild() ? mum() : d.getOwner();
            if (with != null && d.distanceTo(with) < 12) look(with);
            if (d.getAct() != DragonAct.NONE) return;
            if (time % 60 < 30 && d.onGround()) {
                double a = time * 0.16;
                d.getMoveControl().setWantedPosition(d.getX() + Math.cos(a) * 2, d.getY(), d.getZ() + Math.sin(a) * 2, 0.9);
            } else if (time % 60 == 31) d.gesture(random().nextInt(3) == 0 ? DragonAct.CURIOUS : DragonAct.PLAY);
        }
    }

    /** Lo demas: pasear por su territorio, pararse a mirar, echarse un rato, sacudirse. Y si esta en el aire sin motivo, bajar. */
    static final class Wander extends Act {
        private int until, kind;
        @Nullable
        private Vec3 to;

        Wander(DragonSombrio d) { super(d); }

        @Override
        boolean wants() { return !urgent(); }

        @Override
        public void start() {
            super.start();
            pick();
        }

        private void pick() {
            until = time + 120 + random().nextInt(220);
            to = null;
            int roll = random().nextInt(100);
            boolean stay = !wild() && d.obeys() && (d.getOrder() == Order.STAY || d.getOrder() == Order.FOLLOW);
            if (roll < (stay ? 12 : 48)) {
                kind = 1;
                to = place();
            } else if (roll < 66) kind = 2;
            else if (roll < 82) kind = 3;
            else kind = 4;
            if (kind == 4) d.gesture(switch (random().nextInt(5)) {
                case 0 -> DragonAct.SHAKE;
                case 1 -> DragonAct.YAWN;
                case 2 -> DragonAct.SNIFF;
                case 3 -> d.isBaby() ? DragonAct.CALL : DragonAct.SHAKE;
                default -> DragonAct.CURIOUS;
            });
        }

        @Nullable
        private Vec3 place() {
            LivingEntity near = wild() ? small() ? mum() : null : d.getOrder() == Order.FOLLOW || !d.obeys() ? d.getOwner() : null;
            Vec3 c = near != null && d.distanceTo(near) < 24 ? near.position() : Vec3.atCenterOf(d.home());
            double r = near != null ? d.isBaby() ? 6 : 12 : d.getOrder() == Order.STAY && !wild() ? 6 : d.nested && d.egg == null ? 26 : 16;
            for (int i = 0; i < 8; i++) {
                double a = random().nextDouble() * Math.PI * 2, q = r * (0.3 + 0.7 * random().nextDouble());
                int x = Mth.floor(c.x + Math.cos(a) * q), z = Mth.floor(c.z + Math.sin(a) * q);
                if (!d.level().hasChunkAt(new BlockPos(x, 0, z))) continue;
                int y = d.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (Math.abs(y - d.getY()) < 7 && (d.bulk() > 0.6 || d.level().getFluidState(new BlockPos(x, y - 1, z)).isEmpty())) return new Vec3(x + 0.5, y, z + 0.5);
            }
            return null;
        }

        @Override
        void act() {
            if (d.isFlying()) {
                d.setMood(Mood.RETURNING);
                d.trip.land();
                return;
            }
            switch (kind) {
                case 1 -> {
                    d.setMood(Mood.EXPLORING);
                    if (to == null || d.trip.go(to, d.isBaby() ? 0.6 : 0.5, 1.5, 999) || d.trip.lost()) until = Math.min(until, time + 1);
                }
                case 2 -> d.setMood(Mood.OBSERVING);
                case 3 -> d.setMood(Mood.LYING);
                default -> d.setMood(Mood.RESTING);
            }
            if (kind != 1 && time % 80 == 0) {
                Player p = d.level().getNearestPlayer(d, 14);
                if (p != null && !p.isSpectator()) look(p);
            }
            if (time >= until) {
                if (kind == 1) d.getNavigation().stop();
                d.trip.reset();
                pick();
            }
        }
    }
}
