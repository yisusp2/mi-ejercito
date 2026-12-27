package com.miejercito.client;

import com.miejercito.Blueprints;
import com.miejercito.Building;
import com.miejercito.MiEjercito;
import com.miejercito.Net;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/** Colocar un edificio: holograma sobre el terreno, R gira, clic derecho confirma, izquierdo cancela. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
public final class ClientPlanning {
    private ClientPlanning() {}

    @Nullable private static Building placing;
    private static int turns;

    public static void open(Net.Catalog catalog) { Minecraft.getInstance().setScreen(new CatalogScreen(catalog)); }

    static void start(Building building) {
        placing = building;
        turns = 0;
    }

    private record Spot(BlockPos origin, Rotation rotation, Blueprints.Layout layout) {}

    /** Donde quedaria el edificio segun hacia donde mira el jugador. */
    @Nullable
    private static Spot spot(float partialTick) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (placing == null || player == null) return null;
        HitResult hit = player.pick(48.0D, partialTick, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos floor = block.getBlockPos();
        // Apuntando a hierba alta o flores se usa el suelo de debajo
        if (!player.level().getBlockState(floor).canBeReplaced()) floor = floor.above();
        Rotation rotation = Blueprints.facing(player.getDirection()).getRotated(Rotation.values()[turns % 4]);
        Blueprints.Layout layout = Blueprints.get(placing, rotation);
        return new Spot(Blueprints.originFor(floor, layout), rotation, layout);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (ClientSetup.ROTATE.consumeClick()) turns++;
        if (placing == null) return;
        LocalPlayer player = mc.player;
        if (player == null || !player.getMainHandItem().is(MiEjercito.TOWN_PLAN.get())
                && !player.getOffhandItem().is(MiEjercito.TOWN_PLAN.get())) {
            placing = null;
            return;
        }
        Spot spot = spot(1.0F);
        int blocked = spot == null ? 0 : Blueprints.blocked(player.level(), spot.origin(), spot.layout());
        String state = spot == null ? "Apunta al suelo" : blocked == 0 ? "Sitio libre" : blocked + " bloques estorban";
        player.displayClientMessage(Component.literal(placing.label + " · " + state + " · "
                + ClientSetup.ROTATE.getTranslatedKeyMessage().getString()
                + ": girar · clic derecho: construir · clic izquierdo: salir"), true);
    }

    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        if (placing == null || !event.isUseItem() && !event.isAttack()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.isAttack()) {
            placing = null;
            return;
        }
        Spot spot = spot(1.0F);
        if (spot == null) return;
        Net.toServer(new Net.Order(placing.ordinal(), spot.origin(), spot.rotation().ordinal()));
        placing = null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (placing == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Spot spot = spot(event.getPartialTick());
        if (spot == null) return;
        Minecraft mc = Minecraft.getInstance();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        BlockPos origin = spot.origin();

        pose.pushPose();
        pose.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.6F);
        for (Blueprints.Piece piece : spot.layout().pieces()) {
            // Los cimientos quedan bajo tierra: no se dibujan
            if (piece.offset().getY() < 0) continue;
            pose.pushPose();
            pose.translate(piece.offset().getX(), piece.offset().getY(), piece.offset().getZ());
            mc.getBlockRenderer().renderSingleBlock(piece.state(), pose, buffer, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.translucent());
            pose.popPose();
        }
        buffer.endBatch(RenderType.translucent());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        boolean free = mc.level != null && Blueprints.blocked(mc.level, origin, spot.layout()) == 0;
        LevelRenderer.renderLineBox(pose, buffer.getBuffer(RenderType.lines()), 0.0D, 0.0D, 0.0D,
                spot.layout().width(), spot.layout().height(), spot.layout().depth(),
                free ? 0.2F : 1.0F, free ? 1.0F : 0.5F, 0.2F, 1.0F);
        buffer.endBatch();
        pose.popPose();
    }
}
