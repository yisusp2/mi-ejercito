package com.miejercito;

import com.miejercito.charla.Script;
import com.miejercito.reino.*;
import com.miejercito.voz.Synth;
import com.miejercito.voz.Tone;
import com.miejercito.voz.Voice;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.*;

/** Las charlas que estan en marcha: da los turnos, espera a que cada uno acabe de hablar y corta si pasa algo. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
final class Talks {
    private Talks() {}

    /** Hasta donde se ven los bocadillos y se oyen las voces. */
    static final double REACH = 24;
    private static final int LONGEST = 105;

    private static final class Scene {
        final LivingEntity a, b;
        final Voice voiceA, voiceB;
        final Script script;
        int turn;
        long next;

        Scene(LivingEntity a, LivingEntity b, Voice voiceA, Voice voiceB, Script script, long now) {
            this.a = a;
            this.b = b;
            this.voiceA = voiceA;
            this.voiceB = voiceB;
            this.script = script;
            next = now + 5;
        }

        LivingEntity speaker() { return script.turns.get(turn).first() ? a : b; }
    }

    private static final List<Scene> SCENES = new ArrayList<>();
    /** Hasta cuando esta hablando cada uno. */
    private static final Map<UUID, Long> SPEAKING = new HashMap<>();
    /** Solo para las pruebas: lo ultimo que se ha dicho. */
    static final Deque<String> LOG = new ArrayDeque<>();

    static boolean busy(LivingEntity npc) {
        for (Scene s : SCENES) if (s.a == npc || s.b == npc) return true;
        return false;
    }

    static int count() { return SCENES.size(); }

    /** Si cabe otra charla aqui sin que se pisen las voces. */
    static boolean room(LivingEntity at) { return SCENES.stream().filter(s -> s.a.level() == at.level() && s.a.distanceToSqr(at) < 32 * 32).count() < SocialConfig.talks(); }

    static void start(LivingEntity a, LivingEntity b, Voice voiceA, Voice voiceB, Script script) {
        if (script.turns.isEmpty() || busy(a) || busy(b)) return;
        SCENES.add(new Scene(a, b, voiceA, voiceB, script, a.level().getGameTime()));
    }

    static void stop(LivingEntity npc) {
        for (Iterator<Scene> it = SCENES.iterator(); it.hasNext(); ) {
            Scene s = it.next();
            if (s.a != npc && s.b != npc) continue;
            hush(s.a);
            hush(s.b);
            it.remove();
        }
    }

    /** Calla a media frase: se va el bocadillo y se corta la voz. */
    static void hush(LivingEntity npc) {
        if (SPEAKING.remove(npc.getUUID()) == null || !(npc.level() instanceof ServerLevel level)) return;
        for (ServerPlayer p : level.players()) if (p.distanceToSqr(npc) < 64 * 64) Net.send(p, new Net.Hush(npc.getId()));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SCENES.isEmpty()) return;
        for (Scene s : List.copyOf(SCENES)) {
            long now = s.a.level().getGameTime();
            boolean broken = !s.a.isAlive() || !s.b.isAlive() || s.a.level() != s.b.level() || s.a.distanceToSqr(s.b) > 100
                    || s.a instanceof Mob m && m.getTarget() != null || s.b instanceof Mob n && n.getTarget() != null || s.a.hurtTime > 0 || s.b.hurtTime > 0
                    || Conversations.occupied(s.a) || Conversations.occupied(s.b);
            if (broken) {
                stop(s.a);
                continue;
            }
            if (now < s.next) continue;
            if (s.turn >= s.script.turns.size()) {
                SCENES.remove(s);
                continue;
            }
            Script.Turn t = s.script.turns.get(s.turn);
            LivingEntity who = s.speaker(), other = who == s.a ? s.b : s.a;
            int ticks = utter(who, other, t.text(), t.mood(), t.tone(), who == s.a ? s.voiceA : s.voiceB, null);
            s.turn++;
            s.next = now + ticks + 7 + who.getRandom().nextInt(9);
        }
    }

    /**
     * Dice algo en alto: bocadillo y voz para quien este cerca. Lo largo se reparte en varios bocadillos seguidos.
     *
     * @param direct el jugador con quien se habla, o null si es entre vecinos
     * @return los ticks que tarda en decirlo
     */
    static int utter(LivingEntity who, @Nullable LivingEntity to, String text, Mood mood, Tone tone, Voice voice, @Nullable ServerPlayer direct) {
        if (!(who.level() instanceof ServerLevel level)) return 0;
        int delay = 0;
        for (String part : parts(text)) {
            int ticks = Math.max(16, (int) Math.ceil(Synth.seconds(voice, tone, part) * 20));
            Net.Bubble message = new Net.Bubble(who.getId(), part, delay, ticks, to == null ? -1 : to.getId(), mood.ordinal(), tone.ordinal(), direct != null, voice);
            for (ServerPlayer p : level.players()) if (p == direct || p.distanceToSqr(who) < REACH * REACH) Net.send(p, message);
            delay += ticks + 4;
        }
        SPEAKING.put(who.getUUID(), level.getGameTime() + delay);
        if (SPEAKING.size() > 200) SPEAKING.values().removeIf(end -> end < level.getGameTime());
        LOG.addLast(who.getId() + "|" + tone + "|" + text);
        if (LOG.size() > 200) LOG.removeFirst();
        return delay;
    }

    /** Parte lo largo por donde acaban las frases, para que cada bocadillo y cada voz sean de un tamanio comodo. */
    static List<String> parts(String text) {
        if (text.length() <= LONGEST) return List.of(text);
        List<String> out = new ArrayList<>();
        StringBuilder now = new StringBuilder();
        for (String piece : text.split("(?<=[.!?…])\\s+(?=[\\p{Lu}¿¡])")) {
            if (!now.isEmpty() && now.length() + piece.length() > LONGEST) {
                out.add(now.toString());
                now.setLength(0);
            }
            if (!now.isEmpty()) now.append(' ');
            now.append(piece);
        }
        if (!now.isEmpty()) out.add(now.toString());
        return out;
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        SCENES.clear();
        SPEAKING.clear();
        LOG.clear();
    }
}
