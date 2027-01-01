package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.voragine.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Lo que se nota de la Gran Voragine sin verla: la arena que sube, el polvo, el retumbar y el temblor. Todo nace en el cliente, del camino que ya conoce. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
public final class VoragineView {
    private VoragineView() {}

    private static final List<GranVoragine> NOW = new ArrayList<>();
    private static final Map<GranVoragine, Loop[]> LOOPS = new WeakHashMap<>();
    private static float shake, shakeO;

    public static void step(VoragineNet.Step m) { VoragineNet.apply(Minecraft.getInstance().level, m); }

    static void install() { GranVoragine.feel = VoragineView::feel; }

    static float shaking() { return shake; }

    /** El color de la tierra que hay en ese punto de la superficie. */
    private static BlockState soil(Level level, double x, int y, double z) {
        BlockState s = level.getBlockState(BlockPos.containing(x, y - 0.5, z));
        return s.isAir() || !s.getFluidState().isEmpty() ? Blocks.SAND.defaultBlockState() : s;
    }

    private static void feel(GranVoragine v) {
        NOW.add(v);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Level level = v.level();
        RandomSource r = level.random;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        Track t = v.track();
        int rings = v.rings();
        double pace = v.animation.pace(), end = Anatomy.body(rings), under = 1e9, above = 1e9;
        Vec3 low = null, high = null;
        for (double b = -Anatomy.SKULL + 2; b < end; b += 6) {
            Vec3 p = v.ahead(t.head - b);
            double far = p.distanceTo(eye);
            if (far > 170) continue;
            double g = Anatomy.girth(b, rings);
            int top = Ground.top(level, p.x, p.z);
            if (top == Integer.MIN_VALUE) continue;
            boolean out = p.y + g > top + 0.5;
            if (out ? far < above : far < under) {
                if (out) {
                    above = far;
                    high = p;
                } else {
                    under = far;
                    low = p;
                }
            }
            if (pace < 0.02 && v.getAct() == Act.NONE || far > 130) continue;
            double busy = Math.min(1.4, pace * 1.7 + (v.getAct() == Act.SWEEP || v.getAct() == Act.DEATH ? 0.6 : 0));
            if (!out) {
                // Poca tierra encima: polvo que salta por la grieta del monticulo
                double cover = top - p.y - g;
                if (cover < 7 && r.nextDouble() < busy * 0.16 * (1 - cover / 7)) dust(level, r, p.x + (r.nextDouble() - 0.5) * g * 1.6, top + 1.4, p.z + (r.nextDouble() - 0.5) * g * 1.6, top, 0.10, far);
                if (cover < 5 && r.nextDouble() < busy * 0.22) slide(level, r, p, g, top);
            } else if (p.y - g < top + 2) {
                // Aqui el cuerpo atraviesa el suelo: la arena se aparta a los lados y cae
                for (int i = 0; i < 2; i++) {
                    if (r.nextDouble() > busy * 0.55) continue;
                    double a = r.nextDouble() * Math.PI * 2, d = g * (0.95 + r.nextDouble() * 0.35);
                    dust(level, r, p.x + Math.cos(a) * d, top + 1, p.z + Math.sin(a) * d, top, 0.22, far);
                }
                slide(level, r, p, g * 1.15, top);
            } else if (r.nextDouble() < busy * 0.5) {
                // En alto: la arena que traia pegada se le escurre
                double a = r.nextDouble() * Math.PI * 2;
                BlockState s = soil(level, p.x, top, p.z);
                for (int i = 0; i < 3; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), true, p.x + Math.cos(a) * g, p.y - g * 0.3 - i, p.z + Math.sin(a) * g, 0, -0.1, 0);
                if (r.nextInt(3) == 0) level.addParticle(new BlockParticleOption(VoragineContent.DUST.get(), s), true, p.x + Math.cos(a) * g * 0.9, p.y - g * 0.6, p.z + Math.sin(a) * g * 0.9, 0, -0.12, 0);
            }
        }
        // Tiembla segun lo cerca que pasa y lo deprisa que va; mucho mas cuando rompe el suelo o ruge
        double near = Math.min(under * 1.15, above), base = pace * 1.1 * Math.max(0, 1 - near / 64);
        Act act = v.getAct();
        if (act == Act.BREACH || act == Act.RISE || act == Act.ROAR || act == Act.DEATH) base += (act == Act.BREACH ? 1.5 : act == Act.ROAR ? 0.8 : 0.4) * Math.max(0, 1 - near / 110);
        shake = Math.max(shake, (float) Math.min(1.8, base));
        Loop[] loops = LOOPS.computeIfAbsent(v, k -> new Loop[2]);
        loops[0] = loop(mc, loops[0], VoragineContent.UNDERGROUND.get(), low, pace < 0.03 ? 0.12 : 0.35 + pace, under, 84);
        loops[1] = loop(mc, loops[1], VoragineContent.CRAWL.get(), high, pace < 0.03 ? 0 : 0.3 + pace, above, 96);
        if (low != null && pace > 0.1 && v.tickCount % 50 == 7 && under < 70) level.playLocalSound(low.x, Ground.top(level, low.x, low.z), low.z, VoragineContent.SAND.get(), SoundSource.HOSTILE, 1.2F, 0.85F + r.nextFloat() * 0.3F, false);
        if (v.exposed() && pace > 0.2 && v.tickCount % 64 == 11 && high != null) level.playLocalSound(high.x, high.y, high.z, VoragineContent.PLATES.get(), SoundSource.HOSTILE, 1.6F, 0.85F + r.nextFloat() * 0.3F, false);
    }

    private static void dust(Level level, RandomSource r, double x, double y, double z, int top, double up, double far) {
        level.addParticle(new BlockParticleOption(VoragineContent.DUST.get(), soil(level, x, top, z)), true, x, y, z, (r.nextDouble() - 0.5) * 0.18, up * r.nextDouble(), (r.nextDouble() - 0.5) * 0.18);
    }

    /** Pequenias avalanchas: granos que ruedan ladera abajo por los bordes del monticulo. */
    private static void slide(Level level, RandomSource r, Vec3 p, double g, int top) {
        double a = r.nextDouble() * Math.PI * 2, x = p.x + Math.cos(a) * g, z = p.z + Math.sin(a) * g;
        BlockState s = soil(level, x, top, z);
        float lift = SandWave.lift(x, z);
        for (int i = 0; i < 4; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), x + r.nextDouble(), top + lift + 0.15, z + r.nextDouble(), Math.cos(a) * 2.2, 0.4, Math.sin(a) * 2.2);
    }

    // ---------- Zumbido continuo ----------

    private static Loop loop(Minecraft mc, Loop was, SoundEvent sound, Vec3 at, double strength, double far, double reach) {
        float volume = at == null ? 0 : (float) Mth.clamp(strength * Math.pow(Math.max(0, 1 - far / reach), 1.3) * 1.5, 0, 1);
        if (was == null || !mc.getSoundManager().isActive(was)) {
            if (volume < 0.02F) return null;
            was = new Loop(sound);
            was.aim(at, volume);
            mc.getSoundManager().play(was);
            return was;
        }
        was.aim(at, volume);
        return was;
    }

    /** Un ruido que sigue al trozo de cuerpo mas cercano. El volumen se calcula aqui, no lo atenua el juego. */
    private static final class Loop extends AbstractTickableSoundInstance {
        private float goal;
        private int silent, idle;

        Loop(SoundEvent sound) {
            super(sound, SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0.01F;
            attenuation = SoundInstance.Attenuation.NONE;
        }

        void aim(Vec3 at, float goal) {
            this.goal = goal;
            idle = 0;
            if (at == null) return;
            // Se acerca a la camara, para que se oiga de donde viene sin que se pierda
            x = at.x;
            y = at.y;
            z = at.z;
        }

        @Override
        public void tick() {
            // Si el animal ya no esta, nadie lo aviva y se apaga
            if (++idle > 5) goal = 0;
            volume = Mth.lerp(0.08F, volume, goal);
            pitch = 0.92F + 0.14F * volume;
            silent = volume < 0.012F ? silent + 1 : 0;
            if (silent > 40) stop();
        }

        @Override
        public boolean canStartSilent() { return true; }
    }

    // ---------- Sucesos del cliente ----------

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END) return;
        if (mc.level == null || mc.isPaused()) {
            NOW.clear();
            return;
        }
        shakeO = shake;
        shake *= 0.90F;
        if (!NOW.isEmpty() || SandWave.size() > 0) SandWave.tick(mc.level, NOW, mc.gameRenderer.getMainCamera().getPosition());
        // El cuerpo aparta a quien se le mete dentro
        if (mc.player != null && !mc.player.isSpectator() && !mc.player.getAbilities().flying && !mc.player.isPassenger()) for (GranVoragine v : NOW) if (v.exposed()) v.push(mc.player);
        NOW.clear();
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        float k = Mth.lerp((float) event.getPartialTick(), shakeO, shake);
        Minecraft mc = Minecraft.getInstance();
        if (k < 0.01F || mc.player == null) return;
        k *= mc.options.screenEffectScale().get().floatValue();
        double t = mc.player.tickCount + event.getPartialTick();
        event.setPitch(event.getPitch() + (float) (Math.sin(t * 1.9) + Math.sin(t * 3.1 + 1)) * 0.42F * k);
        event.setYaw(event.getYaw() + (float) (Math.sin(t * 1.6 + 2) + Math.sin(t * 2.7)) * 0.34F * k);
        event.setRoll(event.getRoll() + (float) Math.sin(t * 2.3 + 4) * 0.55F * k);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || SandWave.size() == 0) return;
        SandWave.draw(event.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(), event.getCamera().getPosition(), event.getPartialTick());
    }

    // ---------- Polvareda ----------

    @Mod.EventBusSubscriber(modid = MiEjercito.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Particles {
        @SubscribeEvent
        public static void providers(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(VoragineContent.DUST.get(), sprites -> (type, level, x, y, z, vx, vy, vz) -> new Dust(level, x, y, z, vx, vy, vz, sprites, type.getState()));
        }
    }

    private static final class Dust extends TextureSheetParticle {
        private final float from, to, most, turn;

        Dust(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, BlockState state) {
            super(level, x, y, z, 0, 0, 0);
            xd = vx;
            yd = vy;
            zd = vz;
            from = 0.7F + random.nextFloat() * 0.6F;
            to = 2.2F + random.nextFloat() * 2.0F;
            most = 0.34F + random.nextFloat() * 0.18F;
            turn = (random.nextFloat() - 0.5F) * 0.04F;
            friction = 0.95F;
            gravity = 0.012F;
            lifetime = 34 + random.nextInt(34);
            hasPhysics = false;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            quadSize = from;
            pickSprite(sprites);
            int c = state.getMapColor(level, BlockPos.containing(x, y, z)).col;
            float k = 0.92F + random.nextFloat() * 0.16F;
            setColor(Math.min(1, (c >> 16 & 255) / 255F * k), Math.min(1, (c >> 8 & 255) / 255F * k), Math.min(1, (c & 255) / 255F * k));
            setAlpha(0);
        }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            oRoll = roll;
            roll += turn;
            quadSize = Mth.lerp(1 - (1 - t) * (1 - t), from, to);
            setAlpha(most * (t < 0.12F ? t / 0.12F : 1 - (t - 0.12F) / 0.88F));
        }

        @Override
        public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }
}
