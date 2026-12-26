package com.miejercito.client;

import com.miejercito.Identified;
import com.mojang.blaze3d.vertex.PoseStack;
import com.miejercito.reino.Genome;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraftforge.common.ToolActions;

public class NpcRenderer<T extends PathfinderMob & Identified> extends HumanoidMobRenderer<T, PlayerModel<T>> {
    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        addLayer(new BreastLayer<>(this));
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    @Override
    public void render(T soldier, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int light) {
        boolean aiming = soldier.isAggressive()
                && soldier.getMainHandItem().getItem() instanceof ProjectileWeaponItem;
        model.rightArmPose = aiming ? HumanoidModel.ArmPose.BOW_AND_ARROW
                : soldier.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        model.leftArmPose = soldier.getOffhandItem().isEmpty()
                ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        if (soldier.isUsingItem() && soldier.getUseItem().canPerformAction(ToolActions.SHIELD_BLOCK)) {
            if (soldier.getUsedItemHand() == InteractionHand.OFF_HAND) model.leftArmPose = HumanoidModel.ArmPose.BLOCK;
            else model.rightArmPose = HumanoidModel.ArmPose.BLOCK;
        }
        super.render(soldier, yaw, partialTick, pose, buffer, light);
    }

    /** Altura y anchura segun los genes. */
    @Override
    protected void scale(T npc, PoseStack pose, float partialTick) {
        Genome genome = Genome.unpack(npc.genes());
        pose.scale(genome.widthScale(), genome.heightScale(), genome.widthScale());
    }

    @Override
    public ResourceLocation getTextureLocation(T npc) {
        return SkinFactory.get(npc.genes(), npc.isBaby() ? "child" : npc.outfit());
    }
}
