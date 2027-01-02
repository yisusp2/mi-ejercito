package com.miejercito.client;

import com.miejercito.*;
import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

import java.util.function.Consumer;

/** Un viaje de cada clase, pagado y hecho de verdad, y la gente que va por los caminos. Solo para las pruebas del repositorio. */
final class TravelTour {
    private TravelTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static double[] inn;

    private static void step(int wait, String photo, Consumer<ServerLevel> what) { PhotoTour.step(wait, what, photo); }

    private static void client(Runnable r) { Minecraft.getInstance().execute(r); }

    private static int height(ServerLevel l, double x, double z) {
        var c = WorldAtlas.of(l).geography.column((int) x, (int) z);
        return Math.max(c.ground(), c.top());
    }

    private static void trip(String tag, int mode, int ride) {
        step(40, null, l -> {
            BlockPos at = TransitTest.station(l, mode, inn == null ? 0 : inn[0], inn == null ? 0 : inn[2]);
            if (at == null) return;
            PhotoTour.patience = 12;
            PhotoTour.camera(l, at.getX() - 17, Math.max(at.getY(), mode == 1 ? 0 : height(l, at.getX() - 17, at.getZ() - 15)) + 9, at.getZ() - 15, new Vec3(TransitTest.stop.x(), TransitTest.stop.y() + 1, TransitTest.stop.z()));
        });
        step(160, tag + "0 estacion", null);
        step(1, null, l -> {
            if (TransitTest.stop == null) return;
            TransitTest.staffed(l);
            PhotoTour.look = null;
            PhotoTour.patience = 0;
            PhotoTour.gui = PhotoTour.screens = true;
            TransitTest.stand(l, PhotoTour.player(l), mode == 0 ? 0 : 128);
        });
        if (mode == 0) {
            step(60, null, l -> TransitTest.offer(l, PhotoTour.player(l)));
            step(200, null, l -> client(() -> LOG.info("TRANSPORTE elige {}: {}", TransitTest.goal, TravelScreen.pick(TransitTest.goal))));
            step(5, null, l -> client(() -> {
                Voyages.Quote q = TravelScreen.current();
                LOG.info("TRANSPORTE {} presupuesto sin dinero: {}", q != null && q.total() > 0 && !q.enough() ? "bien" : "FALLO", q);
                if (q != null) l.getServer().execute(() -> TransitTest.poor(l, PhotoTour.player(l), q.id()));
            }));
            step(5, null, l -> TransitTest.stand(l, PhotoTour.player(l), 128));
        }
        step(60, null, l -> TransitTest.offer(l, PhotoTour.player(l)));
        step(200, tag + "1 taquilla", l -> client(() -> LOG.info("TRANSPORTE elige {}: {}", TransitTest.goal, TravelScreen.pick(TransitTest.goal))));
        step(30, null, l -> client(() -> {
            Voyages.Quote q = TravelScreen.current();
            LOG.info("TRANSPORTE {} presupuesto: {}", q != null && q.total() > 0 && q.enough() ? "bien" : "FALLO", q);
            if (q != null) l.getServer().execute(() -> TransitTest.buy(l, PhotoTour.player(l), q.id(), q.total()));
            Minecraft.getInstance().setScreen(null);
            PhotoTour.screens = false;
            Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }));
        step(ride, tag + "2 en marcha", null);
        step(ride, tag + "3 desde fuera", l -> {
            TransitTest.progress(PhotoTour.player(l), false);
            client(() -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        });
        step(60, tag + "4 desde dentro", l -> {
            TransitTest.progress(PhotoTour.player(l), true);
            client(() -> Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON));
        });
        if (mode != 1) {
            step(140, null, l -> TransitTest.reload(l, PhotoTour.player(l)));
            step(60, null, null);
            step(1, null, l -> TransitTest.progress(PhotoTour.player(l), true));
        }
        step(900, null, l -> TransitTest.skip(PhotoTour.player(l), mode == 0 ? 60 : 110));
        step(20, tag + "5 llegada", l -> TransitTest.arrived(PhotoTour.player(l)));
    }

    static void plan() {
        step(200, null, l -> {
            var run = l.getServer().createCommandSourceStack();
            for (String s : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false"}) l.getServer().getCommands().performPrefixedCommand(run, s);
            l.setDayTime(3000);
            RealmView.show(0);
            TransitTest.report(l);
        });
        step(60, null, l -> {
            PhotoTour.patience = 13;
            inn = TransitTest.inn(l);
            if (inn != null) PhotoTour.camera(l, inn[0], inn[1], inn[2], new Vec3(inn[3], inn[4], inn[5]));
        });
        step(60, "a0 gran ruta", null);
        step(40, "a1 venta", l -> {
            if (inn != null) PhotoTour.camera(l, inn[6] - 16, height(l, inn[6] - 16, inn[7] - 16) + 20, inn[7] - 16, new Vec3(inn[6] + 6, inn[4] + 2, inn[7] + 6));
        });
        // La gente de paso
        step(70, null, l -> {
            PhotoTour.patience = 0;
            if (inn == null) return;
            PhotoTour.camera(l, inn[0], inn[1] - 3, inn[2], new Vec3(inn[3], inn[4], inn[5]));
            TransitTest.convoys(l, inn[3], inn[5]);
        });
        step(5, "a2 caravana", null);
        step(60, "a3 caravana", null);
        step(60, "a4 comitiva", null);
        step(5, null, TransitTest::moved);
        step(5, null, TransitTest::finish);
        step(80, "a5 carretera gastada", l -> {
            if (inn == null) return;
            PhotoTour.camera(l, inn[0], inn[1] - 2, inn[2], new Vec3(inn[3], inn[4], inn[5]));
            TransitTest.wear(l, inn[3], inn[5]);
        });
        trip("b", 0, 130);
        trip("c", 1, 260);
        trip("d", 2, 260);
        step(5, null, l -> TransitTest.blocked(l, PhotoTour.player(l)));
        step(5, null, TransitTest::old);
        map();
    }

    private static void map() {
        if (!ModList.get().isLoaded("xaeroworldmap")) return;
        step(300, "e0 minimapa", l -> {
            client(() -> Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON));
            if (inn != null) PhotoTour.camera(l, inn[0], inn[1] + 20, inn[2], new Vec3(inn[3], inn[4], inn[5]));
        });
        step(500, "e1 mapa", l -> client(() -> {
            PhotoTour.screens = true;
            for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals("gui.xaero_open_map")) KeyMapping.click(k.getKey());
        }));
        for (int n = 0; n < 3; n++) step(n == 0 ? 300 : 700, "e" + (2 + n) + " mapa de lejos", l -> client(() -> {
            var screen = Minecraft.getInstance().screen;
            if (screen != null) for (int i = 0; i < 6; i++) screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, -1);
        }));
        step(20, null, l -> client(() -> {
            PhotoTour.screens = false;
            Minecraft.getInstance().setScreen(null);
        }));
    }
}
