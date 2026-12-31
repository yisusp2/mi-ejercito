package com.miejercito.criatura.anim;

/** Huesos colocados en el espacio del modelo (x izquierda, y arriba, z al frente), con cinematica inversa para las patas. */
public final class Skeleton {
    private final SkinnedMesh mesh;
    /** Giro (3x3) y sitio de cada hueso. */
    final float[] rot, at;
    /** Matriz 3x4 que lleva del reposo a la postura. */
    final float[] skin;

    public Skeleton(SkinnedMesh mesh) {
        this.mesh = mesh;
        rot = new float[mesh.names.length * 9];
        at = new float[mesh.names.length * 3];
        skin = new float[mesh.names.length * 12];
        for (int i = 0; i < mesh.names.length; i++) turn(i, 0, 0, 0);
    }

    float rest(int bone, int axis) { return mesh.pivot[bone * 3 + axis]; }

    /** Coloca un hueso respecto a su padre. Angulos en radianes: cabeceo (+ baja), guiniada (+ izquierda) y alabeo. */
    void turn(int b, float pitch, float yaw, float roll) { turn(b, pitch, yaw, roll, 0, 0, 0, 1); }

    void turn(int b, float pitch, float yaw, float roll, float dx, float dy, float dz, float scale) {
        float cx = cos(pitch), sx = sin(pitch), cy = cos(yaw), sy = sin(yaw), cz = cos(roll), sz = sin(roll);
        float[] l = {cy * cz + sy * sx * sz, -cy * sz + sy * sx * cz, sy * cx, cx * sz, cx * cz, -sx,
                -sy * cz + cy * sx * sz, sy * sz + cy * sx * cz, cy * cx};
        int p = mesh.parent[b];
        if (p < 0) {
            System.arraycopy(l, 0, rot, b * 9, 9);
            at[b * 3] = rest(b, 0) + dx;
            at[b * 3 + 1] = rest(b, 1) + dy;
            at[b * 3 + 2] = rest(b, 2) + dz;
        } else {
            mul(rot, p * 9, l, 0, rot, b * 9);
            float x = rest(b, 0) - rest(p, 0) + dx, y = rest(b, 1) - rest(p, 1) + dy, z = rest(b, 2) - rest(p, 2) + dz;
            for (int k = 0; k < 3; k++) {
                at[b * 3 + k] = rot[p * 9 + k * 3] * x + rot[p * 9 + k * 3 + 1] * y + rot[p * 9 + k * 3 + 2] * z + at[p * 3 + k];
            }
        }
        bake(b, scale);
    }

    /** Coloca un hueso directamente, con giro y sitio ya calculados. */
    void place(int b, float[] r, float x, float y, float z) {
        System.arraycopy(r, 0, rot, b * 9, 9);
        at[b * 3] = x;
        at[b * 3 + 1] = y;
        at[b * 3 + 2] = z;
        bake(b, 1);
    }

    private void bake(int b, float scale) {
        for (int k = 0; k < 3; k++) {
            float a = rot[b * 9 + k * 3] * scale, c = rot[b * 9 + k * 3 + 1] * scale, d = rot[b * 9 + k * 3 + 2] * scale;
            skin[b * 12 + k * 4] = a;
            skin[b * 12 + k * 4 + 1] = c;
            skin[b * 12 + k * 4 + 2] = d;
            skin[b * 12 + k * 4 + 3] = at[b * 3 + k] - a * rest(b, 0) - c * rest(b, 1) - d * rest(b, 2);
        }
    }

    /** Lleva un punto del reposo a donde lo pone ese hueso. */
    float[] carry(int b, float x, float y, float z) {
        float[] out = new float[3];
        for (int k = 0; k < 3; k++) {
            int o = b * 12 + k * 4;
            out[k] = skin[o] * x + skin[o + 1] * y + skin[o + 2] * z + skin[o + 3];
        }
        return out;
    }

