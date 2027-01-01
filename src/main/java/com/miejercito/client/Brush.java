package com.miejercito.client;

import com.miejercito.cuerpo.Stage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** El lienzo del juego: cada caja son seis caras en el mismo bufer, asi que un vecino entero va en una sola pasada. */
final class Brush implements Stage {
    private static final float PX = 1 / 16.0F, CELL = 0.25F, TEXEL = 1 / 64.0F;
    private final Quaternionf turn = new Quaternionf();
    private final Vector4f at = new Vector4f();
    private final Vector3f normal = new Vector3f();
    private PoseStack pose;
    private VertexConsumer out;
    private int light, overlay;

    void begin(PoseStack pose, VertexConsumer out, int light, int overlay) {
        this.pose = pose;
        this.out = out;
        this.light = light;
        this.overlay = overlay;
    }

    @Override
    public void push() { pose.pushPose(); }

    @Override
    public void pop() { pose.popPose(); }

    @Override
    public void move(float x, float y, float z) { pose.translate(x * PX, y * PX, z * PX); }

    @Override
    public void turn(float x, float y, float z) { pose.mulPose(turn.rotationZYX(z, y, x)); }

    @Override
    public void scale(float x, float y, float z) { pose.scale(x, y, z); }

    @Override
    public void box(float x, float y, float z, float w, float h, float d, Skin skin, int color) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float x0 = x * PX, y0 = y * PX, z0 = z * PX, x1 = (x + w) * PX, y1 = (y + h) * PX, z1 = (z + d) * PX;
        float u = skin.ordinal() % 4 * CELL, v = skin.ordinal() / 4 * CELL;
        float uw = Math.min(15.9F, w) * TEXEL, vh = Math.min(15.9F, h) * TEXEL, ud = Math.min(15.9F, d) * TEXEL;
        float r = (color >> 16 & 255) / 255F, g = (color >> 8 & 255) / 255F, b = (color & 255) / 255F;
        face(m, n, 0, 0, -1, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, u, v, uw, vh, r, g, b);
        face(m, n, 0, 0, 1, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, u, v, uw, vh, r, g, b);
        face(m, n, -1, 0, 0, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, u, v, ud, vh, r, g, b);
        face(m, n, 1, 0, 0, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, u, v, ud, vh, r, g, b);
        face(m, n, 0, -1, 0, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u, v, uw, ud, r, g, b);
        face(m, n, 0, 1, 0, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u, v, uw, ud, r, g, b);
    }

    private void face(Matrix4f m, Matrix3f n, float nx, float ny, float nz, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                      float dx, float dy, float dz, float u, float v, float uw, float vh, float r, float g, float b) {
        n.transform(normal.set(nx, ny, nz));
        point(m, ax, ay, az, u, v, r, g, b);
        point(m, bx, by, bz, u + uw, v, r, g, b);
        point(m, cx, cy, cz, u + uw, v + vh, r, g, b);
        point(m, dx, dy, dz, u, v + vh, r, g, b);
    }

    private void point(Matrix4f m, float x, float y, float z, float u, float v, float r, float g, float b) {
        m.transform(at.set(x, y, z, 1));
        out.vertex(at.x, at.y, at.z, r, g, b, 1, u, v, overlay, light, normal.x, normal.y, normal.z);
    }
}
