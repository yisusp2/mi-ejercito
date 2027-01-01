package com.miejercito.client;

import com.miejercito.criatura.abismo.DevoradorAbisal;
import com.miejercito.criatura.anim.GeckoSkin;
import com.miejercito.criatura.anim.SkinnedMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * GeckoLib lleva huesos y animaciones, pero solo sabe dibujar cubos. Aqui sus huesos doblan una malla facetada, que se modela en Blockbench
 * (herramientas/devorador/devorador_abisal.bbmodel) y se pasa al juego con exportar.py.
 */
public class DevoradorRenderer extends GeoEntityRenderer<DevoradorAbisal> {
    private static final ResourceLocation GLOW = DevoradorModel.id("textures/entity/devorador_abisal/brillo.png");
    private final SkinnedMesh mesh;
    private final Matrix4f[] bones;

    public DevoradorRenderer(EntityRendererProvider.Context context) {
        super(context, new DevoradorModel());
        shadowRadius = 0;
        try (InputStream in = context.getResourceManager().open(DevoradorModel.id("criaturas/devorador_abisal.malla"))) {
            mesh = SkinnedMesh.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer la malla del Devorador Abisal", e);
        }
        bones = new Matrix4f[mesh.names.length];
        for (int i = 0; i < bones.length; i++) bones[i] = new Matrix4f();
    }

    /** Al morir no vuelca de lado como los demas: tiene su animacion. */
    @Override
    protected void applyRotations(DevoradorAbisal beast, PoseStack pose, float age, float yaw, float partial) { pose.mulPose(Axis.YP.rotationDegrees(180 - yaw)); }

    @Override
    public int getPackedOverlay(DevoradorAbisal beast, float u) { return OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(beast.hurtTime > 0)); }

    @Override
    public void renderRecursively(PoseStack pose, DevoradorAbisal beast, GeoBone bone, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, boolean again, float partial, int light,
                                  int overlay, float red, float green, float blue, float alpha) {
        if (bone.getParent() != null) return;
        place(bone, new Matrix4f());
        SkinnedMesh.Level level = mesh.levels[0];
        GeckoSkin.skin(level, bones);
        draw(level, 0, level.faces, pose, buffer, light, overlay, red, green, blue, alpha);
        if (again || beast.isInvisible()) return;
        // Las luces de la piel se apagan con el
        float shine = 1 - Math.min(1, beast.deathTime / 90F);
        if (shine > 0) draw(level, level.glowFrom, level.glowCount, pose, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, shine, shine, shine, 1);
    }

    private void place(GeoBone bone, Matrix4f parent) {
        float x = bone.getPivotX() / 16, y = bone.getPivotY() / 16, z = bone.getPivotZ() / 16;
        Matrix4f m = new Matrix4f(parent).translate(x - bone.getPosX() / 16, y + bone.getPosY() / 16, z + bone.getPosZ() / 16)
                .rotateZ(bone.getRotZ()).rotateY(bone.getRotY()).rotateX(bone.getRotX()).scale(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ()).translate(-x, -y, -z);
        bones[mesh.bone(bone.getName())].set(m);
        for (GeoBone child : bone.getChildBones()) place(child, m);
    }

    private static void draw(SkinnedMesh.Level l, int from, int count, PoseStack stack, VertexConsumer out, int light, int overlay, float red, float green, float blue, float alpha) {
        Matrix4f m = stack.last().pose();
        Matrix3f n = stack.last().normal();
        float[] p = l.out;
        for (int f = from; f < from + count; f++) {
            int a = l.vertex[l.face[f * 4]] * 6, b = l.vertex[l.face[f * 4 + 1]] * 6, c = l.vertex[l.face[f * 4 + 2]] * 6, d = l.vertex[l.face[f * 4 + 3]] * 6;
            // Normal de la cara: el producto de sus diagonales, o de dos lados si es un triangulo
            int s = c == d ? a : b;
            float ux = p[c] - p[a], uy = p[c + 1] - p[a + 1], uz = p[c + 2] - p[a + 2], vx, vy, vz;
            if (c == d) {
                vx = p[c] - p[b];
                vy = p[c + 1] - p[b + 1];
                vz = p[c + 2] - p[b + 2];
            } else {
                vx = p[d] - p[s];
                vy = p[d + 1] - p[s + 1];
                vz = p[d + 2] - p[s + 2];
            }
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, k = 1F / (float) Math.sqrt(nx * nx + ny * ny + nz * nz + 1e-12F);
            nx *= k;
            ny *= k;
            nz *= k;
            float ex = n.m00() * nx + n.m10() * ny + n.m20() * nz, ey = n.m01() * nx + n.m11() * ny + n.m21() * nz, ez = n.m02() * nx + n.m12() * ny + n.m22() * nz;
            for (int i = 0; i < 4; i++) {
                int corner = l.face[f * 4 + i], v = l.vertex[corner] * 6;
                float x = p[v], y = p[v + 1], z = p[v + 2];
                out.vertex(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), m.m02() * x + m.m12() * y + m.m22() * z + m.m32(),
                        red, green, blue, alpha, l.uv[corner * 2], l.uv[corner * 2 + 1], overlay, light, ex, ey, ez);
            }
        }
    }
}
