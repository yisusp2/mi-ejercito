package com.miejercito.mundo.atlas;

/** La tierra que gobierna una casa desde un asentamiento. */
public final class Domain {
    public final int index, realm, settlement;
    public House.Title title;
    public int house;
    /** Dominio de su senor; -1 si solo responde ante la corona. */
    public int liege = -1;
    public int sectors;
    public boolean border;

    Domain(int index, int realm, int settlement, House.Title title) {
        this.index = index;
        this.realm = realm;
        this.settlement = settlement;
        this.title = title;
    }

    public String name(String place) {
        return title.land + (title == House.Title.EMPEROR || title == House.Title.KING ? " de " : " de ") + place;
    }
}
