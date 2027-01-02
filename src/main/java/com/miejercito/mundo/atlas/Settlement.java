package com.miejercito.mundo.atlas;

/** Una ciudad, un pueblo o una aldea. */
public final class Settlement {
    /** A que se dedica. */
    public enum Kind {
        IMPERIAL("Capital imperial"), ROYAL("Capital real"), DUCAL("Capital ducal"), TRADE("Ciudad comercial"), PORT("Ciudad portuaria"), INDUSTRIAL("Ciudad industrial"),
        MINING("Villa minera"), MILITARY("Plaza militar"), RELIGIOUS("Ciudad santa"), UNIVERSITY("Ciudad universitaria"), RIVER("Ciudad fluvial"), COLONY("Colonia"),
        CITY("Ciudad"), TOWN("Villa"), FARMING("Aldea agrícola"), FISHING("Aldea pesquera"), FOREST("Aldea forestal"), RANCH("Poblado ganadero"), BORDER("Villa fronteriza"),
        MOUNTAIN("Aldea de montaña"), CELESTIAL("Ciudad celeste");

        public final String label;

        Kind(String label) { this.label = label; }
    }

    /** Por lo que mide de punta a punta, contando arrabales y huertas. */
    public static final String[] SCALES = {"aldea pequeña", "aldea grande", "pueblo", "ciudad pequeña", "ciudad mediana", "ciudad grande", "metrópolis", "capital imperial"};
    private static final int[] FROM = {0, 250, 500, 900, 1500, 2500, 4000, 7000};

    public final int index;
    /** Casilla del emplazamiento en la malla de ciudades. */
    public final int si, sj;
    public final int x, y, z;
    /** Lo que mide el llano desde el centro: la ciudad vieja cabe dentro. Cero si no la hay. */
    public int reach;
    public Kind kind = Kind.FARMING;
    public String name = "";
    public int realm = -1, domain = -1;
    /** Si se lo trago una ciudad mayor, cual: entonces es uno de sus barrios. */
    public int parent = -1;
    /** De punta a punta, en bloques. */
    public int extent = 120;
    public int wealth = 4, population = 80;
    public int[] percent = new int[Peoples.COUNT];
    /** Paisaje: las constantes de Geography. */
    public int setting;
    public boolean coastal, riverside, walled, sky;
    public int style;
    /** Si hay un paso al cielo (o, arriba, a la tierra), y a que poblacion lleva. */
    public Settlement gate;

    Settlement(int index, int si, int sj, int x, int y, int z, int reach) {
        this.index = index;
        this.si = si;
        this.sj = sj;
        this.x = x;
        this.y = y;
        this.z = z;
        this.reach = reach;
    }

    public int scale() {
        int s = 0;
        for (int i = 0; i < FROM.length; i++) if (extent >= FROM[i]) s = i;
        return s;
    }

    public boolean city() { return extent >= 900; }

    public int radius() { return extent / 2; }

    /** Hasta donde llegan las casas apretadas; mas alla hay arrabales sueltos, huertas y caserios. */
    public int dense() { return sky ? (int) (radius() * 0.93) : (int) (radius() * (extent < 500 ? 0.72 : extent < 1500 ? 0.56 : extent < 4000 ? 0.46 : 0.38)); }

    public int people() { return Peoples.main(percent); }

    public String describe() { return kind.label + " (" + SCALES[scale()] + ")"; }
}
