package com.miejercito.criatura.voragine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * El camino que ha abierto la cabeza: puntos cada dos bloques, de la cola a la cabeza. Todo el cuerpo vive sobre el, y su postura es un solo numero,
 * lo que lleva recorrido la cabeza. Servidor y clientes comparten estos puntos, asi que ningun anillo puede irse por su cuenta.
 * El ultimo punto va siempre por delante de la cabeza y marca hacia donde mira.
 */
public final class Track {
    public static final double STEP = 2;
    /** x, y, z y rumbo horizontal (grados), por punto. 'to' es a donde lo llevan y 'old' donde estaba en el tick anterior (solo en el cliente). */
    private double[] now = new double[4 * 256], to, old;
    private long first;
    private int size;
    public double head, headO;
    /** Primer punto que ha cambiado desde el ultimo envio. */
    private long dirty;
    private double aim;
    private int steps;

    public long first() { return first; }

    public long last() { return first + size - 1; }

    public boolean empty() { return size < 2; }

    private int at(long index) { return (int) (index - first) * 4; }

    private void room() {
        if ((size + 1) * 4 <= now.length) return;
        now = java.util.Arrays.copyOf(now, now.length * 2);
        if (to != null) {
            to = java.util.Arrays.copyOf(to, now.length);
            old = java.util.Arrays.copyOf(old, now.length);
        }
    }

    private void add(double x, double y, double z, double yaw) {
        room();
        int i = size++ * 4;
        for (double[] a : to == null ? new double[][] {now} : new double[][] {now, to, old}) {
            a[i] = x;
            a[i + 1] = y;
            a[i + 2] = z;
            a[i + 3] = yaw;
        }
    }

    // ---------- Servidor ----------

    /** Empieza un camino recto hacia atras desde la cabeza. */
    void lay(Vec3 tip, Vec3 dir, double length) {
        // Si ya tenia otro camino, este no lo continua
        first += size == 0 ? 0 : size + 50;
        size = 0;
        int n = Mth.ceil(length / STEP) + 2;
        double yaw = yaw(dir);
        for (int i = 0; i < n; i++) {
            Vec3 p = tip.add(dir.scale((i - n + 2) * STEP));
            add(p.x, p.y, p.z, yaw);
        }
        head = headO = (last() - 1) * STEP;
        dirty = first;
    }

    static double yaw(Vec3 dir) { return Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG; }

    /** La cabeza avanza hasta ahi. */
    void push(Vec3 tip) {
        for (int guard = 0; guard < 64; guard++) {
            int k = at(last() - 1);
            double dx = tip.x - now[k], dy = tip.y - now[k + 1], dz = tip.z - now[k + 2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < 1e-6) return;
            double flat = Math.sqrt(dx * dx + dz * dz) / d, wish = Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG;
            // Cuando sube o baja a plomo el rumbo no se ve: conserva el que traia
            double yaw = now[k + 3] + Mth.clamp(Mth.wrapDegrees(wish - now[k + 3]), -34, 34) * Mth.clamp((flat - 0.12) * 2.2, 0, 1);
            int e = at(last());
            now[e] = now[k] + dx / d * STEP;
            now[e + 1] = now[k + 1] + dy / d * STEP;
            now[e + 2] = now[k + 2] + dz / d * STEP;
            now[e + 3] = yaw;
            dirty = Math.min(dirty, last());
            if (d < STEP) {
                head = (last() - 1) * STEP + d;
                return;
            }
            add(now[e] + dx / d * STEP, now[e + 1] + dy / d * STEP, now[e + 2] + dz / d * STEP, yaw);
        }
    }

    /** Recoloca un tramo que esta fuera de la tierra. */
    void set(long index, double x, double y, double z, double yaw) {
        while (index > last()) add(x, y, z, yaw);
        int i = at(index);
        now[i] = x;
        now[i + 1] = y;
        now[i + 2] = z;
        now[i + 3] = yaw;
        dirty = Math.min(dirty, index);
    }

    /** Se queda con ese punto como ultimo. */
    void cut(long index) { if (index < last()) size = (int) (index - first) + 1; }

    void sink(double by) {
        for (int i = 0; i < size; i++) now[i * 4 + 1] -= by;
        dirty = first;
    }

    /** Olvida lo que queda por detras de la cola. */
    void trim(double length) {
        int drop = (int) Math.min(size - 4, (long) Math.floor((head - length) / STEP) - 3 - first);
        if (drop < 24) return;
        size -= drop;
        for (double[] a : to == null ? new double[][] {now} : new double[][] {now, to, old}) System.arraycopy(a, drop * 4, a, 0, size * 4);
        first += drop;
        dirty = Math.max(dirty, first);
    }

    // ---------- Consultas ----------

    private double lerp(double[] a, double s, int axis) {
        double u = s / STEP - first;
        int i = Mth.clamp((int) Math.floor(u), 0, Math.max(0, size - 2));
        double f = Mth.clamp(u - i, -4, 4);
        return a[i * 4 + axis] + (a[i * 4 + 4 + axis] - a[i * 4 + axis]) * f;
    }

    /** Punto a esa distancia recorrida. */
    public Vec3 point(double s) { return new Vec3(lerp(now, s, 0), lerp(now, s, 1), lerp(now, s, 2)); }

