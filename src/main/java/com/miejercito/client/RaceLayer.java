package com.miejercito.client;

import com.miejercito.Identified;
import com.miejercito.MiEjercito;
import com.miejercito.reino.Genome;
import com.miejercito.reino.Race;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;

/**
 * Orejas y colas. Son cubos de un solo color: las orejas de elfo toman el tono de la piel
 * y las de las bestias, el del pelo.
 */
public class RaceLayer<T extends PathfinderMob & Identified> extends RenderLayer<T, PlayerModel<T>> {
    private static final ResourceLocation WHITE = new ResourceLocation(MiEjercito.ID, "textures/entity/blanco.png");

    // Coordenadas en pixeles del modelo: la cabeza va de x -4..4 e y -8..0 (hacia abajo es positivo)
    private final ModelPart elfEars = part(mirrored(new float[][] {
            {4, -5, -0.5F, 1.5F, 2, 1}, {5.5F, -6, -0.5F, 1.5F, 2, 1}, {7, -7, -0.5F, 1, 1.5F, 1}}));
    private final ModelPart catEars = part(mirrored(new float[][] {
            {1.5F, -10, -1.5F, 3, 2, 1}, {2.5F, -11, -1.5F, 1.5F, 1, 1}}));
    private final ModelPart catInner = part(mirrored(new float[][] {{2, -9.5F, -1.7F, 2, 1.5F, 0.3F}}));
    private final ModelPart wolfEars = part(mirrored(new float[][] {
            {1.2F, -10.5F, -1.5F, 3, 2.5F, 1.5F}, {2, -12, -1.5F, 2, 1.5F, 1.5F}, {2.8F, -13, -1.5F, 1, 1, 1.5F}}));
    private final ModelPart wolfInner = part(mirrored(new float[][] {{2, -10.5F, -1.7F, 1.6F, 2.5F, 0.3F}}));
    private final ModelPart dogEars = part(mirrored(new float[][] {
            {3, -9, -2, 2, 1, 3}, {4.4F, -8.5F, -2, 1.2F, 4.5F, 3}}));

    // Las colas apuntan hacia atras (+z) desde la base de la espalda
    private final ModelPart dogTail = part(new float[][] {{-1, -1, 0, 2, 2, 7}});
    private final ModelPart catTail = part(new float[][] {{-0.6F, -0.6F, 0, 1.2F, 1.2F, 7},
            {-0.6F, -5.6F, 6, 1.2F, 5.6F, 1.2F}});
    private final ModelPart wolfTail = part(new float[][] {{-1.2F, -1.2F, 0, 2.4F, 2.4F, 3},
            {-1.8F, -1.8F, 3, 3.6F, 3.6F, 6}});
    private final ModelPart wolfTip = part(new float[][] {{-1.2F, -1.2F, 9, 2.4F, 2.4F, 2}});

    public RaceLayer(RenderLayerParent<T, PlayerModel<T>> parent) { super(parent); }

    private static float[][] mirrored(float[][] right) {
        float[][] all = new float[right.length * 2][];
        for (int i = 0; i < right.length; i++) {
            float[] b = right[i];
            all[i * 2] = b;
            all[i * 2 + 1] = new float[] {-b[0] - b[3], b[1], b[2], b[3], b[4], b[5]};
        }
        return all;
    }

    private static ModelPart part(float[][] boxes) {
        CubeListBuilder cubes = CubeListBuilder.create().texOffs(0, 0);
        for (float[] b : boxes) cubes.addBox(b[0], b[1], b[2], b[3], b[4], b[5]);
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("p", cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("p");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, T npc, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        Genome genome = Genome.unpack(npc.genes());
        Race race = genome.race();
        if (race == Race.HUMAN || race == Race.DWARF || npc.isInvisible()) return;
        VertexConsumer out = buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        int overlay = LivingEntityRenderer.getOverlayCoords(npc, 0.0F);
        int skin = SkinFactory.skinColor(genome), fur = SkinFactory.hairColor(genome);

        pose.pushPose();
        if (npc.isBaby()) {
            pose.scale(0.75F, 0.75F, 0.75F);
            pose.translate(0.0F, 1.0F, 0.0F);
        }
        getParentModel().head.translateAndRotate(pose);
        switch (race) {
            case ELF -> draw(elfEars, pose, out, light, overlay, skin);
            case CAT -> {
                draw(catEars, pose, out, light, overlay, fur);
                draw(catInner, pose, out, light, overlay, 0xE8A0A8);
            }
            case WOLF -> {
                draw(wolfEars, pose, out, light, overlay, fur);
                draw(wolfInner, pose, out, light, overlay, 0x3A2A2A);
            }
            case DOG -> draw(dogEars, pose, out, light, overlay, fur);
            default -> {}
        }
        pose.popPose();

        if (race == Race.ELF) return;
        pose.pushPose();
        if (npc.isBaby()) {
            pose.scale(0.5F, 0.5F, 0.5F);
            pose.translate(0.0F, 1.5F, 0.0F);
        }
        getParentModel().body.translateAndRotate(pose);
        pose.translate(0.0F, 10.5F / 16.0F, 2.0F / 16.0F);
        ModelPart tail = race == Race.DOG ? dogTail : race == Race.CAT ? catTail : wolfTail;
        float swing = Mth.sin(age * (race == Race.DOG ? 0.35F : 0.09F)) * (race == Race.DOG ? 0.45F : 0.25F);
        tail.yRot = swing;
        tail.xRot = race == Race.DOG ? 0.6F : race == Race.CAT ? -0.25F : -0.7F;
        draw(tail, pose, out, light, overlay, fur);
        if (race == Race.WOLF) {
            wolfTip.yRot = tail.yRot;
            wolfTip.xRot = tail.xRot;
            draw(wolfTip, pose, out, light, overlay, 0xEDEDED);
        }
        pose.popPose();
    }

    private static void draw(ModelPart part, PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
        part.render(pose, out, light, overlay, (color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F,
                (color & 255) / 255.0F, 1.0F);
    }
}
