package com.miejercito.criatura.voragine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Como avanza la cabeza: siempre hacia delante y girando poco a poco, porque detras viene un cuerpo de diez plantas de largo. */
final class Motion {
    /** Radio minimo de giro en marcha, al subir a plomo y al zambullirse. Menos que esto y los anillos se clavarian unos en otros. */
    static final double WIDE = 25, CLIMB = 20, DIVE = 18;
    private final Individual me;
    private Vec3 course = Vec3.ZERO;
    private int think;
    private double low = Double.NaN, lowAt, level;
    double speed;

    Motion(Individual me) { this.me = me; }

    void pace(double wish) { speed += Mth.clamp(wish - speed, -0.035, 0.045); }

    static Vec3 rotate(Vec3 from, Vec3 to, double most) {
        double cos = Mth.clamp(from.dot(to), -1, 1), angle = Math.acos(cos);
        if (angle <= most || angle < 1e-4) return to;
        Vec3 side = to.subtract(from.scale(cos));
        double n = side.length();
        if (n < 1e-4) {
            side = new Vec3(-from.z, 0, from.x);
            n = Math.max(1e-4, side.length());
        }
        return from.scale(Math.cos(most)).add(side.scale(Math.sin(most) / n)).normalize();
    }

    private void step(Vec3 wish, double radius) {
        me.dir = rotate(me.dir, wish, speed / radius);
        me.advance(speed);
    }

    /** Altura del terreno por aqui: bajo tierra cuenta lo mas bajo de lo que viene, para no asomar en un barranco. */
    private double surface(ServerLevel level, double cover) {
        double at = me.track.head;
        boolean lowest = cover > 0;
        if (!Double.isNaN(low) && Math.abs(at - lowAt) < (cover > 12 ? 6 : 2)) return low;
        lowAt = at;
        Vec3 p = me.tip(), f = new Vec3(me.dir.x, 0, me.dir.z).normalize();
        double sum = 0, min = 1e9;
        int[] ahead = cover > 12 ? new int[] {0, 14, 28, 42} : lowest ? new int[] {2, 8, 14, 20, 26, 32, 38, 44, 50, 57, 64, 72} : new int[] {4, 12, 20};
        for (int d : ahead) {
            if (d > 2 && d > span) continue;
            double y = Ground.guess(level, p.x + f.x * d, p.z + f.z * d);
            if (lowest && cover <= 12) {
                // A ras de suelo tambien cuentan los lados, y un barranco se ve venir: cuanto mas lejos, mas margen queda para bajar
                if (d == 8 || d == 26) for (int q = -9; q <= 9; q += 18) y = Math.min(y, Ground.guess(level, p.x + f.x * d - f.z * q, p.z + f.z * d + f.x * q));
                y += Math.max(0, d - 22 - 30 * Math.max(0, me.dir.y)) * 0.4;
            }
            sum += y;
            min = Math.min(min, y);
        }
        return low = lowest ? min : sum / ahead.length;
    }

    private Vec3 wish(ServerLevel level, Vec3 to, double cover) {
        Vec3 p = me.tip();
        double y = Math.max(level.getMinBuildHeight() + 15, Math.min(roof, surface(level, cover) - cover - Anatomy.GIRTH));
        this.level = y;
        Vec3 flat = new Vec3(to.x - p.x, 0, to.z - p.z);
        flat = flat.lengthSqr() < 1 ? new Vec3(me.dir.x, 0, me.dir.z) : flat;
        flat = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
        double rise = Mth.clamp((y - p.y) / (cover > 12 ? 32 : 15), -0.8, 0.7);
        // Cerca de la superficie no sube mas empinada de lo que puede enderezar: si no, en una cresta se pasaria de largo y asomaria
        if (cover > 0 && cover <= 12 && span > 1e8 && rise > 0) {
            double flatten = 1 - Math.min(0.06, (y - p.y) / (WIDE * 1.5));
            rise = Math.min(rise, Math.sqrt(1 - flatten * flatten));
        }
        return flat.scale(Math.sqrt(1 - rise * rise)).add(0, rise, 0);
    }

