package com.miejercito.criatura.anim;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Malla poligonal con esqueleto: la piel se dobla entre huesos en vez de girar a trozos.
 * El archivo .malla lo genera herramientas/quebrantacumbres; sirve para cualquier otra criatura.
 */
public final class SkinnedMesh {
    /** Un nivel de detalle: vertices de piel, esquinas (vertice, textura, color) y caras de cuatro esquinas. */
    public static final class Level {
        public int vertices, corners, faces, glowFrom, glowCount;
        float[] pos, normal, weight, sway;
        byte[] bone;
        public int[] vertex, face;
        public float[] uv;
        public byte[] colour;
        /** Posiciones y normales ya deformadas: x, y, z, nx, ny, nz. */
        public float[] out;
    }

    public final String[] names;
    public final int[] parent;
    public final float[] pivot;
    public final Level[] levels;
    private final Map<String, Integer> index = new HashMap<>();

    private SkinnedMesh(String[] names, int[] parent, float[] pivot, Level[] levels) {
        this.names = names;
        this.parent = parent;
        this.pivot = pivot;
        this.levels = levels;
        for (int i = 0; i < names.length; i++) index.put(names[i], i);
    }

    public int bone(String name) {
        Integer i = index.get(name);
        if (i == null) throw new IllegalArgumentException("La malla no tiene el hueso " + name);
        return i;
    }

    public static SkinnedMesh read(InputStream raw) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new GZIPInputStream(raw), 1 << 16))) {
            if (in.readInt() != 0x4D4A4D31) throw new IOException("No es una malla MJM1");
            int bones = in.readUnsignedByte();
            String[] names = new String[bones];
            int[] parent = new int[bones];
            float[] pivot = new float[bones * 3];
            for (int i = 0; i < bones; i++) {
                byte[] text = new byte[in.readUnsignedByte()];
                in.readFully(text);
                names[i] = new String(text, StandardCharsets.UTF_8);
                parent[i] = in.readByte();
                for (int k = 0; k < 3; k++) pivot[i * 3 + k] = in.readFloat();
            }
            Level[] levels = new Level[in.readUnsignedByte()];
            for (int l = 0; l < levels.length; l++) {
                Level level = levels[l] = new Level();
                level.vertices = in.readInt();
                level.corners = in.readInt();
                level.faces = in.readInt();
                level.glowFrom = in.readInt();
                level.glowCount = in.readInt();
                level.pos = floats(in, level.vertices * 3);
                level.normal = floats(in, level.vertices * 3);
                level.bone = new byte[level.vertices * 4];
                in.readFully(level.bone);
                level.weight = floats(in, level.vertices * 4);
                level.sway = floats(in, level.vertices * 2);
                level.vertex = ints(in, level.corners);
                level.uv = floats(in, level.corners * 2);
                level.colour = new byte[level.corners * 3];
                in.readFully(level.colour);
                level.face = ints(in, level.faces * 4);
                level.out = new float[level.vertices * 6];
            }
            return new SkinnedMesh(names, parent, pivot, levels);
        }
    }

    private static float[] floats(DataInputStream in, int n) throws IOException {
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = in.readFloat();
        return out;
    }

    private static int[] ints(DataInputStream in, int n) throws IOException {
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = in.readInt();
        return out;
    }

    /** Lleva cada vertice a su sitio segun la postura. El pelo, ademas, ondea y se queda atras al moverse. */
    public void skin(Level l, Skeleton s, float time, float dragX, float dragY, float dragZ) {
        float[] m = s.skin, out = l.out;
        for (int v = 0; v < l.vertices; v++) {
            float x = l.pos[v * 3], y = l.pos[v * 3 + 1], z = l.pos[v * 3 + 2];
            float a = l.normal[v * 3], b = l.normal[v * 3 + 1], c = l.normal[v * 3 + 2];
            float px = 0, py = 0, pz = 0, nx = 0, ny = 0, nz = 0;
            for (int k = 0; k < 4; k++) {
                float w = l.weight[v * 4 + k];
                if (w <= 0) break;
                int o = l.bone[v * 4 + k] * 12;
                px += w * (m[o] * x + m[o + 1] * y + m[o + 2] * z + m[o + 3]);
                py += w * (m[o + 4] * x + m[o + 5] * y + m[o + 6] * z + m[o + 7]);
                pz += w * (m[o + 8] * x + m[o + 9] * y + m[o + 10] * z + m[o + 11]);
                nx += w * (m[o] * a + m[o + 1] * b + m[o + 2] * c);
                ny += w * (m[o + 4] * a + m[o + 5] * b + m[o + 6] * c);
                nz += w * (m[o + 8] * a + m[o + 9] * b + m[o + 10] * c);
            }
            float sway = l.sway[v * 2];
            if (sway > 0) {
                float q = l.sway[v * 2 + 1] * 6.28F + time * 1.7F + x * 2.1F + z * 1.7F;
                px += sway * (dragX + 0.10F * (float) Math.sin(q));
                py += sway * dragY;
                pz += sway * (dragZ + 0.07F * (float) Math.cos(q * 0.83F));
            }
            float n = 1F / (float) Math.sqrt(nx * nx + ny * ny + nz * nz + 1e-9F);
            int o = v * 6;
            out[o] = px;
            out[o + 1] = py;
            out[o + 2] = pz;
            out[o + 3] = nx * n;
            out[o + 4] = ny * n;
            out[o + 5] = nz * n;
        }
    }
}
