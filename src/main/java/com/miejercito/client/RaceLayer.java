package com.miejercito.client;

import com.miejercito.Identified;
import com.miejercito.MiEjercito;
import com.miejercito.ViewConfig;
import com.miejercito.cuerpo.Anatomy;
import com.miejercito.cuerpo.Looks;
import com.miejercito.cuerpo.Motion;
import com.miejercito.reino.Genome;
import com.miejercito.reino.Race;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;

/** Orejas, colas, cuernos, alas y barbas: dibuja las piezas de Anatomy con los colores de cada cual y su movimiento. */
public class RaceLayer<T extends PathfinderMob & Identified> extends RenderLayer<T, PlayerModel<T>> {
    private static final ResourceLocation SHEET = new ResourceLocation(MiEjercito.ID, "textures/entity/razas.png");
    private static final Motion STILL = new Motion(7);

    private final Brush brush = new Brush();

    public RaceLayer(RenderLayerParent<T, PlayerModel<T>> parent) { super(parent); }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, T npc, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (npc.isInvisible() || npc.genes() == 0L) return;
        Genome genome = npc.genome();
        Race race = genome.race();
        if (race == Race.HUMAN && genome.traits().blood() == Race.HUMAN) return;
        double far = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(npc.position());
        int reach = ViewConfig.motionDistance();
        boolean still = !ViewConfig.motion() || far > reach * reach, rough = far > 28 * 28;
        // De lejos no se calcula nada: postura de reposo
        Motion motion = still ? STILL : Motions.of(npc, genome, limbSwing, limbSwingAmount, partialTick, headYaw);
        Looks looks = SkinFactory.looks(genome);
        VertexConsumer out = buffer.getBuffer(RenderType.entityCutoutNoCull(SHEET));
        brush.begin(pose, out, light, LivingEntityRenderer.getOverlayCoords(npc, 0.0F));
        boolean helmet = !npc.getItemBySlot(EquipmentSlot.HEAD).isEmpty();

        pose.pushPose();
        if (npc.isBaby()) {
            pose.scale(0.75F, 0.75F, 0.75F);
            pose.translate(0.0F, 1.0F, 0.0F);
        }
        getParentModel().head.translateAndRotate(pose);
        Anatomy.head(brush, genome, looks, motion, npc.isBaby(), helmet);
        pose.popPose();

        pose.pushPose();
        if (npc.isBaby()) {
            pose.scale(0.5F, 0.5F, 0.5F);
            pose.translate(0.0F, 1.5F, 0.0F);
        }
        getParentModel().body.translateAndRotate(pose);
        Anatomy.body(brush, genome, looks, motion, npc.isBaby(), rough);
        pose.popPose();
    }
}
