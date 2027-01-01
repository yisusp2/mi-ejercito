package com.miejercito.criatura.voragine;

import com.miejercito.criatura.TargetRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** Lo que decide. Casi ciega, vive de las vibraciones: escucha, va a ver, acecha desde abajo y solo entonces sale. */
final class Mind {
    private final GranVoragine v;
    private final Individual me;
    /** Lo ultimo que ha notado, lo inquieta que esta y las ganas que tiene de atacar (0 a 1). */
    private Vec3 noise;
    private double alert, anger;
    private int noiseAge = 9999, lost, encounter, time, phase, pause, held, blows, tries, breachRest, biteRest, sweepRest, strike, sweep;
    @Nullable
    private LivingEntity quarry;
    private Rearing rearing;
    private Vec3 exit, aim = Vec3.ZERO;
    private boolean quick, hit;
    private double side;
    private float hurtHere;

    Mind(GranVoragine v, Individual me) {
        this.v = v;
        this.me = me;
        // Nunca vuelve a medio gesto: si se quedo a media faena, primero se hunde
        if (me.mood.fierce() || me.mood == Mood.SURFACING) mood(Mood.REPOSITIONING, 400);
    }

    private ServerLevel level() { return (ServerLevel) v.level(); }

    private RandomSource random() { return v.getRandom(); }

    Rearing rearing() { return rearing; }

    LivingEntity quarry() { return quarry; }

    double alert() { return alert; }

    void mood(Mood mood, int ticks) {
        if (me.mood != mood) {
            me.motion.forget();
            phase = 0;
        }
        me.mood = mood;
        me.left = ticks;
        time = 0;
        if (mood == Mood.EXPLORING || mood == Mood.TRAVELLING) me.goal = range(level(), me, mood == Mood.EXPLORING ? 120 : 260 + random().nextInt(260));
    }

    /** Un destino dentro de su territorio y de los desiertos. Los biomas se calculan: no carga nada. */
    static Vec3 range(ServerLevel level, Individual me, double far) {
        Vec3 from = me.tip();
        double wide = VoragineConfig.get(VoragineConfig.TERRITORY), heading = Math.atan2(me.dir.z, me.dir.x);
        for (int i = 0; i < 28; i++) {
            // Primero, mas o menos hacia donde ya va; si no hay desierto por ahi, hacia cualquier lado
            double a = heading + (me.random.nextDouble() - 0.5) * (i < 10 ? 2.2 : Math.PI * 2), d = far * (0.65 + me.random.nextDouble() * 0.5) * (i < 18 ? 1 : 0.5), x = from.x + Math.cos(a) * d, z = from.z + Math.sin(a) * d;
            if (Math.hypot(x - me.home.x, z - me.home.z) > wide) continue;
            boolean good = true;
            for (int k = 1; k <= 3 && good; k++) good = Ground.habitat(level, Mth.lerp(k / 3.0, from.x, x), 64, Mth.lerp(k / 3.0, from.z, z));
            if (good) return new Vec3(x, 0, z);
        }
        return me.home.distanceToSqr(from.x, me.home.y, from.z) < 900 ? from.add(me.dir.scale(far * 0.5)) : me.home;
    }

    // ---------- Oido ----------

    /** Ha temblado el suelo ahi. 'loud': un paso 0.25, un bloque roto 0.8, una explosion 8. */
    void hear(Vec3 at, double loud, @Nullable LivingEntity by) {
        if (by != null && by == v || me.mood == Mood.DYING) return;
        double far = Math.min(me.tip().subtract(at).horizontalDistance(), me.near(at.x, at.z) + 25);
        // A la que ya ha echado el ojo la sigue mucho mejor
        double felt = loud / (1 + far / (by != null && by == quarry ? 75 : 34)) * VoragineConfig.get(VoragineConfig.AGGRESSION);
        if (far > 150 || felt < 0.01) return;
        alert = Math.min(30, alert + felt);
        if (noise == null || noiseAge > 30 || felt > 0.12 || by != null && by == quarry) {
            noise = at;
            noiseAge = 0;
        }
        if (by != null && by != quarry && (quarry == null || loud > 2) && prey(by) && far < 130) quarry = by;
        if (by != null && by == quarry) lost = 0;
    }

