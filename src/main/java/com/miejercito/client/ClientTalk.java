package com.miejercito.client;

import com.miejercito.Net;
import net.minecraft.client.Minecraft;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/** Recibe en el cliente los mensajes de conversacion. */
public final class ClientTalk {
    private ClientTalk() {}

    private record Speech(String text, long from, long until) {}

    private static final Map<Integer, Speech> BUBBLES = new HashMap<>();

    public static void open(Net.Open message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TalkScreen screen && screen.entity() == message.entity()) screen.update(message);
        else mc.setScreen(new TalkScreen(message));
    }

    public static void line(Net.Line message) {
        if (Minecraft.getInstance().screen instanceof TalkScreen screen && screen.entity() == message.entity()) {
            screen.add(message);
        }
    }

    public static void bubble(Net.Bubble message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long start = mc.level.getGameTime() + message.delay();
        BUBBLES.put(message.entity(), new Speech(message.text(), start, start + 60 + message.text().length()));
    }

    /** Lo que esta diciendo ese NPC ahora mismo, o null. */
    @Nullable
    static String speaking(int entity, long time) {
        Speech speech = BUBBLES.get(entity);
        if (speech == null || time < speech.from()) return null;
        if (time > speech.until() || speech.until() - time > 2000) {
            BUBBLES.remove(entity);
            return null;
        }
        return speech.text();
    }
}
