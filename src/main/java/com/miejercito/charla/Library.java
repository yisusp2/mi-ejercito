package com.miejercito.charla;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.miejercito.reino.Mood;
import com.miejercito.voz.Tone;

import java.util.*;

/**
 * Todo lo que se puede decir: reglas de texto, temas entre vecinos, preguntas al jugador y lo que se entiende de el.
 * Se carga de data/&lt;cualquier&gt;/charla/*.json, asi que un paquete de datos puede ampliarlo sin tocar el mod.
 */
public final class Library {
    /** Un tema entre dos vecinos: cuando puede salir, lo que se decide de antemano y los guiones posibles. */
    public record Topic(String id, String[][] when, int weight, int affinity, Map<String, List<String>> choices, Map<String, String> data, List<List<String>> scripts, Map<String, String> moods) {}

    /** Una de las contestaciones a una pregunta: lo que dice el jugador, como se reconoce y lo que provoca. */
    public record Answer(String say, List<String> words, String reply, int affinity, String keep, String tone) {}

    public record Question(String id, String[][] when, int weight, String ask, List<Answer> answers, String free, String keep) {}

    /** Algo que el jugador puede querer decir. */
    public record Intent(String id, String[][] when, List<String> words, int weight, int affinity, String tone) {}

    public Grammar grammar = new Grammar();
    public final Map<String, Topic> topics = new LinkedHashMap<>();
    public final Map<String, Question> questions = new LinkedHashMap<>();
    public final Map<String, Intent> intents = new LinkedHashMap<>();

    /** Las reglas de otra, con un solo tema. */
    public void share(Library other, String topic) {
        grammar = other.grammar;
        Topic t = other.topics.get(topic);
        if (t != null) topics.put(topic, t);
    }

    public void read(JsonObject file) {
        each(file, "reglas", (id, value) -> strings(value).forEach(line -> grammar.add(id, line)));
        each(file, "temas", (id, value) -> {
            JsonObject t = value.getAsJsonObject();
            Map<String, List<String>> choices = new LinkedHashMap<>();
            each(t, "elige", (name, options) -> choices.put(name, strings(options)));
            Map<String, String> data = new LinkedHashMap<>(), moods = new HashMap<>();
            each(t, "datos", (name, text) -> data.put(name, text.getAsString()));
            each(t, "animo", (who, mood) -> moods.put(who, mood.getAsString()));
            List<List<String>> scripts = new ArrayList<>();
            JsonArray lines = t.getAsJsonArray("guion");
            if (lines.get(0).isJsonArray()) lines.forEach(s -> scripts.add(strings(s)));
            else scripts.add(strings(lines));
            topics.put(id, new Topic(id, Grammar.conditions(text(t, "si")), number(t, "peso", 10), number(t, "afinidad", 0), choices, data, scripts, moods));
        });
        each(file, "preguntas", (id, value) -> {
            JsonObject q = value.getAsJsonObject();
            List<Answer> answers = new ArrayList<>();
            q.getAsJsonArray("respuestas").forEach(e -> {
                JsonObject a = e.getAsJsonObject();
                answers.add(new Answer(text(a, "di"), words(text(a, "oye")), text(a, "contesta"), number(a, "afinidad", 0), text(a, "guarda"), text(a, "tono")));
            });
            questions.put(id, new Question(id, Grammar.conditions(text(q, "si")), number(q, "peso", 10), text(q, "pregunta"), answers, text(q, "libre"), text(q, "guarda")));
        });
        each(file, "intenciones", (id, value) -> {
            JsonObject i = value.getAsJsonObject();
            intents.put(id, new Intent(id, Grammar.conditions(text(i, "si")), words(text(i, "oye")), number(i, "peso", 10), number(i, "afinidad", 0), text(i, "tono")));
        });
    }

    private static void each(JsonObject o, String key, java.util.function.BiConsumer<String, JsonElement> action) {
        if (o.has(key)) o.getAsJsonObject(key).entrySet().forEach(e -> action.accept(e.getKey(), e.getValue()));
    }

    private static List<String> strings(JsonElement e) {
        if (!e.isJsonArray()) return List.of(e.getAsString());
        List<String> out = new ArrayList<>();
        e.getAsJsonArray().forEach(x -> out.add(x.getAsString()));
        return out;
    }

