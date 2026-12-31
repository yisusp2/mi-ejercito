package com.miejercito.criatura.anim;

/** Lo que puede mover un gesto. Angulos en grados (+ baja la cabeza, + gira a la izquierda) y distancias en centimetros. */
public enum Channel {
    X, Y, Z, PITCH, YAW, ROLL, HIPS, CHEST, CHEST_YAW, NECK, NECK_YAW, NECK_ROLL, HEAD, HEAD_YAW, HEAD_ROLL, JAW, EARS, LIDS, TAIL, TAIL_YAW,
    /** 0: los pies se quedan en el suelo; 1: van con el cuerpo. */
    LOOSE,
    // Mano izquierda y derecha, pie izquierdo y derecho: lado, alto, frente e inclinacion
    LFX, LFY, LFZ, LFP, RFX, RFY, RFZ, RFP, LHX, LHY, LHZ, LHP, RHX, RHY, RHZ, RHP;

    static final int COUNT = values().length;
}
