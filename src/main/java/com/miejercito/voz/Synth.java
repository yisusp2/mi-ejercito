package com.miejercito.voz;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Hace hablar a una voz: coloca los trozos grabados uno tras otro, les da duracion, melodia y caracter, y los funde
 * periodo a periodo. Todo en memoria y en milesimas de segundo; sin dependencias del juego.
 */
public final class Synth {
    private Synth() {}

    private record Span(VoiceBank.Unit unit, VoiceBank.Unit next, VoiceBank.Unit before, double from, double to, double start, double end, boolean first, boolean dry) {}

    private static final String NAMES = "aeiouIUjwpbBtdDkgGfTsxCYmnNJlrR_";
    private static final int[] LENGTHS = {72, 70, 62, 70, 62, 62, 62, 52, 52, 78, 58, 50, 76, 56, 46, 78, 58, 50, 92, 88, 90, 86, 108, 66, 66, 60, 76, 62, 56, 30, 82, 60};

    private static double length(Phonetics.Sound s) { return LENGTHS[Math.max(0, NAMES.indexOf(s.id()))] * (s.stress() ? 1.28 : 1); }

    private static boolean voiced(char c) { return "aeiouIUjwmnNJlrRBDGYbdg".indexOf(c) >= 0; }

    public static short[] speak(VoiceBank bank, Voice voice, Tone tone, String text, long seed) {
        List<Phonetics.Phrase> phrases = Phonetics.read(text);
        Random random = new Random(seed);
        float[] out = new float[bank.rate * 2];
        int at = bank.rate / 50;
        for (int i = 0; i < phrases.size(); i++) {
            Phonetics.Phrase p = phrases.get(i);
            Line line = plan(bank, voice, tone, p, i, phrases.size());
            int need = at + (int) line.total + bank.period * 8 + bank.rate;
            if (need > out.length) out = java.util.Arrays.copyOf(out, need * 2);
            render(bank, voice, tone, line, out, at, random);
            at += (int) line.total + (int) (bank.rate * pause(p.end(), i == phrases.size() - 1) / (voice.speed() * tone.speed));
        }
        return finish(out, Math.min(out.length, at + bank.rate / 12), voice, tone, bank.rate);
    }

    /** Cuantos segundos tarda en decirlo, sin necesitar la grabacion: el servidor lo usa para dar los turnos. */
    public static double seconds(Voice voice, Tone tone, String text) {
        List<Phonetics.Phrase> phrases = Phonetics.read(text);
        double ms = 120, pauses = 0;
        for (int i = 0; i < phrases.size(); i++) {
            for (Phonetics.Sound s : phrases.get(i).sounds()) ms += length(s) * 1.03;
            ms += 75;
            pauses += pause(phrases.get(i).end(), i == phrases.size() - 1);
        }
        return (ms / 1000 + pauses) / (voice.speed() * tone.speed);
    }

    private static double pause(Phonetics.End end, boolean last) {
        if (last) return 0;
        return switch (end) {
            case COMMA -> 0.13;
            case SUSPENSE -> 0.42;
            default -> 0.30;
        };
    }

    /** Una frase ya medida: trozos con su sitio en el tiempo y puntos de la melodia, en semitonos. */
    private static final class Line {
        final List<Span> spans = new ArrayList<>();
        final List<double[]> melody = new ArrayList<>();
        double total;
    }

