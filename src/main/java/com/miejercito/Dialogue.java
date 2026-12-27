package com.miejercito;

import com.miejercito.reino.Census;
import com.miejercito.reino.Persona;
import com.miejercito.reino.Person;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** Respuestas sin inteligencia artificial: reconoce los temas mas habituales. */
final class Dialogue {
    private Dialogue() {}

    static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private static boolean has(String text, String... words) {
        for (String word : words) {
            if (text.matches(".*\\b" + word + ".*")) return true;
        }
        return false;
    }

    static String reply(Person p, Census census, String job, String message) {
        String m = normalize(message);
        Persona persona = Persona.of(p);
        if (has(m, "hola", "buenas", "saludos")) return persona.trait().greeting;
        if (has(m, "gracias")) return "No hay de qué.";
        if (has(m, "comerci", "vende", "compra")) return "Si tengo oficio, pulsa Comerciar y vemos qué hay.";
        if (has(m, "nombre", "quien eres", "te llamas")) return "Soy " + p.fullName() + ".";
        if (has(m, "raza", "orejas", "cola", "elfo", "enano", "bestia")) {
            return "Lo mío viene de familia: " + p.genome.race().label(p.genome.female()) + ".";
        }
        if (has(m, "familia", "padre", "madre", "hermano")) {
            return "Mi madre es " + name(census, p.mother) + " y mi padre, " + name(census, p.father)
                    + ". Hermanos: " + census.siblings(p).size() + ".";
        }
        if (has(m, "casad", "pareja", "esposa", "marido")) {
            return p.spouse == null ? "No, sigo sin pareja." : "Sí, con " + name(census, p.spouse) + ".";
        }
        if (has(m, "hijo")) {
            List<Person> children = census.children(p);
            return children.isEmpty() ? "No tengo hijos." : "Tengo " + children.size() + ". El primero es "
                    + children.get(0).name + ".";
        }
        if (has(m, "de donde", "origen", "pueblo", "naciste")) {
            return "Soy de " + persona.village() + ". Los míos eran " + persona.parentsTrade() + ".";
        }
        if (has(m, "pasado", "historia", "infancia", "nino", "cuentame")) {
            return "De pequeño " + persona.childhood() + ", hasta que " + persona.turningPoint()
                    + ". Vine " + persona.reason() + ".";
        }
        if (has(m, "sueno", "quieres ser", "deseo")) return "Me gustaría " + persona.dream() + ".";
        if (has(m, "miedo", "temes", "asusta")) return "Entre nosotros: " + persona.fear() + ".";
        if (has(m, "gusta", "aficion", "favorit")) return "Me encanta " + persona.likes() + ".";
        if (has(m, "secreto")) {
            return persona.trait() == Persona.Trait.SHY ? "N-no tengo secretos..."
                    : "No se lo digas a nadie: " + persona.secret() + ".";
        }
        if (has(m, "trabajo", "oficio", "haces", "eres")) return "Ahora mismo: " + job + ". " + persona.trait().remark;
        if (has(m, "como estas", "que tal", "como vas")) return persona.trait().remark;
        return persona.trait().remark + " De eso no sé mucho; pregúntame por mi familia, mi pasado o mis sueños.";
    }

    private static String name(Census census, java.util.UUID id) {
        Person person = census.find(id);
        return person == null ? "alguien a quien no conocí" : person.fullName() + (person.alive ? "" : ", que en paz descanse");
    }
}
