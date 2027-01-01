package com.miejercito.charla;

import com.miejercito.reino.Persona;
import com.miejercito.reino.Title;

import java.util.*;

/** Una frase por decir: quien la dice, a quien, donde, cuando y con que datos. */
public final class Context {
    final Who speaker, listener;
    final Tie tie;
    final Set<String> tags = new HashSet<>();
    final Map<String, String> data;
    final Random random;
    final boolean formal;
    /** De quien se habla, por si la frase concuerda con esa persona. */
    boolean thirdFemale;
    /** Piezas ya gastadas: las de quien habla pesan mas que las oidas por ahi. */
    private final Recent own, around;
    final List<String> missing = new ArrayList<>();

    Context(Who speaker, Who listener, Tie tie, Set<String> scene, Map<String, String> shared, Recent own, Recent around, Random random) {
        this.speaker = speaker;
        this.listener = listener;
        this.tie = tie;
        this.data = shared;
        this.own = own;
        this.around = around;
        this.random = random;
        tags.addAll(scene);
        tags.addAll(speaker.tags());
        listener.tags().forEach(t -> tags.add("a:" + t));
        tags.addAll(tie.tags());
        if (speaker.race() != listener.race()) tags.add("otra_raza");
        if (speaker.race() == listener.race()) tags.add("misma_raza");
        if (!speaker.job().isEmpty() && speaker.job().equals(listener.job())) tags.add("mismo_oficio");
        int gap = listener.rank() - speaker.rank();
        if (gap >= 2) tags.add("inferior");
        if (gap <= -2) tags.add("superior");
        formal = formal(speaker, listener, tie, gap);
        tags.add(formal ? "usted" : "tu");
    }

    /** De usted o de tu: manda la jerarquia, luego la confianza y por ultimo el caracter. */
    private static boolean formal(Who s, Who l, Tie tie, int gap) {
        if (l.title() == Title.KING || l.heir()) return !(tie.close() && !tie.kin().isEmpty()) && !(s.title() == Title.KING);
        if (!tie.kin().isEmpty()) return false;
        if (tie.notes().contains("manda")) return tie.affinity() < 75;
        if (gap >= 3) return true;
        if (s.rank() >= 4 && l.rank() >= 4) return tie.affinity() < 60;
        if (gap <= -2 || tie.affinity() >= 25 || l.age() < 16) return false;
        if (s.age() < 16) return l.age() >= 45;
        if (tie.affinity() <= -12) return false;
        boolean proper = s.persona() != null && (s.persona().trait() == Persona.Trait.SHY || s.persona().trait() == Persona.Trait.LOYAL
                || s.persona().trait() == Persona.Trait.WISE) || s.manner() == Persona.Manner.STRICT || s.manner() == Persona.Manner.WARY;
        return proper && (l.player() || l.age() >= 40);
    }

    public boolean is(String tag) { return tags.contains(tag); }

    public void put(String name, String value) { data.put(name, value); }

    double freshness(int id) { return Math.min(own.freshness(id), 0.35 + 0.65 * around.freshness(id)); }

    void used(int id) {
        own.add(id);
        around.add(id);
    }

    String resolve(String rule) {
        for (int i = 0; i < 4 && rule.contains("$"); i++) {
            int at = rule.indexOf('$'), end = at + 1;
            while (end < rule.length() && (Character.isLetterOrDigit(rule.charAt(end)) || rule.charAt(end) == '_')) end++;
            rule = rule.substring(0, at) + get(rule.substring(at + 1, end)) + rule.substring(end);
        }
        return rule;
    }

    boolean second(char mark) {
        return switch (mark) {
            case '@' -> speaker.female();
            case '#' -> listener.female();
            case '%' -> data.containsKey("_f") ? data.get("_f").equals("1") : thirdFemale;
            default -> formal;
        };
    }

    /** Los datos propios de quien habla van antes que los compartidos por los dos. */
    String get(String name) {
        switch (name) {
            case "yo": return speaker.name();
            case "yo_entero": return speaker.name() + " " + speaker.surname();
            case "apellido": return speaker.surname();
            case "tu": return listener.player() && tie.affinity() < 10 && !tie.notes().contains("sabe_nombre") ? vocative() : listener.name();
            case "tu_entero": return listener.name() + " " + listener.surname();
            case "voc": return vocative();
            case "vos": return you();
            case "oficio": return speaker.trade();
            case "tu_oficio": return listener.trade();
            case "raza": return people(speaker);
            case "tu_raza": return people(listener);
            case "anios": return speaker.ancient() ? "más de mil años" : Words.number(speaker.age(), true) + (speaker.age() == 1 ? " año" : " años");
            default:
        }
        Persona p = speaker.persona();
        if (p != null) {
            switch (name) {
                case "pueblo": return p.village();
                case "oficio_padres": return p.parentsTrade();
                case "suenio": return Persona.mine(p.dream());
                case "miedo": return Persona.mine(p.fear());
                case "gusto": return p.likes();
                default:
            }
        }
        String own = speaker.facts().get(name);
        if (own != null) return about(name, own, speaker.facts());
        String shared = data.get(name);
        if (shared != null) return about(name, shared, data);
        if (name.startsWith("tu_")) {
            if (name.equals("tu_pueblo") && listener.persona() != null) return listener.persona().village();
            String other = listener.facts().get(name.substring(3));
            if (other != null) return other;
        }
        missing.add("$" + name);
        return "";
    }

