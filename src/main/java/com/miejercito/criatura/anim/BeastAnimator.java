package com.miejercito.criatura.anim;

/**
 * Anima un cuadrupedo pesado. El paso sale de lo que de verdad se desplaza (los pies no patinan), cada pie busca el suelo que
 * tiene debajo, el tronco se inclina con la pendiente, y encima se suman los gestos, la mirada, la respiracion y los muelles.
 * Se actualiza una vez por tick y se dibuja interpolando.
 */
public final class BeastAnimator {
    /** Lo que se sabe del animal en este tick. Alturas de suelo relativas a sus pies: manos y pies, izquierda y derecha. */
    public static final class Input {
        public double x, y, z;
        /** Guiniada del cuerpo, y de la cabeza respecto al cuerpo, en grados del juego (+ a la derecha). */
        public float yaw, headYaw, headPitch;
        public boolean onGround, lying, asleep, wary, hurt;
        public Act act = Act.NONE;
        /** Ticks desde que empezo el gesto. */
        public int actTime;
        public final float[] ground = new float[4];
    }

    private static final int PHASE = 0, MOVE = 1, SPEED = 2, VX = 3, VZ = 4, TURN = 5, LIE = 6, SLEEP = 7, WARY = 8, G = 9, AIR = 13, FALL = 14, SPRING = 15,
            KICK = 16, BRAKE = 17, LOOK = 18, NOD = 19, DX = 20, DY = 21, DZ = 22, ACT = 23, PAST = 24, BLINK = 25, LEFT = 26, RIGHT = 27, COUNT = 28;
    /** Desfase de cada pata (mano izquierda, derecha, pie izquierdo, derecho) al paso, al trote y al galope. */
    private static final float[][] GAIT = {{0.25F, 0.75F, 0F, 0.5F}, {0.5F, 0F, 0F, 0.5F}, {0.52F, 0.66F, 0F, 0.13F}};
    private static final float[] STRIDE = {1.05F, 1.70F, 2.75F}, DUTY = {0.64F, 0.47F, 0.31F}, HEIGHT = {0.10F, 0.17F, 0.25F}, PACE = {1.0F, 2.7F, 5.2F};
    private static final String[] LEGS = {"I", "D"};

    private final SkinnedMesh mesh;
    public final Skeleton skeleton;
    private final int body, hips, chest, neck, head, jaw, root;
    private final int[] tail, ear, lid, horn, upper, lower, end, foot, toes, shoulder;
    private final float[] now = new float[COUNT], old = new float[COUNT], c = new float[Channel.COUNT];
    private Act act = Act.NONE, past = Act.NONE;
    private double lastX, lastY, lastZ;
    private float lastYaw, lastSpeed;
    private int age, blinkAt = 40, twitchAt = 30;
    private boolean fresh = true;
    private final java.util.Random random;

    public BeastAnimator(SkinnedMesh mesh, long seed) {
        this.mesh = mesh;
        random = new java.util.Random(seed);
        skeleton = new Skeleton(mesh);
        root = mesh.bone("raiz");
        body = mesh.bone("cuerpo");
        hips = mesh.bone("cadera");
        chest = mesh.bone("pecho");
        neck = mesh.bone("cuello");
        head = mesh.bone("cabeza");
        jaw = mesh.bone("mandibula");
        tail = new int[]{mesh.bone("cola1"), mesh.bone("cola2"), mesh.bone("cola3")};
        ear = pair("oreja");
        lid = pair("parpado");
        horn = pair("cuerno");
        shoulder = pair("hombro");
        upper = both("brazo", "muslo");
        lower = both("antebrazo", "pierna");
        end = both("mano", "cana");
        foot = both("mano", "pie");
        toes = both("dedosM", "dedosP");
    }

    private int[] pair(String name) { return new int[]{mesh.bone(name + LEGS[0]), mesh.bone(name + LEGS[1])}; }

    private int[] both(String front, String back) {
        int[] a = pair(front), b = pair(back);
        return new int[]{a[0], a[1], b[0], b[1]};
    }

    private static float ease(float from, float to, float rate) { return from + (to - from) * rate; }