    /** A quien puede atacar: lo que pisa terreno natural. Lo que esta en una casa o sobre un suelo construido no lo nota o no lo alcanza. */
    boolean prey(LivingEntity e) {
        if (!e.isAlive() || e == v || e instanceof GranVoragine || e.isInvulnerable() || e.getType().is(TargetRules.UNTOUCHABLE)) return false;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        if (e.level() != v.level() || e.isInWater() && !(e instanceof Player)) return false;
        int y = Ground.top(v.level(), e.getX(), e.getZ());
        return y != Ground.NONE && e.getY() > y - 3 && e.getY() < y + 9 && Ground.natural(v.level(), e.getX(), e.getZ());
    }

    private boolean keen() { return quarry != null && prey(quarry) && quarry.position().subtract(me.tip()).horizontalDistance() < 190 && Ground.habitat(level(), quarry.getX(), 64, quarry.getZ()); }

    void wounded(@Nullable LivingEntity by, float amount) {
        hurtHere += amount;
        anger = Math.min(1, anger + 0.12);
        if (by != null && prey(by)) {
            quarry = by;
            lost = 0;
        }
        if (me.mood == Mood.RESTING || me.mood == Mood.EXPLORING || me.mood == Mood.TRAVELLING) {
            noise = by == null ? me.tip() : by.position();
            noiseAge = 0;
            alert += 6;
        }
    }

    // ---------- Cada tick ----------

    void tick() {
        time++;
        me.left--;
        noiseAge++;
        alert *= 0.985;
        if (me.calm > 0) me.calm--;
        if (me.show > 0) me.show--;
        if (pause > 0) pause--;
        if (breachRest > 0) breachRest--;
        if (biteRest > 0) biteRest--;
        if (sweepRest > 0) sweepRest--;
        if (quarry != null && (++lost > 700 || time % 20 == 0 && !keen())) quarry = null;
        anger = Mth.clamp(anger + (me.mood == Mood.STALKING || me.mood == Mood.CHASING ? alert * 0.0011 - 0.0007 : -0.0004), 0, 1);
        switch (me.mood) {
            case RESTING -> resting();
            case TRAVELLING, EXPLORING -> roaming();
            case SENSING -> sensing();
            case INVESTIGATING -> investigating();
            case STALKING -> stalking();
            case CHASING -> chasing();
            case EMERGING -> emerging();
            case ATTACKING -> attacking();
            case SURFACING -> surfacing();
            case RETREATING, REPOSITIONING -> sinking();
            case DYING -> { }
        }
    }

    private void cruise(Vec3 to, double cover, double pace) { me.motion.cruise(level(), to, cover, pace); }

    /** En calma solo la despierta algo muy fuerte. */
    private boolean startled() { return alert > (me.calm > 0 ? 9 : me.mood == Mood.RESTING ? 3.4 : 2.1) && noise != null && noiseAge < 60; }

    private void resting() {
        me.motion.pace(0);
        if (me.motion.speed > 0.01) cruise(me.tip().add(me.dir.scale(60)), 40, 0);
        if (time % 900 == 500) v.voice(VoragineContent.BELLOW.get(), 1.6F);
        // Descansar es cosa de lo hondo: con algo fuera, sigue bajando
        if (time == 20 && v.exposed()) mood(Mood.TRAVELLING, 900);
        else if (startled()) sense();
        else if (me.left <= 0) mood(random().nextInt(3) == 0 ? Mood.EXPLORING : Mood.TRAVELLING, 2400);
    }

    private void sense() {
        mood(Mood.SENSING, 70 + random().nextInt(50));
        v.play(Act.LISTEN);
        v.voice(VoragineContent.SENSORS.get(), 2.2F);
    }

