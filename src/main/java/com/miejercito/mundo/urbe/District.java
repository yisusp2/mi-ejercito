package com.miejercito.mundo.urbe;

/** Un barrio de una ciudad: que es, como se llama, como le va y quien vive en el. */
public final class District {
    public enum Kind {
        NOBLE("Barrio noble", 3), MARKET("Barrio comercial", 1), ADMIN("Barrio administrativo", 2), RESIDENTIAL("Barrio residencial", 0), ARTISAN("Barrio artesanal", 0),
        INDUSTRIAL("Barrio industrial", -1), PORT("Barrio portuario", -1), MILITARY("Barrio militar", 0), TEMPLE("Barrio religioso", 1), SCHOOL("Barrio de las escuelas", 1),
        SUBURB("Arrabal", -2), SLUM("Barrio marginal", -4);

        public final String label;
        final int wealth;

        Kind(String label, int wealth) {
            this.label = label;
            this.wealth = wealth;
        }
    }

    public final int index, x, z;
    public Kind kind;
    public String name = "", dive = "";
    public int wealth;
    public int[] percent;
    /** Raza de la comunidad que le da caracter, o -1 si es un barrio mezclado. */
    public int community = -1;
    /** Su plaza, si la tiene. */
    int square = -1;

    District(int index, int x, int z, Kind kind) {
        this.index = index;
        this.x = x;
        this.z = z;
        this.kind = kind;
    }

    /** 0 pobre, 1 media, 2 rica, 3 noble. */
    int rank() { return wealth <= 2 ? 0 : wealth <= 6 ? 1 : 2; }

    /** Cuanta gente de mal vivir se mueve por ahi. */
    public boolean rough() { return kind == Kind.SLUM || kind == Kind.PORT && wealth <= 3; }
}
