package com.miejercito.client;

import com.miejercito.Identified;
import com.miejercito.MiEjercito;
import com.miejercito.cuerpo.Motion;
import com.miejercito.reino.Genome;
import com.miejercito.reino.Mood;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Lleva el movimiento de cada vecino visible y le cuenta lo que pasa a su alrededor: quien le habla, que ha sonado, quien se acerca. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
final class Motions {
    private Motions() {}

    private static final class Entry {
        final Motion motion;
        double last = -1;
        float body;
        float call = Float.NaN;
        long looked = -100, seen;

        Entry(int seed) { motion = new Motion(seed); }
    }

    private record Noise(Vec3 at, long time) {}

    private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
    private static final Deque<Noise> NOISES = new ArrayDeque<>();

    static <T extends PathfinderMob & Identified> Motion of(T npc, Genome genome, float stride, float pace, float partial, float headYaw) {
        Entry e = ENTRIES.computeIfAbsent(npc.getId(), id -> new Entry((int) (npc.genes() ^ npc.genes() >>> 32) & 0xFFFF));
        double now = npc.tickCount + partial;
        long time = npc.level().getGameTime();
        e.seen = time;
        float body = Mth.rotLerp(partial, npc.yBodyRotO, npc.yBodyRot);
        if (e.last < 0 || now < e.last || now - e.last > 40) {
            e.last = now - 1;
            e.body = body;
        }
        float dt = (float) (now - e.last);
        // La ventana de conversacion dibuja al mismo vecino en el mismo instante: no se mueve dos veces
        if (dt < 0.001F) return e.motion;
        float turn = Mth.wrapDegrees(body - e.body) * Mth.DEG_TO_RAD / dt;
        e.last = now;
        e.body = body;
        Mood mood = ClientTalk.mood(npc.getId(), time);
        boolean speaking = mood != null, listening = false;
        if (mood == null || mood == Mood.CALM) mood = Mood.at(npc.mood());
        if (time - e.looked >= 4) {
            e.looked = time;
            e.call = call(npc, time, headYaw, body);
        }
        listening = !speaking && ClientTalk.addressedBy(npc.getId(), time) >= 0;
        e.motion.update(new Motion.Sense(mood, speaking, listening, e.call, Math.min(1, pace), stride, turn, (float) npc.getDeltaMovement().y * (npc.onGround() ? 0 : 1),
                npc.isAggressive() || npc.swinging, npc.isSleeping(), !Float.isNaN(e.call)), genome, dt);
        return e.motion;
    }

    /** Hacia donde se le van las orejas: quien le habla, un ruido cercano o alguien que se acerca, por ese orden. */
    private static float call(PathfinderMob npc, long time, float headYaw, float body) {
        Vec3 target = null;
        int speaker = ClientTalk.addressedBy(npc.getId(), time);
        Entity who = speaker < 0 ? null : npc.level().getEntity(speaker);
        if (who != null) target = who.getEyePosition();
        if (target == null) {
            double best = 14 * 14;
            for (Noise n : NOISES) {
                double d = n.at.distanceToSqr(npc.getEyePosition());
                // Sus propios pasos no cuentan
                if (time - n.time < 30 && d < best && d > 2.5) {
                    best = d;
                    target = n.at;
                }
            }
        }
        if (target == null) {
            Entity player = Minecraft.getInstance().player;
            if (player != null && player.distanceToSqr(npc) < 25) target = player.getEyePosition();
        }
        if (target == null) return Float.NaN;
        Vec3 d = target.subtract(npc.getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
        return -Mth.wrapDegrees(yaw - (body + headYaw)) * Mth.DEG_TO_RAD;
    }

    @SubscribeEvent
    public static void heard(PlaySoundEvent event) {
        SoundInstance s = event.getSound();
        if (s == null || s.isRelative() || s.getSource() == SoundSource.MUSIC || s.getSource() == SoundSource.AMBIENT || s.getSource() == SoundSource.WEATHER || s.getSource() == SoundSource.RECORDS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.isSameThread()) return;
        NOISES.addLast(new Noise(new Vec3(s.getX(), s.getY(), s.getZ()), mc.level.getGameTime()));
        while (NOISES.size() > 24) NOISES.removeFirst();
    }

    /** Se olvida a quien ya no se ve: la lista no crece sin fin. */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.level.getGameTime() % 200 != 0) return;
        long now = mc.level.getGameTime();
        ENTRIES.values().removeIf(e -> Math.abs(now - e.seen) > 400);
    }

    @SubscribeEvent
    public static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        ENTRIES.clear();
        NOISES.clear();
    }

    /** Para las pruebas. */
    static int size() { return ENTRIES.size(); }

    static Motion peek(int entity) {
        Entry e = ENTRIES.get(entity);
        return e == null ? null : e.motion;
    }
}
