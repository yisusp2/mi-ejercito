package com.miejercito.mundo.terreno;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongFunction;

/**
 * Memoria limitada para calculos deterministas compartida entre hilos. Guarda dos generaciones: al llenarse
 * la nueva se tira la vieja. Si dos hilos calculan lo mismo a la vez, da igual cual se quede.
 */
final class Cache<V> {
    private final int limit;
    private final LongFunction<V> source;
    private volatile ConcurrentHashMap<Long, V> young = new ConcurrentHashMap<>(), old = new ConcurrentHashMap<>();

    Cache(int limit, LongFunction<V> source) {
        this.limit = limit;
        this.source = source;
    }

    static long key(int x, int z) { return (long) x << 32 | z & 0xffffffffL; }

    static int x(long key) { return (int) (key >> 32); }

    static int z(long key) { return (int) key; }

    /** Lo ya calculado, o null: no calcula nada. */
    V peek(int x, int z) {
        Long key = key(x, z);
        V value = young.get(key);
        return value != null ? value : old.get(key);
    }

    V get(int x, int z) {
        Long key = key(x, z);
        V value = young.get(key);
        if (value != null) return value;
        value = old.get(key);
        if (value == null) value = source.apply(key);
        if (young.size() >= limit) {
            synchronized (this) {
                if (young.size() >= limit) {
                    old = young;
                    young = new ConcurrentHashMap<>();
                }
            }
        }
        young.put(key, value);
        return value;
    }
}
