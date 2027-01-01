package com.miejercito.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtils;

import java.util.Map;

/**
 * Dibuja los cubos de un modelo de GeckoLib mucho mas deprisa que el propio GeckoLib: como los cubos no se mueven dentro de su hueso, sus
 * esquinas se calculan una sola vez. Los huesos "_luz" brillan solos y los "_det" son detalle fino que de lejos no se dibuja.
 */
final class GeoDraw {
    private GeoDraw() {}

    enum Pass { ALL, NO_DETAIL, LIGHTS }

    /** Por cara: normal (3), si es un plano (1) y cuatro esquinas de x, y, z, u, v. */
    private static final int FACE = 24;
    private static final float[] EMPTY = new float[0];
    /** Por identidad: para GeckoLib, dos huesos con el mismo nombre de modelos distintos son "iguales". */
    private static final Map<GeoBone, float[]> BAKED = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private static float[] bake(GeoBone bone) {
        if (bone.getCubes().isEmpty()) return EMPTY;
        int n = 0;
        for (GeoCube cube : bone.getCubes()) for (GeoQuad q : cube.quads()) if (q != null) n++;
        float[] out = new float[n * FACE];
        int i = 0;
        for (GeoCube cube : bone.getCubes()) {
            Vec3 p = cube.pivot(), r = cube.rotation();
            float px = (float) p.x / 16, py = (float) p.y / 16, pz = (float) p.z / 16;
            Matrix4f m = new Matrix4f().translate(px, py, pz).rotateZ((float) r.z).rotateY((float) r.y).rotateX((float) r.x).translate(-px, -py, -pz);
            boolean flat = cube.size().x == 0 || cube.size().y == 0 || cube.size().z == 0;
            for (GeoQuad q : cube.quads()) {
                if (q == null) continue;
                Vector3f normal = m.transformDirection(new Vector3f(q.normal()));
                out[i++] = normal.x;
                out[i++] = normal.y;
                out[i++] = normal.z;
                out[i++] = flat ? 1 : 0;
                for (GeoVertex v : q.vertices()) {
                    Vector3f at = m.transformPosition(new Vector3f(v.position()));
                    out[i++] = at.x;
                    out[i++] = at.y;
                    out[i++] = at.z;
                    out[i++] = v.texU();
                    out[i++] = v.texV();
                }
            }
        }
        return out;
    }

    static void bone(PoseStack pose, GeoBone bone, VertexConsumer out, Pass pass, int light, int overlay, float red, float green, float blue, float alpha) {
        if (bone.isHidden() && bone.isHidingChildren()) return;
        String name = bone.getName();
        boolean lamp = name.endsWith("_luz");
        if (pass == Pass.NO_DETAIL && name.endsWith("_det")) return;
        pose.pushPose();
        RenderUtils.prepMatrixForBone(pose, bone);
        if (!bone.isHidden() && lamp == (pass == Pass.LIGHTS)) faces(BAKED.computeIfAbsent(bone, GeoDraw::bake), pose, out, light, overlay, red, green, blue, alpha);
        if (!bone.isHidingChildren()) for (GeoBone child : bone.getChildBones()) bone(pose, child, out, pass, light, overlay, red, green, blue, alpha);
        pose.popPose();
    }

    private static void faces(float[] f, PoseStack pose, VertexConsumer out, int light, int overlay, float red, float green, float blue, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (int i = 0; i < f.length; i += FACE) {
            float a = f[i], b = f[i + 1], c = f[i + 2];
            float nx = n.m00() * a + n.m10() * b + n.m20() * c, ny = n.m01() * a + n.m11() * b + n.m21() * c, nz = n.m02() * a + n.m12() * b + n.m22() * c, k = nx * nx + ny * ny + nz * nz;
            if (k > 1.02F || k < 0.98F) {
                k = 1 / (float) Math.sqrt(Math.max(k, 1e-9F));
                nx *= k;
                ny *= k;
                nz *= k;
            }
            for (int v = i + 4; v < i + FACE; v += 5) {
                float x = f[v], y = f[v + 1], z = f[v + 2];
                float wx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), wy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), wz = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
                // Los planos se ven por las dos caras: la luz, siempre la del lado que mira a la camara
                if (v == i + 4 && f[i + 3] > 0 && nx * wx + ny * wy + nz * wz > 0) {
                    nx = -nx;
                    ny = -ny;
                    nz = -nz;
                }
                out.vertex(wx, wy, wz, red, green, blue, alpha, f[v + 3], f[v + 4], overlay, light, nx, ny, nz);
            }
        }
    }
}
