package com.miejercito.criatura.dragon;

import net.minecraft.util.Mth;

/** Edades del dragon. Cada una tiene su modelo; dentro de ella el cuerpo crece poco a poco hasta enlazar con el tamanio de la siguiente. */
public enum Stage {
    HATCHLING("cria", 0.24F, 0.42F, 2.66F, 3.0F, 3.1F, 0.544F, 24, 3, 0, 0.34),
    YOUNG("joven", 0.29F, 0.52F, 3.91F, 5.0F, 5.9F, 0.860F, 70, 6, 4, 0.36),
    SUBADULT("subadulto", 0.45F, 0.82F, 4.53F, 6.0F, 7.4F, 1, 180, 11, 9, 0.38),
    ADULT("adulto", 0.78F, 1, 4.75F, 6.0F, 7.7F, 1, 360, 18, 14, 0.39);

    public final String file;
    /** Escala al empezar y al acabar la edad. */
    final float from, to;
    /** Medidas del modelo, en bloques: altura del lomo, altura de la cabeza y distancia al morro. */
    public final float back, head, snout;
    /** Largo de sus pasos respecto a los del adulto. */
    final float stride;
    final double health, damage, armour, speed;

    Stage(String file, float from, float to, float back, float head, float snout, float stride, double health, double damage, double armour, double speed) {
        this.file = file;
        this.from = from;
        this.to = to;
        this.back = back;
        this.head = head;
        this.snout = snout;
        this.stride = stride;
        this.health = health;
        this.damage = damage;
        this.armour = armour;
        this.speed = speed;
    }

    public float scale(float growth) { return Mth.lerp(Mth.clamp(growth, 0, 1), from, to); }

    public boolean flies() { return this != HATCHLING; }

    public Stage next() { return this == ADULT ? ADULT : values()[ordinal() + 1]; }

    static Stage at(int i) { return values()[Mth.clamp(i, 0, 3)]; }
}