    private static float wrap(float degrees) {
        degrees %= 360;
        return degrees >= 180 ? degrees - 360 : degrees < -180 ? degrees + 360 : degrees;
    }

    /** Desde el ultimo aviso ha cambiado de sitio de golpe (teletransporte o entra en la vista). */
    public void reset() { fresh = true; }

    public void tick(Input in) {
        System.arraycopy(now, 0, old, 0, COUNT);
        float yaw = (float) Math.toRadians(in.yaw);
        double mx = in.x - lastX, my = in.y - lastY, mz = in.z - lastZ;
        float turn = -(float) Math.toRadians(wrap(in.yaw - lastYaw));
        if (fresh || mx * mx + mz * mz > 9) {
            mx = my = mz = 0;
            turn = 0;
            System.arraycopy(in.ground, 0, now, G, 4);
        }
        lastX = in.x;
        lastY = in.y;
        lastZ = in.z;
        lastYaw = in.yaw;
        age++;
        // Velocidad en el espacio del modelo, en bloques por segundo
        float sin = (float) Math.sin(yaw), cos = (float) Math.cos(yaw);
        float forward = (float) (-mx * sin + mz * cos) * 20, side = (float) (mx * cos + mz * sin) * 20, spin = turn * 20;
        now[VX] = ease(now[VX], side, 0.45F);
        now[VZ] = ease(now[VZ], forward, 0.45F);
        now[TURN] = ease(now[TURN], Math.max(-4, Math.min(4, spin)), 0.35F);
        float real = (float) Math.sqrt(forward * forward + side * side), pace = Math.max(real, Math.abs(spin) * 0.55F);
        now[SPEED] = ease(now[SPEED], pace, 0.4F);
        now[MOVE] = ease(now[MOVE], !in.onGround ? 0 : Math.min(1, pace / 0.45F), pace > 0.05F ? 0.35F : 0.22F);
        now[PHASE] += pace / 20 / blend(STRIDE, now[SPEED]);
        // Al frenar en seco echa el peso atras
        float slowing = Math.max(0, lastSpeed - real);
        lastSpeed = real;
        now[BRAKE] = ease(now[BRAKE] + slowing * 0.10F, 0, 0.18F);
        now[LIE] = approach(now[LIE], in.lying && in.onGround ? 1 : 0, in.lying ? 0.034F : 0.060F);
        now[SLEEP] = approach(now[SLEEP], in.asleep && in.lying ? 1 : 0, in.asleep ? 0.025F : 0.06F);
        now[WARY] = approach(now[WARY], in.wary ? 1 : 0, 0.09F);
        // Al subir un escalon el juego lo eleva de golpe: los pies se quedan donde estaban y se acomodan despues
        if (in.onGround && old[AIR] < 0.2F) for (int i = 0; i < 4; i++) now[G + i] = clamp(now[G + i] - (float) my, 1.1F);
        for (int i = 0; i < 4; i++) now[G + i] = ease(now[G + i], in.onGround ? Math.max(-0.75F, Math.min(0.75F, in.ground[i])) : 0, 0.38F);
        // En el aire recoge las patas; al caer, un muelle amortigua
        boolean landed = in.onGround && old[AIR] > 0.35F;
        now[AIR] = ease(now[AIR], in.onGround ? 0 : 1, in.onGround ? 0.45F : 0.3F);
        if (landed && now[KICK] > -0.05F) now[KICK] = Math.max(-0.16F, now[FALL] * 0.013F) - 0.02F;
        now[FALL] = in.onGround ? 0 : ease(now[FALL], (float) my * 20, 0.6F);
        now[KICK] = (now[KICK] - now[SPRING] * 0.32F) * 0.66F;
        now[SPRING] += now[KICK];
        // Mirada
        float yawLimit = in.lying ? 40 : 55;
        now[LOOK] = ease(now[LOOK], in.asleep ? 0 : -Math.max(-yawLimit, Math.min(yawLimit, wrap(in.headYaw))), 0.22F);
        now[NOD] = ease(now[NOD], in.asleep ? 0 : Math.max(-35, Math.min(35, in.headPitch)), 0.22F);
        // El pelo largo se queda atras
        now[DX] = ease(now[DX], clamp(-side * 0.09F - spin * 0.05F, 0.5F), 0.16F);
        now[DY] = ease(now[DY], clamp((float) -my * 0.9F, 0.5F), 0.2F);
        now[DZ] = ease(now[DZ], clamp(-forward * 0.09F, 0.6F), 0.16F);
        // Parpadeo y orejas
        if (age >= blinkAt) blinkAt = age + 50 + random.nextInt(90);
        now[BLINK] = blinkAt - age <= 4 ? (blinkAt - age == 4 || blinkAt - age == 1 ? 0.5F : 1) : 0;
        if (age >= twitchAt) {
            now[random.nextBoolean() ? LEFT : RIGHT] = 20 + random.nextInt(16);
            twitchAt = age + 25 + random.nextInt(70);
        }
        now[LEFT] *= 0.55F;
        now[RIGHT] *= 0.55F;
        // Cambio de gesto: el anterior se queda y se desvanece
        if (in.act != act || in.actTime < now[ACT] - 2) {
            past = act;
            old[PAST] = now[PAST] = 1;
            pastTime = Math.min(now[ACT], act.clip.loop ? 1e6F : act.length());
            act = in.act;
            old[ACT] = in.actTime - 1;
        }
        now[ACT] = in.actTime;
        now[PAST] = Math.max(0, now[PAST] - 0.2F);
        if (now[PHASE] > 1000) {
            now[PHASE] -= 1000;
            old[PHASE] -= 1000;
        }
        if (fresh) {
            now[LIE] = in.lying ? 1 : 0;
            now[SLEEP] = in.asleep ? 1 : 0;
            now[AIR] = 0;
            System.arraycopy(now, 0, old, 0, COUNT);
            fresh = false;
        }
    }

