package com.miejercito.cuerpo;

import com.miejercito.reino.Genome;
import com.miejercito.reino.Mood;
import com.miejercito.reino.Race;

/**
 * El movimiento de orejas, colas y alas de un vecino. Hay un solo estado por persona y una sola meta cada vez: manda lo mas urgente
 * (peligro, pelea, conversacion, animo, paso, reposo) y todo se acerca a esa meta poco a poco. Asi dos estados nunca tiran del mismo hueso.
 * Sin dependencias del juego.
 */
public final class Motion {
    /**
     * Lo que le esta pasando.
     *
     * @param turnTo hacia donde suena algo o alguien le habla, respecto a su cabeza, en radianes; NaN si nada le llama
     * @param speed  lo deprisa que anda, de 0 a 1
     * @param turn   lo que gira el cuerpo, en radianes por tick
     * @param rise   velocidad vertical, en bloques por tick
     */
    public record Sense(Mood mood, boolean speaking, boolean listening, float turnTo, float speed, float stride, float turn, float rise, boolean fighting, boolean sleeping, boolean close) {}

    // Orejas: giro hacia fuera, hacia atras (1 pegadas) y caida
    public float earLeft, earRight, earBack, earDroop, twitchLeft, twitchRight;
    // Cola: altura, balanceo, curva, abanico y erizado
    public float tailLift, tailCurl, tailSpread, tailPuff, tailAmp, tailSide, tailPhase, tailLag;
    // Alas: cuanto se abren, cuanto se alzan, el batir y el temblor
    public float wingOpen, wingRaise, wingFlap, wingShiver, flapPhase;
    public float nod;
    private float tailPace = 1, flapAmp, flapPace = 1, startle;
    private Mood before = Mood.CALM;
    private double twitchAt, now;
    private final int seed;

    public Motion(int seed) { this.seed = seed; }

    private static float ease(float from, float to, float rate, float dt) { return from + (to - from) * (1 - (float) Math.exp(-rate * dt)); }

    /** Ruido suave y propio de cada uno. */
    private float drift(double t, int salt) {
        double a = seed * 0.37 + salt * 1.7;
        return (float) (Math.sin(t * 0.7 + a) * 0.5 + Math.sin(t * 1.63 + a * 2.1) * 0.3 + Math.sin(t * 0.31 + a * 0.6) * 0.2);
    }

