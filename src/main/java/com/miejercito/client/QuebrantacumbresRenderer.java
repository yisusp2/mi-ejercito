package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.MountainBeast;
import com.miejercito.criatura.Quebrantacumbres;
import com.miejercito.criatura.anim.BeastAnimator;
import com.miejercito.criatura.anim.SkinnedMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Dibuja la malla con piel del Quebrantacumbres, con tres niveles de detalle segun la distancia, y sus ojos encendidos. */
public class QuebrantacumbresRenderer extends EntityRenderer<Quebrantacumbres> {
    private static final double[] DETAIL = {15 * 15, 34 * 34};
    private static final double[][] FEET = {{0.40, 0.56}, {-0.40, 0.56}, {0.34, -0.47}, {-0.34, -0.47}};

    /** Animacion de un animal concreto y el ultimo tick que ha visto. */
    private static final class State {
        final SkinnedMesh mesh;
        final BeastAnimator animator;
        final BeastAnimator.Input input = new BeastAnimator.Input();
        int tick = -100;

        State(SkinnedMesh mesh, long seed) {
            this.mesh = mesh;
            animator = new BeastAnimator(mesh, seed);
        }
    }

    private final SkinnedMesh mesh;
    private final ResourceLocation[] skin = new ResourceLocation[3], glow = new ResourceLocation[3];

    public QuebrantacumbresRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.95F;
        for (int i = 0; i < 3; i++) {
            skin[i] = new ResourceLocation(MiEjercito.ID, "textures/entity/quebrantacumbres/piel_" + i + ".png");
            glow[i] = new ResourceLocation(MiEjercito.ID, "textures/entity/quebrantacumbres/brillo_" + i + ".png");
        }
        try (InputStream in = context.getResourceManager().open(new ResourceLocation(MiEjercito.ID, "criaturas/quebrantacumbres.malla"))) {
            mesh = SkinnedMesh.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer la malla del Quebrantacumbres", e);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(Quebrantacumbres beast) { return skin[0]; }

    private State state(Quebrantacumbres beast) {
        State state = beast.animation instanceof State s && s.mesh == mesh ? s : null;
        if (state == null) beast.animation = state = new State(mesh, beast.getUUID().getLeastSignificantBits());
        if (state.tick == beast.tickCount) return state;
        // Si llevaba un rato sin verse, empieza desde la postura que toca, sin recorrer lo que se ha perdido
        if (Math.abs(beast.tickCount - state.tick) > 6) state.animator.reset();
        state.tick = beast.tickCount;
        BeastAnimator.Input in = state.input;
        in.x = beast.getX();
        in.y = beast.getY();
        in.z = beast.getZ();
        in.yaw = beast.yBodyRot;
        in.headYaw = Mth.wrapDegrees(beast.yHeadRot - beast.yBodyRot);
        in.headPitch = beast.getXRot();
        in.onGround = beast.onGround() || beast.isPassenger() || beast.isInWater() || beast.isNoAi();
        MountainBeast.Mood mood = beast.getMood();
        in.lying = beast.isLying();
        in.asleep = mood == MountainBeast.Mood.SLEEPING;
        in.wary = switch (mood) {
            case ALERT, TERRITORIAL, CHASING, FIGHTING -> true;
            default -> false;
        };
        in.act = beast.getAct();
        in.actTime = beast.getActTime();
        double yaw = Math.toRadians(beast.yBodyRot), sin = Math.sin(yaw), cos = Math.cos(yaw);
        for (int i = 0; i < 4; i++) {
            in.ground[i] = (float) (floor(beast, beast.getX() + FEET[i][0] * cos - FEET[i][1] * sin, beast.getZ() + FEET[i][0] * sin + FEET[i][1] * cos) - beast.getY());
        }
        state.animator.tick(in);
        return state;
    }

    /** Altura del suelo bajo un pie: lo mas alto que pueda pisar, hasta un bloque por encima o por debajo. */
    private static double floor(Quebrantacumbres beast, double x, double z) {
        double y = beast.getY();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x), bz = Mth.floor(z);
        for (int by = Mth.floor(y + 0.95); by >= Mth.floor(y - 1.2); by--) {
            VoxelShape shape = beast.level().getBlockState(at.set(bx, by, bz)).getCollisionShape(beast.level(), at);
            if (shape.isEmpty()) continue;
            double top = by + shape.max(Direction.Axis.Y);
            if (top <= y + 1.02) return top;
        }
        return y;
    }

    @Override
    public void render(Quebrantacumbres beast, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        State state = state(beast);
        Minecraft minecraft = Minecraft.getInstance();
        boolean hidden = beast.isInvisible();
        if (!hidden || minecraft.player != null && !beast.isInvisibleTo(minecraft.player)) {
            double far = entityRenderDispatcher.distanceToSqr(beast);
            int detail = far < DETAIL[0] ? 0 : far < DETAIL[1] ? 1 : 2;
            SkinnedMesh.Level level = mesh.levels[detail];
            state.animator.pose(partial);
            state.animator.skin(level, partial);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, beast.yBodyRotO, beast.yBodyRot)));
            int overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(beast.hurtTime > 0));
            RenderType type = hidden ? RenderType.itemEntityTranslucentCull(skin[detail]) : RenderType.entityCutoutNoCull(skin[detail]);
            draw(level, 0, level.faces, pose, buffers.getBuffer(type), light, overlay, hidden ? 0.15F : 1);
            if (!hidden && !state.input.asleep && beast.deathTime < 30) {
                draw(level, level.glowFrom, level.glowCount, pose, buffers.getBuffer(RenderType.eyes(glow[detail])), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1);
            }
            pose.popPose();
        }
        super.render(beast, yaw, partial, pose, buffers, light);
    }

    private static void draw(SkinnedMesh.Level l, int from, int count, PoseStack stack, VertexConsumer out, int light, int overlay, float alpha) {
        Matrix4f m = stack.last().pose();
        Matrix3f n = stack.last().normal();
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(),
                m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        float n00 = n.m00(), n01 = n.m01(), n02 = n.m02(), n10 = n.m10(), n11 = n.m11(), n12 = n.m12(), n20 = n.m20(), n21 = n.m21(), n22 = n.m22();
        float[] p = l.out;
        for (int i = from * 4; i < (from + count) * 4; i++) {
            int c = l.face[i], v = l.vertex[c] * 6;
            float x = p[v], y = p[v + 1], z = p[v + 2], a = p[v + 3], b = p[v + 4], d = p[v + 5];
            out.vertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
                    (l.colour[c * 3] & 255) / 255F, (l.colour[c * 3 + 1] & 255) / 255F, (l.colour[c * 3 + 2] & 255) / 255F, alpha,
                    l.uv[c * 2], l.uv[c * 2 + 1], overlay, light,
                    n00 * a + n10 * b + n20 * d, n01 * a + n11 * b + n21 * d, n02 * a + n12 * b + n22 * d);
        }
    }
}
