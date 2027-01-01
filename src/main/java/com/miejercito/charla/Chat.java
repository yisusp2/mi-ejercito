package com.miejercito.charla;

import com.miejercito.reino.Mood;
import com.miejercito.voz.Tone;

import javax.annotation.Nullable;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** La conversacion con un jugador: entiende lo que dice, contesta, pregunta y se acuerda. Sin dependencias del juego. */
public final class Chat {
    /** Lo que se sabe en el momento de contestar. Cambia de una frase a otra. */
    public record Moment(Who npc, Who player, Tie tie, Tie back, Set<String> scene, Map<String, String> data, boolean female, Recent own, Recent around) {}

    /**
     * @param affinity lo que cambia la relacion
     * @param keep     algo que recordar, "clase:texto", o vacio
     * @param bye      si se ha despedido
     */
    public record Reply(String text, Mood mood, Tone tone, int affinity, String keep, boolean bye) {}

    /** Una frase preparada para que la diga el jugador. */
    public record Option(String label, String intent, int answer) {}

    private final Library library;
    private final Random random;
    @Nullable private Library.Question pending;
    private String lastIntent = "";
    private int turns;
    private final Deque<String> heard = new ArrayDeque<>();
    private final Set<String> asked = new HashSet<>();
    public final List<Option> options = new ArrayList<>();
    public final List<String> missing = new ArrayList<>();

    public Chat(Library library, Random random) {
        this.library = library;
        this.random = random;
    }

    private Context context(Moment m) {
        Context c = new Context(m.npc, m.player, m.tie, m.scene, new HashMap<>(m.data), m.own, m.around, random);
        c.thirdFemale = m.female;
        return c;
    }

    /** El saludo: retoma lo que quedo pendiente, cuenta la novedad o solo saluda. */
    public Reply open(Moment m) {
        Context c = context(m);
        String text = "<hola>";
        if (c.is("recuerda_plan") && ask("plan", c)) text += " " + pending.ask();
        else if (c.is("hay_noticia") && !c.is("mal_trato") && random.nextInt(100) < 45) text += " <noticia.entrada> <noticia.$noticia>";
        else if (random.nextInt(100) < 55) text += " <hola.sigue>";
        return finish(m, c, text, "", 0, "");
    }

    private boolean ask(String id, Context c) {
        Library.Question q = library.questions.get(id);
        if (q == null || !Grammar.holds(q.when(), c.tags)) return false;
        pending = q;
        asked.add(id);
        return true;
    }

    /** El jugador elige una de las frases que se le ofrecen. */
    public Reply pick(Moment m, int index) {
        Option o = options.get(index);
        if (o.answer >= 0 && pending != null) return answered(m, pending.answers().get(o.answer), o.label);
        return reply(m, o.intent, "");
    }

    /** Una frase suelta por algo que ha hecho el jugador: una orden, un regalo... */
    public Reply line(Moment m, String text, String tone) {
        Context c = context(m);
        if (!tone.isEmpty()) c.tags.add("tono_" + tone);
        String said = Script.dress(library, c, library.grammar.fill(text, c), random);
        missing.addAll(c.missing);
        suggest(m);
        return new Reply(said, Library.mood(tone, m.npc.mood()), Library.tone(tone, m.npc), 0, "", false);
    }

    /** Lo que dice el jugador de viva voz al elegir una frase, si hay alguna en ese hueco. */
    public String label(int index) { return index >= 0 && index < options.size() ? options.get(index).label() : ""; }

    /** El jugador pulsa un boton o dice algo de un tema concreto. */
    public Reply about(Moment m, String intent) { return reply(m, intent, ""); }

    private static final Pattern PLAN = Pattern.compile("(?iu)\\b(?:voy a|tengo que|quiero|pienso|necesito|me voy a|intentaré|debo)\\s+((?:\\p{L}*(?:ar|er|ir|ír|arme|erme|irme|arlo|erlo|irlo|arla|erla|irla|arlos|erlos|arles))\\b[^.,;!?]*)");
    private static final Pattern GOING = Pattern.compile("(?iu)\\b(?:voy a|tengo que|mañana|pienso|intentaré)\\s");
    private static final Pattern NAME = Pattern.compile("(?iu)\\b(?:me llamo|mi nombre es|puedes llamarme|llámame)\\s+(\\p{L}{2,20})");
    private static final Pattern HURT = Pattern.compile("(me quiero morir|quiero morirme|quiero morir|suicid|quitarme la vida|matarme|hacerme danio|hacerme dano|autolesi|cortarme las venas|no quiero vivir|no quiero seguir viv)");

