package com.miejercito;

public enum CombatMode {
    DEFENSIVE("defensivo"), AGGRESSIVE("agresivo"), PASSIVE("pasivo");

    public final String key;

    CombatMode(String key) { this.key = key; }
}
