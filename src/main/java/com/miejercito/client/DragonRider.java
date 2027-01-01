package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.dragon.DragonAct;
import com.miejercito.criatura.dragon.DragonNet;
import com.miejercito.criatura.dragon.DragonSombrio;
import com.miejercito.criatura.dragon.Power;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

/** Los mandos del jinete, lo que ve en pantalla y la camara. */
public final class DragonRider {
    private DragonRider() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final String GROUP = "key.categories.miejercito.dragon";
    static final KeyMapping DOWN = key("bajar", GLFW.GLFW_KEY_Z);
    static final KeyMapping[] POWERS = {key("aliento", GLFW.GLFW_KEY_R), key("oscuridad", GLFW.GLFW_KEY_G), key("rugido", GLFW.GLFW_KEY_V), key("manto", GLFW.GLFW_KEY_B)};
    private static final boolean[] held = new boolean[POWERS.length];
    private static int asked;
    @Nullable
    private static Method move;
    private static boolean searched;
    private static float zoom;

    private static KeyMapping key(String name, int code) { return new KeyMapping("key.miejercito.dragon." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, code, GROUP); }

    @Nullable
    static DragonSombrio mount() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.getVehicle() instanceof DragonSombrio d && d.getControllingPassenger() == p ? d : null;
    }

    @Mod.EventBusSubscriber(modid = MiEjercito.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(DOWN);
            for (KeyMapping k : POWERS) event.register(k);
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent event) { event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "dragon_sombrio", (gui, graphics, partial, width, height) -> { if (!gui.getMinecraft().options.hideGui) hud(graphics, width, height); }); }
    }

    @Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
    public static final class Ride {
        private Ride() {}

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.START) return;
            Minecraft mc = Minecraft.getInstance();
            DragonSombrio d = mount();
            zoom = Mth.lerp(0.12F, zoom, d != null ? 9 : 0);
            if (d == null || mc.player == null) return;
            boolean free = mc.screen == null, jump = free && mc.options.keyJump.isDown();
            d.controls(jump, free && DOWN.isDown(), mc.options.keySprint.isDown() || mc.player.isSprinting());
            if (asked > 0) asked--;
            // Saltar en tierra es despegar; y si se tira de un risco, abre las alas solo
            if (!d.isFlying() && asked == 0 && (jump && d.onGround() && d.getAct() != DragonAct.CROUCH && d.getAct() != DragonAct.TAKEOFF || !d.onGround() && d.fallDistance > 2.5F)) {
                asked = 12;
                DragonNet.toServer(new DragonNet.Flight(true));
            }
            for (int i = 0; i < POWERS.length; i++) {
                boolean now = free && POWERS[i].isDown();
                if (now != held[i]) DragonNet.toServer(new DragonNet.Use(i, now));
                held[i] = now;
            }
        }

        /** Con la mano vacia, el boton de atacar es el mordisco. */
        @SubscribeEvent
        public static void click(InputEvent.InteractionKeyMappingTriggered event) {
            DragonSombrio d = mount();
            if (d == null || !event.isAttack() || Minecraft.getInstance().player == null || !Minecraft.getInstance().player.getMainHandItem().isEmpty()) return;
            event.setCanceled(true);
            event.setSwingHand(false);
            DragonNet.toServer(new DragonNet.Use(-1, true));
        }

        /** El jinete se ladea con la montura. */
        @SubscribeEvent
        public static void before(RenderPlayerEvent.Pre event) {
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            if (!(event.getEntity().getVehicle() instanceof DragonSombrio d)) return;
            float partial = event.getPartialTick(), yaw = Mth.rotLerp(partial, d.yRotO, d.getYRot()), pitch = d.isFlying() ? Mth.lerp(partial, d.xRotO, d.getXRot()) : 0;
            pose.translate(0, 0.45, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.ZP.rotationDegrees(d.animation.bank(partial)));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(0, -0.45, 0);
        }

        @SubscribeEvent
        public static void after(RenderPlayerEvent.Post event) { event.getPoseStack().popPose(); }

        /** En tercera persona la camara se aleja lo que pide un animal de quince bloques, sin meterse en las paredes. */
        @SubscribeEvent
        public static void camera(ViewportEvent.ComputeCameraAngles event) {
            Camera camera = event.getCamera();
            if (zoom < 0.05F || !camera.isDetached() || Minecraft.getInstance().level == null) return;
            if (!searched) {
                searched = true;
                try {
                    move = ObfuscationReflectionHelper.findMethod(Camera.class, "m_90568_", double.class, double.class, double.class);
                } catch (RuntimeException e) {
                    LOG.warn("No se puede alejar la camara al montar en dragon", e);
                }
            }
            if (move == null) return;
            var eye = camera.getPosition();
            var look = camera.getLookVector();
            var end = eye.subtract(look.x() * (zoom + 0.5), look.y() * (zoom + 0.5), look.z() * (zoom + 0.5));
            var hit = Minecraft.getInstance().level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, camera.getEntity()));
            double far = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? zoom : Math.max(0, hit.getLocation().distanceTo(eye) - 0.5);
            try {
                move.invoke(camera, -far, 0.0, 0.0);
            } catch (ReflectiveOperationException e) {
                move = null;
            }
        }
    }

    // ---------- Pantalla ----------

    private static void hud(GuiGraphics g, int width, int height) {
        DragonSombrio d = mount();
        if (d == null) return;
        Minecraft mc = Minecraft.getInstance();
        int x = width / 2 + 98, y = height - 22;
        // Fuerza sombria
        int full = 92, now = Math.round(full * d.getEnergy() / 100F);
        g.fill(x - 1, y + 14, x + full + 1, y + 19, 0xC0100C18);
        g.fill(x, y + 15, x + now, y + 18, 0xFF8A3FE0);
        g.fill(x, y + 15, x + now, y + 16, 0xFFC58BFF);
        for (int i = 0; i < POWERS.length; i++) {
            Power p = Power.values()[i];
            int bx = x + i * 24;
            float rest = d.resting(p);
            boolean ready = rest <= 0 && d.getEnergy() >= p.cost;
            g.fill(bx, y - 8, bx + 20, y + 12, 0xC0100C18);
            g.fill(bx + 1, y - 7, bx + 19, y + 11, ready ? COLOURS[i] : 0xFF2A2733);
            if (rest > 0) g.fill(bx + 1, y - 7, bx + 19, y - 7 + Math.round(18 * rest), 0xB0000000);
            icon(g, i, bx + 2, y - 6, ready ? 0xFFFFFFFF : 0xFF8A8694);
            String k = POWERS[i].getTranslatedKeyMessage().getString();
            g.drawString(mc.font, k.length() > 2 ? k.substring(0, 2) : k, bx + 13, y + 4, 0xFFFFFFFF, true);
        }
        g.drawString(mc.font, Math.round(d.getHealth()) + "/" + Math.round(d.getMaxHealth()), x, y - 19, 0xFFE8D8FF, true);
    }

    private static final int[] COLOURS = {0xFF3E7A12, 0xFF3A1E66, 0xFF7A4A16, 0xFF1D2A4A};
    /** Dibujos de 11 por 9 puntos: una nube, una luna, una boca abierta y una capa. */
    private static final String[][] ICONS = {
            {"....###....", "..#######..", ".#########.", "###########", "###.###.###", ".#########.", "..#.#.#.#..", ".#..#..#..."},
            {"...####....", ".###.......", "###........", "###.....#..", "###........", ".###...#...", "..######...", "...####...."},
            {"##.......##", ".###...###.", "..#.#.#.#..", "...........", "...........", "..#.#.#.#..", ".###...###.", "##.......##"},
            {"....###....", "...#####...", "..#######..", "..##.#.##..", ".####.####.", ".####.####.", "#####.#####", "##.##.##.##"}};

    private static void icon(GuiGraphics g, int which, int x, int y, int colour) {
        String[] rows = ICONS[which];
        for (int r = 0; r < rows.length; r++) for (int c = 0; c < rows[r].length(); c++) if (rows[r].charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, colour);
    }
}