    /** El jugador escribe lo que quiere. */
    public Reply hear(Moment m, String text) {
        String plain = Words.plain(text);
        // Si alguien parece estar mal de verdad, se acaba el personaje
        if (HURT.matcher(plain).find()) {
            pending = null;
            return new Reply("Salgo un momento del personaje, porque esto importa más que el juego. Si lo estás pasando mal o piensas en hacerte daño, habla ahora con alguien de confianza"
                    + " o llama a emergencias: 112 en España y Europa, 911 en buena parte de América. No tienes que pasar por esto a solas.", Mood.CALM, Tone.TENDER, 0, "", false);
        }
        if (pending != null) {
            Library.Answer best = null;
            int score = 0;
            for (Library.Answer a : pending.answers()) {
                int s = score(a.words(), plain);
                if (s > score) {
                    score = s;
                    best = a;
                }
            }
            Library.Intent intent = understand(m, plain);
            // Una contestacion clara gana; si ha cambiado de tema del todo, se le sigue a el
            // Contar lo que va a hacer pesa mas que una palabra suelta que suene a respuesta
            boolean plans = GOING.matcher(text).find() && PLAN.matcher(text).find() && !text.contains("?") && !pending.id().equals("plan");
            if (best != null && !(plans && score < 2) && (intent == null || score >= score(intent.words(), plain))) return answered(m, best, text);
            if (!plans && intent == null && !pending.free().isEmpty()) {
                Library.Question q = pending;
                pending = null;
                Context c = context(m);
                c.put("dicho", tidy(Words.turned(text, c.formal)));
                return finish(m, c, q.free(), "", 1, q.keep().isEmpty() ? "" : q.keep() + ":" + tidy(text));
            }
        }
        Matcher name = NAME.matcher(text);
        if (name.find()) return reply(m, "me_llamo", Words.capital(name.group(1)));
        Library.Intent intent = understand(m, plain);
        Matcher plan = PLAN.matcher(text);
        if (plan.find() && (intent == null || score(intent.words(), plain) < 2 && !text.contains("?"))) {
            Context c = context(m);
            String what = tidy(plan.group(1));
            if (what.length() >= 4 && what.length() <= 70) {
                pending = null;
                c.put("plan", Words.turned(what, c.formal));
                return finish(m, c, "<r.plan>", "", 2, "plan:" + what);
            }
        }
        if (intent != null) return reply(m, intent.id(), "");
        pending = null;
        Context c = context(m);
        return finish(m, c, text.contains("?") ? "<r.no_se>" : "<r.escucha>", "", 0, "");
    }

    private static String tidy(String text) { return text.strip().replaceAll("[.!?¡¿…\\s]+$", "").replaceAll("[<>{}$@#%\\[\\]|/()]", ""); }

    @Nullable
    private Library.Intent understand(Moment m, String plain) {
        Library.Intent best = null;
        int score = 0;
        for (Library.Intent i : library.intents.values()) {
            // Un si o un no solo lo son si van casi solos
            if ((i.id().equals("si") || i.id().equals("no")) && plain.split(" ").length > 3) continue;
            int s = score(i.words(), plain);
            if (s > score) {
                score = s;
                best = i;
            }
        }
        return best;
    }

    /** Las expresiones largas dicen mas que las palabras sueltas. Una palabra acabada en * vale como principio de otras. */
    private static int score(List<String> words, String plain) {
        String text = " " + plain + " ";
        int best = 0;
        for (String w : words) {
            if (w.isEmpty()) continue;
            boolean open = w.length() > 4 && !w.contains(" ");
            if (text.contains(" " + w + (open ? "" : " "))) best = Math.max(best, w.split(" ").length * 2 - 1 + (w.length() > 7 ? 1 : 0));
        }
        return best;
    }

