package com.miejercito.charla;

import java.util.*;

/**
 * Los textos, en piezas que se combinan. Una regla es una lista de opciones, y cada opcion puede llevar:
 * <pre>
 *   [alegre|bromista !noche x3]  condiciones: espacio es "y", | es "o", ! es "no"; x3 la hace tres veces mas probable
 *   &lt;otra.regla&gt;  &lt;otra?&gt;  &lt;noticia.$clase&gt;   otra regla, media vez si, o elegida por una variable
 *   {uno|otro|}                  una de las opciones
 *   $nombre                      un dato
 *   (tienes/tiene)               de tu o de usted
 *   cansad@  @(el/la)            segun quien habla; con # segun quien escucha y con % segun de quien se habla
 * </pre>
 * Aniadir frases solo es aniadir lineas: el motor no cambia. Sin dependencias del juego.
 */
public final class Grammar {
    private static final int MAX_DEPTH = 24;

    /** Una opcion ya preparada. */
    private record Option(String rule, String text, String[][] when, int weight, int id, Node body) {}

    private interface Node { void write(StringBuilder out, Context c, int depth); }

    private final Map<String, List<Option>> rules = new HashMap<>();

    public void add(String rule, String line) {
        String text = line;
        int weight = 1;
        List<String[]> when = new ArrayList<>();
        if (text.startsWith("[")) {
            int end = text.indexOf(']');
            for (String token : text.substring(1, end).trim().split("\\s+")) {
                if (token.matches("x\\d+")) weight = Integer.parseInt(token.substring(1));
                else if (!token.isEmpty()) when.add(token.split("\\|"));
            }
            text = text.substring(end + 1).trim();
        }
        rules.computeIfAbsent(rule, k -> new ArrayList<>())
                .add(new Option(rule, text, when.toArray(new String[0][]), weight, (rule + "\0" + line).hashCode(), new Parser(text, rule).all()));
    }

    public boolean has(String rule) { return rules.containsKey(rule); }

    public Set<String> names() { return rules.keySet(); }

    public int lines() { return rules.values().stream().mapToInt(List::size).sum(); }

    static boolean holds(String[][] when, Set<String> tags) {
        for (String[] any : when) {
            boolean ok = false;
            for (String one : any) ok |= one.startsWith("!") ? !tags.contains(one.substring(1)) : tags.contains(one);
            if (!ok) return false;
        }
        return true;
    }

    static String[][] conditions(String text) {
        if (text == null || text.isBlank()) return new String[0][];
        return Arrays.stream(text.trim().split("\\s+")).map(t -> t.split("\\|")).toArray(String[][]::new);
    }

    /** Una frase completa y repasada. */
    public String say(String rule, Context c) {
        StringBuilder out = new StringBuilder();
        expand(rule, c, out, 0);
        return Wording.polish(out.toString());
    }

    /** Igual, pero a partir de un texto con piezas dentro. */
    public String fill(String text, Context c) {
        StringBuilder out = new StringBuilder();
        new Parser(text, "suelto").all().write(out, c, 0);
        return Wording.polish(out.toString());
    }

    /** Un trozo sin repasar, para guardarlo como dato. */
    String piece(String text, Context c) {
        StringBuilder out = new StringBuilder();
        new Parser(text, "suelto").all().write(out, c, 0);
        return out.toString().trim();
    }