    private float pastTime;

    private static float clamp(float v, float limit) { return Math.max(-limit, Math.min(limit, v)); }

    private static float approach(float v, float to, float step) { return v < to ? Math.min(to, v + step) : Math.max(to, v - step); }

    private static float blend(float[] values, float speed) {
        if (speed <= PACE[0]) return values[0];
        for (int i = 1; i < PACE.length; i++) {
            if (speed < PACE[i]) return values[i - 1] + (values[i] - values[i - 1]) * (speed - PACE[i - 1]) / (PACE[i] - PACE[i - 1]);
        }
        return values[PACE.length - 1];
    }

    private static float phaseOf(int leg, float speed) {
        int i = speed < (PACE[0] + PACE[1]) / 2 ? 0 : speed < (PACE[1] + PACE[2]) / 2 ? 1 : 2;
        float edge = i == 0 ? (PACE[0] + PACE[1]) / 2 : (PACE[1] + PACE[2]) / 2, t = i == 2 ? 1 : Math.max(0, Math.min(1, (speed - edge + 0.7F) / 0.7F));
        if (i == 2) return GAIT[2][leg];
        float a = GAIT[i][leg], b = GAIT[i + 1][leg], d = b - a;
        if (d > 0.5F) d -= 1;
        if (d < -0.5F) d += 1;
        return a + d * smooth(t);
    }

    private static float smooth(float t) { return t * t * (3 - 2 * t); }

    private float at(int i, float t) { return old[i] + (now[i] - old[i]) * t; }

    private float ch(Channel channel) { return c[channel.ordinal()]; }

    private static float rad(float degrees) { return degrees * 0.017453292F; }

