package com.miejercito.charla;

import com.miejercito.reino.Mood;
import com.miejercito.reino.Persona;
import com.miejercito.reino.Race;
import com.miejercito.reino.Title;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lo que el motor de conversacion necesita saber de alguien.
 *
 * @param job   oficio en una palabra (granjero, guardia, rey...); vacio si no tiene
 * @param facts datos suyos que pueden nombrarse: madre, hermano, ciudad, reino...
 * @param extra etiquetas propias: memoria, situacion familiar, lo que piensa de otras razas...
 */
public record Who(UUID id, String name, String surname, boolean female, boolean player, long age, Race race, Race blood, @Nullable Persona persona,
                  @Nullable Persona.Manner manner, String job, String trade, Title title, boolean heir, Mood mood, Map<String, String> facts, Set<String> extra) {

    public long seed() { return id.getMostSignificantBits() ^ id.getLeastSignificantBits(); }

    /** Que lugar ocupa: cuanto mas alto, mas respeto se le debe. */
    public int rank() {
        if (title == Title.KING) return 9;
        if (heir) return 8;
        return switch (title) {
            case DUKE -> 7;
            case COUNT -> 6;
            case BARON, CACIQUE -> 5;
            case KNIGHT -> 4;
            default -> extra.contains("oficial") ? 3 : extra.contains("soldado") || extra.contains("clero") ? 2 : 1;
        };
    }

    public boolean ancient() { return age >= 900; }

    public String stage() { return age < 3 ? "bebe" : age < 12 ? "nino" : age < 18 ? "adolescente" : age < 50 || race.ancient() && !ancient() ? "adulto" : "mayor"; }

    private static final Map<Persona.Trait, String> TRAITS = Map.of(Persona.Trait.BRAVE, "valiente", Persona.Trait.SHY, "timido", Persona.Trait.CHEERFUL, "alegre",
            Persona.Trait.GRUMPY, "grunon", Persona.Trait.WISE, "sabio", Persona.Trait.AMBITIOUS, "ambicioso", Persona.Trait.LOYAL, "leal", Persona.Trait.CURIOUS, "curioso");

    public static String tag(Persona.Trait trait) { return TRAITS.get(trait); }

    public static String tag(Race race) {
        return switch (race) {
            case HUMAN -> "humano";
            case ELF -> "elfo";
            case DWARF -> "enano";
            case DOG -> "perro";
            case CAT -> "gato";
            case WOLF -> "lobo";
            case ANGEL -> "angel";
            case DEMON -> "demonio";
            case KITSUNE -> "kitsune";
        };
    }

    /** Todo lo que es, en palabras que los textos pueden pedir. */
    public Set<String> tags() {
        Set<String> t = new LinkedHashSet<>(extra);
        t.add(female ? "mujer" : "hombre");
        String stage = stage();
        t.add(stage);
        if (stage.equals("bebe")) t.add("nino");
        if (age < 18) t.add("menor");
        if (ancient()) t.add("antiguo");
        t.add(tag(race));
        if (race.beast()) t.add("bestia");
        if (blood != race) {
            t.add("mestizo");
            t.add("sangre_" + tag(blood));
        }
        if (player) t.add("jugador");
        else t.add(mood.tag);
        if (persona != null) {
            t.add(tag(persona.trait()));
            t.addAll(persona.tags());
        }
        if (manner != null) t.add(manner.tag);
        if (!job.isEmpty()) t.add(job);
        if (title == Title.KING) t.add("corona");
        if (heir) t.add("heredero");
        if (title == Title.CACIQUE) t.add("cacique");
        if (title == Title.DUKE) t.add("duque");
        if (title == Title.COUNT) t.add("conde");
        if (title == Title.BARON) t.add("baron");
        if (title == Title.KNIGHT) t.add("caballero");
        if (rank() >= 4) t.add("noble");
        if (rank() <= 2) t.add("pueblo");
        return t;
    }
}
