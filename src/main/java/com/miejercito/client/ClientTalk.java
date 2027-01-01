package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.Net;
import com.miejercito.reino.Mood;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Recibe en el cliente los mensajes de conversacion: ventana, bocadillos y voces. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
public final class ClientTalk {
    private ClientTalk() {}

    private static final class Speech {
        final Net.Bubble message;
        final long from, until;
        @Nullable final CompletableFuture<short[]> voice;
        boolean started;

        Speech(Net.Bubble message, long from, long until, @Nullable CompletableFuture<short[]> voice) {
            this.message = message;
            this.from = from;
            this.until = until;
            this.voice = voice;
        }
    }

    /** Lo que cada uno tiene por decir, en orden. */
    private static final Map<Integer, Deque<Speech>> BUBBLES = new HashMap<>();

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

    public static void options(Net.Options message) {
        if (Minecraft.getInstance().screen instanceof TalkScreen screen && screen.entity() == message.entity()) {
            screen.options(message.labels());
        }
    }

    public static void bubble(Net.Bubble message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Deque<Speech> queue = BUBBLES.computeIfAbsent(message.entity(), k -> new ArrayDeque<>());
        if (message.delay() == 0) {
            // Empieza a decir otra cosa: lo de antes se corta
            if (!queue.isEmpty()) NpcVoices.hush(message.entity());
            queue.clear();
        }
        long start = mc.level.getGameTime() + message.delay();
        // Lo escrito se queda un poco mas que la voz, para que de tiempo a leerlo
        queue.addLast(new Speech(message, start, start + message.ticks() + 8 + message.text().length() / 4, NpcVoices.prepare(message)));
    }

    public static void hush(Net.Hush message) {
        BUBBLES.remove(message.entity());
        NpcVoices.hush(message.entity());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || BUBBLES.isEmpty()) return;
        long now = mc.level.getGameTime();
        for (Iterator<Deque<Speech>> it = BUBBLES.values().iterator(); it.hasNext(); ) {
            Deque<Speech> queue = it.next();
            while (!queue.isEmpty()) {
                Speech s = queue.peekFirst();
                Speech second = queue.size() < 2 ? null : queue.stream().skip(1).findFirst().get();
                // Con otra frase esperando, no se alarga la anterior; y si el reloj ha dado un salto, fuera
                if (now > s.until || s.until - now > 2000 || second != null && now >= second.from) {
                    queue.removeFirst();
                    continue;
                }
                if (now >= s.from && !s.started && (s.voice == null || s.voice.isDone())) {
                    s.started = true;
                    if (s.voice != null && !s.voice.isCompletedExceptionally() && now - s.from < 30) NpcVoices.play(s.message, s.voice.join());
                }
                break;
            }
            if (queue.isEmpty()) it.remove();
        }
    }

    @SubscribeEvent
    public static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        BUBBLES.clear();
        NpcVoices.hushAll();
    }

    @Nullable
    private static Speech now(int entity, long time) {
        Deque<Speech> queue = BUBBLES.get(entity);
        Speech s = queue == null ? null : queue.peekFirst();
        return s == null || time < s.from || time > s.until ? null : s;
    }

    /** Lo que esta diciendo ese NPC ahora mismo, o null. */
    @Nullable
    static String speaking(int entity, long time) {
        Speech s = now(entity, time);
        return s == null ? null : s.message.text();
    }

    /** Si esta moviendo la boca: lo escrito dura mas que la voz. */
    static boolean talking(int entity, long time) {
        Speech s = now(entity, time);
        return s != null && s.message.voice() != null && time < s.from + s.message.ticks();
    }

    /** Con que animo lo dice, o null si esta callado. */
    @Nullable
    static Mood mood(int entity, long time) {
        Speech s = now(entity, time);
        return s == null || s.message.voice() == null ? null : Mood.at(s.message.mood());
    }

    /** Quien le esta hablando a el, o -1. */
    static int addressedBy(int entity, long time) {
        for (var e : BUBBLES.entrySet()) {
            Speech s = now(e.getKey(), time);
            if (s != null && s.message.target() == entity) return e.getKey();
        }
        return -1;
    }
}