    private void expand(String rule, Context c, StringBuilder out, int depth) {
        List<Option> options = rules.get(rule);
        if (options == null || depth > MAX_DEPTH) {
            c.missing.add(rule);
            return;
        }
        // Las manias de cada cual no cambian: siempre elige la misma entre las que le van
        boolean habit = rule.startsWith("mio.");
        double total = 0;
        double[] weights = new double[options.size()];
        for (int i = 0; i < weights.length; i++) {
            Option o = options.get(i);
            if (!holds(o.when, c.tags)) continue;
            // Lo que encaja con mas condiciones es mas propio del momento
            weights[i] = o.weight * (habit ? 1 : (1 + o.when.length * 2.2) * c.freshness(o.id));
            total += weights[i];
        }
        if (total <= 0) return;
        double roll = (habit ? new Random(c.speaker.seed() * 31 + rule.hashCode()).nextDouble() : c.random.nextDouble()) * total;
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (weights[i] <= 0 || roll > 0) continue;
            Option o = options.get(i);
            if (!habit) c.used(o.id);
            o.body.write(out, c, depth + 1);
            return;
        }
    }

    /** Si alguna opcion de la regla vale ahora. */
    public boolean possible(String rule, Context c) {
        List<Option> options = rules.get(rule);
        return options != null && options.stream().anyMatch(o -> holds(o.when, c.tags));
    }

    /** Cuantas frases distintas salen de una regla, sin contar nombres ni condiciones. */
    public double count(String rule) { return count(rule, new HashMap<>(), 0); }

    private double count(String rule, Map<String, Double> known, int depth) {
        Double already = known.get(rule);
        if (already != null) return already;
        List<Option> options = rules.get(rule);
        if (options == null || depth > MAX_DEPTH) return 1;
        known.put(rule, 1.0);
        double sum = 0;
        for (Option o : options) sum += new Parser(o.text, rule).size(r -> r.contains("$") ? dynamic(r, known) : count(r, known, depth + 1));
        known.put(rule, sum);
        return sum;
    }

    double size(String text) {
        Map<String, Double> known = new HashMap<>();
        return new Parser(text, "suelto").size(r -> r.contains("$") ? dynamic(r, known) : count(r, known, 1));
    }

    /** Una regla elegida por una variable cuenta como la media de las que encajan. */
    private double dynamic(String rule, Map<String, Double> known) {
        String shape = java.util.regex.Pattern.quote(rule.replaceAll("\\$[a-z0-9_]+", "\u0001")).replace("\u0001", "\\E[^.]+\\Q");
        return rules.keySet().stream().filter(n -> n.matches(shape)).mapToDouble(n -> count(n, known, 1)).average().orElse(1);
    }

    /** Reglas que se nombran y no existen, y datos que se piden y nadie pone. */
    public List<String> errors(Set<String> variables) {
        List<String> found = new ArrayList<>();
        for (List<Option> options : rules.values()) {
            for (Option o : options) found.addAll(check(o.text, o.rule, variables));
        }
        return found;
    }

    List<String> check(String text, String where, Set<String> variables) {
        List<String> found = new ArrayList<>();
        new Parser(text, where).size(r -> {
            if (!r.contains("$") && !rules.containsKey(r)) found.add(where + " pide la regla " + r);
            return 1.0;
        });
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\$([a-z0-9_]+)").matcher(text);
        while (m.find()) if (!variables.contains(m.group(1))) found.add(where + " pide el dato " + m.group(1));
        return found;
    }

    /** Lee una opcion. Hace dos cosas con el mismo recorrido: prepararla y contar cuantas frases da. */
    private final class Parser {
        private final String s, where;
        private int i;

        Parser(String s, String where) {
            this.s = s;
            this.where = where;
        }

        Node all() {
            Node n = sequence("");
            if (i < s.length()) throw new IllegalArgumentException("Sobra '" + s.charAt(i) + "' en " + where + ": " + s);
            return n;
        }

        private Node sequence(String stops) {
            List<Node> parts = new ArrayList<>();
            StringBuilder plain = new StringBuilder();
            while (i < s.length() && stops.indexOf(s.charAt(i)) < 0) {
                char c = s.charAt(i);
                char mark = 0;
                if ("@#%".indexOf(c) >= 0 && i + 1 < s.length() && s.charAt(i + 1) == '(') {
                    mark = c;
                    i++;
                    c = '(';
                }
                if ("<{$(@#%".indexOf(c) < 0) {
                    plain.append(c);
                    i++;
                    continue;
                }
                if (!plain.isEmpty()) {
                    String text = plain.toString();
                    parts.add((out, x, d) -> out.append(text));
                    plain.setLength(0);
                }
                i++;
                switch (c) {
                    case '<' -> {
                        int end = until('>');
                        String name = s.substring(i, end);
                        i = end + 1;
                        boolean maybe = name.endsWith("?");
                        String rule = maybe ? name.substring(0, name.length() - 1) : name;
                        parts.add((out, x, d) -> {
                            if (!maybe || x.random.nextBoolean()) expand(rule.contains("$") ? x.resolve(rule) : rule, x, out, d);
                        });
                    }
                    case '{' -> {
                        List<Node> choices = new ArrayList<>();
                        List<String[][]> whens = new ArrayList<>();
                        do {
                            // Una opcion suelta tambien puede llevar condiciones
                            boolean only = i < s.length() && s.charAt(i) == '[';
                            int end = only ? until(']') : i;
                            whens.add(only ? conditions(s.substring(i + 1, end)) : new String[0][]);
                            if (only) i = s.startsWith("] ", end) ? end + 2 : end + 1;
                            choices.add(sequence("|}"));
                            if (i >= s.length()) throw new IllegalArgumentException("Falta } en " + where + ": " + s);
                        } while (s.charAt(i++) == '|');
                        parts.add((out, x, d) -> {
                            List<Node> fit = new ArrayList<>();
                            for (int k = 0; k < choices.size(); k++) if (holds(whens.get(k), x.tags)) fit.add(choices.get(k));
                            if (!fit.isEmpty()) fit.get(x.random.nextInt(fit.size())).write(out, x, d);
                        });
                    }
                    case '$' -> {
                        int start = i;
                        while (i < s.length() && (Character.isLowerCase(s.charAt(i)) || Character.isDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
                        String name = s.substring(start, i);
                        parts.add((out, x, d) -> out.append(x.get(name)));
                    }
                    case '(' -> {
                        Node first = sequence("/");
                        if (i >= s.length()) throw new IllegalArgumentException("Falta / en " + where + ": " + s);
                        i++;
                        Node second = sequence(")");
                        if (i >= s.length()) throw new IllegalArgumentException("Falta ) en " + where + ": " + s);
                        i++;
                        char kind = mark;
                        parts.add((out, x, d) -> (x.second(kind) ? second : first).write(out, x, d));
                    }
                    default -> {
                        char who = c;
                        parts.add((out, x, d) -> out.append(x.second(who) ? 'a' : 'o'));
                    }
                }
            }
            if (!plain.isEmpty()) {
                String text = plain.toString();
                parts.add((out, x, d) -> out.append(text));
            }
            return (out, x, d) -> parts.forEach(p -> p.write(out, x, d));
        }

        private int until(char end) {
            int at = s.indexOf(end, i);
            if (at < 0) throw new IllegalArgumentException("Falta " + end + " en " + where + ": " + s);
            return at;
        }

        double size(java.util.function.ToDoubleFunction<String> rule) { return size("", rule); }

        private double size(String stops, java.util.function.ToDoubleFunction<String> rule) {
            double product = 1;
            while (i < s.length() && stops.indexOf(s.charAt(i)) < 0) {
                char c = s.charAt(i++);
                if (c == '<') {
                    int end = until('>');
                    String name = s.substring(i, end);
                    i = end + 1;
                    boolean maybe = name.endsWith("?");
                    double n = rule.applyAsDouble(maybe ? name.substring(0, name.length() - 1) : name);
                    product *= maybe ? n + 1 : n;
                } else if (c == '{') {
                    double sum = 0;
                    do sum += size("|}", rule); while (i < s.length() && s.charAt(i++) == '|');
                    product *= sum;
                }
            }
            return product;
        }
    }
}