    private Reply answered(Moment m, Library.Answer a, String said) {
        Library.Question q = pending;
        pending = null;
        Context c = context(m);
        c.put("dicho", tidy(Words.turned(said, c.formal)));
        return finish(m, c, a.reply(), a.tone(), a.affinity(), a.keep());
    }

    private Reply reply(Moment m, String id, String detail) {
        pending = null;
        Context c = context(m);
        if (!detail.isEmpty()) c.put("dicho", detail);
        Library.Intent i = library.intents.get(id);
        boolean again = heard.contains(id) && !id.equals("si") && !id.equals("no");
        if (again) c.tags.add("repetido");
        if (!lastIntent.isEmpty()) c.tags.add("tras_" + lastIntent);
        heard.addLast(id);
        if (heard.size() > 5) heard.removeFirst();
        String text = "<r." + id + ">";
        // A veces sigue hablando de lo mismo
        if (!again && library.grammar.has("r." + id + ".mas") && random.nextInt(100) < 45) text += " <r." + id + ".mas>";
        lastIntent = id;
        String keep = id.equals("me_llamo") ? "nombre:" + detail : id.equals("soy_mujer") ? "genero:f" : id.equals("soy_hombre") ? "genero:m" : id.equals("insulto") ? "ofensa:" : "";
        return finish(m, c, text, i == null ? "" : i.tone(), again ? 0 : i == null ? 0 : i.affinity(), keep);
    }

    private Reply finish(Moment m, Context c, String text, String tone, int affinity, String keep) {
        turns++;
        boolean bye = lastIntent.equals("adios");
        c.tags.removeIf(t -> t.startsWith("tono_"));
        if (!tone.isEmpty()) c.tags.add("tono_" + tone);
        String said = Script.dress(library, c, library.grammar.fill(text, c), random);
        if (said.isEmpty()) said = library.grammar.say("r.escucha", c);
        // De vez en cuando es el quien pregunta
        if (pending == null && !bye && affinity >= 0 && !tone.equals("enfadado") && !c.is("mal_trato") && turns > 1 && said.length() < 190 && !said.endsWith("?") && random.nextInt(100) < 38) {
            List<Library.Question> fit = library.questions.values().stream()
                    .filter(q -> !asked.contains(q.id()) && q.weight() > 0 && Grammar.holds(q.when(), c.tags)).toList();
            int total = fit.stream().mapToInt(Library.Question::weight).sum(), roll = total == 0 ? 0 : random.nextInt(total);
            for (Library.Question q : fit) {
                roll -= q.weight();
                if (roll >= 0) continue;
                pending = q;
                asked.add(q.id());
                said += " " + library.grammar.fill(q.ask(), c);
                break;
            }
        }
        missing.addAll(c.missing);
        suggest(m);
        return new Reply(said, Library.mood(tone, m.npc.mood()), Library.tone(tone, m.npc), affinity, keep, bye);
    }

    /** Las frases que se le ofrecen al jugador: las de la pregunta pendiente o temas que vienen a cuento. */
    private void suggest(Moment m) {
        options.clear();
        Context me = new Context(m.player, m.npc, m.back, m.scene, new HashMap<>(m.data), new Recent(8), new Recent(8), random);
        me.thirdFemale = m.female;
        if (pending != null) {
            for (int i = 0; i < pending.answers().size() && options.size() < 4; i++) {
                String say = pending.answers().get(i).say();
                if (say.isEmpty()) continue;
                options.add(new Option(library.grammar.fill(say, me), "", i));
            }
        }
        Context npc = context(m);
        List<Library.Intent> fit = new ArrayList<>(library.intents.values().stream()
                .filter(i -> i.weight() > 0 && !heard.contains(i.id()) && library.grammar.has("di." + i.id()) && Grammar.holds(i.when(), npc.tags)).toList());
        while (options.size() < 5 && !fit.isEmpty()) {
            int roll = random.nextInt(fit.stream().mapToInt(Library.Intent::weight).sum());
            for (Iterator<Library.Intent> it = fit.iterator(); it.hasNext(); ) {
                Library.Intent i = it.next();
                roll -= i.weight();
                if (roll >= 0) continue;
                it.remove();
                String label = library.grammar.say("di." + i.id(), me);
                if (!label.isEmpty()) options.add(new Option(label, i.id(), -1));
                break;
            }
        }
        missing.addAll(me.missing);
    }
}
