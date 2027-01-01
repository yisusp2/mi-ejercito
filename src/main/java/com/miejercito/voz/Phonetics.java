package com.miejercito.voz;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Del texto en castellano a los sonidos que se pronuncian, con sus silabas fuertes y sus pausas. Sin dependencias del juego. */
public final class Phonetics {
    private Phonetics() {}

    /** Como acaba un trozo de frase: decide la melodia y la pausa. */
    public enum End { COMMA, STATEMENT, QUESTION, WONDER, EXCLAMATION, SUSPENSE }

    /** Un sonido; `stress` si es la vocal de la silaba fuerte. */
    public record Sound(char id, boolean stress) {}

    public record Phrase(List<Sound> sounds, End end) {}

    private static final Set<String> WEAK = Set.of("el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "a", "al", "en", "con", "por",
            "para", "que", "y", "e", "o", "u", "ni", "mi", "tu", "su", "mis", "tus", "sus", "me", "te", "se", "le", "lo", "nos", "os", "les", "si",
            "como", "cuando", "donde", "pero", "sin", "sobre", "entre", "hasta", "desde", "pues", "porque", "aunque", "vuestra", "vuestro", "don");
    private static final Set<String> ASKING = Set.of("qué", "quién", "quiénes", "cómo", "cuándo", "dónde", "cuál", "cuáles", "cuánto", "cuánta",
            "cuántos", "cuántas", "adónde");

