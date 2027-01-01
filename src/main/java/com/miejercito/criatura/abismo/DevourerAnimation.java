package com.miejercito.criatura.abismo;

import net.minecraft.util.Mth;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

import java.util.EnumMap;
import java.util.Map;

/**
 * Controladores de GeckoLib. Cada uno mueve sus propios huesos (natacion, giros, cabeza, mandibula, branquias y acciones), asi que se
 * suman: puede morder mientras nada y vira, y al acabar cada gesto vuelve suavemente a lo que estaba haciendo.
 */
public final class DevourerAnimation {
    private static final RawAnimation IDLE = loop("reposo"), SLEEP = loop("descanso"), SLOW = loop("nado_lento"), CRUISE = loop("nado_normal"), FAST = loop("nado_rapido"),
            STALK = loop("acecho"), PATROL = loop("patrulla"), SEARCH = loop("investigacion"), LEFT = loop("giro_izquierda"), RIGHT = loop("giro_derecha"), UP = loop("giro_ascenso"),
            DOWN = loop("giro_descenso"), HEAD = loop("movimiento_cabeza"), JAW = loop("movimiento_mandibula"), GILLS = loop("movimiento_branquias"),
            START = RawAnimation.begin().thenPlay("aceleracion"), BRAKE = RawAnimation.begin().thenPlay("deceleracion");
    private static final Map<DevourerAct, RawAnimation> ACTIONS = new EnumMap<>(DevourerAct.class);

    static {
        for (DevourerAct act : DevourerAct.values()) {
            if (act == DevourerAct.NONE) continue;
            ACTIONS.put(act, act == DevourerAct.RAM ? loop(act.animation) : RawAnimation.begin().thenPlayAndHold(act.animation));
        }
    }

    private final DevoradorAbisal beast;
    /** Velocidad, tendencia y giros ya suavizados. */
    private double speed, trend, x, y, z;
    private float yaw, pitch, spin, tilt;
    private int burst, seen = -2;
    private RawAnimation gait = PATROL, change;
    private boolean started;

    DevourerAnimation(DevoradorAbisal beast) { this.beast = beast; }

    private static RawAnimation loop(String name) { return RawAnimation.begin().thenLoop(name); }

    void tick() {
        if (!started) {
            started = true;
            keep();
        }
        double dx = beast.getX() - x, dy = beast.getY() - y, dz = beast.getZ() - z, now = Math.min(1.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), before = speed;
        speed = Mth.lerp(0.12, speed, now);
        trend = Mth.lerp(0.15, trend, speed - before);
        spin = Mth.lerp(0.15F, spin, Mth.wrapDegrees(beast.getYRot() - yaw));
        tilt = Mth.lerp(0.15F, tilt, beast.getXRot() - pitch);
        keep();
        if (burst > 0) burst--;
        DevoradorAbisal.Mood mood = beast.getMood();
        if (burst == 0) {
            change = null;
            if (trend > 0.0065 && speed < 0.4) set(START, 29);
            else if (trend < -0.0065 && speed > 0.1) set(BRAKE, 43);
        }
        // Cada marcha se suelta un poco por debajo de donde entra, para no andar cambiando
        RawAnimation next;
        if (speed > (gait == FAST ? 0.27 : 0.32)) next = FAST;
        else if (mood == DevoradorAbisal.Mood.STALKING) next = STALK;
        else if (mood == DevoradorAbisal.Mood.INVESTIGATING || mood == DevoradorAbisal.Mood.NOTICING) next = SEARCH;
        else if (speed > (gait == CRUISE ? 0.155 : 0.185)) next = CRUISE;
        else if (speed > (gait == PATROL || gait == SLOW ? 0.03 : 0.05)) next = mood == DevoradorAbisal.Mood.PATROLLING ? PATROL : SLOW;
        else next = mood == DevoradorAbisal.Mood.RESTING ? SLEEP : IDLE;
        gait = next;
    }

    private void set(RawAnimation animation, int ticks) {
        change = animation;
        burst = ticks;
    }

    private void keep() {
        x = beast.getX();
        y = beast.getY();
        z = beast.getZ();
        yaw = beast.getYRot();
        pitch = beast.getXRot();
    }

    void register(AnimatableManager.ControllerRegistrar out) {
        out.add(new AnimationController<>(beast, "nado", 12, s -> s.setAndContinue(beast.isDeadOrDying() ? IDLE : change != null ? change : gait)));
        out.add(new AnimationController<>(beast, "giro", 14, s -> {
            if (beast.isDeadOrDying()) return PlayState.STOP;
            if (Math.abs(spin) > 0.55F) return s.setAndContinue(spin < 0 ? LEFT : RIGHT);
            if (Math.abs(tilt) > 0.35F) return s.setAndContinue(tilt < 0 ? UP : DOWN);
            return PlayState.STOP;
        }));
        out.add(new AnimationController<>(beast, "cabeza", 10, s -> beast.isDeadOrDying() || beast.getAct() != DevourerAct.NONE ? PlayState.STOP : s.setAndContinue(HEAD)));
        out.add(new AnimationController<>(beast, "mandibula", 10, s -> beast.isDeadOrDying() ? PlayState.STOP : s.setAndContinue(JAW)));
        out.add(new AnimationController<>(beast, "branquias", 10, s -> beast.isDeadOrDying() ? PlayState.STOP : s.setAndContinue(GILLS)));
        out.add(new AnimationController<>(beast, "accion", 4, s -> {
            DevourerAct act = beast.getAct();
            if (act == DevourerAct.NONE) return PlayState.STOP;
            if (seen != beast.getActCount()) {
                seen = beast.getActCount();
                s.getController().forceAnimationReset();
            }
            return s.setAndContinue(ACTIONS.get(act));
        }));
    }

    /** Nombre de lo que suena en cada controlador, para las pruebas. */
    public String gait() { return (change != null ? change : gait).getAnimationStages().get(0).animationName(); }
}
