package com.miejercito.client;

import com.miejercito.criatura.voragine.Ground;
import com.miejercito.criatura.voragine.GranVoragine;
import com.miejercito.criatura.voragine.Mood;
import com.miejercito.criatura.voragine.VoragineTest;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.function.Consumer;

/** Fotos de la Gran Voragine en un desierto de verdad: el monticulo, las emergencias, los ataques y un encuentro con un jugador. Solo para las pruebas del repositorio. */
final class VoragineTour {
    private VoragineTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static BlockPos home;
    private static GranVoragine v;
    private static Vec3 spot = Vec3.ZERO, face = Vec3.ZERO;
    private static Mob golem;

    private static void state(String what) {
        var c = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(v.getId());
        if (!(c instanceof GranVoragine g)) {
            LOG.info("FOTOS {}: {} {}, el cliente no la ve", what, v.getMood(), v.getAct());
            return;
        }
        double s = g.track().head, gap = 0;
        for (int b = 0; b < 200; b += 10) gap = Math.max(gap, g.track().point(s - b).distanceTo(v.track().point(s - b)));
        LOG.info("FOTOS {}: {} {}, animacion {}, alto {}, anillos dibujados {}, columnas de arena {} (hasta {}), temblor {}, retraso {} y desfase {} bloques", what, v.getMood(), v.getAct(), g.animation.gait(), Math.round(VoragineTest.tallness(v)), VoragineRenderer.drawn, SandWave.size(),
                String.format("%.1f", SandWave.highest()), String.format("%.2f", VoragineView.shaking()), String.format("%.1f", v.track().head - s), String.format("%.2f", gap));
    }

    private static void step(int wait, String photo, Consumer<ServerLevel> what) {
        PhotoTour.step(wait, l -> { if (home != null) what.accept(l); }, photo);
        PhotoTour.step(1, l -> { if (v != null && photo != null) state(photo); }, null);
    }

    /** Camara alrededor de la cabeza: angulo respecto a su frente, distancia, altura sobre el suelo. */
    private static void around(ServerLevel l, double angle, double far, double up, double aim) {
        Vec3 h = v.head(), d = v.track().way(v.track().head);
        double a = Math.atan2(d.z, d.x) + Math.toRadians(angle), x = h.x + Math.cos(a) * far, z = h.z + Math.sin(a) * far;
        PhotoTour.camera(l, x, Math.max(Ground.top(l, x, z) + 2, h.y + up), z, h.add(0, aim, 0));
    }

    /** Camara a un lado del sitio por el que sale. */
    private static void beside(ServerLevel l, double angle, double far, double up, Vec3 at) {
        double a = Math.atan2(face.z, face.x) + Math.toRadians(angle), x = spot.x + Math.cos(a) * far, z = spot.z + Math.sin(a) * far;
        PhotoTour.camera(l, x, Math.max(Ground.top(l, x, z), spot.y) + up, z, at);
    }

    private static void arrive(String biome, String photo) {
        PhotoTour.step(1700, l -> {
            home = VoragineTest.nearest(l, biome);
            LOG.info("FOTOS sitio {} {}", biome, home);
            if (home == null) return;
            PhotoTour.camera(l, home.getX(), home.getY() + 40, home.getZ(), new Vec3(home.getX() + 60, home.getY(), home.getZ() + 20));
        }, photo);
    }

    /** La trae bajo tierra a cien bloques del claro, mirando hacia el. */
    private static void bring(ServerLevel l, double back, double deep) {
        spot = VoragineTest.open(l, home.getX(), home.getZ());
        if (spot == null) spot = new Vec3(home.getX(), Ground.top(l, home.getX(), home.getZ()), home.getZ());
        face = new Vec3(1, 0, 0);
        v = VoragineTest.bring(l, spot.x - back, spot.z, deep, -90);
        LOG.info("FOTOS claro {} {}", spot, v);
    }

    private static void golem(ServerLevel l, Vec3 at) {
        if (golem != null) golem.discard();
        golem = EntityType.IRON_GOLEM.create(l);
        golem.moveTo(at.x, Ground.top(l, at.x, at.z), at.z, 90, 0);
        golem.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        golem.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        golem.setHealth(1000);
        l.addFreshEntity(golem);
    }