    /** Sin nadie delante: derecho a su destino, a saltos de varios ticks. */
    void blind(ServerLevel level, Vec3 to, double cover, double pace, int ticks) {
        speed = pace;
        me.dir = rotate(me.dir, wish(level, to, cover), pace * ticks / WIDE);
        me.advance(pace * ticks);
    }

    /** Si puede llegar hasta ahi girando sin mas. Lo que cae dentro de su circulo de giro no lo alcanza nunca: solo daria vueltas alrededor. */
    boolean reach(Vec3 to, double slack) {
        Vec3 p = me.tip(), f = new Vec3(me.dir.x, 0, me.dir.z).normalize();
        double x = to.x - p.x, z = to.z - p.z, along = x * f.x + z * f.z, across = Math.abs(x * f.z - z * f.x), r = WIDE * slack;
        return along * along + (across - r) * (across - r) > r * r;
    }

    /** Si su propio cuerpo pasa por debajo de ese sitio: por ahi no puede salir. */
    boolean tangled(Vec3 at) {
        for (double b = 30; b < me.length(); b += 8) if (me.track.point(me.track.head - b).subtract(at).horizontalDistance() < Anatomy.girth(b, me.rings) + 13) return true;
        return false;
    }

    /** Techo al que se ajusta, lo que le importan los estorbos y hasta donde mira: al ir a salir, lo que hay pasado el sitio no cuenta. */
    private double roof = 1e9, fuss = 1, span = 1e9;

    /** Se acerca por debajo al sitio por el que va a salir, a la hondura justa para empinarse. */
    void approach(ServerLevel level, Vec3 exit, double pace) {
        roof = exit.y - 27;
        // En el ultimo tramo va derecha: un rodeo por una cueva la sacaria de su sitio
        span = exit.subtract(me.tip()).horizontalDistance();
        fuss = span < 75 ? 0.3 : 1;
        cruise(level, exit, 5, pace);
        fuss = 1;
        roof = span = 1e9;
    }

    /** Avanza bajo tierra (o por encima, si 'cover' es negativo) rodeando cuevas, agua, obras y su propio cuerpo. */
    void cruise(ServerLevel level, Vec3 to, double cover, double pace) {
        pace(pace);
        if (--think <= 0 || course.lengthSqr() < 0.5) {
            think = 5;
            course = avoid(level, wish(level, to, cover), cover);
        }
        step(course, WIDE);
    }

