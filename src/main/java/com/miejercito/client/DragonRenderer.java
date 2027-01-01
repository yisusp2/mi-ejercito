package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.dragon.DragonAct;
import com.miejercito.criatura.dragon.DragonSombrio;
import com.miejercito.criatura.dragon.Stage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** El dragon: un modelo de cubos por edad, con la mirada, la cola y la inclinacion del vuelo encima de las animaciones. */
public class DragonRenderer extends GeoEntityRenderer<DragonSombrio> {
    private static final ResourceLocation[] MODELS = files("geo/entity/dragon_sombrio_", ".geo.json"), ANIMATIONS = files("animations/entity/dragon_sombrio_", ".animation.json"), SKINS = files("textures/entity/dragon_sombrio/", ".png");

    private static ResourceLocation[] files(String before, String after) {
        ResourceLocation[] out = new ResourceLocation[Stage.values().length];
        for (Stage s : Stage.values()) out[s.ordinal()] = new ResourceLocation(MiEjercito.ID, before + s.file + after);
        return out;
    }

    public DragonRenderer(EntityRendererProvider.Context context) { super(context, new Model()); }

    private static final class Model extends GeoModel<DragonSombrio> {
        @Override
        public ResourceLocation getModelResource(DragonSombrio d) { return MODELS[d.getStage().ordinal()]; }

        @Override
        public ResourceLocation getTextureResource(DragonSombrio d) { return SKINS[d.getStage().ordinal()]; }

        @Override
        public ResourceLocation getAnimationResource(DragonSombrio d) { return ANIMATIONS[d.getStage().ordinal()]; }