    private static List<String> words(String text) { return text.isEmpty() ? List.of() : Arrays.stream(text.split("\\|")).map(Words::plain).toList(); }

    private static String text(JsonObject o, String key) { return o.has(key) ? o.get(key).getAsString() : ""; }

    private static int number(JsonObject o, String key, int def) { return o.has(key) ? o.get(key).getAsInt() : def; }

    /** El tono que pide un texto: un estado de animo o uno de los modos de hablar. */
    public static Mood mood(String tag, Mood otherwise) {
        return switch (tag) {
            case "" -> otherwise;
            case "broma" -> Mood.HAPPY;
            case "orden" -> Mood.PROUD;
            case "secreto", "formal" -> Mood.CALM;
            default -> Mood.byTag(tag);
        };
    }

    public static Tone tone(String tag, Who who) {
        switch (tag) {
            case "broma": return Tone.AMUSED;
            case "orden": return Tone.FIRM;
            case "secreto": return Tone.SECRET;
            case "formal": return Tone.FORMAL;
            case "": break;
            default: return Mood.byTag(tag).tone;
        }
        if (who.mood() != Mood.CALM) return who.mood().tone;
        // Sin nada especial, cada cual suena a lo que es
        if (who.persona() != null) {
            switch (who.persona().trait()) {
                case SHY: return Tone.SHY;
                case CHEERFUL: return Tone.HAPPY;
                case BRAVE: return Tone.FIRM;
                default:
            }
        }
        if (who.rank() >= 4) return Tone.FORMAL;
        return Tone.CALM;
    }

    /** Lo que esta mal escrito en los textos: reglas que no existen y datos que nadie pone. */
    public List<String> errors() {
        Set<String> known = new HashSet<>(KNOWN);
        topics.values().forEach(t -> {
            known.addAll(t.choices.keySet());
            known.addAll(t.data.keySet());
        });
        List<String> found = new ArrayList<>(grammar.errors(known));
        for (Topic t : topics.values()) {
            t.data.values().forEach(d -> found.addAll(grammar.check(d, "tema " + t.id, known)));
            for (List<String> script : t.scripts) for (String line : script) {
                if (!line.matches("(?s)\\??[AB](\\+\\S+)? .*")) found.add("tema " + t.id + ": linea rara: " + line);
                found.addAll(grammar.check(Script.body(line), "tema " + t.id, known));
            }
        }
        for (Question q : questions.values()) {
            found.addAll(grammar.check(q.ask, "pregunta " + q.id, known));
            for (Answer a : q.answers) {
                found.addAll(grammar.check(a.say, "pregunta " + q.id, known));
                found.addAll(grammar.check(a.reply, "pregunta " + q.id, known));
            }
            found.addAll(grammar.check(q.free, "pregunta " + q.id, known));
        }
        for (String id : intents.keySet()) if (!grammar.has("r." + id)) found.add("intencion " + id + " sin regla r." + id);
        return found;
    }

    /** Datos que pone el motor. */
    static final Set<String> KNOWN = Set.of("yo", "yo_entero", "apellido", "tu", "tu_entero", "voc", "vos", "oficio", "tu_oficio", "raza", "tu_raza", "anios",
            "pueblo", "oficio_padres", "suenio", "miedo", "gusto",
            // De la ficha: con tu_ delante, los de quien escucha
            "madre", "padre", "hermano", "hijo", "pareja", "hijos", "hermanos", "ciudad", "reino", "rey", "casa_real", "cacique", "senior", "difunto",
            "amigo", "rival", "amado", "tu_ciudad", "tu_reino", "tu_pueblo", "tu_gusto",
            // De la noticia, el recuerdo o lo que acaba de decir el jugador
            "noticia", "na", "nb", "nlugar", "cuando", "plan", "dicho", "vida", "bajas", "escuadron", "jugador", "comida");

    /** Cuantas conversaciones completas distintas puede haber de un tema, sin contar nombres. */
    public double count(Topic t) {
        double sum = 0;
        for (List<String> script : t.scripts) {
            double one = 1;
            for (String line : script) {
                one *= grammar.size(Script.body(line)) + (line.startsWith("?") ? 1 : 0);
            }
            sum += one;
        }
        for (List<String> options : t.choices.values()) sum *= options.size();
        return sum;
    }
}
