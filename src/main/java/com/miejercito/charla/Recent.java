package com.miejercito.charla;

import java.util.HashMap;
import java.util.Map;

/** Las ultimas piezas de frase usadas, para no repetirlas. */
public final class Recent {
    private final int[] ring;
    private final Map<Integer, Integer> last = new HashMap<>();
    private int at;

    public Recent(int size) { ring = new int[size]; }

    public static Recent of(int size, int[] saved) {
        Recent r = new Recent(size);
        for (int id : saved) if (id != 0) r.add(id);
        return r;
    }

    public void add(int id) {
        int old = ring[Math.floorMod(at, ring.length)];
        if (at >= ring.length && last.getOrDefault(old, -1) == at - ring.length) last.remove(old);
        ring[Math.floorMod(at, ring.length)] = id;
        last.put(id, at++);
    }

    /** Casi 0 si se acaba de usar y 1 si hace mucho o nunca. */
    double freshness(int id) {
        Integer when = last.get(id);
        if (when == null) return 1;
        double gone = (at - when) / (double) ring.length;
        return 0.004 + 0.6 * gone * gone;
    }

    /** De la mas antigua a la mas nueva. */
    public int[] save() {
        int n = Math.min(at, ring.length);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = ring[Math.floorMod(at - n + i, ring.length)];
        return out;
    }
}