    static void plan() {
        PhotoTour.step(20, l -> {
            var run = l.getServer().createCommandSourceStack();
            for (String s : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "difficulty normal"}) l.getServer().getCommands().performPrefixedCommand(run, s);
            l.setDayTime(3500);
        }, null);
        arrive("desert", "00 desierto");
        // El monticulo
        step(60, null, l -> {
            bring(l, 105, 15);
            VoragineTest.show(v, "explora", spot.add(160, 0, 0), null);
            beside(l, 90, 34, 9, spot.add(-20, 0, 0));
        });
        for (int i = 0; i < 4; i++) step(55, "1" + i + " monticulo", l -> {
            Vec3 h = v.head();
            PhotoTour.look = new Vec3(h.x - 8, spot.y, h.z);
        });
        step(50, "14 monticulo desde arriba", l -> {
            Vec3 h = v.head();
            PhotoTour.camera(l, h.x - 10, spot.y + 52, h.z + 26, new Vec3(h.x - 24, spot.y, h.z));
        });
        // Emergencia lenta
        step(40, null, l -> {
            bring(l, 75, 24);
            VoragineTest.show(v, "lenta", spot, null);
            beside(l, 62, 62, 7, spot.add(12, 16, 0));
        });
        for (int i = 0; i < 9; i++) step(38, "2" + i + " emerge", l -> {});
        step(90, null, l -> {});
        // Retratos, parada
        step(30, "30 alzada", l -> {
            v.setNoAi(true);
            VoragineTest.show(v, "erguida", null, null);
            LOG.info("FOTOS estado al posar {} alto {}", v.getMood(), VoragineTest.tallness(v));
            around(l, 55, 46, -6, 4);
        });
        step(30, "31 alzada de lado", l -> around(l, 92, 58, -8, 4));
        step(30, "32 cabeza", l -> around(l, 38, 30, -8, -5));
        step(30, "33 cabeza de lado", l -> around(l, 88, 27, -6, -6));
        step(30, "34 desde el suelo", l -> around(l, 12, 46, -40, -6));
        step(30, "35 desde lejos", l -> around(l, 70, 105, 6, -4));
        step(22, "36 fauces", l -> {
            VoragineTest.show(v, "JAWS", null, null);
            around(l, 24, 34, -18, -8);
        });
        step(60, null, l -> {});
        step(40, "37 rugido", l -> {
            VoragineTest.show(v, "ROAR", null, null);
            around(l, 40, 38, -12, -6);
        });
        step(70, null, l -> {});
        step(24, "38 se sacude", l -> {
            VoragineTest.show(v, "SHAKE", null, null);
            around(l, 75, 52, -8, 2);
        });
        // Se hunde en arco: pasa el cuerpo entero
        step(1, null, l -> {
            v.setNoAi(false);
            VoragineTest.show(v, "irse", null, null);
            beside(l, 80, 78, 12, spot.add(22, 14, 0));
        });
        for (int i = 0; i < 8; i++) step(34, "4" + i + " se hunde", l -> {});
        // Por encima de la arena
        step(200, null, l -> {
            bring(l, 100, 20);
            VoragineTest.show(v, "superficie", spot.add(190, 0, 0), null);
            beside(l, 100, 70, 30, spot.add(-10, 0, 0));
        });
        for (int i = 0; i < 6; i++) step(50, "5" + i + " repta", l -> {
            Vec3 h = v.head();
            if (Minecraft.getInstance().player != null) PhotoTour.look = new Vec3(h.x - 26, h.y, h.z);
        });
        // Emergencia colosal bajo un golem
        step(30, null, l -> {
            bring(l, 78, 24);
            golem(l, spot);
            VoragineTest.show(v, "rapida", spot, golem);
            beside(l, 75, 66, 10, spot.add(14, 16, 0));
        });
        for (int i = 0; i < 9; i++) step(16, "6" + i + " emergencia", l -> {});
        // Ataques
        step(60, null, l -> {
            bring(l, 75, 24);
            golem(l, spot.add(42, 0, 0));
            VoragineTest.show(v, "lenta", spot, golem);
            beside(l, 55, 72, 9, spot.add(24, 10, 0));
        });
        PhotoTour.step(330, null, null);
        for (int i = 0; i < 10; i++) step(20, "7" + i + " ataca", l -> VoragineTest.show(v, "seguir", null, null));
        // Un jugador de carne y hueso
        step(40, null, l -> {
            golem.discard();
            bring(l, 70, 24);
            ServerPlayer p = PhotoTour.player(l);
            PhotoTour.look = null;
            p.setGameMode(GameType.SURVIVAL);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 9000, 2, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 9000, 1, false, false));
            // En lo mas alto de por ahi, para que ningun escalon tape la vista
            Vec3 on = spot;
            for (int i = 0; i < 60; i++) {
                double x = spot.x + Math.cos(i * 2.4) * i * 0.25, z = spot.z + Math.sin(i * 2.4) * i * 0.25;
                int y = Ground.top(l, x, z);
                if (y > on.y && y < spot.y + 6) on = new Vec3(x, y, z);
            }
            p.teleportTo(l, on.x, on.y + 0.1, on.z, 90, 4);
            VoragineTest.show(v, "caza", null, p);
        });
        for (int i = 0; i < 20; i++) {
            int n = i;
            step(35, String.format("8%02d encuentro", i), l -> {
                ServerPlayer p = PhotoTour.player(l);
                Vec3 h = v.head();
                PhotoTour.look = v.exposed() ? h : new Vec3(h.x, p.getEyeY(), h.z);
                if (v.getMood() == Mood.STALKING) VoragineTest.show(v, "enfada", null, p);
                LOG.info("FOTOS encuentro {}: vida {}, jugador en {}, cabeza a {}", n, p.getHealth(), p.blockPosition().toShortString(), (int) p.position().distanceTo(h));
            });
        }
        // Muerte
        step(40, null, l -> {
            PhotoTour.player(l).setGameMode(GameType.SPECTATOR);
            bring(l, 75, 24);
            VoragineTest.show(v, "lenta", spot, null);
            beside(l, 62, 70, 12, spot.add(20, 12, 0));
        });
        PhotoTour.step(400, null, null);
        step(50, "90 muere", l -> VoragineTest.show(v, "morir", null, null));
        step(65, "91 cae", l -> {});
        step(70, "92 la arena se la traga", l -> {});
        // Otro desierto: las tierras rojas
        arrive("badlands", "93 tierras rojas");
        step(40, null, l -> {
            bring(l, 75, 24);
            VoragineTest.show(v, "lenta", spot, null);
            beside(l, 62, 66, 9, spot.add(14, 14, 0));
        });
        step(200, "94 emerge en tierras rojas", l -> {});
        step(170, "95 alzada en tierras rojas", l -> {});
        step(5, null, l -> LOG.info("VORAGINE {} sale tambien en las tierras rojas: {}", v.getMood() == Mood.ATTACKING || v.getMood() == Mood.EMERGING && v.exposed() ? "bien" : "FALLO", v.getMood()));
        PhotoTour.step(5, l -> LOG.info("FOTOS sonidos {}", Minecraft.getInstance().getSoundManager().getDebugString()), null);
    }
}
