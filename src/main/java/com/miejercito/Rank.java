package com.miejercito;

/** Se sube de rango matando enemigos. Cada rango da +4 de vida y +1 de ataque. */
public enum Rank {
    RECRUIT("recluta", 0), PRIVATE("soldado", 3), CORPORAL("cabo", 10), SERGEANT("sargento", 25), CAPTAIN("capitan", 50);

    public final String key;
    public final int kills;

    Rank(String key, int kills) {
        this.key = key;
        this.kills = kills;
    }

    public static Rank of(int kills) {
        Rank result = RECRUIT;
        for (Rank rank : values()) {
            if (kills >= rank.kills) result = rank;
        }
        return result;
    }
}
