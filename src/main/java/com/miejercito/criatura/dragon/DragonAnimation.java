package com.miejercito.criatura.dragon;

import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import java.util.EnumMap;
import java.util.Map;

/**
 * Que animacion toca en cada momento. Una capa lleva el cuerpo (andar, volar, echarse) y encima van los gestos, los parpados y la
 * respiracion, cada una con sus huesos: nunca hay dos mandando sobre lo mismo. Los pasos van al ritmo del suelo que se recorre.
 */
public final class DragonAnimation {
    private static final RawAnimation IDLE = loop("reposo"), WATCH = loop("observar"), GUARD = loop("vigilar_nido"), SLEEP = loop("dormir"), LIE = loop("descanso"), BROOD = loop("proteger_huevo"),
            WALK = loop("caminar"), RUN = loop("correr"), STALK = loop("acechar"), LEFT = loop("girar_izquierda"), RIGHT = loop("girar_derecha"), FLY = loop("vuelo"), FAST = loop("vuelo_rapido"),
            HOVER = loop("suspendido"), GLIDE = loop("planeo"), BANK_LEFT = loop("giro_aire_izquierda"), BANK_RIGHT = loop("giro_aire_derecha"), SINK = loop("descenso"), DIVE = loop("picado"),
            BLINK = loop("parpadeo"), DROWSY = loop("parpadeo_lento"), SHUT = loop("ojos_cerrados"), BREATHE = loop("respiracion"), PANT = loop("jadeo"), BRAKE = RawAnimation.begin().thenPlay("frenar");
    private static final Map<DragonAct, RawAnimation> ACTIONS = new EnumMap<>(DragonAct.class);
    private static final Map<DragonAct, RawAnimation> ALOFT = new EnumMap<>(DragonAct.class);

    static {
        for (DragonAct act : DragonAct.values()) if (act != DragonAct.NONE) ACTIONS.put(act, act == DragonAct.BREATH ? loop(act.animation) : RawAnimation.begin().thenPlayAndHold(act.animation));
        ALOFT.put(DragonAct.ROAR, RawAnimation.begin().thenPlayAndHold("rugido_aire"));
        ALOFT.put(DragonAct.WAVE, RawAnimation.begin().thenPlayAndHold("onda_aire"));
        ALOFT.put(DragonAct.VEIL, RawAnimation.begin().thenPlayAndHold("manto_aire"));
        for (DragonAct act : new DragonAct[] {DragonAct.BITE, DragonAct.BREATH_IN, DragonAct.BREATH, DragonAct.BREATH_OUT, DragonAct.HURT, DragonAct.DEATH}) ALOFT.put(act, ACTIONS.get(act));
    }

    private final DragonSombrio d;
    private double x, y, z, pace, rise, trend;
    private float yaw, spin, bank, bankO, sway, swayO;
    private RawAnimation gait = IDLE;
    private double tempo = 1;
    private int held, brake, beat, seen = -2, bodySeen = -2, glide;
    private double phase;
    private boolean started;

    DragonAnimation(DragonSombrio d) { this.d = d; }

    private static RawAnimation loop(String name) { return RawAnimation.begin().thenLoop(name); }

    /** Lo que se ladea al virar, en grados; positivo, hacia su derecha. */
    public float bank(float partial) { return Mth.lerp(partial, bankO, bank); }

    /** Lo que se queda atras la cola al girar. */
    public float sway(float partial) { return Mth.lerp(partial, swayO, sway); }

    /** Donde queda el asiento en el modelo ya animado (lado, altura y hacia delante, en bloques del modelo), y de que tick es. */
    private net.minecraft.world.phys.Vec3 saddle = net.minecraft.world.phys.Vec3.ZERO;
    private int saddled = -99;

    public void saddle(float x, float y, float ahead) {
        saddle = new net.minecraft.world.phys.Vec3(x, y, ahead);
        saddled = d.tickCount;
    }

    /** El asiento segun la animacion, o el de reposo si hace rato que no se dibuja. */
    net.minecraft.world.phys.Vec3 saddle() { return d.tickCount - saddled < 5 && d.tickCount >= saddled ? saddle : null; }

    public double pace() { return pace; }

    void tick() {
        if (!started) {
            started = true;
            keep();
        }
        double dx = d.getX() - x, dy = d.getY() - y, dz = d.getZ() - z, now = Math.min(3, Math.sqrt(dx * dx + dz * dz)), before = pace;
        pace = Mth.lerp(0.35, pace, now);
        rise = Mth.lerp(0.25, rise, Mth.clamp(dy, -3, 3));
        trend = Mth.lerp(0.2, trend, pace - before);
        spin = Mth.lerp(0.3F, spin, Mth.wrapDegrees(d.getYRot() - yaw));
        keep();
        bankO = bank;
        swayO = sway;
        bank = Mth.lerp(0.16F, bank, d.isFlying() && !d.isDeadOrDying() ? Mth.clamp(spin * 9F * (float) Mth.clamp(pace * 2.2, 0.15, 1), -46, 46) : 0);
        sway = Mth.lerp(0.14F, sway, Mth.clamp(spin * 7, -46, 46));
        if (held > 0) held--;
        if (brake > 0) brake--;
        RawAnimation next = d.isFlying() ? air() : ground();
        if (next != gait && (held == 0 || d.isFlying() == onLand(gait))) {
            gait = next;
            held = 7;
        }
        flap();
    }

    private static boolean onLand(RawAnimation a) { return a == IDLE || a == WATCH || a == GUARD || a == SLEEP || a == LIE || a == BROOD || a == WALK || a == RUN || a == STALK || a == LEFT || a == RIGHT || a == BRAKE; }

