package com.miejercito.criatura.voragine;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;

import java.util.EnumMap;
import java.util.Map;

/** Que animacion toca. Una sola lleva cabeza y cuerpo a la vez, para que no haya dos relojes. */
public final class VoragineAnimation {
    private static final RawAnimation REST = loop("reposo"), ADVANCE = loop("avance"), DIG = loop("excava"), LEFT = loop("giro_izquierda"), RIGHT = loop("giro_derecha"), SINK = loop("descenso"), RISE = loop("ascenso"), STALK = loop("acecho"), TALL = loop("erguida"), CRAWL = loop("superficie"), WAVE = loop("ondulacion");
    private static final Map<Act, RawAnimation> ACTS = new EnumMap<>(Act.class);

    static { for (Act a : Act.values()) if (a != Act.NONE) ACTS.put(a, RawAnimation.begin().thenPlayAndHold(a.animation)); }

    private final GranVoragine v;
    private RawAnimation gait = REST;
    private double pace, tempo = 1;
    private float spin, pitch, yaw;
    private int held, seen = -1;

    VoragineAnimation(GranVoragine v) { this.v = v; }

    private static RawAnimation loop(String name) { return RawAnimation.begin().thenLoop(name); }

    /** Bloques por tick a los que avanza el cuerpo. */
    public double pace() { return pace; }

    void tick() {
        Track t = v.track();
        pace = Mth.lerp(0.2, pace, Math.abs(t.head - t.headO));
        Vec3 d = t.way(t.head);
        float y = (float) Track.yaw(d);
        pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(d.y, -1, 1)));
        spin = Mth.lerp(0.15F, spin, Math.abs(pitch) > 60 ? 0 : Mth.wrapDegrees(y - yaw));
        yaw = y;
        if (held-- > 0) return;
        RawAnimation next = choose();
        if (next == gait) return;
        gait = next;
        held = 20;
    }

    private RawAnimation choose() {
        Mood mood = v.getMood();
        tempo = 1;
        if (mood == Mood.ATTACKING) return TALL;
        if (pace < 0.03) return mood == Mood.RESTING || mood == Mood.DYING ? REST : STALK;
        tempo = Mth.clamp(0.5 + pace, 0.6, 1.7);
        if (mood == Mood.SURFACING && v.exposed()) return CRAWL;
        if (pitch > 26) return RISE;
        if (pitch < -24) return SINK;
        if (Math.abs(spin) > 0.55F) return spin < 0 ? LEFT : RIGHT;
        return mood == Mood.STALKING ? STALK : mood == Mood.CHASING || pace > 0.6 ? DIG : mood == Mood.TRAVELLING && v.tickCount % 800 < 300 ? WAVE : ADVANCE;
    }

    void register(AnimatableManager.ControllerRegistrar out) {
        out.add(new AnimationController<>(v, "cuerpo", 8, s -> {
            Act act = v.isDeadOrDying() ? Act.DEATH : v.getAct();
            AnimationController<?> c = s.getController();
            if (act != Act.NONE) {
                c.setAnimationSpeed(act == Act.RISE ? 0.78 : 1);
                if (seen != v.getActCount()) {
                    seen = v.getActCount();
                    c.forceAnimationReset();
                }
                return s.setAndContinue(ACTS.get(act));
            }
            c.setAnimationSpeed(tempo);
            return s.setAndContinue(gait);
        }));
    }

    public String gait() { return v.getAct() != Act.NONE ? v.getAct().animation : gait.getAnimationStages().get(0).animationName(); }
}