    /** Al nombrar a alguien se apunta si es mujer, para que lo que siga concuerde, lo diga quien lo diga. */
    private String about(String name, String value, Map<String, String> from) {
        String female = from.get(name + "_f");
        if (female != null) data.put("_f", female);
        return value;
    }

    private static String people(Who w) {
        return switch (w.race()) {
            case DOG -> "de la gente perro";
            case CAT -> "de la gente gato";
            case WOLF -> "de la gente lobo";
            case ANGEL -> "un ángel";
            case KITSUNE -> "kitsune";
            default -> w.race().label(w.female()).toLowerCase(Locale.ROOT);
        };
    }

    /** Como le habla: majestad, excelencia, forastero, amigo mio... */
    private String you() {
        if (!formal) return "tú";
        if (listener.title() == Title.KING) return "Vuestra Majestad";
        if (listener.heir()) return "Vuestra Alteza";
        if (listener.title() == Title.DUKE) return "Vuestra Excelencia";
        if (listener.title() == Title.COUNT || listener.title() == Title.BARON || listener.title() == Title.CACIQUE) return "Vuestra Señoría";
        return "usted";
    }

    private String vocative() {
        boolean f = listener.female();
        List<String> o = new ArrayList<>();
        if (tie.kin().equals("madre") || tie.kin().equals("padre")) return tie.kin();
        if (tie.kin().equals("conyuge") || tie.kin().equals("pareja")) {
            o.addAll(List.of("mi vida", "cariño", "mi amor", listener.name()));
            return habit(o, "voc");
        }
        if (tie.kin().equals("hijo")) return pick(List.of(f ? "hija" : "hijo", listener.name(), f ? "pequeña mía" : "pequeño mío"));
        if (tie.kin().equals("hermano")) return pick(List.of(f ? "hermana" : "hermano", listener.name()));
        if (formal || listener.rank() >= speaker.rank() + 2 && listener.rank() >= 4) {
            if (listener.title() == Title.KING) return pick(List.of("majestad", f ? "mi reina" : "mi rey", f ? "mi señora" : "mi señor"));
            if (listener.heir()) return pick(List.of("alteza", f ? "princesa" : "príncipe"));
            if (listener.title() == Title.DUKE) return pick(List.of("excelencia", f ? "señora duquesa" : "señor duque"));
            if (listener.title() == Title.COUNT) return pick(List.of(f ? "señora condesa" : "señor conde", "señoría"));
            if (listener.title() == Title.BARON) return pick(List.of(f ? "señora baronesa" : "señor barón", "señoría"));
            if (listener.title() == Title.CACIQUE) return pick(List.of(f ? "mi señora" : "mi señor", "señoría"));
            if (listener.title() == Title.KNIGHT) return f ? "mi dama" : "señor caballero";
        }
        if (tie.notes().contains("manda")) return habit(List.of("mi capitán", "mi comandante", f ? "mi señora" : "mi señor", "jefe"), "voc");
        if (listener.player()) {
            if (tie.affinity() >= 40) return pick(List.of(listener.name(), f ? "amiga" : "amigo", f ? "amiga mía" : "amigo mío", listener.name()));
            if (tie.affinity() >= 10 || tie.notes().contains("sabe_nombre")) return listener.name();
            return habit(List.of(f ? "forastera" : "forastero", f ? "viajera" : "viajero", f ? "extranjera" : "extranjero", f ? "aventurera" : "aventurero"), "voc");
        }
        if (listener.age() < 14) return pick(List.of(f ? "pequeña" : "pequeño", listener.name(), f ? "chiquilla" : "chiquillo"));
        if (tie.affinity() >= 60) return pick(List.of(listener.name(), listener.name(), f ? "amiga" : "amigo", f ? "compañera" : "compañero"));
        if (tags.contains("soldado") && tags.contains("a:soldado")) return pick(List.of(f ? "compañera" : "compañero", listener.name(), "camarada"));
        if (formal) return pick(List.of(f ? "señora" : "señor", (f ? "doña " : "don ") + listener.name()));
        return listener.name();
    }

    private String pick(List<String> options) { return options.get(random.nextInt(options.size())); }

    private String habit(List<String> options, String what) {
        return options.get((int) Math.floorMod((speaker.seed() * 31 + what.hashCode()) * 0x9E3779B97F4A7C15L >>> 17, (long) options.size()));
    }
}
