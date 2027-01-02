package com.miejercito.mundo.via;

/** La categoria de una via: de ella salen su anchura, su firme, lo que se corre por ella y lo que hay a los lados. */
public enum Grade {
    IMPERIAL("Gran ruta imperial", "Calzada Imperial", 4.3, 1.15, 760, 0xffd24a),
    MAIN("Carretera principal", "Camino Real", 3.4, 1.0, 1050, 0xf2efe4),
    SECONDARY("Carretera secundaria", "Carretera", 2.6, 0.88, 1700, 0xd0a878),
    RURAL("Camino rural", "Camino", 1.8, 0.72, 0, 0xa08058);

    public final String label, title;
    /** Del eje al borde, en bloques. */
    public final double half;
    /** Lo que cunde comparada con una carretera principal. */
    public final double pace;
    /** Cada cuantos bloques hay una venta; 0 si no hay. */
    public final int inns;
    public final int color;

    Grade(String label, String title, double half, double pace, int inns, int color) {
        this.label = label;
        this.title = title;
        this.half = half;
        this.pace = pace;
        this.inns = inns;
        this.color = color;
    }

    /** La mas importante de las dos. */
    public Grade over(Grade o) { return ordinal() <= o.ordinal() ? this : o; }
}
