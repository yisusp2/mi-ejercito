package com.miejercito.voz;

/**
 * La voz de una persona: la grabacion de la que parte y lo que la hace suya.
 * Tono y garganta son multiplicadores sobre la grabacion: 1 la deja igual, mas de 1 suena mas aguda o mas menuda.
 */
public record Voice(int bank, float pitch, float throat, float speed, float range, float breath, float age, float loud) {
    /** Las grabaciones disponibles; su posicion se envia por la red. */
    public static final String[] BANKS = {"bruno", "martin", "clara", "daniela"};
}
