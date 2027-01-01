package com.miejercito.criatura.voragine;

/** Gestos con principio y fin. El servidor los manda y el cliente les pone la animacion. */
public enum Act {
    NONE("", 0), LISTEN("escucha", 100), RISE("emerge_lenta", 230), BREACH("emerge_rapida", 64), JAWS("abre_mandibula", 48), BITE("mordisco", 30), ROAR("rugido", 92), SHAKE("sacudida", 60),
    SWEEP("barrido", 68), SINK("hundimiento", 90), HURT("herida", 18), DEATH("muerte", 190);

    public final String animation;
    public final int length;

    Act(String animation, int length) {
        this.animation = animation;
        this.length = length;
    }
}
