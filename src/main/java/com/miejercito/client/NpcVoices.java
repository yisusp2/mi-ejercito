package com.miejercito.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.miejercito.MiEjercito;
import com.miejercito.Net;
import com.miejercito.ViewConfig;
import com.miejercito.VoiceSounds;
import com.miejercito.voz.Synth;
import com.miejercito.voz.Tone;
import com.miejercito.voz.Voice;
import com.miejercito.voz.VoiceBank;
import com.mojang.blaze3d.audio.OggAudioStream;
import com.mojang.logging.LogUtils;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.Entity;
import org.lwjgl.BufferUtils;

import javax.annotation.Nullable;
import javax.sound.sampled.AudioFormat;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Da voz a los bocadillos: compone cada frase en segundo plano con la voz de quien la dice y la hace sonar desde su boca.
 * Decide tambien que se oye cuando hablan varios, y corta a quien se calla o se marcha.
 */
public final class NpcVoices {
    private NpcVoices() {}

    private static final Map<Integer, CompletableFuture<VoiceBank>> BANKS = new ConcurrentHashMap<>();
    private static final List<Talking> PLAYING = new ArrayList<>();
    private static final boolean TRACE = Boolean.getBoolean("miejercito.fotos");
    /** Para las pruebas. */
    static int spoken, cut, skipped;
    static double seconds;

    /** Empieza a componer la frase en cuanto llega, para que este lista cuando toque. */
    static CompletableFuture<short[]> prepare(Net.Bubble m) {
        Voice voice = m.voice();
        if (voice == null || !ViewConfig.voices() || ViewConfig.volume(m.direct()) <= 0 || !m.direct() && !chosen(m)) return null;
        return bank(voice.bank()).thenApplyAsync(bank -> bank == null ? new short[0]
                : Synth.speak(bank, voice, Tone.at(m.tone()), m.text(), m.text().hashCode() * 31L + m.entity()), Util.backgroundExecutor());
    }

    /** La frecuencia se decide por charla y no por frase: o se oye entera o no se oye. */
    private static boolean chosen(Net.Bubble m) {
        int often = ViewConfig.often();
        if (often >= 100) return true;
        long pair = Math.min(m.entity(), m.target()) * 73856093L ^ Math.max(m.entity(), m.target()) * 19349663L ^ System.currentTimeMillis() / 60000;
        return Math.floorMod(pair * 0x9E3779B97F4A7C15L >>> 20, 100L) < often;
    }

    private static CompletableFuture<VoiceBank> bank(int i) {
        int index = Math.max(0, Math.min(Voice.BANKS.length - 1, i));
        ResourceManager files = Minecraft.getInstance().getResourceManager();
        return BANKS.computeIfAbsent(index, k -> CompletableFuture.supplyAsync(() -> load(files, Voice.BANKS[k]), Util.backgroundExecutor()));
    }

    @Nullable
    private static VoiceBank load(ResourceManager files, String name) {
        try (InputStream index = files.open(new ResourceLocation(MiEjercito.ID, "voces/" + name + ".json"));
             OggAudioStream audio = new OggAudioStream(files.open(new ResourceLocation(MiEjercito.ID, "sounds/voces/" + name + ".ogg")))) {
            JsonObject json = JsonParser.parseReader(new InputStreamReader(index, StandardCharsets.UTF_8)).getAsJsonObject();
            ByteBuffer bytes = audio.readAll();
            short[] pcm = new short[bytes.remaining() / 2];
            bytes.order(ByteOrder.nativeOrder()).asShortBuffer().get(pcm);
            VoiceBank bank = new VoiceBank(pcm, json.get("muestras").getAsInt(), json.get("periodo").getAsInt());
            json.getAsJsonObject("difonos").entrySet().forEach(e -> {
                JsonArray a = e.getValue().getAsJsonArray();
                bank.add(e.getKey(), a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsFloat());
            });
            return bank;
        } catch (Exception e) {
            LogUtils.getLogger().error("No se pudo cargar la voz {}", name, e);
            return null;
        }
    }

