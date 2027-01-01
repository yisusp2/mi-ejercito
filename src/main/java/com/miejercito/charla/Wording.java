package com.miejercito.charla;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repaso final de una frase: contracciones, conjunciones, espacios, mayusculas y punto. Sin dependencias del juego. */
final class Wording {
    private Wording() {}

    private static final Pattern DE_EL = Pattern.compile("\\b([dD])e el (?=\\p{L})"), A_EL = Pattern.compile("\\b([aA]) el (?=\\p{L})"),
            Y_I = Pattern.compile("(?<![\\p{L}¿¡])([yY]) (?=(?:[iíIÍ]|[hH][iíIÍ])(?![eéaáoó]))"), O_O = Pattern.compile("(?<!\\p{L})([oO]) (?=(?:[oóOÓ]|[hH][oóOÓ]))"),
            TWICE = Pattern.compile("(?iu)(?<!\\p{L})(de|la|el|los|las|que|en|con|un|una|me|te|se|mi|tu|su|por|para|a|al|del) \\1(?!\\p{L})"),
            ARTICLE_A = Pattern.compile("(?iu)(?<!\\p{L})(la) (?=(?:agua|alma|águila|hacha|hambre|arma|aula)(?!\\p{L}))");

    static String polish(String raw) {
        String s = raw.replaceAll("\\s+", " ").trim();
        s = Y_I.matcher(s).replaceAll(m -> m.group(1).equals("y") ? "e " : "E ");
        s = O_O.matcher(s).replaceAll(m -> m.group(1).equals("o") ? "u " : "U ");
        s = DE_EL.matcher(s).replaceAll("$1el ");
        s = A_EL.matcher(s).replaceAll("$1l ");
        s = ARTICLE_A.matcher(s).replaceAll(m -> m.group(1).startsWith("L") ? "El " : "el ");
        s = TWICE.matcher(s).replaceAll("$1");
        s = s.replaceAll(" +([,.;:!?…])", "$1").replaceAll("([¿¡]) +", "$1").replaceAll(",+", ",").replaceAll(",([.!?…;:])", "$1").replaceAll("([.!?…]),", "$1")
                .replaceAll("([!?]) ?\\.(?!\\.)", "$1").replaceAll("(?<!\\.)\\.\\.(?!\\.)", ".").replaceAll("\\.{4,}", "...").replaceAll("([,;:])(?=\\p{L})", "$1 ")
                .replaceAll("([.!?…])(?=[\\p{L}¿¡])", "$1 ").replaceAll("^[,;:. ]+(?!\\.)", "");
        StringBuilder out = new StringBuilder();
        boolean start = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (start && Character.isLetter(c)) {
                out.append(Character.toUpperCase(c));
                start = false;
                continue;
            }
            // Tras puntos suspensivos se sigue en minuscula si asi estaba escrito
            if (c == '!' || c == '?' || c == '.' && !(i >= 2 && s.startsWith("..", i - 2)) && !(s.startsWith("...", i))) start = true;
            else if (c == ',' || c == ';') start = false;
            out.append(c);
        }
        s = out.toString();
        if (!s.isEmpty() && Character.isLetterOrDigit(s.charAt(s.length() - 1))) s += ".";
        return s;
    }

    /** Una palabra con la primera silaba a trompicones. */
    static String stutter(String s) {
        Matcher m = Pattern.compile("^([¿¡]?)(\\p{L})(\\p{L}+)").matcher(s);
        if (!m.find() || "aeiouáéíóúh".indexOf(Character.toLowerCase(m.group(2).charAt(0))) >= 0) return s;
        return m.group(1) + m.group(2) + "-" + m.group(2).toLowerCase(Locale.ROOT) + m.group(3) + s.substring(m.end());
    }
}