    /** Para las pruebas: a que hondura quiere ir y que tiene debajo. */
    String why(ServerLevel l) {
        Vec3 p = me.tip();
        int[] n = new int[6];
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 60; i++) n[Ground.kind(l, at, p.x + me.dir.x * (i % 6) * 8, p.y - i / 6 * 4, p.z + me.dir.z * (i % 6) * 8)]++;
        return String.format("en %.0f %.0f %.0f, suelo %d, queria %.0f, rumbo %.2f y va a %.2f, debajo %s", p.x, p.y, p.z, Ground.top(l, p.x, p.z), level, me.dir.y, course.y, java.util.Arrays.toString(n));
    }

    private Vec3 avoid(ServerLevel level, Vec3 wish, double cover) {
        Vec3 side = new Vec3(-wish.z, 0, wish.x).normalize(), up = side.cross(wish).normalize();
        if (up.y < 0) up = up.scale(-1);
        Vec3 best = wish, before = course.lengthSqr() < 0.5 ? wish : course;
        double least = 1e9;
        for (int i = 0; i < 16; i++) {
            Vec3 c = wish;
            if (i > 0) {
                double yaw = Math.toRadians(new double[] {0, 28, -28, 62, -62}[(i - 1) % 5]), pitch = Math.toRadians(new double[] {0, 24, -28}[(i - 1) / 5]);
                if (yaw == 0 && pitch == 0) continue;
                c = wish.scale(Math.cos(yaw) * Math.cos(pitch)).add(side.scale(Math.sin(yaw) * Math.cos(pitch))).add(up.scale(Math.sin(pitch)));
            }
            double cost = cost(level, c, cover, least / fuss) * fuss + Math.acos(Mth.clamp(c.dot(wish), -1, 1)) * 1.1 + Math.acos(Mth.clamp(c.dot(before), -1, 1)) * 0.3;
            if (cost < least) {
                least = cost;
                best = c;
            }
            // Si el camino recto esta limpio no hace falta mirar mas
            if (i == 0 && cost < 0.5) break;
        }
        return best;
    }

    private double cost(ServerLevel level, Vec3 c, double cover, double most) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        Vec3 p = me.tip(), d = me.dir;
        double cost = 0, floor = level.getMinBuildHeight() + 12;
        boolean open = cover < 0;
        for (int k = 1; k <= 8 && cost < most && (k == 1 || k * 8 <= span + 4); k++) {
            d = rotate(d, c, 8 / WIDE);
            p = p.add(d.scale(8));
            // Al llegar a su hondura se pone llana: no va a seguir subiendo hasta salir
            if (!open && cover <= 12) p = new Vec3(p.x, Math.min(p.y, Math.max(me.tip().y, this.level)), p.z);
            double w = 1.7 - k * 0.13;
            Vec3 side = new Vec3(-d.z, 0, d.x).scale(7);
            if (p.y < floor) cost += (floor - p.y) * 0.3 * w;
            double over = Ground.cover(level, p, Anatomy.GIRTH), need = open ? cover - 5 : Math.min(cover, 14) - 1.5;
            if (over < need) cost += (need - over) * 0.16 * w;
            // Salir al aire sin querer es lo peor que puede hacer: antes pasa por debajo de lo que sea
            if (!open && over < 0) cost += (5 + Math.min(20, -over) * 0.3) * w;
            for (int q = 0; q < 5; q++) {
                int kind = q == 0 ? Ground.kind(level, at, p.x, p.y, p.z) : q == 1 ? Ground.kind(level, at, p.x + side.x, p.y, p.z + side.z) : q == 2 ? Ground.kind(level, at, p.x - side.x, p.y, p.z - side.z)
                        : q == 3 ? Ground.kind(level, at, p.x, p.y + 7, p.z) : Ground.kind(level, at, p.x, p.y - 7, p.z);
                cost += w * (kind == Ground.VOID ? open ? 0 : 0.35 : kind == Ground.FLUID ? 0.8 : kind == Ground.BUILT ? open ? 2.5 : 1.2 : kind == Ground.HARD ? 2 : kind == Ground.UNKNOWN ? 0.04 : 0);
            }
            // Su propio cuerpo: no puede cruzarse consigo misma
            for (double b = 52 - k * 8; b < me.length(); b += 7) {
                if (b < 30) continue;
                Vec3 q = me.track.point(me.track.head - b);
                double gap = q.distanceToSqr(p), need2 = Anatomy.girth(b, me.rings) + 11;
                if (gap < need2 * need2) cost += (need2 - Math.sqrt(gap)) * 0.45 * w;
            }
        }
        return cost;
    }

    /** Se empina hasta casi la vertical sin cambiar de rumbo. */
    void climb(Vec3 heading, double degrees, double pace) {
        pace(pace);
        double a = Math.toRadians(degrees);
        step(new Vec3(heading.x * Math.cos(a), Math.sin(a), heading.z * Math.cos(a)).normalize(), CLIMB);
    }

    /** Cae de cabeza hacia la tierra. */
    void plunge(double pace) {
        pace(pace);
        Vec3 flat = new Vec3(me.dir.x, 0, me.dir.z);
        double turn = Math.toRadians(me.track.turn(me.track.head));
        flat = flat.lengthSqr() < 0.01 ? new Vec3(-Math.sin(turn), 0, Math.cos(turn)) : flat.normalize();
        step(flat.scale(0.42).add(0, -0.91, 0).normalize(), DIVE);
    }

    void forget() {
        course = Vec3.ZERO;
        think = 0;
        low = Double.NaN;
    }
}
