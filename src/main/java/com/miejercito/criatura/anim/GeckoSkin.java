package com.miejercito.criatura.anim;

import org.joml.Matrix4f;

/** Dobla una {@link SkinnedMesh} con huesos que ya vienen colocados de fuera, como los de GeckoLib. */
public final class GeckoSkin {
    private GeckoSkin() {}

    /** Solo posiciones: la normal de cada cara se saca despues de la cara ya doblada, que es lo que da el aspecto facetado. */
    public static void skin(SkinnedMesh.Level l, Matrix4f[] bones) {
        float[] out = l.out, pos = l.pos;
        for (int v = 0; v < l.vertices; v++) {
            float x = pos[v * 3], y = pos[v * 3 + 1], z = pos[v * 3 + 2], px = 0, py = 0, pz = 0;
            for (int k = v * 4; k < v * 4 + 4; k++) {
                float w = l.weight[k];
                if (w <= 0) break;
                Matrix4f m = bones[l.bone[k]];
                px += w * (m.m00() * x + m.m10() * y + m.m20() * z + m.m30());
                py += w * (m.m01() * x + m.m11() * y + m.m21() * z + m.m31());
                pz += w * (m.m02() * x + m.m12() * y + m.m22() * z + m.m32());
            }
            out[v * 6] = px;
            out[v * 6 + 1] = py;
            out[v * 6 + 2] = pz;
        }
    }
}
