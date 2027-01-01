package com.miejercito.client;

import com.miejercito.TerrainGenerator;
import com.miejercito.criatura.abismo.AbyssCreatures;
import com.miejercito.criatura.abismo.DevoradorAbisal;
import com.miejercito.criatura.abismo.DevourerAct;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Fotos del Devorador Abisal en el juego: retratos en una pecera iluminada, y luego suelto en el Abismo con un jugador de presa. */
final class DevourerTour {
    private DevourerTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static DevoradorAbisal model;
    private static Vec3 spot;
    private static float life;

    private static DevoradorAbisal put(ServerLevel l, Vec3 at, float yaw, boolean ai) {
        if (model != null) model.discard();
        model = AbyssCreatures.DEVORADOR.get().create(l);
        model.moveTo(at.x, at.y, at.z, yaw, 0);
        model.yBodyRot = model.yHeadRot = yaw;
        model.setNoAi(!ai);
        l.addFreshEntity(model);
        return model;
    }

    /** Angulo respecto a su frente (0 = de cara), distancia, altura y a cuantos bloques de su centro se mira. */
    private static void shot(int wait, String photo, double angle, double far, double up, double along, DevourerAct act) {
        PhotoTour.step(wait, l -> {
            double a = Math.toRadians(model.getYRot() + angle);
            Vec3 c = model.centre(), look = c.add(model.forward().scale(along));
            PhotoTour.camera(l, look.x - Math.sin(a) * far, c.y + up, look.z + Math.cos(a) * far, look);
            if (act != null) model.play(act);
        }, photo);
    }

    static void plan() {
        PhotoTour.step(20, l -> {
            var run = l.getServer().createCommandSourceStack();
            for (String s : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "difficulty normal"}) l.getServer().getCommands().performPrefixedCommand(run, s);
            l.setDayTime(5000);
            var geography = ((TerrainGenerator) l.getChunkSource().getGenerator()).geography();
            int[] land = geography.abyssLand(0, 0);
            for (var d : geography.depths(land[0], land[1], land[2])) if (d.kind().equals("llanura")) spot = new Vec3(d.x(), d.y(), d.z());
            PhotoTour.camera(l, spot.x, 30, spot.z, spot.add(20, 300, 0));
        }, null);
        // Retratos a poca hondura, donde hay luz
        PhotoTour.step(420, l -> put(l, new Vec3(spot.x, 26, spot.z), 0, false), null);
        shot(60, "10 de lado", 90, 27, 2, -5, null);
        shot(25, "11 tres cuartos", 42, 17, 4, 4, null);
        shot(25, "12 de frente", 6, 20, 0, 6, null);
        shot(25, "13 desde atras", 150, 26, 8, -6, null);
        shot(25, "14 cabeza", 62, 10, 1, 8.5, null);
        shot(25, "15 desde abajo", 70, 20, -12, -2, null);
        shot(9, "20 mordisco abierto", 60, 15, 2, 6, DevourerAct.BITE);
        shot(40, null, 60, 15, 2, 6, null);
        shot(17, "21 mordisco cerrado", 60, 15, 2, 6, DevourerAct.BITE);
        shot(40, null, 60, 24, 10, -4, null);
        shot(20, "22 preparacion", 50, 22, 6, 0, DevourerAct.BRACE);
        shot(40, null, 60, 24, 10, -4, null);
        shot(20, "23 barrido", 60, 27, 20, -6, DevourerAct.TAIL_LEFT);
        shot(40, null, 60, 24, 10, -4, null);
        shot(18, "24 embestida", 60, 24, 4, -2, DevourerAct.RAM);
        shot(50, null, 60, 24, 10, -4, null);
        shot(24, "25 vocalizacion", 70, 14, 1, 7, DevourerAct.CALL);
        // Nadando suelto, todavia con luz
        PhotoTour.step(160, l -> put(l, new Vec3(spot.x, -40, spot.z), 30, true), null);
        for (int i = 0; i < 3; i++) {
            shot(60, null, 70, 26, 6, -3, null);
            shot(2, "3" + i + " nadando", 70 + i * 50, 26, 6 + i * 4, -3, null);
        }
        // En lo hondo: sin luz, y con una linterna de mar
        PhotoTour.step(300, l -> put(l, spot.add(0, 24, 0), 30, false), null);
        shot(60, "40 a oscuras", 50, 15, 2, 6, null);
        PhotoTour.step(60, l -> {
            Vec3 f = model.forward(), s = f.cross(new Vec3(0, 1, 0)).normalize(), m = model.centre().add(f.scale(7));
            for (double[] d : new double[][] {{6, 3}, {5, -4}, {-3, 5}}) l.setBlock(BlockPos.containing(m.add(f.scale(d[1])).add(s.scale(d[0])).add(0, 1, 0)), Blocks.SEA_LANTERN.defaultBlockState(), 3);
        }, "41 con linternas de mar");
        shot(25, "42 con linternas de frente", 20, 15, 1, 6, null);
        // Un jugador de verdad como presa
        PhotoTour.step(200, l -> {
            put(l, spot.add(0, 26, 0), 0, true);
            model.tempt();
            ServerPlayer p = PhotoTour.player(l);
            p.setGameMode(GameType.SURVIVAL);
            p.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 99999, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 99999, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 99999, 120, false, false));
            p.setHealth(p.getMaxHealth());
            life = p.getHealth();
            p.teleportTo(l, spot.x, spot.y + 28, spot.z + 34, 0, 0);
            PhotoTour.look = null;
        }, null);
        for (int i = 0; i < 14; i++) {
            int n = i;
            PhotoTour.step(55, l -> {
                ServerPlayer p = PhotoTour.player(l);
                PhotoTour.look = model.centre().add(model.forward().scale(6));
                LOG.info("FOTOS presa {}: animo {}, gesto {}, distancia {}, objetivo {}, vida del jugador {} de {}", n, model.getMood(), model.getAct(), (int) model.distanceTo(p), model.getTarget() == null ? "nadie" : model.getTarget().getName().getString(), (int) p.getHealth(), (int) life);
            }, String.format("5%s caza", (char) ('a' + i)));
        }
        PhotoTour.step(95, l -> {
            ServerPlayer p = PhotoTour.player(l);
            p.setGameMode(GameType.SPECTATOR);
            put(l, new Vec3(spot.x, 20, spot.z), 0, false);
            PhotoTour.camera(l, spot.x + 24, 26, spot.z + 4, model.centre().add(0, 0, -4));
        }, null);
        PhotoTour.step(75, l -> model.hurt(l.damageSources().genericKill(), 1e6F), "60 muriendo");
        PhotoTour.step(40, null, "61 muerto");
        PhotoTour.step(10, l -> Minecraft.getInstance().execute(() -> LOG.info("FOTOS memoria usada {} MB", (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20)), null);
    }
}
