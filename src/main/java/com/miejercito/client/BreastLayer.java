package com.miejercito.client;

import com.miejercito.Identified;
import com.miejercito.reino.Genome;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;

/** Pecho de las mujeres adultas; su tamanio depende de un gen. La armadura lo cubre. */
public class BreastLayer<T extends PathfinderMob & Identified> extends RenderLayer<T, PlayerModel<T>> {
    private final ModelPart chest;

    public BreastLayer(RenderLayerParent<T, PlayerModel<T>> parent) {
        super(parent);
        MeshDefinition mesh = new MeshDefinition();
        // La textura sale de la parte delantera del torso, asi la ropa se ve encima
        mesh.getRoot().addOrReplaceChild("pecho",
                CubeListBuilder.create().texOffs(18, 19).addBox(-3.0F, -1.5F, -1.5F, 6.0F, 3.0F, 3.0F), PartPose.ZERO);
        chest = LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("pecho");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, T npc, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        Genome genome = Genome.unpack(npc.genes());
        if (!genome.female() || npc.isBaby() || npc.isInvisible()
                || !npc.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) return;
        float size = 0.6F + genome.breast() * 0.6F;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        pose.translate(0.0F, 3.2F / 16.0F, -1.9F / 16.0F);
        pose.mulPose(Axis.XP.rotationDegrees(-18.0F));
        pose.scale(1.0F, size, size);
        chest.render(pose, buffer.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(npc))),
                light, LivingEntityRenderer.getOverlayCoords(npc, 0.0F));
        pose.popPose();
    }
}
