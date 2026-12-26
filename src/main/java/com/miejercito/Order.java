package com.miejercito;

public enum Order {
    FOLLOW("seguir"), STAY("quieto"), GUARD("vigilar"), FREE("libre");

    public final String key;

    Order(String key) { this.key = key; }
}
