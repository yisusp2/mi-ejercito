package com.miejercito.charla;

import java.util.Set;

/**
 * Lo que une a quien habla con quien escucha.
 *
 * @param affinity de -100 a 100
 * @param kin      que es para quien habla quien escucha: conyuge, pareja, madre, padre, hijo, hermano... o vacio
 * @param notes    etiquetas de lo vivido juntos: primera_vez, discutieron, se_ama, manda (quien escucha le da ordenes)...
 */
public record Tie(int affinity, String kin, Set<String> notes) {
    public Set<String> tags() {
        Set<String> t = new java.util.LinkedHashSet<>(notes);
        t.add(affinity <= -40 ? "enemigo" : affinity <= -12 ? "antipatia" : affinity < 10 ? "desconocido" : affinity < 40 ? "conocido" : affinity < 75 ? "amigo" : "intimo");
        if (affinity >= 40) t.add("confianza");
        if (affinity < -11) t.add("mal_trato");
        if (!kin.isEmpty()) {
            t.add(kin);
            t.add("familia");
        }
        return t;
    }

    boolean close() { return affinity >= 40 || !kin.isEmpty(); }
}