    public static List<Phrase> read(String text) {
        List<Phrase> phrases = new ArrayList<>();
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean asking = false, shouting = false;
        String clean = text.toLowerCase(Locale.ROOT) + ".";
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (Character.isLetter(c)) {
                word.append(c);
                continue;
            }
            if (!word.isEmpty()) {
                words.add(word.toString());
                word.setLength(0);
            }
            if (Character.isDigit(c)) {
                int j = i;
                while (j < clean.length() && Character.isDigit(clean.charAt(j))) j++;
                words.addAll(List.of(number(Integer.parseInt(clean.substring(i, Math.min(j, i + 9)))).split(" ")));
                i = j - 1;
                continue;
            }
            End end = null;
            switch (c) {
                case '¿' -> asking = true;
                case '¡' -> shouting = true;
                case '?' -> {
                    end = wonder(words) ? End.WONDER : End.QUESTION;
                    asking = false;
                }
                case '!' -> {
                    end = End.EXCLAMATION;
                    shouting = false;
                }
                case '.' -> {
                    end = i + 2 < clean.length() && clean.startsWith("...", i) ? End.SUSPENSE : End.STATEMENT;
                    if (end == End.SUSPENSE) i += 2;
                }
                case '…' -> end = End.SUSPENSE;
                case ',', ';', ':', '(', ')', '—' -> end = shouting && !asking ? End.EXCLAMATION : End.COMMA;
                default -> {}
            }
            if (end == null || words.isEmpty()) continue;
            phrases.add(new Phrase(sounds(words), end));
            words.clear();
        }
        return phrases;
    }

    private static boolean wonder(List<String> words) {
        for (int i = 0; i < Math.min(3, words.size()); i++) if (ASKING.contains(words.get(i))) return true;
        return false;
    }

    private static List<Sound> sounds(List<String> words) {
        List<Sound> all = new ArrayList<>();
        for (String word : words) all.addAll(word(word));
        // Lo que cambia al juntarse con el sonido vecino, tambien entre palabras
        List<Sound> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            char c = all.get(i).id, last = out.isEmpty() ? '_' : out.get(out.size() - 1).id, next = i + 1 < all.size() ? all.get(i + 1).id : '_';
            boolean free = last != '_' && "mnJN".indexOf(last) < 0;
            if (c == 'b' && free) c = 'B';
            if (c == 'd' && free && last != 'l') c = 'D';
            if (c == 'g' && free) c = 'G';
            if (c == 'n' && "pbmB".indexOf(next) >= 0) c = 'm';
            if (c == 'n' && "kgxw".indexOf(next) >= 0) c = 'J';
            if (c == last && "aeiou".indexOf(c) < 0) continue;
            if (c == 'R' && last == 'r') out.remove(out.size() - 1);
            if (c == 'r' && last == 'R') continue;
            out.add(new Sound(c, all.get(i).stress));
        }
        return out;
    }

    private static boolean vowel(char c) { return "aeiouáéíóúü".indexOf(c) >= 0; }

    private static List<Sound> word(String w) {
        StringBuilder out = new StringBuilder();
        int marked = -1;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i), n = i + 1 < w.length() ? w.charAt(i + 1) : '_', p = i > 0 ? w.charAt(i - 1) : '_';
            boolean soft = "eiéí".indexOf(n) >= 0;
            switch (c) {
                case 'á', 'é', 'í', 'ó', 'ú' -> {
                    marked = out.length();
                    out.append("aeiou".charAt("áéíóú".indexOf(c)));
                }
                case 'a', 'e', 'o' -> out.append(c);
                case 'i' -> out.append(glide(w, i, 'i', 'j', 'I'));
                case 'u', 'ü' -> out.append(glide(w, i, 'u', 'w', 'U'));
                case 'y' -> {
                    if (w.length() == 1) out.append('i');
                    else if (vowel(n)) out.append('Y');
                    else out.append(vowel(p) ? 'I' : 'i');
                }
                case 'b', 'v' -> out.append('b');
                case 'c' -> {
                    if (n == 'h') {
                        out.append('C');
                        i++;
                    } else out.append(soft ? 'T' : 'k');
                }
                case 'd' -> out.append('d');
                case 'f' -> out.append('f');
                case 'g' -> {
                    if (soft) out.append('x');
                    else {
                        out.append('g');
                        if (n == 'u' && i + 2 < w.length() && "eiéí".indexOf(w.charAt(i + 2)) >= 0) i++;
                    }
                }
                case 'h' -> {
                    if (i == 0 && n == 'i' && w.length() > 2 && "eé".indexOf(w.charAt(2)) >= 0) {
                        out.append('Y');
                        i++;
                    }
                }
                case 'j' -> out.append('x');
                case 'k' -> out.append('k');
                case 'l' -> {
                    if (n == 'l') {
                        out.append('Y');
                        i++;
                    } else out.append('l');
                }
                case 'm' -> out.append('m');
                case 'n' -> out.append('n');
                case 'ñ' -> out.append('N');
                case 'p' -> {
                    if (i > 0 || n != 's') out.append('p');
                }
                case 'q' -> {
                    out.append('k');
                    if (n == 'u') i++;
                }
                case 'r' -> {
                    if (n == 'r') {
                        out.append('R');
                        i++;
                    } else out.append(i == 0 || "lns".indexOf(p) >= 0 ? 'R' : 'r');
                }
                case 's' -> out.append('s');
                case 't' -> out.append('t');
                case 'w' -> out.append('w');
                case 'x' -> out.append(i == 0 ? "s" : w.startsWith("méx") || w.startsWith("mex") ? "x" : "ks");
                case 'z' -> out.append('T');
                default -> {}
            }
        }
        List<Integer> centres = new ArrayList<>();
        for (int i = 0; i < out.length(); i++) if ("aeiou".indexOf(out.charAt(i)) >= 0) centres.add(i);
        int strong = -1;
        if (!WEAK.contains(w) && !centres.isEmpty()) {
            char last = w.charAt(w.length() - 1);
            strong = marked >= 0 ? marked : centres.get(Math.max(0, centres.size() - (centres.size() > 1 && (vowel(last) || last == 'n' || last == 's') ? 2 : 1)));
        }
        List<Sound> sounds = new ArrayList<>();
        for (int i = 0; i < out.length(); i++) sounds.add(new Sound(out.charAt(i), i == strong));
        return sounds;
    }

    /** La i y la u sin acento se deslizan hacia la vocal de al lado. */
    private static char glide(String w, int i, char full, char before, char after) {
        char p = i > 0 ? w.charAt(i - 1) : '_', n = i + 1 < w.length() ? w.charAt(i + 1) : '_';
        if (vowel(n) && !(p != '_' && vowel(p) && "iu".indexOf(n) < 0 && "iu".indexOf(p) < 0 && false)) return before;
        if ("aeoáéó".indexOf(p) >= 0) return after;
        return full;
    }

    private static final String[] UNITS = {"cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece",
            "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidós", "veintitrés", "veinticuatro",
            "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve"};
    private static final String[] TENS = {"", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa"};
    private static final String[] HUNDREDS = {"", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos",
            "ochocientos", "novecientos"};

    /** El numero en palabras. */
    public static String number(int n) {
        if (n < 0) return "menos " + number(-n);
        if (n < 30) return UNITS[n];
        if (n < 100) return TENS[n / 10] + (n % 10 == 0 ? "" : " y " + UNITS[n % 10]);
        if (n == 100) return "cien";
        if (n < 1000) return HUNDREDS[n / 100] + (n % 100 == 0 ? "" : " " + number(n % 100));
        if (n < 1000000) return (n < 2000 ? "mil" : shorten(number(n / 1000)) + " mil") + (n % 1000 == 0 ? "" : " " + number(n % 1000));
        return n / 1000000 == 1 ? "un millón" : shorten(number(n / 1000000)) + " millones";
    }

    private static String shorten(String s) { return s.endsWith("uno") ? s.substring(0, s.length() - 1) : s; }
}