    private static Line plan(VoiceBank bank, Voice voice, Tone tone, Phonetics.Phrase phrase, int order, int count) {
        List<Phonetics.Sound> sounds = new ArrayList<>(phrase.sounds());
        Phonetics.Sound silence = new Phonetics.Sound('_', false);
        sounds.add(0, silence);
        sounds.add(silence);
        int n = sounds.size(), lastStress = -1, firstStress = -1;
        for (int i = 0; i < n; i++) {
            if (!sounds.get(i).stress()) continue;
            if (firstStress < 0) firstStress = i;
            lastStress = i;
        }
        double speed = voice.speed() * tone.speed, samples = bank.rate / 1000.0;
        VoiceBank.Unit[] units = new VoiceBank.Unit[n - 1];
        for (int i = 0; i < n - 1; i++) units[i] = bank.unit(sounds.get(i).id(), sounds.get(i + 1).id());
        double[] starts = new double[n + 1];
        double t = 0;
        Line line = new Line();
        for (int i = 0; i < n; i++) {
            starts[i] = t;
            double left = i == 0 ? 0 : units[i - 1].length() - units[i - 1].turn(), right = i == n - 1 ? 0 : units[i].turn();
            // Las vocales siguen la tabla; las consonantes duran casi lo que se grabaron, que es como se entienden
            double d = length(sounds.get(i)) * samples;
            if ("aeiou".indexOf(sounds.get(i).id()) < 0) d = d * 0.3 + (left + right) * bank.period * 0.7;
            d /= speed;
            // Lo ultimo de la frase se alarga, y mas si se duda o se exclama
            if (lastStress >= 0 && i >= lastStress && i < n - 1) d *= phrase.end() == Phonetics.End.SUSPENSE ? 1.5 : phrase.end() == Phonetics.End.COMMA ? 1.18 : 1.28;
            double half = left + right <= 0 ? 0 : d * left / (left + right);
            boolean dry = "pbtdkgC_".indexOf(sounds.get(i).id()) >= 0;
            if (i > 0) line.spans.add(new Span(units[i - 1], i < n - 1 ? units[i] : null, null, units[i - 1].turn(), units[i - 1].length(), t, t + half, false, dry));
            if (i < n - 1) line.spans.add(new Span(units[i], null, i > 0 ? units[i - 1] : null, 0, units[i].turn(), t + half, t + d, true, dry));
            t += d;
        }
        starts[n] = t;
        line.total = t;

        double range = voice.range() * tone.range;
        boolean single = firstStress == lastStress;
        line.melody.add(new double[] {0, 0.6 * range});
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (!sounds.get(i).stress()) continue;
            double middle = (starts[i] + starts[i + 1]) / 2, slope = 1.5 - 3.5 * middle / t;
            if (i != lastStress || single && phrase.end() != Phonetics.End.QUESTION) {
                double peak = i == firstStress ? phrase.end() == Phonetics.End.WONDER ? 5.5 : phrase.end() == Phonetics.End.EXCLAMATION ? 5 : 3.4 : 2.4 - (k % 2) * 0.7;
                line.melody.add(new double[] {starts[i], (slope + 0.2) * range});
                line.melody.add(new double[] {starts[i + 1], (slope + peak) * range});
                if (i + 2 < n) line.melody.add(new double[] {starts[Math.min(n, i + 3)], (slope + 0.4) * range});
            }
            k++;
        }
        if (lastStress >= 0) {
            double s = starts[lastStress], e = starts[lastStress + 1];
            switch (phrase.end()) {
                case QUESTION -> {
                    line.melody.add(new double[] {s, -2.2 * range});
                    line.melody.add(new double[] {e, -1.5 * range});
                    line.melody.add(new double[] {t, 7.5 * Math.max(0.8, range)});
                }
                case WONDER -> {
                    if (!single) line.melody.add(new double[] {s, 0.3 * range});
                    line.melody.add(new double[] {e, -1.5 * range});
                    line.melody.add(new double[] {t, -0.4 * range});
                }
                case EXCLAMATION -> {
                    if (!single) line.melody.add(new double[] {(s + e) / 2, 3.6 * range});
                    line.melody.add(new double[] {t, -3.6 * range});
                }
                case COMMA -> {
                    if (!single) line.melody.add(new double[] {s, -0.6 * range});
                    line.melody.add(new double[] {t, 2.4 * range});
                }
                case SUSPENSE -> {
                    if (!single) line.melody.add(new double[] {s, -0.8 * range});
                    line.melody.add(new double[] {t, -0.6 * range});
                }
                default -> {
                    if (!single) line.melody.add(new double[] {s, 0.2 * range});
                    line.melody.add(new double[] {e, -2.6 * range});
                    line.melody.add(new double[] {t, -4.2 * range});
                }
            }
        } else line.melody.add(new double[] {t, (phrase.end() == Phonetics.End.QUESTION ? 5 : -2) * range});
        // Al avanzar por varias frases la voz va bajando un poco, y vuelve a subir con la siguiente idea
        double drift = count > 1 ? 0.5 - 0.8 * order / count : 0;
        line.melody.forEach(p -> p[1] += drift);
        line.melody.sort(java.util.Comparator.comparingDouble(p -> p[0]));
        return line;
    }

    private static double melody(Line line, double t) {
        List<double[]> m = line.melody;
        for (int i = 1; i < m.size(); i++) {
            double[] a = m.get(i - 1), b = m.get(i);
            if (t > b[0]) continue;
            double x = b[0] - a[0] < 1 ? 1 : (t - a[0]) / (b[0] - a[0]);
            return a[1] + (b[1] - a[1]) * (1 - Math.cos(Math.PI * Math.max(0, Math.min(1, x)))) / 2;
        }
        return m.get(m.size() - 1)[1];
    }

    private static void render(VoiceBank bank, Voice voice, Tone tone, Line line, float[] out, int offset, Random random) {
        double t = 0, throat = voice.throat(), shiver = Math.max(tone.tremor, voice.age() * 0.4), phase = random.nextDouble() * 6.28;
        double breath = Math.min(0.95, voice.breath() + tone.breath), wander = 0;
        int i = 0, n = bank.period;
        while (t < line.total) {
            while (i < line.spans.size() - 1 && t >= line.spans.get(i).end) i++;
            Span s = line.spans.get(i);
            double part = s.end - s.start < 1 ? 0 : (t - s.start) / (s.end - s.start), pos = s.from + (s.to - s.from) * part;
            wander = wander * 0.96 + random.nextGaussian() * 0.035;
            double tremble = Math.sin(phase + t / bank.rate * 2 * Math.PI * 5.6) * shiver * 0.9 + random.nextGaussian() * shiver * 0.25;
            double semis = melody(line, t) + tone.pitch + tremble + wander;
            double step = n / (voice.pitch() * Math.pow(2, semis / 12));
            float gain = (float) (Math.sqrt(step / n) * (1 + 0.3 * shiver * Math.sin(phase * 2 + t / bank.rate * 2 * Math.PI * 5.1)));
            // En la mitad de cada sonido se funden los dos trozos que se juntan en el, salvo en los golpes secos
            double mix = 0, near = Math.max(1, Math.min(s.end - s.start, bank.rate * 0.03));
            VoiceBank.Unit other = null;
            double there = 0;
            if (s.dry) {
                mix = 0;
            } else if (!s.first && s.next != null) {
                mix = 0.5 * Math.max(0, 1 - (s.end - t) / near);
                other = s.next;
            } else if (s.first && s.before != null) {
                mix = 0.5 * Math.max(0, 1 - (t - s.start) / near);
                other = s.before;
                there = s.before.length();
            }
            add(bank, out, offset + t, s.unit.start() + pos, throat, gain * (float) (1 - mix), breath, random);
            if (other != null && mix > 0.02) add(bank, out, offset + t, other.start() + there, throat, gain * (float) mix, breath, random);
            t += step;
        }
    }

    /** Suma un periodo, estirado segun la garganta; con aire, la mitad que se pierde vuelve como susurro. */
    private static void add(VoiceBank bank, float[] out, double at, double period, double throat, float gain, double breath, Random random) {
        int n = bank.period, centre = (int) Math.round(period) * n, reach = (int) (n / throat), middle = (int) at;
        if (centre < n || centre + n + 1 >= bank.pcm.length) return;
        double clear = Math.sqrt(1 - breath), air = Math.sqrt(breath) * 1.25;
        int grain = breath > 0.01 ? random.nextInt(4) + 2 : 1;
        float sign = 1;
        for (int k = -reach; k <= reach; k++) {
            int to = middle + k;
            if (to < 0 || to >= out.length) continue;
            double from = centre + k * throat;
            int a = (int) from;
            double f = from - a, v = bank.pcm[a] * (1 - f) + bank.pcm[a + 1] * f, w = 0.5 + 0.5 * Math.cos(Math.PI * k / (reach + 1));
            if (breath > 0.01) {
                if ((k + reach) % grain == 0) sign = random.nextBoolean() ? 1 : -1;
                v = v * clear + v * sign * air * 0.7;
            }
            out[to] += (float) (v * w) * gain;
        }
    }

    /** Ultimos retoques: aspereza del enfado, suavidad de la tristeza, volumen parejo y sin chasquidos. */
    private static short[] finish(float[] out, int length, Voice voice, Tone tone, int rate) {
        double energy = 0;
        int loud = 0;
        for (int i = 0; i < length; i++) {
            if (Math.abs(out[i]) < 300) continue;
            energy += out[i] * out[i];
            loud++;
        }
        double level = loud == 0 ? 1 : 5200 * tone.loud * voice.loud() / Math.sqrt(energy / loud), low = 0;
        double soft = tone.loud < 0.9 ? (0.9 - tone.loud) * 1.4 : 0, edge = tone.tense * 0.55;
        short[] pcm = new short[length];
        for (int i = 0; i < length; i++) {
            double v = out[i] * level;
            low += (v - low) * 0.35;
            v = v * (1 - soft) + low * soft + (v - low) * edge;
            if (edge > 0) v = v * (1 - edge * 0.5) + Math.tanh(v / 9000) * 9000 * edge * 0.5;
            double fade = Math.min(1, Math.min(i, length - i) / (rate * 0.01));
            pcm[i] = (short) Math.max(-32000, Math.min(32000, Math.tanh(v * fade / 30000) * 31000));
        }
        return pcm;
    }
}
