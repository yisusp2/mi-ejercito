package com.miejercito.client;

import com.miejercito.Rank;
import com.miejercito.SoldierEntity;
import com.miejercito.SoldierMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public class SoldierScreen extends AbstractContainerScreen<SoldierMenu> {
    private static final int PANEL = 110;
    private Button squadButton;
    private Button leaderButton;

    public SoldierScreen(SoldierMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 186;
        inventoryLabelY = 93;
    }

    @Override
    protected void init() {
        super.init();
        leftPos = (width - imageWidth - PANEL) / 2; // deja sitio al panel lateral
        int x = leftPos + imageWidth + 8;
        squadButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(0))
                .bounds(x, topPos + 50, PANEL - 12, 20).build());
        leaderButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(1))
                .bounds(x, topPos + 74, PANEL - 12, 20).build());
        updateButtons();
    }

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void updateButtons() {
        SoldierEntity soldier = menu.getSoldier();
        if (soldier == null) return;
        squadButton.setMessage(soldier.getSquad().displayName());
        leaderButton.setMessage(Component.translatable(soldier.isLeader()
                ? "gui.miejercito.quitar_mando" : "gui.miejercito.dar_mando"));
        leaderButton.active = soldier.isLeader() || soldier.canLead();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    /** El panel lateral tambien es parte de la ventana: un clic ahi no tira objetos. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        boolean inPanel = mouseX >= left + imageWidth && mouseX < left + imageWidth + PANEL
                && mouseY >= top && mouseY < top + imageHeight;
        return !inPanel && super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        String curio = hoveredSlot == null ? null : menu.curioName(hoveredSlot);
        if (curio != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            g.renderTooltip(font, Component.translatable("curios.identifier." + curio), mouseX, mouseY);
        } else {
            super.renderTooltip(g, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFFC6C6C6);
        g.fill(leftPos + imageWidth + 2, topPos, leftPos + imageWidth + PANEL, topPos + 100, 0xFFC6C6C6);
        if (menu.curioCount() > 0) {
            int rows = (menu.curioCount() + 4) / 5;
            g.fill(leftPos + imageWidth + 2, topPos + 103, leftPos + imageWidth + PANEL,
                    topPos + 111 + rows * 18, 0xFFC6C6C6);
        }
        for (Slot slot : menu.slots) {
            int x = leftPos + slot.x, y = topPos + slot.y;
            g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
            g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        }
        g.fill(leftPos + 26, topPos + 17, leftPos + 75, topPos + 89, 0xFF000000);
        SoldierEntity soldier = menu.getSoldier();
        if (soldier != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, leftPos + 50, topPos + 85, 30,
                    leftPos + 50 - mouseX, topPos + 35 - mouseY, soldier);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        g.drawString(font, Component.translatable("gui.miejercito.mochila"), 98, 25, 0x404040, false);
        SoldierEntity soldier = menu.getSoldier();
        if (soldier != null) {
            int x = imageWidth + 8;
            Rank rank = soldier.getRank();
            g.drawString(font, Component.translatable("rango.miejercito." + rank.key), x, 8, 0x404040, false);
            String next = rank == Rank.CAPTAIN ? "" : "/" + Rank.values()[rank.ordinal() + 1].kills;
            g.drawString(font, Component.translatable("gui.miejercito.bajas", soldier.getKills() + next),
                    x, 20, 0x404040, false);
            String health = "\u2764 " + (int) Math.ceil(soldier.getHealth()) + "/" + (int) soldier.getMaxHealth();
            g.drawString(font, health, x, 32, 0xAA0000, false);
        }
    }
}