    /** Le llega el turno a una frase. */
    static void play(Net.Bubble m, short[] pcm) {
        Minecraft mc = Minecraft.getInstance();
        Entity who = mc.level == null ? null : mc.level.getEntity(m.entity());
        if (who == null || mc.player == null || pcm.length == 0) return;
        hush(m.entity());
        double far = who.distanceTo(mc.player);
        if (!m.direct() && far > ViewConfig.distance()) return;
        PLAYING.removeIf(t -> t.isStopped() || !mc.getSoundManager().isActive(t) && t.age > 10);
        if (m.direct()) {
            // Quien habla contigo manda: los demas se callan
            silence(t -> !t.direct);
        } else {
            if (PLAYING.stream().anyMatch(t -> t.direct)) {
                skipped++;
                return;
            }
            List<Talking> others = PLAYING.stream().filter(t -> t.entity != m.target()).toList();
            switch (ViewConfig.crowd()) {
                case UNA -> {
                    if (!others.isEmpty()) {
                        skipped++;
                        return;
                    }
                }
                case CERCANA -> {
                    // Solo cede el turno a alguien claramente mas cercano: si no, se cortarian sin parar
                    if (others.stream().anyMatch(t -> t.far() * 0.6 <= far)) {
                        skipped++;
                        return;
                    }
                    silence(others::contains);
                }
                case TODAS -> {
                    if (PLAYING.size() >= ViewConfig.atOnce()) {
                        skipped++;
                        return;
                    }
                }
            }
        }
        Talking sound = new Talking(who, m, pcm);
        PLAYING.add(sound);
        spoken++;
        seconds += pcm.length / (double) Talking.RATE;
        if (TRACE) LogUtils.getLogger().info("VOZ {} {} {}s: {}", Voice.BANKS[m.voice().bank()], Tone.at(m.tone()), Math.round(pcm.length * 10.0 / Talking.RATE) / 10.0, m.text());
        mc.getSoundManager().play(sound);
    }

    private static void silence(java.util.function.Predicate<Talking> which) {
        for (Iterator<Talking> it = PLAYING.iterator(); it.hasNext(); ) {
            Talking t = it.next();
            if (!which.test(t)) continue;
            t.quiet();
            it.remove();
            cut++;
        }
    }

    static void hush(int entity) { silence(t -> t.entity == entity); }

    static void hushAll() { silence(t -> true); }

    static int playing() { return PLAYING.size(); }

    /** Una frase que esta sonando: sigue a quien la dice y se apaga con suavidad si se le corta. */
    private static final class Talking extends AbstractTickableSoundInstance {
        static final int RATE = 22050;
        final int entity;
        final boolean direct;
        private final Entity who;
        private final short[] pcm;
        private final float base;
        private final int length;
        int age;
        private boolean fading;

        Talking(Entity who, Net.Bubble m, short[] pcm) {
            super(SoundEvent.createVariableRangeEvent(VoiceSounds.id(Voice.BANKS[Math.max(0, Math.min(Voice.BANKS.length - 1, m.voice().bank()))])), SoundSource.VOICE, SoundInstance.createUnseededRandom());
            this.who = who;
            this.pcm = pcm;
            entity = m.entity();
            direct = m.direct();
            base = Math.min(1, ViewConfig.volume(direct));
            volume = base;
            length = pcm.length * 20 / RATE + 6;
            place();
        }

        private void place() {
            x = who.getX();
            y = who.getEyeY();
            z = who.getZ();
        }

        double far() {
            Entity me = Minecraft.getInstance().player;
            return me == null ? 99 : who.distanceTo(me);
        }

        void quiet() { fading = true; }

        @Override
        public void tick() {
            age++;
            if (!who.isAlive() || who.isRemoved() || !ViewConfig.voices() || age > length) stop();
            if (fading) {
                volume -= base * 0.34F;
                if (volume <= 0.02F) stop();
            }
            place();
        }

        /** La grabacion registrada sirve de ficha; lo que suena es la frase compuesta, con el alcance que elija el jugador. */
        @Override
        public WeighedSoundEvents resolve(SoundManager manager) {
            WeighedSoundEvents events = manager.getSoundEvent(location);
            sound = new Sound(MiEjercito.ID + ":voces/" + Voice.BANKS[0], ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false,
                    (int) Math.round(ViewConfig.distance() * (direct ? 1.5 : 1)));
            return events;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
            float gain = ViewConfig.volume(direct);
            return CompletableFuture.completedFuture(new Pcm(pcm, gain > 1 ? gain : 1));
        }
    }

    private static final class Pcm implements AudioStream {
        private static final AudioFormat FORMAT = new AudioFormat(Talking.RATE, 16, 1, true, ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);
        private final short[] pcm;
        private final float gain;
        private int at;

        Pcm(short[] pcm, float gain) {
            this.pcm = pcm;
            this.gain = gain;
        }

        @Override
        public AudioFormat getFormat() { return FORMAT; }

        @Nullable
        @Override
        public ByteBuffer read(int size) {
            int n = Math.min(size / 2, pcm.length - at);
            if (n <= 0) return null;
            ByteBuffer out = BufferUtils.createByteBuffer(n * 2);
            for (int i = 0; i < n; i++) out.putShort((short) Math.max(-32768, Math.min(32767, pcm[at + i] * gain)));
            at += n;
            out.flip();
            return out;
        }

        @Override
        public void close() {}
    }
}
