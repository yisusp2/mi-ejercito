package com.miejercito.client;

import com.miejercito.Blueprints;
import com.miejercito.Building;
import com.miejercito.Net;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.Rotation;
import net.minecraftforge.client.model.data.ModelData;

import java.util.Arrays;
import java.util.List;

/** Catalogo de edificios con una maqueta giratoria de cada uno. */
public class CatalogScreen extends Screen {
    private static final int WIDTH = 318, HEIGHT = 232, ROWS = 8;

    /** Se recuerda entre aperturas. */
    private static Building.Category category = Building.Category.HOUSING;
    private static Building selected = Building.CABIN;
    private int page;
    private float angle = 35.0F;
    private final Net.Catalog info;

    CatalogScreen(Net.Catalog info) {
        super(Component.literal("Catálogo de obras"));
        this.info = info;
    }

    private int left() { return (width - WIDTH) / 2; }

    private int top() { return Math.max(0, (height - HEIGHT) / 2); }

    private List<Building> shown() {
        return Arrays.stream(Building.values()).filter(b -> b.category == category).toList();
    }

    private Button button(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(left() + x, top() + y, w, 16).build());
    }

    @Override
    protected void init() {
        Building.Category[] categories = Building.Category.values();
        for (int i = 0; i < categories.length; i++) {
            Building.Category each = categories[i];
            button(each.label, 4 + i * 62, 16, 60, () -> {
                category = each;
                page = 0;
                selected = shown().get(0);
                rebuildWidgets();
            }).active = each != category;
        }
        List<Building> list = shown();
        int pages = (list.size() + ROWS - 1) / ROWS;
        for (int i = 0; i < ROWS && page * ROWS + i < list.size(); i++) {
            Building building = list.get(page * ROWS + i);
            button(building.label, 4, 36 + i * 17, 126, () -> {
                selected = building;
                rebuildWidgets();
            }).active = building != selected;
        }
        if (pages > 1) {
            button("<", 4, 174, 20, () -> {
                page = (page + pages - 1) % pages;
                rebuildWidgets();
            });
            button(">", 110, 174, 20, () -> {
                page = (page + 1) % pages;
                rebuildWidgets();
            });
        }
        button("Elegir sitio", 186, 174, 80, () -> {
            ClientPlanning.start(selected);
            onClose();
        });
        button("Auto: " + (info.auto() ? "SÍ" : "NO"), 4, 212, 68, () -> Net.toServer(new Net.Plan(0)));
        button("Anular último", 76, 212, 90, () -> Net.toServer(new Net.Plan(1)));
        button("Centro del pueblo aquí", 170, 212, 144, () -> Net.toServer(new Net.Plan(2)));
    }

    @Override
    public void tick() { angle += 1.0F; }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int x = left(), y = top();
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xE0101418);
        graphics.fill(x, y, x + WIDTH, y + 1, 0xFFC9A44C);
        graphics.drawString(font, "Tesoro " + info.treasury() + "  Madera " + info.wood() + "  Piedra " + info.stone(),
                x + 6, y + 5, 0xFFD770);
        graphics.fill(x + 134, y + 36, x + 314, y + 136, 0xFF1D242C);
        model(graphics, x + 224, y + 86, angle + partialTick);
        graphics.drawString(font, selected.label, x + 136, y + 140, 0xFFFFFF);
        String cost = selected.wood + " mad. " + selected.stone + " pie.";
        graphics.drawString(font, cost, x + 312 - font.width(cost), y + 140, 0xAAAAAA);
        List<FormattedCharSequence> use = font.split(Component.literal(selected.use), 178);
        for (int i = 0; i < Math.min(2, use.size()); i++) {
            graphics.drawString(font, use.get(i), x + 136, y + 151 + i * 10, 0x9FE0A0);
        }
        String now = info.project().isEmpty() ? "nada" : info.project();
        String waiting = info.queue().isEmpty() ? "" : "  ·  En cola: " + info.queue();
        graphics.drawString(font, font.plainSubstrByWidth("En obra: " + now + waiting, WIDTH - 12),
                x + 6, y + 198, 0xBBBBBB);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** Maqueta isometrica que da vueltas. */
    private void model(GuiGraphics graphics, int centerX, int centerY, float spin) {
        Blueprints.Layout layout = Blueprints.get(selected, Rotation.NONE);
        float size = Math.max(layout.height() * 1.2F, (layout.width() + layout.depth()) * 0.75F);
        float scale = Math.min(14.0F, 100.0F / Math.max(1.0F, size));
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(centerX, centerY, 200.0F);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(28.0F));
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.translate(-layout.width() / 2.0F, -layout.height() / 2.0F, -layout.depth() / 2.0F);
        Lighting.setupFor3DItems();
        for (Blueprints.Piece piece : layout.pieces()) {
            if (piece.offset().getY() < -1) continue;
            pose.pushPose();
            pose.translate(piece.offset().getX(), piece.offset().getY(), piece.offset().getZ());
            minecraft.getBlockRenderer().renderSingleBlock(piece.state(), pose, graphics.bufferSource(),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        graphics.flush();
        pose.popPose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