    /** Coloca el esqueleto para dibujar en ese punto entre el tick anterior y este. */
    public void pose(float t) {
        java.util.Arrays.fill(c, 0);
        float actTime = Math.max(0, at(ACT, t)), fade = at(PAST, t);
        act.clip.add(actTime, act.clip.loop ? 1 - fade : 1, c);
        if (fade > 0) past.clip.add(pastTime, smooth(fade), c);
        float time = age + t, move = at(MOVE, t), speed = at(SPEED, t), lie = smooth(at(LIE, t)), sleep = smooth(at(SLEEP, t)), wary = smooth(at(WARY, t)), air = at(AIR, t);
        float phase = at(PHASE, t), run = Math.max(0, Math.min(1, (speed - 2.6F) / 2.2F)), trot = Math.max(0, 1 - Math.abs(speed - 2.6F) / 1.4F), up = 1 - lie;
        float vx = at(VX, t), vz = at(VZ, t), turn = at(TURN, t), brake = Math.min(1, at(BRAKE, t));
        float breathRate = 0.085F + 0.05F * Math.min(1, speed / 4) - 0.035F * sleep, breath = (float) Math.sin(time * breathRate * 1.9F);

        float[] g = new float[4];
        for (int i = 0; i < 4; i++) g[i] = at(G + i, t);
        float front = (g[0] + g[1]) / 2, back = (g[2] + g[3]) / 2, left = (g[0] + g[2]) / 2, right = (g[1] + g[3]) / 2;
        float slope = -(float) Math.atan2(front - back, 1.05F) * 0.72F, lean = (float) Math.atan2(left - right, 0.75F) * 0.45F;
        float level = Math.min((front + back) / 2, Math.min(front, back) + 0.22F);

        // Vaiven propio de cada paso
        float two = (float) (phase * Math.PI * 4), one = (float) (phase * Math.PI * 2);
        float walkBob = (float) Math.cos(two + 0.9F) * 0.014F * (1 - run) * (1 + trot * 1.3F), gallop = (float) Math.sin(one - 0.6F) * run;
        float y = move * (walkBob - 0.035F - 0.02F * run + gallop * 0.055F) + breath * 0.004F + at(SPRING, t) - lie * (0.505F - breath * 0.004F) - wary * 0.05F * up + level - brake * 0.05F;
        float pitch = slope * (1 - lie * 0.4F) + move * (float) Math.cos(one - 0.6F) * run * 0.135F - brake * 0.16F - air * rad(at(FALL, t) * -0.9F) * 0.6F;
        float roll = lean + move * (1 - run) * (float) Math.sin(one + 0.4F) * 0.030F - clamp(turn * speed * 0.012F, 0.12F);
        float sway = move * (1 - run) * (float) Math.sin(one + 0.4F);
        skeleton.turn(root, 0, 0, 0);
        skeleton.turn(body, pitch + rad(ch(Channel.PITCH)), rad(ch(Channel.YAW)) + sway * 0.02F, roll + rad(ch(Channel.ROLL)),
                ch(Channel.X) / 100 + sway * 0.012F, y + ch(Channel.Y) / 100, ch(Channel.Z) / 100 - brake * 0.08F, 1);
        float bend = clamp(turn * 0.09F, 0.22F);
        skeleton.turn(hips, rad(ch(Channel.HIPS)) - gallopBend(one, run, move) + lie * 0.10F, -bend * 0.7F - sway * 0.05F, move * (1 - run) * (float) Math.sin(one) * 0.045F);
        skeleton.turn(chest, rad(ch(Channel.CHEST)) + gallopBend(one, run, move) * 0.8F + breath * 0.007F - lie * 0.05F + wary * up * 0.05F, bend + sway * 0.05F + rad(ch(Channel.CHEST_YAW)),
                -move * (1 - run) * (float) Math.sin(one + 0.5F) * 0.040F, 0, 0, 0, 1 + 0.014F * breath + 0.005F * move * run);
        float look = rad(at(LOOK, t)), nod = rad(at(NOD, t)), nodding = move * ((float) Math.cos(two + 0.2F) * 0.035F * (1 - run) + (float) Math.sin(one) * 0.10F * run);
        float headLow = wary * up * 0.30F + move * run * 0.16F + 0.06F;
        skeleton.turn(neck, headLow - slope * 0.45F - pitch * 0.12F + nod * 0.35F + nodding + rad(ch(Channel.NECK)) + sleep * 0.66F - lie * (1 - sleep) * 0.10F + breath * 0.008F,
                look * 0.45F + bend * 0.6F + rad(ch(Channel.NECK_YAW)) + sleep * 0.28F, rad(ch(Channel.NECK_ROLL)) - look * 0.10F);
        skeleton.turn(head, -headLow * 0.35F - slope * 0.40F + nod * 0.65F - nodding * 0.7F + rad(ch(Channel.HEAD)) + wary * up * 0.16F - sleep * 0.42F, look * 0.55F + rad(ch(Channel.HEAD_YAW)) + sleep * 0.12F,
                rad(ch(Channel.HEAD_ROLL)) + sleep * 0.16F);
        float open = Math.max(0, ch(Channel.JAW) + wary * 3.5F * up + move * run * 4 + (float) Math.sin(time * 0.31F) * run * move * 1.5F);
        skeleton.turn(jaw, rad(open - 4.5F * (1 - Math.min(1, open / 6))), 0, 0);
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, flat = ch(Channel.EARS) + wary * 14 + move * run * 16 + at(i == 0 ? LEFT : RIGHT, t);
            skeleton.turn(ear[i], rad(flat) * 0.4F, -s * rad(flat), -s * rad(flat * 0.5F + sleep * 12));
            skeleton.turn(horn[i], 0, 0, 0);
            float shut = Math.max(sleep, Math.max(at(BLINK, t), Math.min(1, Math.max(0, ch(Channel.LIDS) / 100))));
            skeleton.turn(lid[i], rad(-6 + 10 * wary + 78 * shut), 0, 0);
        }
        float wag = (float) Math.sin(time * 0.055F) * 0.12F * (1 - run) - bend * 1.2F + sway * 0.12F;
        for (int i = 0; i < 3; i++) {
            skeleton.turn(tail[i], rad(ch(Channel.TAIL)) * 0.5F - move * run * 0.38F - wary * 0.12F * up + lie * 0.10F + (float) Math.sin(time * 0.07F - i) * 0.03F, wag * (0.6F + i * 0.3F) + rad(ch(Channel.TAIL_YAW)) * 0.5F, 0);
        }
        legs(g, phase, speed, move, run, vx, vz, turn, lie, sleep, air, slope);
    }

    private static float gallopBend(float one, float run, float move) { return (float) Math.sin(one + 0.35F) * run * move * 0.17F; }

    /** Los pies van primero, y el resto de la pata se dobla para seguirlos. */
    private void legs(float[] ground, float phase, float speed, float move, float run, float vx, float vz, float turn, float lie, float sleep, float air, float slope) {
        float duty = blend(DUTY, speed), stride = blend(STRIDE, speed) * duty, lift = blend(HEIGHT, speed), loose = Math.max(Math.min(1, Math.max(0, ch(Channel.LOOSE) / 100)), air * 0.9F);
        for (int i = 0; i < 4; i++) {
            boolean fore = i < 2;
            float s = i % 2 == 0 ? 1 : -1;
            int k = Channel.LFX.ordinal() + i * 4;
            float rx = skeleton.rest(foot[i], 0), rz = fore ? 0.56F : -0.47F;
            // Hacia donde barre este pie: avance mas giro
            float fx = vx - turn * rz * -1F, fz = vz - turn * rx, norm = (float) Math.sqrt(fx * fx + fz * fz);
            if (norm > 1e-3F) {
                fx /= norm;
                fz /= norm;
            } else fz = 1;
            float p = phase + phaseOf(i, speed);
            p -= (float) Math.floor(p);
            float reach, high = 0, tilt = 0, half = Math.min(stride, 0.80F) / 2, curl = 0;
            if (p < duty) {
                float u = p / duty;
                reach = half * (1 - 2 * u);
                tilt = 24 * smooth(Math.max(0, (u - 0.68F) / 0.32F)) * (0.7F + 0.6F * run);
            } else {
                float u = (p - duty) / (1 - duty);
                reach = half * (-1 + 2 * smooth(u));
                high = lift * (float) Math.pow(Math.sin(Math.PI * Math.min(1, u * 1.04F)), 0.85) * (fore ? 1 : 0.85F);
                tilt = u < 0.5F ? 24 * (0.7F + 0.6F * run) + 26 * (float) Math.sin(Math.PI * u) : 40 * (1 - u) * 1.6F - 14 * (float) Math.sin(Math.PI * (u - 0.5F) * 2);
                curl = (float) Math.sin(Math.PI * u) * 20;
            }
            reach *= move;
            high *= move;
            tilt *= move;
            float x = rx + fx * reach - s * 0.05F * run * move, yy = high + ground[i] * (1 - air), z = rz + fz * reach;
            // Tumbado: manos al frente y pies recogidos bajo la grupa
            float dx = fore ? s * 0.015F : s * 0.115F, dz = fore ? (s > 0 ? 0.30F : 0.24F) + 0.04F * sleep : 0.40F, bump = (float) Math.sin(Math.PI * Math.min(1, lie * 1.25F)) * 0.05F * (lie < 0.8F ? 1 : 0);
            x += dx * lie;
            z += dz * lie;
            yy += bump;
            // En el aire, manos recogidas al subir y al frente al caer
            float drop = Math.max(-1, Math.min(1, -at(FALL, 1) / 6));
            z += air * (fore ? 0.10F + 0.14F * drop : -0.16F + 0.18F * drop);
            yy += air * (fore ? 0.17F - 0.14F * drop : 0.10F - 0.08F * drop);
            tilt += air * (fore ? 26 - 34 * drop : 30 - 22 * drop);
            yy += Math.max(0, tilt) * 0.0011F;
            x += c[k] / 100;
            yy += c[k + 1] / 100;
            z += c[k + 2] / 100;
            tilt += c[k + 3];

            float[] turned = {1, 0, 0, 0, 1, 0, 0, 0, 1};
            if (loose > 0) {
                float[] carried = skeleton.carry(body, x, yy, z);
                x += (carried[0] - x) * loose;
                yy += (carried[1] - yy) * loose;
                z += (carried[2] - z) * loose;
                turned = Skeleton.towards(skeleton.rot, body * 9, loose);
            }
            float[] r = new float[9];
            Skeleton.mul(turned, 0, Skeleton.pitch(rad(tilt)), 0, r, 0);
            float[] ankle = offset(r, foot[i], rx, rz, x, yy, z);
            if (fore) {
                // El omoplato acompania al brazo
                float swing = (z - rz) * 0.55F;
                skeleton.turn(shoulder[i], -swing, 0, 0, 0, Math.max(-0.03F, Math.min(0.09F, (yy - ground[i] * (1 - air)) * 0.25F)) + lie * 0.10F, swing * 0.10F, 1);
                float[] got = skeleton.reach(upper[i], lower[i], end[i], ankle, s * (0.10F + 0.35F * lie));
                skeleton.place(foot[i], r, got[0], got[1], got[2]);
            } else {
                // La cania se inclina segun lo atras que quede el pie
                float shin = -(z - rz) * 1.15F + rad(tilt) * 0.55F - lie * 1.02F;
                float[] rs = new float[9];
                Skeleton.mul(turned, 0, Skeleton.pitch(shin), 0, rs, 0);
                float[] hock = new float[3];
                for (int a = 0; a < 3; a++) {
                    hock[a] = ankle[a];
                    for (int b = 0; b < 3; b++) hock[a] += rs[a * 3 + b] * (skeleton.rest(end[i], b) - skeleton.rest(foot[i], b));
                }
                float[] got = skeleton.reach(upper[i], lower[i], end[i], hock, s * (0.12F + 0.55F * lie));
                skeleton.place(end[i], rs, got[0], got[1], got[2]);
                skeleton.place(foot[i], r, got[0] + ankle[0] - hock[0], got[1] + ankle[1] - hock[1], got[2] + ankle[2] - hock[2]);
            }
            skeleton.turn(toes[i], rad(-Math.max(0, tilt) * (high > 0.02F ? 0.5F : 0.95F) + curl * 0.6F), 0, 0);
        }
    }

    /** Sitio del tobillo si el pie, inclinado, pisa en (x, y, z) con las almohadillas. */
    private float[] offset(float[] r, int bone, float rx, float rz, float x, float y, float z) {
        float[] d = {skeleton.rest(bone, 0) - rx, skeleton.rest(bone, 1), skeleton.rest(bone, 2) - rz}, out = {x, y, z};
        for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) out[a] += r[a * 3 + b] * d[b];
        return out;
    }

    /** Deforma la malla con la postura actual. */
    public void skin(SkinnedMesh.Level level, float t) {
        mesh.skin(level, skeleton, (age + t) * 0.05F, at(DX, t), at(DY, t), at(DZ, t));
    }
}