    private RawAnimation air() {
        tempo = 1;
        double slow = 0.75 + 0.25 / Math.max(0.35, d.bulk());
        if (pace < (gait == HOVER ? 0.20 : 0.14)) {
            tempo = (rise > 0.1 ? 1.25 : 1) * slow;
            return HOVER;
        }
        if (d.getXRot() > 34 && rise < -0.2) return DIVE;
        if (rise > 0.07 || trend > 0.004 || pace > 0.95) {
            glide = 0;
            tempo = (rise > 0.2 ? 1.2 : 1) * slow;
            return pace > 0.9 || rise > 0.24 ? FAST : FLY;
        }
        if (Math.abs(spin) > (gait == BANK_LEFT || gait == BANK_RIGHT ? 1.3 : 2.2)) return spin < 0 ? BANK_LEFT : BANK_RIGHT;
        if (rise < -0.13) return pace < 0.5 ? SINK : GLIDE;
        // En crucero alterna: unas batidas y un rato planeando
        if (++glide > 150) glide = 0;
        tempo = slow;
        return glide < 82 ? FLY : GLIDE;
    }

    private RawAnimation ground() {
        tempo = 1;
        DragonSombrio.Mood mood = d.getMood();
        if (d.lying() && pace < 0.03 && !d.isVehicle()) return mood == DragonSombrio.Mood.SLEEPING ? SLEEP : mood == DragonSombrio.Mood.BROODING ? BROOD : LIE;
        double unit = d.getStage().stride * d.size(), u = pace / unit;
        if (u > (gait == RUN ? 0.13 : 0.17)) {
            tempo = Mth.clamp(u / 0.313, 0.55, 2.1);
            return RUN;
        }
        if (gait == RUN && u < 0.10 && trend < -0.004) brake = 16;
        if (brake > 0 && u < 0.12) return BRAKE;
        if (u > (gait == WALK || gait == STALK ? 0.010 : 0.018)) {
            boolean low = mood == DragonSombrio.Mood.INVESTIGATING || mood == DragonSombrio.Mood.THREATENING;
            tempo = Mth.clamp(u / (low ? 0.038 : 0.077), 0.4, 2.2);
            return low ? STALK : WALK;
        }
        if (Math.abs(spin) > (gait == LEFT || gait == RIGHT ? 0.5 : 1.1)) {
            tempo = Mth.clamp(Math.abs(spin) / 3.2, 0.6, 1.8);
            return spin < 0 ? LEFT : RIGHT;
        }
        return mood == DragonSombrio.Mood.OBSERVING ? WATCH : mood == DragonSombrio.Mood.GUARDING || mood == DragonSombrio.Mood.THREATENING ? GUARD : IDLE;
    }

    /** El golpe de las alas suena con cada batida. */
    private void flap() {
        int period = gait == FLY ? 27 : gait == FAST ? 20 : gait == HOVER ? 23 : 0;
        if (period == 0 || d.isDeadOrDying() || !d.isFlying()) {
            phase = 0;
            return;
        }
        phase += tempo;
        if (phase < period * 0.3 || beat == 1 && phase < period) return;
        if (beat == 0) {
            beat = 1;
            d.level().playLocalSound(d.getX(), d.getY() + 2, d.getZ(), DragonContent.FLAP.get(), SoundSource.NEUTRAL, 0.5F + 1.3F * d.bulk(), (1.4F - 0.4F * d.bulk()) * (0.93F + d.getRandom().nextFloat() * 0.14F), false);
            DragonFeel.gust(d);
        } else {
            phase -= period;
            beat = 0;
        }
    }

    private void keep() {
        x = d.getX();
        y = d.getY();
        z = d.getZ();
        yaw = d.getYRot();
    }

    void register(AnimatableManager.ControllerRegistrar out) {
        out.add(new AnimationController<>(d, "cuerpo", 6, s -> {
            DragonAct act = d.getAct();
            AnimationController<?> c = s.getController();
            if (act.body() && act != DragonAct.BRAKE) {
                c.setAnimationSpeed(1);
                if (bodySeen != d.getActCount()) {
                    bodySeen = d.getActCount();
                    c.forceAnimationReset();
                }
                return s.setAndContinue(ACTIONS.get(act));
            }
            c.setAnimationSpeed(d.isDeadOrDying() ? 1 : tempo);
            return s.setAndContinue(d.isDeadOrDying() ? IDLE : gait);
        }));
        out.add(new AnimationController<>(d, "respiracion", 8, s -> d.isDeadOrDying() ? PlayState.STOP : s.setAndContinue(d.getMood() == DragonSombrio.Mood.FIGHTING || d.getMood() == DragonSombrio.Mood.CHASING || pace > 0.25 && !d.isFlying() ? PANT : BREATHE)));
        out.add(new AnimationController<>(d, "parpados", 4, s -> d.isDeadOrDying() ? PlayState.STOP : s.setAndContinue(d.asleep() && !d.isFlying() ? SHUT : d.getMood() == DragonSombrio.Mood.LYING ? DROWSY : BLINK)));
        out.add(new AnimationController<>(d, "gesto", 4, s -> {
            DragonAct act = d.getAct();
            RawAnimation play = act == DragonAct.NONE || act.body() ? null : d.isFlying() ? ALOFT.get(act) : ACTIONS.get(act);
            if (play == null) return PlayState.STOP;
            if (seen != d.getActCount()) {
                seen = d.getActCount();
                s.getController().forceAnimationReset();
            }
            return s.setAndContinue(play);
        }));
    }

    /** Nombre de lo que lleva el cuerpo, para las pruebas. */
    public String gait() { return gait.getAnimationStages().get(0).animationName(); }
}
