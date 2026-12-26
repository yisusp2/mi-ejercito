package com.miejercito;

public enum Order {
    FOLLOW("seguir"), STAY("quieto"), GUARD("vigilar");

    public final String key;

    Order(String key) { this.key = key; }
}
