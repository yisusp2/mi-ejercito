package com.miejercito.cuerpo;

/** Donde se dibujan las piezas del cuerpo. En el juego es la pila de matrices; en las herramientas, un lienzo propio. Medidas en pixeles del modelo. */
public interface Stage {
    void push();

    void pop();

    void move(float x, float y, float z);

    /** Giros en radianes, en el mismo orden que las piezas del juego: z, y, x. */
    void turn(float x, float y, float z);

    void scale(float x, float y, float z);

    /** Una caja con una de las texturas de la lamina, tenida de ese color. */
    void box(float x, float y, float z, float w, float h, float d, Skin skin, int color);

    /** Casillas de 16 pixeles de la lamina textures/entity/razas.png. */
    enum Skin { FUR, LONG_FUR, FEATHER, DOWN, HORN, SMOOTH, BRAID, GLOW }
}
