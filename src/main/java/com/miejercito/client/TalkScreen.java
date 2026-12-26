package com.miejercito.client;

import com.miejercito.Net;
import com.miejercito.TalkAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/** Ventana de conversacion: retrato, lo que se dice, acciones y una caja para escribir. */
public class TalkScreen extends Screen {
    private static final int WIDTH = 316, HEIGHT = 228, LOG_LINES = 10;

    private record Row(FormattedCharSequence text, int color) {}

    private Net.Open info;
    private int affinity;
    private final List<Row> log = new ArrayList<>();
    private int scroll;
    private EditBox input;
    private String draft = "";

    TalkScreen(Net.Open info) {
        super(Component.literal(info.name()));
        this.info = info;
        this.affinity = info.affinity();
    }

    int entity() { return info.entity(); }

    void update(Net.Open message) {
        info = message;
        affinity = message.affinity();
        rebuildWidgets();
    }

    void add(Net.Line line) {
        affinity = line.affinity();
        String text = line.speaker().isEmpty() ? line.text() : line.speaker() + ": " + line.text();
        int color = line.speaker().isEmpty() ? 0x999999 : line.speaker().equals("Tú") ? 0x7FE7FF : 0xFFE9A0;
        for (FormattedCharSequence row : font.split(Component.literal(text), WIDTH - 88)) log.add(new Row(row, color));
        while (log.size() > 200) log.remove(0);
        scroll = 0;
    }

    private int left() { return (width - WIDTH) / 2; }

    private int top() { return (height - HEIGHT) / 2; }

    @Override
    protected void init() {
        int[] actions = info.actions();
        TalkAction[] all = TalkAction.values();
        for (int i = 0; i < actions.length; i++) {
            int action = actions[i];
            addRenderableWidget(Button.builder(Component.literal(all[action].label),
                            b -> Net.toServer(new Net.Act(info.entity(), action)))
                    .bounds(left() + 6 + (i % 4) * 77, top() + 134 + (i / 4) * 18, 74, 16).build());
        }
        input = new EditBox(font, left() + 8, top() + HEIGHT - 20, WIDTH - 66, 16, Component.literal("Escribe"));
        input.setMaxLength(250);
        input.setValue(draft);
        input.setResponder(value -> draft = value);
        addRenderableWidget(input);
        addRenderableWidget(Button.builder(Component.literal("Decir"), b -> send())
                .bounds(left() + WIDTH - 54, top() + HEIGHT - 20, 48, 16).build());
        setInitialFocus(input);
    }

    private void send() {
        String text = input.getValue().strip();
        if (text.isEmpty()) return;
        Net.toServer(new Net.Say(info.entity(), text));
        input.setValue("");
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        // Intro
        if (key == 257 || key == 335) {
            send();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        scroll = Math.max(0, Math.min(Math.max(0, log.size() - LOG_LINES), scroll + (int) Math.signum(amount)));
        return true;
    }

    @Override
    public void tick() { input.tick(); }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int x = left(), y = top();
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xE0101418);
        graphics.fill(x, y, x + WIDTH, y + 1, 0xFFC9A44C);
        graphics.drawString(font, info.name(), x + 8, y + 6, 0xFFD770);
        graphics.drawString(font, info.subtitle(), x + 8, y + 17, 0xAAAAAA);
        String bond = affinity <= -20 ? "Le caes mal" : affinity < 10 ? "Desconocido"
                : affinity < 40 ? "Conocido" : affinity < 75 ? "Amigo" : "Gran amigo";
        String right = bond + " (" + affinity + ")";
        graphics.drawString(font, right, x + WIDTH - 8 - font.width(right), y + 6, affinity < 0 ? 0xFF7070 : 0xFF9CC2);
        graphics.fill(x + 6, y + 29, x + 74, y + 130, 0xFF1D242C);
        Entity found = minecraft.level == null ? null : minecraft.level.getEntity(info.entity());
        if (found instanceof LivingEntity npc) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + 40, y + 120, 40,
                    x + 40 - mouseX, y + 55 - mouseY, npc);
        }
        int end = Math.max(0, log.size() - scroll), start = Math.max(0, end - LOG_LINES);
        for (int i = start; i < end; i++) {
            graphics.drawString(font, log.get(i).text(), x + 80, y + 30 + (i - start) * 10, log.get(i).color());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void removed() { Net.toServer(new Net.Close(info.entity())); }

    @Override
    public boolean isPauseScreen() { return false; }
}
