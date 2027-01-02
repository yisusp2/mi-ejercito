package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.Creatures;
import com.miejercito.criatura.MountainBeast;
import com.miejercito.criatura.Quebrantacumbres;
import com.miejercito.criatura.anim.Act;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/** Recorrido automatico que hace fotos dentro del juego. Solo con -Dmiejercito.fotos=true, para las pruebas del repositorio. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
public final class PhotoTour {
    private PhotoTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final boolean ON = Boolean.getBoolean("miejercito.fotos");

    private record Step(int ticks, Consumer<ServerLevel> before, String photo) {}

    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static int idle, clock;
    private static boolean planned;
    private static Step current;
    private static Quebrantacumbres model;
    static volatile Vec3 look;
    /** Deja abierta la ventana de conversacion. */
    static volatile boolean windows;
    /** Con la interfaz a la vista, y sin cerrar las pantallas que se abran. */
    static volatile boolean gui, screens;
    /** Espera a que este cargado y dibujado todo lo de alrededor, hasta esta distancia en chunks; 0 no mira. */
    static volatile int patience;
    private static int waited;
    private static volatile boolean busy;

    private static boolean ready(Minecraft mc) {
        if (patience == 0 || current.photo == null || waited++ > 4000) return true;
        int cx = mc.player.chunkPosition().x, cz = mc.player.chunkPosition().z;
        for (int a = -patience; a <= patience; a++) for (int b = -patience; b <= patience; b++) if (a * a + b * b <= patience * patience && !mc.level.getChunkSource().hasChunk(cx + a, cz + b)) return false;
        return mc.levelRenderer.hasRenderedAllChunks();
    }
    private static BlockPos floor;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (!ON || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) {
            // Avisos antes de entrar en el mundo: se aceptan
            if (mc.screen != null && ++idle % 40 == 0) {
                LOG.info("FOTOS pantalla {}", mc.screen.getClass().getName());
                for (var child : mc.screen.children()) {
                    if (!(child instanceof Button b)) continue;
                    String text = b.getMessage().toString();
                    LOG.info("FOTOS   boton {}", text);
                    if (text.contains("backupJoinSkip") || text.contains("gui.yes") || text.contains("proceed") || text.contains("gui.continue")) {
                        b.onPress();
                        break;
                    }
                }
            }
            return;
        }
        if (!planned) {
            planned = true;
            if ("abismo".equals(System.getProperty("miejercito.ruta"))) dive();
            else if ("devorador".equals(System.getProperty("miejercito.ruta"))) DevourerTour.plan();
            else if ("dragon".equals(System.getProperty("miejercito.ruta"))) DragonTour.plan();
            else if ("voragine".equals(System.getProperty("miejercito.ruta"))) VoragineTour.plan();
            else if ("reinos".equals(System.getProperty("miejercito.ruta"))) RealmTour.plan();
            else if ("transporte".equals(System.getProperty("miejercito.ruta"))) TravelTour.plan();
            else if ("puentes".equals(System.getProperty("miejercito.ruta"))) BridgeTour.plan();
            else if ("sociedad".equals(System.getProperty("miejercito.ruta"))) SocietyTour.plan();
            else plan();
        }
        mc.options.hideGui = !gui;
        if (mc.screen != null && !screens && !(windows && mc.screen instanceof TalkScreen)) mc.setScreen(null);
        ServerLevel level = mc.getSingleplayerServer().overworld();
        if (look != null) aim(mc, look);
        if (current == null) {
            current = STEPS.poll();
            if (current == null) {
                LOG.info("FOTOS FIN");
                mc.stop();
                return;
            }
            clock = current.ticks;
            Consumer<ServerLevel> action = current.before;
            busy = action != null;
            if (action != null) mc.getSingleplayerServer().execute(() -> {
                try {
                    action.accept(level);
                } catch (RuntimeException e) {
                    LOG.error("FOTOS fallo", e);
                } finally {
                    busy = false;
                }
            });
            return;
        }
        // No corre el reloj hasta que el servidor ha hecho lo suyo
        if (busy) return;
        if (clock-- > 0 || !ready(mc)) return;
        waited = 0;
        if (current.photo != null) {
            String name = current.photo;
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> LOG.info("FOTOS {} ({} fps)", name, mc.getFps()));
        }
        current = null;
    }

    private static void aim(Minecraft mc, Vec3 at) {
        Vec3 eye = mc.player.getEyePosition(), d = at.subtract(eye);
        mc.player.setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90);
        mc.player.setXRot((float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
        mc.player.yRotO = mc.player.getYRot();
        mc.player.xRotO = mc.player.getXRot();
    }

    static void step(int wait, Consumer<ServerLevel> before, String photo) { STEPS.add(new Step(wait, before, photo)); }

    static ServerPlayer player(ServerLevel level) { return level.getServer().getPlayerList().getPlayers().get(0); }

    static void camera(ServerLevel level, double x, double y, double z, Vec3 at) {
        ServerPlayer p = player(level);
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(level, x, y - 1.62, z, 0, 0);
        look = at;
    }

    /** Camara alrededor del modelo: distancia, giro respecto a su frente y altura. */
    private static void around(ServerLevel level, double far, double angle, double up, double aimUp) {
        double a = Math.toRadians(model.getYRot() + angle);
        camera(level, model.getX() - Math.sin(a) * far, model.getY() + up, model.getZ() + Math.cos(a) * far, model.position().add(0, aimUp, 0));
    }

    private static void model(ServerLevel level, BlockPos at, float yaw, boolean ai) {
        if (model != null) model.discard();
        model = Creatures.QUEBRANTACUMBRES.get().create(level);
        model.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        model.setYBodyRot(yaw);
        model.setYHeadRot(yaw);
        model.setNoAi(!ai);
        model.setPersistenceRequired();
        level.addFreshEntity(model);
    }

    /** Un sitio a esa distancia del animal desde el que se vean. */
    private static BlockPos facing(ServerLevel l, int far) {
        for (int i = 0; i < 64; i++) {
            double a = i * Math.PI / 32;
            BlockPos q = ground(l, floor.getX() + (int) Math.round(Math.sin(a) * far), floor.getZ() + (int) Math.round(Math.cos(a) * far));
            Vec3 eye = Vec3.atBottomCenterOf(q).add(0, 1.6, 0);
            boolean open = l.clip(new net.minecraft.world.level.ClipContext(eye, model.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, model)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
            if (open && Math.abs(q.getY() - floor.getY()) < 4) return q;
        }
        return ground(l, floor.getX(), floor.getZ() + far);
    }

    private static BlockPos ground(ServerLevel level, int x, int z) { return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)); }

    /** Bajada por el Abismo Eterno: la misma fosa a distintas profundidades, y lo mas llamativo de cada clase. */
    private static void dive() {
        step(20, l -> {
            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack(), "gamerule doDaylightCycle false");
            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack(), "gamerule doWeatherCycle false");
            l.setDayTime(5000);
            var geography = ((com.miejercito.TerrainGenerator) l.getChunkSource().getGenerator()).geography();
            int[] land = geography.abyssLand(0, 0);
            for (var d : geography.depths(land[0], land[1], land[2])) {
                LOG.info("FOTOS sitio {}", d);
                SIGHTS.put(d.kind(), new BlockPos(d.x(), d.y(), d.z()));
            }
            BlockPos t = SIGHTS.get("fosa");
            camera(l, t.getX(), 68, t.getZ(), new Vec3(t.getX() + 60, 58, t.getZ() + 20));
        }, null);
        step(500, null, "00 sobre el agua");
        int[] levels = {57, 35, 0, -60, -130, -220, -330, -460, -620, -800};
        String[] sites = {"fosa", "fosa", "borde", "cordillera", "borde", "volcan", "canon", "fosa", "fosa", "fosa"};
        for (int i = 0; i < levels.length; i++) {
            int y = levels[i], n = i;
            String site = sites[i];
            step(i > 0 && !site.equals(sites[i - 1]) ? 260 : 40, l -> {
                BlockPos t = SIGHTS.get(site);
                camera(l, t.getX(), y, t.getZ(), new Vec3(t.getX() + 60, y - 4, t.getZ() + 25));
            }, null);
            step(i < 2 ? 200 : 130, l -> {
                LOG.info("FOTOS profundidad {} -> y={}", 63 - y, y);
                facade(l, SIGHTS.get(site), y);
            }, String.format("1%d frente a %d", n, 63 - y));
            step(25, l -> {
                ServerPlayer p = player(l);
                look = new Vec3(p.getX() + 24, y + 60, p.getZ() + 10);
            }, String.format("1%d arriba a %d", n, 63 - y));
        }
        step(160, l -> {
            BlockPos t = SIGHTS.get("fosa");
            camera(l, t.getX(), t.getY() + 5, t.getZ(), new Vec3(t.getX() + 30, t.getY() + 6, t.getZ() + 12));
        }, "20 fondo sin luz");
        step(80, l -> {
            BlockPos t = SIGHTS.get("fosa");
            for (int[] d : new int[][] {{6, 1, 3}, {13, 3, -4}, {20, 2, 9}, {9, 12, 14}}) l.setBlock(t.offset(d[0], d[1], d[2]), Blocks.SEA_LANTERN.defaultBlockState(), 3);
        }, "21 fondo con faroles");
        for (String kind : new String[] {"cordillera", "volcan", "canon", "llanura", "arco", "borde"}) {
            step(260, l -> {
                BlockPos t = SIGHTS.get(kind);
                if (t == null) return;
                double up = kind.equals("volcan") ? 95 : kind.equals("arco") ? 10 : 22, back = kind.equals("canon") ? 6 : kind.equals("arco") ? 34 : 50;
                if (kind.equals("arco")) {
                    // Desde donde haya mas sitio libre
                    double dir = 0;
                    int far = 0;
                    for (int k = 0; k < 24; k++) {
                        int d = 0;
                        while (d < 46 && !l.getFluidState(new BlockPos((int) (t.getX() + Math.cos(k * Math.PI / 12) * d), t.getY() + 9, (int) (t.getZ() + Math.sin(k * Math.PI / 12) * d))).isEmpty()) d += 2;
                        if (d <= far) continue;
                        far = d;
                        dir = k * Math.PI / 12;
                    }
                    LOG.info("FOTOS   arco con {} libres", far);
                    camera(l, t.getX() + Math.cos(dir) * far * 0.72, t.getY() + 16, t.getZ() + Math.sin(dir) * far * 0.72, new Vec3(t.getX(), t.getY() - 6, t.getZ()));
                    return;
                }
                camera(l, t.getX() - back, Math.min(58, t.getY() + up), t.getZ() - back * 0.4, new Vec3(t.getX(), t.getY(), t.getZ()));
            }, "3 " + kind);
            // Lo mismo sin el efecto, para juzgar solo el terreno
            step(40, l -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().player.addEffect(
                    new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 60, 0, false, false))), "3 " + kind + " con vision nocturna");
            step(10, l -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().player.removeEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)), null);
        }
        step(5, l -> {
            Runtime r = Runtime.getRuntime();
            System.gc();
            LOG.info("FOTOS memoria usada {} MB de {}", (r.totalMemory() - r.freeMemory()) >> 20, r.maxMemory() >> 20);
        }, null);
    }

    /** Busca cerca una pared con agua delante a esa altura, y la mira de lado desde unos treinta bloques. */
    private static void facade(ServerLevel l, BlockPos t, int y) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double best = 1e9, dir = 0.4, ray = 0, at = 0;
        for (int k = 0; k < 32; k++) {
            double a = k * Math.PI / 16;
            int run = 0;
            boolean wall = false;
            for (int d = 0; d < 124; d += 2) {
                boolean water = !l.getFluidState(p.set((int) (t.getX() + Math.cos(a) * d), y, (int) (t.getZ() + Math.sin(a) * d))).isEmpty();
                if (water) {
                    run++;
                    if (wall && run == 15 && d < best) {
                        best = d;
                        dir = a + Math.PI;
                        ray = a;
                        at = d;
                    }
                } else {
                    if (run >= 15 && d < best) {
                        best = d;
                        dir = ray = a;
                        at = d - 30;
                    }
                    wall = true;
                    run = 0;
                }
            }
        }
        double x = t.getX() + Math.cos(ray) * at, z = t.getZ() + Math.sin(ray) * at;
        LOG.info("FOTOS   pared a {}", best);
        camera(l, x, y, z, new Vec3(x + Math.cos(dir + 0.6) * 60, y - 5, z + Math.sin(dir + 0.6) * 60));
    }

    private static final java.util.Map<String, BlockPos> SIGHTS = new java.util.concurrent.ConcurrentHashMap<>();

    private static void plan() {
        step(20, l -> {
            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack(), "gamerule doDaylightCycle false");
            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack(), "gamerule doWeatherCycle false");
            l.setDayTime(2500);
            camera(l, 2011, 420, -1240, new Vec3(2050, 360, -1200));
        }, null);
        step(900, null, "00 cordillera");
        // Un llano de la propia cordillera para los retratos
        step(20, l -> {
            BlockPos best = null;
            int flat = 99;
            for (int x = 1980; x < 2090; x += 3) for (int z = -1290; z < -1190; z += 3) {
                BlockPos p = ground(l, x, z);
                int d = 0;
                for (int i = -3; i <= 3; i += 3) for (int j = -3; j <= 3; j += 3) d = Math.max(d, Math.abs(ground(l, x + i, z + j).getY() - p.getY()));
                if (d < flat && l.getFluidState(p.below()).isEmpty()) {
                    flat = d;
                    best = p;
                }
            }
            floor = best;
            LOG.info("FOTOS llano en {} (desnivel {})", best, flat);
            model(l, floor, 0, false);
            around(l, 2.7, 0, 1.25, 0.95);
        }, null);
        step(120, null, "01 frente");
        step(40, l -> around(l, 2.7, 35, 1.45, 0.85), "02 tres cuartos");
        step(40, l -> around(l, 2.6, 90, 1.2, 0.8), "03 perfil");
        step(40, l -> around(l, 3.0, 150, 2.4, 0.8), "04 espalda");
        step(40, l -> around(l, 1.75, 14, 1.25, 1.05), "05 cara");
        step(22, l -> {
            around(l, 2.5, 24, 1.0, 0.8);
            model.setMood(MountainBeast.Mood.TERRITORIAL);
            model.play(Act.ROAR);
        }, "06 rugido");
        step(60, null, null);
        step(17, l -> model.play(Act.BRACE), "07 prepara embestida");
        step(40, null, null);
        step(7, l -> model.play(Act.SWIPE_LEFT), "08 zarpazo");
        step(40, null, null);
        step(6, l -> model.play(Act.BITE), "09 mordisco");
        step(60, l -> {
            model.setMood(MountainBeast.Mood.RESTING);
            around(l, 2.8, 40, 1.5, 0.45);
        }, "10 tumbado");
        step(80, l -> model.setMood(MountainBeast.Mood.SLEEPING), "11 dormido");
        step(40, l -> around(l, 18, 40, 5, 0.5), "12 lejos nivel 1");
        step(40, l -> around(l, 45, 40, 9, 0.5), "13 lejos nivel 2");
        step(60, l -> {
            l.setDayTime(18000);
            model.setMood(MountainBeast.Mood.ALERT);
            around(l, 2.8, 20, 1.3, 0.9);
        }, "14 noche");
        // Con su propia cabeza: ronda, busca repisa y se tumba
        step(20, l -> {
            l.setDayTime(3000);
            model(l, floor, 0, true);
            model.finalizeSpawn(l, l.getCurrentDifficultyAt(floor), net.minecraft.world.entity.MobSpawnType.NATURAL, null, null);
        }, null);
        for (int i = 0; i < 6; i++) step(150, l -> {
            LOG.info("FOTOS a su aire: {} {} en {}", model.getMood(), model.getAct(), model.blockPosition().toShortString());
            around(l, 4.5, 50, 2.4, 0.6);
        }, "2" + i + " a su aire");
        // Un jugador de carne y hueso se le acerca
        step(10, l -> {
            model(l, floor, 0, true);
            ServerPlayer p = player(l);
            BlockPos at = facing(l, 13);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().armor.set(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 6000, 2, false, false));
            p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        }, null);
        for (int i = 0; i < 36; i++) {
            boolean closer = i == 6;
            step(9, l -> {
                if (closer) {
                    BlockPos at = facing(l, 7);
                    player(l).teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
                }
                look = model.position().add(0, 0.9, 0);
                LOG.info("FOTOS pelea: {} {} vida jugador {} distancia {} se ven {} dificultad {}", model.getMood(), model.getAct(), player(l).getHealth(), Math.round(model.distanceTo(player(l)) * 10) / 10.0, model.hasLineOfSight(player(l)), l.getDifficulty());
            }, String.format("3%02d pelea", i));
        }
        // Aparicion natural: esperar y contar
        step(1500, l -> {
            model.discard();
            camera(l, floor.getX(), floor.getY() + 40, floor.getZ(), new Vec3(floor.getX() + 40, floor.getY(), floor.getZ() + 40));
            // Con un espectador no aparece nada
            player(l).setGameMode(GameType.CREATIVE);
            player(l).getAbilities().flying = true;
            player(l).onUpdateAbilities();
        }, null);
        step(5, l -> {
            StringBuilder where = new StringBuilder();
            int n = 0;
            for (var e : l.getAllEntities()) {
                if (!(e instanceof Quebrantacumbres q) || q.getY() > 595) continue;
                n++;
                where.append(' ').append(q.blockPosition().toShortString()).append(' ').append(q.getMood());
                if (n == 1) {
                    model = q;
                    around(l, 6, 40, 2.4, 0.6);
                }
            }
            LOG.info("FOTOS aparicion natural: {} en la zona:{}", n, where);
        }, null);
        step(60, null, "40 silvestre");
    }
}
