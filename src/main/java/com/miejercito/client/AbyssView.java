package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.ModWorld;
import com.miejercito.ViewConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Lo que se ve al bajar por el Abismo Eterno. El juego no deja que un bioma cambie la luz con la altura (el agua apaga la del cielo
 * en quince bloques y de ahi para abajo todo es igual), asi que se hace aqui, segun lo hondo que este la camara:
 * <ul>
 * <li>la luz ambiente bajo el agua: llega mucho mas abajo que en un oceano normal y se va apagando hasta desaparecer;</li>
 * <li>la niebla: su color pasa de azul claro a negro, y su alcance se acorta;</li>
 * <li>el fondo: mas claro hacia la superficie y mas oscuro hacia abajo, para que las paredes se recorten contra la luz.</li>
 * </ul>
 * Solo actua con la camara bajo el agua del bioma, y entra y sale poco a poco. Todo son sumas sencillas: una muestra de biomas por
 * tick y un degradado por fotograma. La luz de antorchas y faroles no se toca.
 */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
public final class AbyssView {
    private AbyssView() {}

    /** Profundidad, alcance de la vista, luz ambiente, color del agua a lo lejos, y color hacia arriba. */
    private static final float[][] STEPS = {
            {0, 128, 0.80F, 0.105F, 0.420F, 0.580F, 0.50F, 0.90F, 0.98F},
            {25, 124, 0.68F, 0.075F, 0.355F, 0.520F, 0.40F, 0.82F, 0.93F},
            {60, 114, 0.50F, 0.045F, 0.265F, 0.420F, 0.24F, 0.66F, 0.82F},
            {110, 102, 0.33F, 0.024F, 0.175F, 0.305F, 0.12F, 0.45F, 0.62F},
            {180, 88, 0.185F, 0.011F, 0.098F, 0.190F, 0.045F, 0.25F, 0.39F},
            {270, 74, 0.085F, 0.005F, 0.046F, 0.100F, 0.015F, 0.115F, 0.20F},
            {380, 62, 0.028F, 0.002F, 0.018F, 0.045F, 0.005F, 0.040F, 0.080F},
            {500, 53, 0.006F, 0.001F, 0.006F, 0.018F, 0.0015F, 0.011F, 0.026F},
            {650, 46, 0, 0, 0.0015F, 0.006F, 0, 0.002F, 0.007F},
            {820, 40, 0, 0, 0, 0.0012F, 0, 0, 0.0012F},
            {1100, 36, 0, 0, 0, 0, 0, 0, 0}};
    private static final int FAR = 1, LIGHT = 2, FOG = 3, UP = 6;

    /** Cuanto actua (0 a 1), y los valores de la profundidad actual. */
    private static float strength, wanted;
    private static final float[] now = new float[9];

    private static float depth(double y) { return (float) Math.max(0, 63 - y); }

    private static void look(float depth) {
        int i = 0;
        while (i < STEPS.length - 2 && depth > STEPS[i + 1][0]) i++;
        float t = Mth.clamp((depth - STEPS[i][0]) / (STEPS[i + 1][0] - STEPS[i][0]), 0, 1);
        for (int k = 0; k < now.length; k++) now[k] = STEPS[i][k] + (STEPS[i + 1][k] - STEPS[i][k]) * t;
    }