        @Override
        public void setCustomAnimations(DragonSombrio d, long id, AnimationState<DragonSombrio> state) {
            if (d.isDeadOrDying()) return;
            float partial = state.getPartialTick();
            DragonAct act = d.getAct();
            boolean free = !d.asleep() && act != DragonAct.NUZZLE && act != DragonAct.EAT && act != DragonAct.FEED && act != DragonAct.SNIFF && act != DragonAct.PLAY;
            if (free) {
                float yaw = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, d.yHeadRotO, d.yHeadRot) - Mth.rotLerp(partial, d.yRotO, d.getYRot())), -65, 65), pitch = d.aim();
                if (d.isFlying()) {
                    pitch -= Mth.lerp(partial, d.xRotO, d.getXRot());
                    // Parado en el aire el cuerpo va levantado: al soplar, el cuello lo compensa
                    if (d.animation.gait().equals("suspendido") && (act == DragonAct.BREATH || act == DragonAct.BITE)) pitch += 30;
                }
                pitch = Mth.clamp(pitch, -60, 65);
                for (int i = 1; i <= 6; i++) add("cuello" + i, -pitch * 0.11F, -yaw * 0.115F);
                add("cabeza", -pitch * 0.34F, -yaw * 0.31F);
            }
            float sway = d.animation.sway(partial);
            if (Math.abs(sway) > 0.3F && !d.lying()) for (int i = 1; i <= 9; i++) add("cola" + i, 0, sway * (0.05F + 0.014F * i));
        }

        private void add(String name, float pitch, float yaw) {
            CoreGeoBone bone = getAnimationProcessor().getBone(name);
            if (bone == null) return;
            bone.setRotX(bone.getRotX() + pitch * Mth.DEG_TO_RAD);
            bone.setRotY(bone.getRotY() + yaw * Mth.DEG_TO_RAD);
            // Si no, GeckoLib cree que lo ha movido una animacion y el giro se iria sumando
            bone.resetStateChanges();
        }
    }

    private GeoDraw.Pass pass = GeoDraw.Pass.ALL;

    @Override
    public void render(DragonSombrio d, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        withScale(d.size());
        shadowRadius = d.getBbWidth() * 0.55F;
        double far = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(d.position());
        pass = far > 60 * 60 * Math.max(0.1, d.size()) ? GeoDraw.Pass.NO_DETAIL : GeoDraw.Pass.ALL;
        super.render(d, yaw, partial, pose, buffers, light);
    }

    /** Gira con el cuerpo; en el aire cabecea y se ladea alrededor del pecho, no de los pies. Al morir no vuelca: tiene su animacion. */
    @Override
    protected void applyRotations(DragonSombrio d, PoseStack pose, float age, float yaw, float partial) {
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        float pitch = d.isFlying() ? Mth.lerp(partial, d.xRotO, d.getXRot()) : 0, bank = d.animation.bank(partial);
        if (Math.abs(pitch) + Math.abs(bank) < 0.05F) return;
        float hub = 3.3F;
        pose.translate(0, hub, 0);
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(-bank));
        pose.translate(0, -hub, 0);
    }

    @Override
    public int getPackedOverlay(DragonSombrio d, float u, float partial) { return OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(d.hurtTime > 0 && !d.isDeadOrDying())); }

    @Override
    public void renderRecursively(PoseStack pose, DragonSombrio d, GeoBone bone, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, boolean again, float partial, int light,
                                  int overlay, float red, float green, float blue, float alpha) {
        remember(pose);
        if (d.isVehicle()) saddle(d, bone);
        float dark = d.isVeiled() ? 0.45F : 1;
        GeoDraw.bone(pose, bone, buffer, pass, light, overlay, red * dark, green * dark, blue * dark, alpha);
    }

    /** Los ojos y las grietas, encima, con luz propia. Se apagan con el. */
    @Override
    public void applyRenderLayers(PoseStack pose, DragonSombrio d, BakedGeoModel model, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, float partial, int light, int overlay) {
        super.applyRenderLayers(pose, d, model, type, buffers, buffer, partial, light, overlay);
        if (d.isInvisible()) return;
        float shine = 1 - Math.min(1, d.deathTime / 80F);
        if (shine <= 0) return;
        lights(pose, d, model, buffers, partial, shine);
    }

    private void lights(PoseStack pose, DragonSombrio d, BakedGeoModel model, MultiBufferSource buffers, float partial, float shine) {
        VertexConsumer out = buffers.getBuffer(RenderType.eyes(getTextureLocation(d)));
        pose.pushPose();
        pose.last().pose().set(placed);
        pose.last().normal().set(turned);
        for (GeoBone bone : model.topLevelBones()) GeoDraw.bone(pose, bone, out, GeoDraw.Pass.LIGHTS, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, shine, shine, shine, 1);
        pose.popPose();
    }

    /** Donde quedo colocado el modelo en la ultima pasada: las luces van exactamente encima. */
    private final org.joml.Matrix4f placed = new org.joml.Matrix4f();
    private final org.joml.Matrix3f turned = new org.joml.Matrix3f();

    /** Sigue el sitio del jinete por los huesos del tronco, para que suba y baje con el lomo. */
    private static void saddle(DragonSombrio d, GeoBone root) {
        org.joml.Matrix4f m = new org.joml.Matrix4f();
        GeoBone bone = root;
        while (bone != null) {
            float x = bone.getPivotX() / 16, y = bone.getPivotY() / 16, z = bone.getPivotZ() / 16;
            m.translate(x - bone.getPosX() / 16, y + bone.getPosY() / 16, z + bone.getPosZ() / 16).rotateZ(bone.getRotZ()).rotateY(bone.getRotY()).rotateX(bone.getRotX()).translate(-x, -y, -z);
            GeoBone next = null;
            if (!bone.getName().equals("pecho")) for (GeoBone child : bone.getChildBones()) if (child.getName().equals(bone.getName().equals("raiz") ? "cuerpo" : "pecho")) next = child;
            bone = next;
        }
        org.joml.Vector3f at = m.transformPosition(new org.joml.Vector3f(0, 4.94F, -0.35F));
        d.animation.saddle(-at.x, at.y, -at.z);
    }

    private void remember(PoseStack pose) {
        placed.set(pose.last().pose());
        turned.set(pose.last().normal());
    }
}