    public Vec3 point(double s, float partial) {
        if (old == null || partial >= 1) return point(s);
        return new Vec3(Mth.lerp(partial, lerp(old, s, 0), lerp(now, s, 0)), Mth.lerp(partial, lerp(old, s, 1), lerp(now, s, 1)), Mth.lerp(partial, lerp(old, s, 2), lerp(now, s, 2)));
    }

    /** Hacia donde va el cuerpo ahi, suavizado para que los anillos no den tirones al pasar de un punto a otro. */
    public Vec3 way(double s, float partial) {
        Vec3 d = point(s + 2.6, partial).subtract(point(s - 2.6, partial));
        double n = d.length();
        return n < 1e-5 ? new Vec3(0, 0, 1) : d.scale(1 / n);
    }

    public Vec3 way(double s) { return way(s, 1); }

    public float turn(double s) {
        double u = s / STEP - first;
        int i = Mth.clamp((int) Math.floor(u), 0, Math.max(0, size - 2));
        return (float) (now[i * 4 + 3] + Mth.wrapDegrees(now[i * 4 + 7] - now[i * 4 + 3]) * Mth.clamp(u - i, 0, 1));
    }

    // ---------- Cliente ----------

    /** Acerca cada punto a donde dice el servidor y hace avanzar la cabeza sin tirones. */
    void glide() {
        headO = head;
        if (steps > 0) {
            head += (aim - head) / steps;
            steps--;
        }
        System.arraycopy(now, 0, old, 0, size * 4);
        for (int i = 0; i < size * 4; i++) {
            double gap = to[i] - now[i];
            if (gap == 0) continue;
            if ((i & 3) == 3) gap = Mth.wrapDegrees(gap);
            now[i] = Math.abs(gap) < 1e-3 ? to[i] : now[i] + gap * 0.55;
        }
    }

    // ---------- Red y disco ----------

    boolean changed() { return dirty <= last(); }

    /** Lo que ha cambiado desde el ultimo envio (o todo). Distancias al primer punto en 1/64 de bloque. */
    void write(FriendlyByteBuf b, boolean all) {
        long from = all ? first : Math.max(first, Math.min(dirty, last()));
        int n = (int) (last() - from) + 1, i = at(from);
        b.writeDouble(head);
        b.writeVarLong(first);
        b.writeVarLong(from);
        b.writeVarInt(n);
        double x = now[i], y = now[i + 1], z = now[i + 2];
        b.writeDouble(x);
        b.writeDouble(y);
        b.writeDouble(z);
        for (int k = 0; k < n; k++, i += 4) {
            b.writeShort((int) Math.round((now[i] - x) * 64));
            b.writeShort((int) Math.round((now[i + 1] - y) * 64));
            b.writeShort((int) Math.round((now[i + 2] - z) * 64));
            b.writeByte((int) Math.round(Mth.wrapDegrees(now[i + 3]) * 127 / 180));
        }
    }

    void sent() { dirty = last() + 1; }

    void read(FriendlyByteBuf b, boolean fresh) {
        double goal = b.readDouble();
        long start = b.readVarLong(), from = b.readVarLong();
        int n = b.readVarInt();
        double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
        if (to == null) {
            to = new double[now.length];
            old = new double[now.length];
        }
        // Falta un trozo del camino (se perdio de vista un momento): se empieza de nuevo por aqui
        if (fresh || size == 0 || from > last() + 1 || from < first) {
            size = 0;
            first = from;
            fresh = true;
        }
        for (int k = 0; k < n; k++) {
            double px = x + b.readShort() / 64.0, py = y + b.readShort() / 64.0, pz = z + b.readShort() / 64.0, yaw = b.readByte() * 180.0 / 127;
            long index = from + k;
            if (index > last() || size == 0) add(px, py, pz, yaw);
            else {
                int i = at(index);
                to[i] = px;
                to[i + 1] = py;
                to[i + 2] = pz;
                to[i + 3] = yaw;
            }
        }
        cut(from + n - 1);
        int drop = (int) Math.min(start - first, size - 4);
        if (drop > 32) {
            size -= drop;
            for (double[] a : new double[][] {now, to, old}) System.arraycopy(a, drop * 4, a, 0, size * 4);
            first += drop;
        }
        aim = goal;
        steps = 3;
        if (fresh || Math.abs(goal - head) > 24) {
            head = headO = goal;
            steps = 0;
        }
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("primero", first);
        t.putDouble("cabeza", head);
        ListTag list = new ListTag();
        for (int i = 0; i < size * 4; i++) list.add(net.minecraft.nbt.DoubleTag.valueOf(now[i]));
        t.put("puntos", list);
        return t;
    }

    void load(CompoundTag t) {
        first = t.getLong("primero");
        ListTag list = t.getList("puntos", Tag.TAG_DOUBLE);
        size = 0;
        for (int i = 0; i + 3 < list.size(); i += 4) add(list.getDouble(i), list.getDouble(i + 1), list.getDouble(i + 2), list.getDouble(i + 3));
        head = headO = t.getDouble("cabeza");
        dirty = first;
    }
}