    /** Una vez por tick: que parte de los alrededores es Abismo. Asi el efecto entra poco a poco al cruzar el borde. */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.gameRenderer == null) {
            strength = 0;
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || level.effects().getClass() != Effects.class) {
            strength = 0;
            return;
        }
        Vec3 at = camera.getPosition();
        int inside = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                if (level.getBiome(pos.set(Mth.floor(at.x) + i * 14, Mth.floor(at.y), Mth.floor(at.z) + j * 14)).is(ModWorld.ABYSS)) inside++;
            }
        }
        wanted = inside / 9F * (float) ViewConfig.darkness();
        // Al aparecer de golpe en lo hondo no hay transicion que valga
        strength = wanted > 0.5F && strength == 0 && depth(at.y) > 120 ? wanted : strength + (wanted - strength) * 0.09F;
        if (strength < 0.003F) strength = 0;
    }

    /** Si ahora mismo se esta mirando desde dentro del agua del Abismo. */
    private static boolean active(Camera camera) {
        if (strength <= 0 || camera.getFluidInCamera() != FogType.WATER) return false;
        look(depth(camera.getPosition().y));
        return true;
    }

    /** De dia y de noche: 1 a mediodia y casi nada a medianoche. */
    private static float day(ClientLevel level, float partial) { return Mth.clamp((level.getSkyDarken(partial) - 0.16F) / 0.80F, 0.07F, 1); }

    // ---------- Luz ----------

    /** Los efectos del mundo normal, con la luz ambiente del Abismo. El juego los consulta al rehacer su tabla de luces, una vez por tick. */
    public static final class Effects extends DimensionSpecialEffects.OverworldEffects {
        @Override
        public void adjustLightmapColors(ClientLevel level, float partial, float skyDarken, float skyLight, float blockLight, int block, int sky, Vector3f colors) {
            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            if (!active(camera)) return;
            float light = now[LIGHT] * day(level, partial), lamp = block / 15F;
            // Lo que baja del cielo, azulado y mas cuanto mas hondo
            float warm = Mth.clamp(now[LIGHT] / 0.8F, 0, 1);
            float r = Math.max(colors.x * light, light * (0.28F + 0.42F * warm)), g = Math.max(colors.y * light, light * (0.72F + 0.20F * warm)), b = Math.max(colors.z * light, light);
            // Con la tabla del juego, "sin luz" no es negro del todo: aqui abajo si, salvo junto a una luz de verdad
            float black = 0.055F * (1 - Mth.clamp(now[LIGHT] / 0.20F, 0, 1)) * (1 - lamp);
            float own = sky == 0 ? 1 : 1 - strength * (1 - light) * (1 - lamp);
            colors.set(Mth.lerp(strength, colors.x, Math.max(colors.x * (sky == 0 ? 1 : own), r) - black),
                    Mth.lerp(strength, colors.y, Math.max(colors.y * (sky == 0 ? 1 : own), g) - black),
                    Mth.lerp(strength, colors.z, Math.max(colors.z * (sky == 0 ? 1 : own), b) - black));
        }
    }

    // ---------- Niebla ----------

    @SubscribeEvent
    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!active(event.getCamera())) return;
        float day = day(Minecraft.getInstance().level, (float) event.getPartialTick());
        event.setRed(Mth.lerp(strength, event.getRed(), now[FOG] * day));
        event.setGreen(Mth.lerp(strength, event.getGreen(), now[FOG + 1] * day));
        event.setBlue(Mth.lerp(strength, event.getBlue(), now[FOG + 2] * day));
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog event) {
        if (event.getType() != FogType.WATER || !active(event.getCamera())) return;
        event.setNearPlaneDistance(Mth.lerp(strength, event.getNearPlaneDistance(), -2));
        event.setFarPlaneDistance(Mth.lerp(strength, event.getFarPlaneDistance(), now[FAR]));
        event.setCanceled(true);
    }

    // ---------- Fondo y rayos ----------

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        boolean back = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY, front = event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER;
        if (!back && !front || !active(event.getCamera()) || Shaders.on()) return;
        ClientLevel level = Minecraft.getInstance().level;
        float day = day(level, event.getPartialTick());
        if (back) backdrop(event.getPoseStack().last().pose(), day);
        else if (ViewConfig.rays()) rays(event.getPoseStack().last().pose(), event.getCamera().getPosition(), level, event.getPartialTick(), day);
    }

    /** Una esfera pintada detras de todo: el color de la niebla en el horizonte, claridad hacia arriba y negrura hacia abajo. */
    private static void backdrop(Matrix4f pose, float day) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int rows = 14, cols = 20;
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < cols; j++) {
                for (int k = 0; k < 4; k++) {
                    int a = i + (k == 1 || k == 2 ? 1 : 0), b = j + (k >= 2 ? 1 : 0);
                    double pitch = Math.PI * (a / (double) rows - 0.5), yaw = Math.PI * 2 * b / cols, flat = Math.cos(pitch) * 60;
                    float up = (float) Math.sin(pitch), t = up > 0 ? (float) Math.pow(up, 1.7) : 0, down = up < 0 ? 1 + up * 0.62F : 1;
                    out.vertex(pose, (float) (Math.cos(yaw) * flat), up * 60, (float) (Math.sin(yaw) * flat))
                            .color(Mth.clamp(Mth.lerp(t, now[FOG], now[UP]) * down * day, 0, 1), Mth.clamp(Mth.lerp(t, now[FOG + 1], now[UP + 1]) * down * day, 0, 1),
                                    Mth.clamp(Mth.lerp(t, now[FOG + 2], now[UP + 2]) * down * day, 0, 1), strength).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    /** Haces de luz que entran por la superficie y mueren a unas decenas de bloques: no llegan nunca al fondo. */
    private static void rays(Matrix4f pose, Vec3 eye, ClientLevel level, float partial, float day) {
        float depth = depth(eye.y), fade = strength * day * (1 - Mth.clamp((depth - 45) / 65, 0, 1));
        if (fade <= 0.02F || level.isRaining()) return;
        float time = (level.getGameTime() % 24000 + partial) / 20F, sun = level.getSunAngle(partial);
        double lean = Mth.clamp(-Math.sin(sun), -0.8, 0.8) * 0.55;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int size = 11, ci = Mth.floor(eye.x / size), cj = Mth.floor(eye.z / size);
        for (int i = ci - 6; i <= ci + 6; i++) {
            for (int j = cj - 6; j <= cj + 6; j++) {
                int h = (i * 0x1f123bb5 ^ j * 0x5f356495) * 0x2c1b3c6d;
                h ^= h >>> 15;
                if ((h & 7) > 2) continue;
                double x = (i + (h >>> 4 & 63) / 63.0) * size - eye.x, z = (j + (h >>> 10 & 63) / 63.0) * size - eye.z, far = Math.sqrt(x * x + z * z);
                float a = fade * (float) (1 - Mth.clamp((far - 30) / 38, 0, 1)) * (float) Mth.clamp((far - 2) / 8, 0, 1)
                        * (0.055F + 0.045F * Mth.sin(time * (0.35F + (h >>> 16 & 7) * 0.06F) + (h >>> 19 & 63)));
                if (a < 0.004F) continue;
                double wide = 0.7 + (h >>> 22 & 7) * 0.33, tall = 26 + (h >>> 25 & 31), sx = -z / Math.max(far, 0.1) * wide, sz = x / Math.max(far, 0.1) * wide;
                float y0 = (float) (62.86 - eye.y), y1 = (float) (62.86 - tall - eye.y);
                double bx = x + lean * tall;
                // Dos mitades, para que los bordes se difuminen
                for (int side = -1; side <= 1; side += 2) {
                    out.vertex(pose, (float) x, y0, (float) z).color(0.62F, 0.93F, 1F, a).endVertex();
                    out.vertex(pose, (float) (x + sx * side), y0, (float) (z + sz * side)).color(0.62F, 0.93F, 1F, 0).endVertex();
                    out.vertex(pose, (float) (bx + sx * side * 2.1), y1, (float) (z + sz * side * 2.1)).color(0.30F, 0.70F, 0.9F, 0).endVertex();
                    out.vertex(pose, (float) bx, y1, (float) z).color(0.30F, 0.70F, 0.9F, 0).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** Con un paquete de shaders activo manda el, y el fondo y los rayos no se pintan. Se mira sin depender de ese mod. */
    private static final class Shaders {
        private static final java.util.function.BooleanSupplier IN_USE = find();

        private static java.util.function.BooleanSupplier find() {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object instance = api.getMethod("getInstance").invoke(null);
                java.lang.reflect.Method used = api.getMethod("isShaderPackInUse");
                return () -> {
                    try {
                        return (boolean) used.invoke(instance);
                    } catch (ReflectiveOperationException e) {
                        return false;
                    }
                };
            } catch (ReflectiveOperationException | LinkageError none) {
                return () -> false;
            }
        }

        static boolean on() { return IN_USE.getAsBoolean(); }
    }
}