    private void roaming() {
        boolean shallow = me.mood == Mood.EXPLORING;
        cruise(me.goal, me.mood.cover, me.mood.pace);
        if (time % 760 == 400 && random().nextInt(3) == 0) v.voice(VoragineContent.BELLOW.get(), 2F);
        if (startled()) {
            sense();
            return;
        }
        boolean there = me.tip().subtract(me.goal).horizontalDistance() < 34;
        if (shallow && me.show == 0 && time > 160 && time % 40 == 0 && stage()) return;
        if (me.left <= 0 && there || me.left < -1200) {
            int dice = random().nextInt(10);
            if (shallow && dice < 5 || dice < 2) mood(Mood.RESTING, 2400 + random().nextInt(4800));
            else mood(shallow ? Mood.TRAVELLING : Mood.EXPLORING, 1500 + random().nextInt(1500));
        } else if (there) me.goal = range(level(), me, shallow ? 110 : 300);
    }

    /** De tarde en tarde se deja ver sin que nadie la provoque: se alza, o cruza un trecho por encima de la arena. */
    private boolean stage() {
        Vec3 f = new Vec3(me.dir.x, 0, me.dir.z).normalize(), p = me.tip();
        if (random().nextBoolean()) {
            for (int i = 1; i <= 8; i++) if (!Ground.opening(level(), p.x + f.x * i * 20, p.z + f.z * i * 20, 12, 9)) return false;
            me.goal = new Vec3(p.x + f.x * 230, 0, p.z + f.z * 230);
            mood(Mood.SURFACING, 400 + random().nextInt(180));
            v.voice(VoragineContent.RUMBLE.get(), 4);
        } else {
            Vec3 x = opening(p.add(f.scale(60)), 22);
            if (x == null || close(x, 34) || !me.motion.reach(x, 1.3) || me.motion.tangled(x) || !clear(x, x.subtract(p), 20, 40)) return false;
            emerge(x, false);
        }
        me.show = 7000 + random().nextInt(9000);
        return true;
    }

    /** Si hay algun jugador a menos de esa distancia: nunca sale encima de quien no la ha molestado. */
    private boolean close(Vec3 at, double far) {
        for (Player p : level().players()) if (!p.isSpectator() && p.position().subtract(at).horizontalDistance() < far) return true;
        return false;
    }

    /** El claro natural mas cercano a ese punto. */
    @Nullable
    private Vec3 opening(Vec3 about, double reach) {
        for (int i = 0; i < 14; i++) {
            double a = i * 2.4, r = reach * Math.sqrt(i / 13.0), x = about.x + Math.cos(a) * r, z = about.z + Math.sin(a) * r;
            if (Ground.opening(level(), x, z, 11, 8)) return new Vec3(x, Ground.top(level(), x, z), z);
        }
        return null;
    }

    private void sensing() {
        cruise(me.tip().add(me.dir.scale(60)), Math.min(me.mood.cover, 30), me.mood.pace);
        if (me.left > 0) return;
        if (alert > 1.1 && noise != null) mood(Mood.INVESTIGATING, 700);
        else mood(Mood.EXPLORING, 1400);
    }

    private void investigating() {
        Vec3 to = noise == null ? me.goal : noise;
        double far = me.tip().subtract(to).horizontalDistance();
        cruise(to, far < 70 ? 7 : me.mood.cover, me.mood.pace);
        if (time % 90 == 30) v.voice(VoragineContent.RUMBLE.get(), 3);
        if (quarry == null && time % 20 == 0 && noise != null && far < 90) quarry = nearest(noise, 26);
        if (quarry != null && far < 80) {
            mood(Mood.STALKING, 620);
            anger = Math.max(anger, 0.15);
            v.voice(VoragineContent.SENSORS.get(), 2.6F);
        } else if (me.left <= 0 || far < 20 && noiseAge > 160) mood(Mood.EXPLORING, 1500);
    }