    /** @param dt ticks desde la ultima vez */
    public void update(Sense s, Genome g, float dt) {
        now += dt;
        Race race = g.race();
        dt = Math.min(dt, 10);
        Mood mood = s.mood;
        if (mood != before) {
            // Un sobresalto al cambiar de golpe a algo fuerte
            if (mood == Mood.AFRAID || mood == Mood.SURPRISED || mood == Mood.ANGRY) startle = 1;
            before = mood;
        }
        startle = ease(startle, 0, 0.16F, dt);

        // ---- La meta de este momento, de lo menos a lo mas urgente ----
        float back = 0.12F, droop = 0, lift = 0.15F, curl = 0.15F, spread = 0.5F, puff = 0, amp = 0.16F, pace = 1, open = 0, raise = 0, flaps = 0, fpace = 1, shiver = 0;
        float aside = drift(now / 20, 1) * 0.16F;
        // Cada raza descansa a su manera
        switch (race) {
            case DOG -> {
                lift = 0.55F;
                amp = 0.22F;
                pace = 2.2F;
            }
            case CAT -> {
                lift = 0.35F;
                curl = 0.55F;
                amp = 0.26F;
                pace = 0.75F;
            }
            case WOLF -> {
                lift = -0.25F;
                amp = 0.13F;
            }
            case KITSUNE -> {
                lift = 0.45F;
                curl = 0.4F;
                amp = 0.17F;
                pace = 0.8F;
            }
            case DEMON -> {
                lift = 0.05F;
                curl = 0.5F;
                amp = 0.24F;
                pace = 0.7F;
            }
            default -> {}
        }
        if (s.sleeping) {
            lift = -0.7F;
            amp = 0.03F;
            droop = 0.35F;
            back = 0.45F;
        } else if (s.speed > 0.05F) {
            // Al andar se compensa el paso; al correr, todo hacia atras
            lift += s.speed * (race == Race.WOLF || race == Race.DOG ? 0.35F : 0.2F);
            curl *= 1 - s.speed * 0.5F;
            spread *= 1 - s.speed * 0.45F;
            amp = Math.max(amp, 0.12F + s.speed * 0.16F);
            back += s.speed > 0.75F ? 0.35F : 0.05F;
            open = s.speed > 0.75F ? 0.28F : 0.06F;
            raise = s.speed > 0.75F ? 0.15F : 0;
        }
        switch (mood) {
            case HAPPY -> {
                lift += 0.35F;
                amp *= race == Race.DOG ? 2.6F : 1.8F;
                pace *= race == Race.DOG ? 2.4F : 1.7F;
                back = 0;
                spread += 0.25F;
                open += 0.22F;
                raise += 0.2F;
                flaps = 0.16F;
                fpace = 1.5F;
            }
            case LOVING -> {
                lift += 0.2F;
                curl += 0.35F;
                amp *= 1.3F;
                back = 0.1F;
                droop = 0.12F;
                spread += 0.15F;
                open += 0.18F;
                flaps = 0.07F;
            }
            case SAD -> {
                lift = -0.6F;
                curl = 0.05F;
                amp *= 0.35F;
                pace *= 0.6F;
                back = 0.3F;
                droop = 0.75F;
                spread = 0.15F;
                raise = -0.25F;
            }
            case SHY -> {
                lift -= 0.35F;
                curl += 0.3F;
                amp *= 0.6F;
                back = 0.5F;
                droop = 0.35F;
                spread = 0.2F;
                raise = -0.05F;
                // La cola se acerca al costado, como para esconderse tras ella
                aside += 0.35F;
            }
            case CURIOUS, SURPRISED -> {
                lift += 0.25F;
                back = -0.15F;
                amp *= 1.15F;
                curl += 0.15F;
                open += mood == Mood.SURPRISED ? 0.55F : 0.12F;
                raise += mood == Mood.SURPRISED ? 0.35F : 0.05F;
            }
            case PROUD -> {
                lift += 0.45F;
                spread += 0.3F;
                amp *= 0.8F;
                open += 0.35F;
                raise += 0.15F;
            }
            case ANGRY -> {
                lift += race == Race.CAT || race == Race.DEMON ? 0.3F : 0.5F;
                amp *= race == Race.CAT || race == Race.DEMON ? 2.0F : 0.5F;
                pace *= 2.2F;
                curl = 0.1F;
                back = 0.85F;
                puff = 0.45F;
                spread += 0.45F;
                open += 0.55F;
                raise += 0.45F;
                shiver = 0.25F;
            }
            case AFRAID -> {
                lift = race == Race.CAT ? 0.7F : -0.95F;
                curl = race == Race.CAT ? 0 : 0.7F;
                amp *= 0.3F;
                back = 0.95F;
                droop = 0.25F;
                puff = race == Race.CAT || race == Race.KITSUNE ? 0.6F : 0.1F;
                spread = 0.05F;
                raise = 0.1F;
                shiver = 1;
            }
            default -> {}
        }
        if (s.speaking) {
            // Lo que se dice se acompania: pequenios golpes al ritmo de las palabras
            float beat = (float) Math.max(0, Math.sin(now * 0.55 + seed)) * 0.5F + drift(now / 6, 4) * 0.3F;
            lift += beat * 0.14F;
            amp *= 1.25F;
            open += 0.10F + beat * 0.10F;
            raise += beat * 0.1F;
        } else if (s.listening) {
            back = Math.min(back, mood == Mood.AFRAID || mood == Mood.ANGRY ? back : 0);
            amp *= 0.8F;
        }
        if (s.fighting) {
            back = 0.8F;
            lift = Math.max(lift, 0.3F);
            open = Math.max(open, 0.45F);
            raise = Math.max(raise, 0.3F);
            amp *= 0.7F;
        }
        // Caer o saltar: las alas se abren y baten, la cola hace de contrapeso
        if (s.rise < -0.18F) {
            open = 1;
            raise = 0.35F;
            flaps = 0.45F;
            fpace = 2.6F;
            lift += 0.5F;
        } else if (s.rise > 0.12F) {
            open = Math.max(open, 0.7F);
            lift -= 0.3F;
        }

        // ---- Y el camino hasta ella ----
        float quick = mood == Mood.AFRAID || mood == Mood.SURPRISED || s.fighting ? 0.35F : 0.13F;
        float toward = Float.isNaN(s.turnTo) ? 0 : Math.max(-1.2F, Math.min(1.2F, s.turnTo));
        boolean alert = !Float.isNaN(s.turnTo);
        // La oreja de ese lado gira mas que la otra
        earLeft = ease(earLeft, (alert ? toward * (toward > 0 ? 0.55F : 0.35F) : 0) + drift(now / 25, 2) * 0.10F, 0.28F, dt);
        earRight = ease(earRight, (alert ? toward * (toward < 0 ? 0.55F : 0.35F) : 0) + drift(now / 25, 3) * 0.10F, 0.28F, dt);
        earBack = ease(earBack, back, quick, dt);
        earDroop = ease(earDroop, droop, quick * 0.7F, dt);
        if (now > twitchAt) {
            // De vez en cuando una oreja se sacude sola
            twitchAt = now + 50 + Math.abs(drift(now, 9)) * 160;
            if (((int) now + seed) % 2 == 0) twitchLeft = 1;
            else twitchRight = 1;
        }
        twitchLeft = ease(twitchLeft, 0, 0.3F, dt);
        twitchRight = ease(twitchRight, 0, 0.3F, dt);

        tailLift = ease(tailLift, lift, quick, dt);
        tailCurl = ease(tailCurl, curl, quick * 0.8F, dt);
        tailSpread = ease(tailSpread, spread, quick * 0.7F, dt);
        tailPuff = ease(tailPuff, Math.max(puff, startle * 0.5F), 0.3F, dt);
        tailAmp = ease(tailAmp, amp, 0.12F, dt);
        tailSide = ease(tailSide, aside, 0.08F, dt);
        tailPace = ease(tailPace, pace, 0.1F, dt);
        tailPhase += dt * 0.11F * tailPace + s.speed * dt * 0.25F;
        // Al girar, la cola se queda atras y luego alcanza al cuerpo
        tailLag = ease(tailLag, Math.max(-0.9F, Math.min(0.9F, s.turn * 3.2F)), 0.22F, dt);

        wingOpen = ease(wingOpen, Math.min(1, open + startle * 0.35F), quick * 0.9F, dt);
        wingRaise = ease(wingRaise, raise, quick, dt);
        flapAmp = ease(flapAmp, flaps, 0.14F, dt);
        flapPace = ease(flapPace, fpace, 0.14F, dt);
        flapPhase += dt * 0.28F * flapPace;
        wingFlap = (float) Math.sin(flapPhase) * flapAmp + (float) Math.sin(now * 0.07 + seed) * 0.025F + s.speed * (float) Math.sin(s.stride * 0.66F) * 0.05F;
        wingShiver = ease(wingShiver, shiver, 0.2F, dt);
        nod = ease(nod, s.speaking ? 1 : 0, 0.2F, dt);
    }

    /** Temblor rapido de miedo o de rabia. */
    public float tremble(int salt) { return wingShiver * (float) Math.sin(now * 2.3 + salt * 1.9) * 0.05F; }

    public double time() { return now; }

    public int seed() { return seed; }
}
