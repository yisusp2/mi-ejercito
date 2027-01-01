package com.miejercito.criatura.dragon;

import net.minecraftforge.common.ForgeConfigSpec;

/** Las habilidades. Son las mismas cuando decide el dragon que cuando las pide su jinete. */
public enum Power {
    BREATH(DragonAct.BREATH_IN, Stage.YOUNG, 14, DragonConfig.BREATH_REST), WAVE(DragonAct.WAVE, Stage.SUBADULT, 26, DragonConfig.WAVE_REST),
    ROAR(DragonAct.ROAR, Stage.YOUNG, 10, DragonConfig.ROAR_REST), VEIL(DragonAct.VEIL, Stage.SUBADULT, 38, DragonConfig.VEIL_REST);

    public final DragonAct act;
    final Stage since;
    /** Fuerza sombria que gasta al empezar, de cien. El aliento gasta ademas mientras dura. */
    public final int cost;
    private final ForgeConfigSpec.IntValue rest;

    Power(DragonAct act, Stage since, int cost, ForgeConfigSpec.IntValue rest) {
        this.act = act;
        this.since = since;
        this.cost = cost;
        this.rest = rest;
    }

    public int rest() { return DragonConfig.get(rest) * 20; }
}
