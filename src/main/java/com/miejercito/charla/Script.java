package com.miejercito.charla;

import com.miejercito.reino.Mood;
import com.miejercito.voz.Tone;

import javax.annotation.Nullable;
import java.util.*;

/** Una conversacion entera entre dos vecinos, con principio, desarrollo y final. Sin dependencias del juego. */
public final class Script {
    /** Una intervencion. `first` si habla quien empezo. */
    public record Turn(boolean first, String text, Mood mood, Tone tone, boolean formal) {}

    public final String topic;
    public final List<Turn> turns;
    public final int affinity;
    /** Como se queda cada uno despues, o null si igual. */
    @Nullable public final Mood firstMood, secondMood;
    /** Huecos que nadie supo llenar: solo en las pruebas. */
    public final List<String> missing;

    private Script(String topic, List<Turn> turns, int affinity, @Nullable Mood firstMood, @Nullable Mood secondMood, List<String> missing) {
        this.topic = topic;
        this.turns = turns;
        this.affinity = affinity;
        this.firstMood = firstMood;
        this.secondMood = secondMood;
        this.missing = missing;
    }

    static String body(String line) { return line.substring(line.indexOf(' ') + 1); }

    /**
     * @param scene  etiquetas del momento: hora, tiempo, lugar, si hay noticia...
     * @param data   datos del momento: la noticia, el lugar...
     * @param female si es mujer la persona de la que se habla
     * @param worn   temas que estos dos ya han tocado hace poco
     */
    @Nullable
    public static Script write(Library library, Who a, Who b, Tie ab, Tie ba, Set<String> scene, Map<String, String> data, boolean female, Collection<String> worn,
                               Recent ofA, Recent ofB, Recent around, Random random) {
        Map<String, String> shared = new HashMap<>(data);
        Context ca = new Context(a, b, ab, scene, shared, ofA, around, random), cb = new Context(b, a, ba, scene, shared, ofB, around, random);
        ca.thirdFemale = cb.thirdFemale = female;
        Library.Topic topic = choose(library, ca, worn, random);
        if (topic == null) return null;
        topic.choices().forEach((name, options) -> shared.put(name, weighted(options, ca, random)));
        topic.data().forEach((name, text) -> shared.put(name, library.grammar.piece(text, ca)));

        List<Turn> turns = new ArrayList<>();
        boolean cold = ca.is("mal_trato"), kin = !ab.kin().isEmpty();
        int chance = random.nextInt(100);
        // No todas empiezan igual: unas con saludo y respuesta, otras con el saludo pegado al tema, otras directas
        String opening = chance < (cold ? 15 : kin ? 30 : 55) ? "<saludo>" : "";
        if (!opening.isEmpty() && random.nextInt(100) < 65) {
            turns.add(turn(library, ca, true, "", opening, random));
            turns.add(turn(library, cb, false, "", "<saludo.vuelta>", random));
            opening = "";
        }
        for (String line : topic.scripts().get(random.nextInt(topic.scripts().size()))) {
            boolean optional = line.startsWith("?");
            if (optional && random.nextBoolean()) continue;
            String head = line.substring(optional ? 1 : 0, line.indexOf(' ')), text = body(line);
            boolean first = head.charAt(0) == 'A';
            Context c = first ? ca : cb;
            if (text.startsWith("[")) {
                int end = text.indexOf(']');
                if (!Grammar.holds(Grammar.conditions(text.substring(1, end)), c.tags)) continue;
                text = text.substring(end + 1).trim();
            }
            if (first && !opening.isEmpty()) {
                text = opening + " " + text;
                opening = "";
            }
            Turn t = turn(library, c, first, head.length() > 2 ? head.substring(2) : "", text, random);
            if (!t.text.isEmpty()) turns.add(t);
        }
        if (random.nextInt(100) < (cold ? 25 : 50) && turns.size() < 9) {
            boolean last = turns.get(turns.size() - 1).first;
            turns.add(turn(library, last ? cb : ca, !last, "", "<despedida>", random));
            if (random.nextInt(100) < 55) turns.add(turn(library, last ? ca : cb, last, "", "<despedida.vuelta>", random));
        }
        List<String> missing = new ArrayList<>(ca.missing);
        missing.addAll(cb.missing);
        return new Script(topic.id(), turns, topic.affinity(), mood(topic, "A"), mood(topic, "B"), missing);
    }