    @Nullable
    private LivingEntity nearest(Vec3 at, double reach) {
        LivingEntity best = null;
        double least = 1e9;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach, 24, reach), this::prey)) {
            double d = e.position().distanceToSqr(at) * (e instanceof Player ? 0.3 : 1);
            if (d < least) {
                least = d;
                best = e;
            }
        }
        return best;
    }

    /** Da vueltas por debajo, cada vez mas cerca de la superficie. Quien se queda quieto puede librarse. */
    private void stalking() {
        if (quarry == null) {
            if (time % 20 == 0 && noise != null && noiseAge < 60) quarry = nearest(noise, 30);
            cruise(noise == null ? me.goal : noise, 9, me.mood.pace);
            if (time > 260 && quarry == null || me.left <= 0) mood(Mood.EXPLORING, 1500);
            return;
        }
        // Da vueltas a su alrededor, tan anchas que no se muerde la cola y que en cualquier momento puede cerrarlas y salir por dentro
        Vec3 q = quarry.position(), from = me.tip().subtract(q).multiply(1, 0, 1);
        double far = from.length(), turn = Math.atan2(from.z, from.x) + (from.x * me.dir.z - from.z * me.dir.x >= 0 ? 0.55 : -0.55);
        cruise(far > 100 ? q : q.add(Math.cos(turn) * 70, 0, Math.sin(turn) * 70), me.mood.cover, far > 100 ? 0.65 : me.mood.pace);
        if (time % 60 == 20) v.voice(VoragineContent.RUMBLE.get(), 3.4F);
        if (time % 110 == 70) v.voice(VoragineContent.SENSORS.get(), 2.4F);
        if (lost < 40 && far > 120 && time > 60) {
            mood(Mood.CHASING, 420);
            return;
        }
        if (time > 130 && anger > 0.32 && time % 15 == 0 && strikeFrom(anger > 0.75 || random().nextInt(5) < 2)) return;
        if (me.left <= 0 || lost > 260) {
            // Se ha quedado inmovil: pierde el rastro
            quarry = null;
            anger *= 0.3;
            me.calm = Math.max(me.calm, 500);
            mood(Mood.EXPLORING, 1600);
        }
    }

    private void chasing() {
        if (quarry == null || me.left <= 0) {
            mood(Mood.RETREATING, 700);
            return;
        }
        Vec3 q = quarry.position(), lead = q.add(quarry.getDeltaMovement().multiply(26, 0, 26));
        double far = me.tip().subtract(q).horizontalDistance();
        cruise(lead, me.mood.cover, me.mood.pace);
        if (time % 40 == 5) v.voice(VoragineContent.RUMBLE.get(), 4);
        anger = Math.max(anger, 0.4);
        if (far < 84 && time % 10 == 0) strikeFrom(true);
    }

    /** Si el suelo es natural a esas distancias en esa direccion: ni sus golpes ni su salto deben caer sobre una casa. */
    private boolean clear(Vec3 from, Vec3 way, double... at) {
        Vec3 d = way.multiply(1, 0, 1).normalize();
        for (double r : at) if (!Ground.natural(level(), from.x + d.x * r, from.z + d.z * r)) return false;
        return true;
    }

    /**
     * Elige por donde salir para atacar: bajo la presa (rapida) o a unos cuarenta bloques, alzandose ante ella. Solo valen los claros a los que llega
     * girando desde donde esta; si ahora no hay ninguno, sigue acechando.
     */
    private boolean strikeFrom(boolean fast) {
        Vec3 q = quarry.position(), here = me.tip(), f = new Vec3(me.dir.x, 0, me.dir.z).normalize(), best = null;
        if (fast && breachRest > 0) fast = false;
        double least = 1e9;
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 8 + i / 16 * 0.13, r = fast ? 5 + i / 16 * 4 : 30 + i / 16 * 9, x = q.x + Math.cos(a) * r, z = q.z + Math.sin(a) * r;
            Vec3 gap = new Vec3(x - here.x, 0, z - here.z);
            double far = gap.length(), score = far * 0.02 + Math.acos(Mth.clamp(f.dot(gap.normalize()), -1, 1));
            if (far < 36 || far > 130 || score >= least || !me.motion.reach(new Vec3(x, 0, z), 1.3) || me.motion.tangled(new Vec3(x, 0, z)) || !Ground.opening(level(), x, z, 11, 8)) continue;
            Vec3 at = new Vec3(x, Ground.top(level(), x, z), z);
            if (!(fast ? clear(at, gap, 22, 38, 52) : clear(at, q.subtract(at), 12, 24, 36, 48))) continue;
            least = score;
            best = at;
        }
        if (best == null) return false;
        emerge(best, fast);
        return true;
    }

    // ---------- Salir ----------

    void emerge(Vec3 at, boolean fast) {
        mood(Mood.EMERGING, 900);
        exit = at;
        quick = fast;
        tries = 0;
        blows = 0;
        hurtHere = 0;
    }

    private void emerging() {
        Vec3 p = me.tip(), gap = new Vec3(exit.x - p.x, 0, exit.z - p.z), flat = new Vec3(me.dir.x, 0, me.dir.z).normalize();
        double far = gap.horizontalDistance();
        if (phase == 0) {
            // Se coloca por debajo, con sitio para empinarse
            me.motion.approach(level(), exit, quick ? 0.95 : 0.6);
            if (far < 24 && exit.y - p.y > 17 && flat.dot(gap.normalize()) > 0.92) {
                phase = 1;
                aim = gap.normalize();
                v.voice(VoragineContent.RUMBLE.get(), 5);
            } else if (far < 15 || far > 23 && !me.motion.reach(exit, 0.95)) {
                // Se le ha quedado dentro del giro. Volver seria cruzarse con su propio cuerpo: busca otra salida mas adelante
                int before = tries + 1;
                if (before > 3 || !elsewhere(p, flat)) {
                    abandon();
                    return;
                }
                tries = before;
            }
            if (me.left <= 0) abandon();
        } else if (phase == 1) {
            me.motion.climb(aim, 84, quick ? 1.15 : 0.5);
            int top = Ground.top(level(), p.x, p.z);
            if (time % 4 == 0 && p.y > exit.y - 18 && !Ground.natural(level(), p.x, p.z)) {
                abandon();
                return;
            }
            if (p.y > (top == Ground.NONE ? exit.y : top) - 7 && me.dir.y > 0.94) {
                rearing = new Rearing(me, quick ? Rearing.LEAP : Rearing.HIGH, quick ? Rearing.LONG_LEAP : Rearing.LONG_NECK);
                phase = 2;
                hit = false;
                v.play(quick ? Act.BREACH : Act.RISE);
                v.voice(VoragineContent.EMERGE.get(), quick ? 6 : 5);
            } else if (p.y > exit.y + 6) abandon();
        } else {
            double grow = quick ? 1.3 : 0.31;
            rearing.tick(grow, 1.4);
            if (quarry != null && !quick) rearing.goal = bearing(quarry.position());
            if (!hit && rearing.ext > (quick ? 9 : 16)) {
                hit = true;
                v.erupt(new Vec3(rearing.foot.x, exit.y, rearing.foot.z), quick ? 1 : 0.35);
            }
            if (!quick && rearing.ext > 40 && v.getAct() == Act.RISE && time % 50 == 0) v.voice(VoragineContent.PLATES.get(), 3);
            if (!rearing.out()) return;
            if (quick) {
                breachRest = VoragineConfig.get(VoragineConfig.BREACH_REST) * 20;
                encounter++;
                leave();
            } else {
                mood(Mood.ATTACKING, quarry == null ? 230 + random().nextInt(160) : 620);
                pause = 12;
                held = blows = strike = sweep = 0;
            }
        }
    }

    private boolean elsewhere(Vec3 p, Vec3 flat) {
        if (quarry != null) return strikeFrom(quick);
        Vec3 x = opening(p.add(flat.scale(70)), 20);
        if (x == null || !me.motion.reach(x, 1.2) || me.motion.tangled(x)) return false;
        emerge(x, quick);
        return true;
    }

    private void abandon() {
        rearing = null;
        mood(quarry != null && tries < 9 ? Mood.REPOSITIONING : Mood.RETREATING, 500);
    }

    private double bearing(Vec3 to) { return Mth.atan2(-(to.x - rearing.foot.x), to.z - rearing.foot.z) * Mth.RAD_TO_DEG; }

    /** Alzada: se encara con su presa, muerde, barre y, cuando tiene bastante, se hunde. */
    private void attacking() {
        held++;
        boolean foe = quarry != null;
        double far = foe ? quarry.position().subtract(rearing.foot).horizontalDistance() : 0, off = foe ? Math.abs(Mth.wrapDegrees(bearing(quarry.position()) - rearing.yaw)) : 0;
        if (foe && strike == 0 && sweep == 0) rearing.goal = bearing(quarry.position());
        rearing.tick(0, strike > 8 || sweep > 0 ? 0 : foe ? 1.7 : 0.5);
        if (strike > 0) striking();
        else if (sweep > 0) sweeping();
        else if (me.left <= 0 || held > 60 && hurtHere > v.getMaxHealth() * 0.16 || blows >= 6) leave();
        else if (!foe) {
            // Solo se deja ver: mira alrededor, abre las fauces y ruge
            if (held % 90 == 30) rearing.goal = rearing.yaw + (random().nextDouble() - 0.5) * 130;
            if (held == 40) v.roar();
            if (held == 165) v.play(random().nextBoolean() ? Act.SHAKE : Act.JAWS);
            if (time % 25 == 0 && alert > 1.5 && noise != null) quarry = nearest(noise, 30);
        } else if (pause == 0) {
            if (held < 30 && blows == 0 && random().nextInt(3) == 0) {
                v.roar();
                pause = 80;
            } else if (sweepRest == 0 && far < 62 && (far < 30 || blows > 0 && random().nextInt(3) == 0) && open()) {
                sweep = 1;
                side = Mth.wrapDegrees(bearing(quarry.position()) - rearing.yaw) >= 0 ? 1 : -1;
                v.play(Act.SWEEP);
            } else if (biteRest == 0 && far > 20 && far < 78 && off < 16) {
                strike = 1;
                hit = false;
                v.play(Act.BITE);
                rearing.pose(Rearing.COIL, 0, 9);
            } else if (far > 90 && held > 80) leave();
        }
    }

    /** El mordisco: se encoge, cae sobre donde esta la presa y cierra las fauces. Se ve venir, asi que se puede esquivar. */
    private void striking() {
        if (strike == 8 && quarry != null) {
            aim = quarry.position().add(quarry.getDeltaMovement().multiply(5, 0, 5)).add(0, 2, 0);
            rearing.pose(rearing.strike(aim), 0, 10);
        }
        if (strike == 17) v.bite();
        if (strike == 24) rearing.pose(Rearing.HIGH, 0, 34);
        if (++strike > 58) {
            strike = 0;
            blows++;
            biteRest = VoragineConfig.get(VoragineConfig.BITE_REST) * 20;
            pause = 14 + random().nextInt(20);
        }
    }

    /** Sitio para barrer: todo el arco delante de ella es terreno natural. */
    private boolean open() {
        for (int a = -75; a <= 75; a += 25) {
            double y = Math.toRadians(rearing.yaw + a);
            if (!clear(rearing.foot, new Vec3(-Math.sin(y), 0, Math.cos(y)), 20, 38, 56)) {
                // No mira otra vez hasta dentro de un rato
                sweepRest = 40;
                return false;
            }
        }
        return true;
    }

    /** El barrido: se tiende a un lado y recorre el suelo hasta el otro. */
    private void sweeping() {
        if (sweep == 1) rearing.pose(rearing.settle(level(), Rearing.FLAT, -75 * side), -75 * side, 20);
        if (sweep == 20) {
            rearing.pose(rearing.settle(level(), Rearing.FLAT, 75 * side), 75 * side, 32);
            v.voice(VoragineContent.SWEEP.get(), 4);
            v.begin();
        }
        if (sweep > 22 && sweep < 52) v.sweep(rearing);
        if (sweep == 53) rearing.pose(Rearing.HIGH, 0, 36);
        if (++sweep > 92) {
            sweep = 0;
            blows += 2;
            sweepRest = VoragineConfig.get(VoragineConfig.SWEEP_REST) * 20;
            pause = 12;
        }
    }

    // ---------- Irse ----------

    /** Se zambulle. Si aun tiene presa y ganas, da la vuelta por debajo; si no, se va a lo hondo una buena temporada. */
    void leave() {
        rearing = null;
        boolean again = quarry != null && encounter < 3 && hurtHere < v.getMaxHealth() * 0.16 && anger > 0.3;
        encounter = again ? encounter + 1 : 0;
        v.play(Act.SINK);
        v.voice(VoragineContent.SINK.get(), 4.5F);
        if (!again) {
            me.calm = VoragineConfig.get(VoragineConfig.CALM) * 20;
            quarry = null;
            anger = 0;
            alert = 0;
        }
        mood(again ? Mood.REPOSITIONING : Mood.RETREATING, again ? 420 : 900);
    }

    private void sinking() {
        Vec3 p = me.tip();
        if (phase == 0) {
            me.motion.plunge(0.8);
            int top = Ground.top(level(), p.x, p.z);
            if (top != Ground.NONE && p.y > top - 24 && time < 400) return;
            phase = 1;
            boolean back = me.mood == Mood.REPOSITIONING && quarry != null;
            me.goal = back ? p.add(new Vec3(me.dir.x, 0, me.dir.z).normalize().scale(70)) : range(level(), me, 230);
        }
        cruise(me.goal, me.mood.cover, me.mood.pace);
        if (me.mood == Mood.REPOSITIONING) {
            // El cuerpo entero tiene que estar otra vez bajo tierra antes de volver a salir
            if (time > 130 && quarry != null && !v.exposed()) mood(Mood.STALKING, 520);
            else if (quarry == null && time > 200 || me.left <= 0) mood(Mood.EXPLORING, 1500);
        } else if (me.left <= 0 || time > 200 && p.subtract(me.goal).horizontalDistance() < 40) {
            // Aun queda cola por entrar: sigue tirando de ella
            if (v.exposed() && me.left > -900) me.goal = p.subtract(me.goal).horizontalDistance() < 40 ? range(level(), me, 160) : me.goal;
            else mood(Mood.RESTING, 2400 + random().nextInt(3600));
        }
    }

    /** Un trecho por encima de la arena, medio hundida, y otra vez abajo. */
    private void surfacing() {
        boolean down = me.left < 0;
        cruise(me.goal, down ? 24 : me.mood.cover, down ? 0.6 : me.mood.pace);
        if (time == 60 || time == 230) v.voice(VoragineContent.PLATES.get(), 3.4F);
        if (time == 120) v.roar();
        Vec3 p = me.tip();
        if (!down && time % 10 == 0 && !Ground.natural(level(), p.x + me.dir.x * 24, p.z + me.dir.z * 24)) me.left = 0;
        if (me.left == -1) {
            v.play(Act.SINK);
            v.voice(VoragineContent.SINK.get(), 4);
        }
        if (me.left < -160) mood(Mood.EXPLORING, 900);
    }

    // ---------- Para las pruebas ----------

    void order(LivingEntity target, double rage) {
        quarry = target;
        lost = 0;
        anger = rage;
        me.calm = 0;
    }

    /** Como si nada hubiera pasado. */
    void forget() {
        quarry = null;
        noise = null;
        noiseAge = 9999;
        alert = anger = 0;
        lost = 0;
    }

    /** Erguida del todo, a medio gesto o no: para las fotos. */
    void stand() {
        if (rearing == null) return;
        forget();
        strike = sweep = 0;
        rearing.pose(Rearing.HIGH, 0, 1);
        for (int i = 0; i < 3; i++) rearing.tick(0, 0);
        v.play(Act.NONE);
    }

    void ready() { breachRest = biteRest = sweepRest = pause = encounter = 0; }
}