    /**
     * Dobla dos huesos (arriba-medio) para que el tercero (extremo) llegue al destino. La articulacion se dobla hacia
     * donde lo hace en reposo, segun gire el hueso padre. Devuelve el sitio real del extremo.
     */
    float[] reach(int upper, int lower, int end, float[] target, float outward) {
        int p = mesh.parent[upper];
        turn(upper, 0, 0, 0);
        float[] s = {at[upper * 3], at[upper * 3 + 1], at[upper * 3 + 2]};
        float[] s0 = v(upper), e0 = v(lower), w0 = v(end);
        float l1 = len(sub(e0, s0)), l2 = len(sub(w0, e0));
        float[] d0 = unit(sub(w0, s0)), pole0 = sub(e0, s0);
        float along = dot(pole0, d0);
        pole0 = unit(new float[]{pole0[0] - d0[0] * along, pole0[1] - d0[1] * along, pole0[2] - d0[2] * along});
        float[] d = sub(target, s);
        float dist = len(d), max = (l1 + l2) * 0.995F, min = Math.abs(l1 - l2) + 0.06F;
        float reach = Math.max(min, Math.min(max, dist));
        d = unit(d);
        float[] pole = new float[3];
        for (int k = 0; k < 3; k++) {
            pole[k] = rot[p * 9 + k * 3] * pole0[0] + rot[p * 9 + k * 3 + 1] * pole0[1] + rot[p * 9 + k * 3 + 2] * pole0[2];
        }
        pole[0] += outward;
        float q = dot(pole, d);
        pole = unit(new float[]{pole[0] - d[0] * q, pole[1] - d[1] * q, pole[2] - d[2] * q});
        float a = (l1 * l1 - l2 * l2 + reach * reach) / (2 * reach), h = (float) Math.sqrt(Math.max(0, l1 * l1 - a * a));
        float[] e = new float[3], w = new float[3];
        for (int k = 0; k < 3; k++) {
            e[k] = s[k] + d[k] * a + pole[k] * h;
            w[k] = s[k] + d[k] * reach;
        }
        float[] n0 = unit(cross(d0, pole0)), n = unit(cross(d, pole));
        place(upper, align(unit(sub(e0, s0)), n0, unit(sub(e, s)), n), s[0], s[1], s[2]);
        place(lower, align(unit(sub(w0, e0)), n0, unit(sub(w, e)), n), e[0], e[1], e[2]);
        return w;
    }

    private float[] v(int b) { return new float[]{rest(b, 0), rest(b, 1), rest(b, 2)}; }

    /** Giro que lleva la pareja (direccion, normal) del reposo a la nueva. */
    private static float[] align(float[] d0, float[] n0, float[] d, float[] n) {
        float[] b0 = cross(d0, n0), b = cross(d, n), out = new float[9];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) out[i * 3 + j] = d[i] * d0[j] + n[i] * n0[j] + b[i] * b0[j];
        return out;
    }

    static float[] pitch(float a) { return new float[]{1, 0, 0, 0, cos(a), -sin(a), 0, sin(a), cos(a)}; }

    static void mul(float[] a, int i, float[] b, int j, float[] out, int o) {
        float[] r = new float[9];
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) {
            r[x * 3 + y] = a[i + x * 3] * b[j + y] + a[i + x * 3 + 1] * b[j + 3 + y] + a[i + x * 3 + 2] * b[j + 6 + y];
        }
        System.arraycopy(r, 0, out, o, 9);
    }

    /** Mezcla con el giro neutro, sin deformar. */
    static float[] towards(float[] r, int o, float t) {
        float[] m = new float[9];
        for (int i = 0; i < 9; i++) m[i] = r[o + i] * t + (i % 4 == 0 ? 1 - t : 0);
        float[] x = unit(new float[]{m[0], m[3], m[6]}), y = {m[1], m[4], m[7]};
        float q = dot(x, y);
        y = unit(new float[]{y[0] - x[0] * q, y[1] - x[1] * q, y[2] - x[2] * q});
        float[] z = cross(x, y);
        return new float[]{x[0], y[0], z[0], x[1], y[1], z[1], x[2], y[2], z[2]};
    }

    static float[] sub(float[] a, float[] b) { return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    static float len(float[] a) { return (float) Math.sqrt(dot(a, a)); }
    static float[] unit(float[] a) { float l = Math.max(1e-6F, len(a)); return new float[]{a[0] / l, a[1] / l, a[2] / l}; }
    static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
    static float sin(float a) { return (float) Math.sin(a); }
    static float cos(float a) { return (float) Math.cos(a); }
}