    @Nullable
    private static Mood mood(Library.Topic t, String who) { return t.moods().containsKey(who) ? Mood.byTag(t.moods().get(who)) : null; }

    @Nullable
    private static Library.Topic choose(Library library, Context c, Collection<String> worn, Random random) {
        List<Library.Topic> fit = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0;
        for (Library.Topic t : library.topics.values()) {
            if (!Grammar.holds(t.when(), c.tags)) continue;
            double w = t.weight() * (worn.contains(t.id()) ? 0.05 : 1) * c.freshness(("tema " + t.id()).hashCode());
            fit.add(t);
            weights.add(w);
            total += w;
        }
        double roll = random.nextDouble() * total;
        for (int i = 0; i < fit.size(); i++) {
            roll -= weights.get(i);
            if (roll > 0) continue;
            c.used(("tema " + fit.get(i).id()).hashCode());
            return fit.get(i);
        }
        return null;
    }

    private static String weighted(List<String> options, Context c, Random random) {
        List<String> all = new ArrayList<>();
        for (String o : options) {
            String text = o;
            if (o.startsWith("[")) {
                if (!Grammar.holds(Grammar.conditions(o.substring(1, o.indexOf(']'))), c.tags)) continue;
                text = o.substring(o.indexOf(']') + 1).trim();
            }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.*) x(\\d+)$").matcher(text);
            int n = m.matches() ? Integer.parseInt(m.group(2)) : 1;
            for (int i = 0; i < n; i++) all.add(m.matches() ? m.group(1) : text);
        }
        return all.isEmpty() ? "" : all.get(random.nextInt(all.size()));
    }

    static Turn turn(Library library, Context c, boolean first, String tone, String text, Random random) {
        c.tags.removeIf(t -> t.startsWith("tono_"));
        if (!tone.isEmpty()) c.tags.add("tono_" + tone);
        String said = dress(library, c, library.grammar.fill(text, c), random);
        return new Turn(first, said, Library.mood(tone, c.speaker.mood()), Library.tone(tone, c.speaker), c.formal);
    }

    /** El sello de cada cual: una muletilla suya, un arranque propio de su caracter, un titubeo. */
    static String dress(Library library, Context c, String said, Random random) {
        if (said.isEmpty()) return said;
        // Quien aun no sabe hablar, balbucea
        if (c.is("bebe")) return library.grammar.say("balbuceo", c);
        int words = said.split(" ").length;
        // En los momentos serios no hay muletillas
        boolean grave = c.tags.contains("tono_triste") || c.tags.contains("tono_carinioso") || c.tags.contains("tono_melancolico") || c.tags.contains("tono_asustado");
        if (!grave && words >= 4 && words < 26 && random.nextInt(100) < 17) {
            String before = library.grammar.say("adorno.antes", c);
            if (!before.isEmpty() && !said.startsWith(before.split("[ .,]")[0])) said = before + " " + said;
        }
        if (!grave && words >= 6 && words < 26 && said.endsWith(".") && !said.endsWith("...") && random.nextInt(100) < 14) {
            StringBuilder tail = new StringBuilder(library.grammar.say("mio.muletilla", c));
            if (tail.length() > 1) {
                if (tail.charAt(tail.length() - 1) == '.') tail.setLength(tail.length() - 1);
                int letter = Character.isLetter(tail.charAt(0)) ? 0 : 1;
                tail.setCharAt(letter, Character.toLowerCase(tail.charAt(letter)));
                String end = tail.toString();
                said = said.substring(0, said.length() - 1) + ", " + end + (end.endsWith("?") || end.endsWith("!") ? "" : ".");
            }
        }
        if ((c.is("timido") || c.is("asustado")) && random.nextInt(100) < 22) said = Wording.stutter(said);
        return said;
    }
}
