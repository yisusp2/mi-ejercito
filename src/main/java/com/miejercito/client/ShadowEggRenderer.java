package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.dragon.ShadowEgg;
import com.miejercito.criatura.dragon.ShadowEggBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** El huevo en el suelo: late, se agrieta y se abre. Las vetas solo brillan si se esta incubando. */
public class ShadowEggRenderer extends GeoBlockRenderer<ShadowEgg> {
    private final Matrix4f placed = new Matrix4f();
    private final Matrix3f turned = new Matrix3f();

    public ShadowEggRenderer() { super(new Model()); }

    private static final class Model extends GeoModel<ShadowEgg> {
        private static ResourceLocation id(String path) { return new ResourceLocation(MiEjercito.ID, path); }

        private static final ResourceLocation MODEL = id("geo/entity/huevo_sombrio.geo.json"), SKIN = id("textures/entity/dragon_sombrio/huevo.png"), ANIMATION = id("animations/entity/huevo_sombrio.animation.json");

        @Override
        public ResourceLocation getModelResource(ShadowEgg egg) { return MODEL; }

        @Override
        public ResourceLocation getTextureResource(ShadowEgg egg) { return SKIN; }

        @Override
        public ResourceLocation getAnimationResource(ShadowEgg egg) { return ANIMATION; }

        @Override
        public void setCustomAnimations(ShadowEgg egg, long id, AnimationState<ShadowEgg> state) {
            int cracks = egg.isHatching() ? 4 : egg.getBlockState().hasProperty(ShadowEggBlock.CRACKS) ? egg.getBlockState().getValue(ShadowEggBlock.CRACKS) : 0;
            for (int i = 1; i <= 4; i++) hide("grieta" + i + "_luz", cracks < i);
        }

        private void hide(String name, boolean hidden) {
            CoreGeoBone bone = getAnimationProcessor().getBone(name);
            if (bone != null) bone.setHidden(hidden);
        }
    }

    @Override
    public void renderRecursively(PoseStack pose, ShadowEgg egg, GeoBone bone, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, boolean again, float partial, int light,
                                  int overlay, float red, float green, float blue, float alpha) {
        placed.set(pose.last().pose());
        turned.set(pose.last().normal());
        GeoDraw.bone(pose, bone, buffer, GeoDraw.Pass.ALL, light, overlay, red, green, blue, alpha);
    }

    @Override
    public void applyRenderLayers(PoseStack pose, ShadowEgg egg, BakedGeoModel model, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, float partial, int light, int overlay) {
        super.applyRenderLayers(pose, egg, model, type, buffers, buffer, partial, light, overlay);
        float shine = egg.isHatching() ? 1 : egg.getRate() <= 0 ? 0.18F : 0.45F + 0.35F * (float) Math.min(1, egg.getRate());
        VertexConsumer out = buffers.getBuffer(RenderType.eyes(getTextureLocation(egg)));
        pose.pushPose();
        pose.last().pose().set(placed);
        pose.last().normal().set(turned);
        for (GeoBone bone : model.topLevelBones()) GeoDraw.bone(pose, bone, out, GeoDraw.Pass.LIGHTS, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, shine, shine, shine, 1);
        pose.popPose();
    }
}
