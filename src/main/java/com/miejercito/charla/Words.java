package com.miejercito.charla;

import com.miejercito.voz.Phonetics;

import java.text.Normalizer;
import java.util.Locale;

/** Utilidades de palabras: numeros, fechas y textos sin acentos. Sin dependencias del juego. */
public final class Words {
    private Words() {}

    /** El numero en palabras; delante de un sustantivo, "veintiun" y no "veintiuno". */
    public static String number(long n, boolean before) {
        String s = Phonetics.number((int) Math.max(0, Math.min(999999, n)));
        if (!before) return s;
        return s.equals("veintiuno") ? "veintiún" : s.endsWith("uno") ? s.substring(0, s.length() - 1) : s;
    }

    /** Hace cuanto, como lo diria cualquiera. */
    public static String ago(long days) {
        if (days <= 0) return "hoy mismo";
        if (days == 1) return "ayer";
        if (days == 2) return "anteayer";
        if (days < 7) return "hace " + number(days, true) + " días";
        if (days < 14) return "hace una semana";
        if (days < 30) return "hace unas semanas";
        return "hace ya bastante tiempo";
    }

    public static String plain(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^a-z0-9ñ ]", " ").replaceAll("\\s+", " ").trim();
    }

    public static String capital(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    /** "vencer a mi enemigo" dicho por el jugador es "vencer a tu enemigo" para quien le escucha. */
    public static String turned(String text, boolean formal) {
        StringBuilder out = new StringBuilder();
        for (String w : text.trim().split("\\s+")) {
            String mark = w.replaceAll("^[\\p{L}]+", ""), core = w.substring(0, w.length() - mark.length());
            String t = switch (core.toLowerCase(Locale.ROOT)) {
                case "mi" -> formal ? "su" : "tu";
                case "mis" -> formal ? "sus" : "tus";
                case "me" -> formal ? "se" : "te";
                case "mí" -> formal ? "usted" : "ti";
                case "conmigo" -> formal ? "con usted" : "contigo";
                case "yo" -> formal ? "usted" : "tú";
                case "mío" -> formal ? "suyo" : "tuyo";
                case "mía" -> formal ? "suya" : "tuya";
                case "míos" -> formal ? "suyos" : "tuyos";
                case "mías" -> formal ? "suyas" : "tuyas";
                default -> core.length() > 4 && core.matches("(?i).*(?:ar|er|ir)me") ? core.substring(0, core.length() - 2) + (formal ? "se" : "te") : core;
            };
            out.append(out.isEmpty() ? "" : " ").append(t).append(mark);
        }
        return out.toString();
    }
}
