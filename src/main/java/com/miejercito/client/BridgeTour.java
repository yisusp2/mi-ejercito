package com.miejercito.client;

import com.miejercito.Roads;
import com.miejercito.mundo.Spans;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Visita a los puentes especiales de las carreteras: comprueba que se cruzan andando y los retrata. Solo para las pruebas del repositorio. */
final class BridgeTour {
    private BridgeTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static Spans.Span[] spans;
    private static Spans.Span now;

    private static void step(int wait, String photo, java.util.function.Consumer<ServerLevel> what) { PhotoTour.step(wait, l -> { if (now != null) what.accept(l); }, photo); }

    /** Camara en coordenadas del puente (a lo largo desde el centro, a un lado, sobre el tablero), y lo mismo para lo que mira. */
    private static void camera(ServerLevel l, double t, double side, double up, double t2, double side2, double up2) {
        double n = Math.hypot(now.bx() - now.ax(), now.bz() - now.az()), ux = (now.bx() - now.ax()) / n, uz = (now.bz() - now.az()) / n,
                x = (now.ax() + now.bx()) / 2 + 0.5, z = (now.az() + now.bz()) / 2 + 0.5;
        PhotoTour.camera(l, x + ux * t - uz * side, now.y() + up, z + uz * t + ux * side, new Vec3(x + ux * t2 - uz * side2, now.y() + up2, z + uz * t2 + ux * side2));
    }

    /** Anda por el centro de punta a punta y un poco mas: suelo entero, sin escalones de un bloque y con sitio para la cabeza. */
    private static void walk(ServerLevel l, String name) {
        int length = now.length();
        double last = Double.NaN, worst = 0;
        int holes = 0, low = 0, lamps = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int t = -6; t <= length + 6; t++) {
            int x = (int) Math.round(now.ax() + (now.bx() - now.ax()) * t / length), z = (int) Math.round(now.az() + (now.bz() - now.az()) * t / length);
            double floor = Double.NaN;
            for (int y = (int) now.y() + 9; y > now.y() - 7; y--) {
                var shape = l.getBlockState(p.set(x, y, z)).getCollisionShape(l, p);
                if (shape.isEmpty() || y > now.y() + 4 && now.timber()) continue;
                floor = y + shape.max(net.minecraft.core.Direction.Axis.Y);
                break;
            }
            if (Double.isNaN(floor)) holes++;
            else {
                if (!Double.isNaN(last)) worst = Math.max(worst, Math.abs(floor - last));
                for (int up = 1; up <= 2; up++) if (!l.getBlockState(p.set(x, (int) Math.ceil(floor) + up - 1, z)).getCollisionShape(l, p).isEmpty()) low++;
            }
            last = floor;
            for (int a = -5; a <= 5; a++) for (int y = -6; y < 16; y++) if (l.getBlockState(p.set(now.bx() != now.ax() ? x : x + a, (int) now.y() + y, now.bx() != now.ax() ? z + a : z)).is(net.minecraft.world.level.block.Blocks.LANTERN)) lamps++;
        }
        boolean good = holes == 0 && low == 0 && worst <= 0.6 && lamps > 3;
        LOG.info("PUENTES {} {}: {} de largo, huecos {}, mayor escalon {}, estorbos {}, faroles {}; {}", good ? "bien" : "FALLO", name, length, holes, worst, low, lamps, now);
    }

    static void plan() {
        PhotoTour.step(20, l -> {
            var run = l.getServer().createCommandSourceStack();
            for (String s : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false"}) l.getServer().getCommands().performPrefixedCommand(run, s);
            l.setDayTime(2500);
            spans = Roads.showy(l, new ChunkPos(0, 0));
            for (int i = 0; i < 2; i++) if (spans[i] == null) LOG.info("PUENTES FALLO no hay ninguno {}", i == 0 ? "florido" : "de madera");
        }, null);
        for (int i = 0; i < 2; i++) {
            int n = i;
            String name = i == 0 ? "florido" : "de madera";
            PhotoTour.step(1300, l -> {
                now = spans[n];
                if (now != null) camera(l, 0, 0, 30, 20, 0, 0);
            }, null);
            step(10, null, l -> walk(l, name));
            step(120, n + "0 " + name, l -> camera(l, -now.length() * 0.45, -now.length() * 0.5 - 7, now.length() * 0.15 + 6, 0, 0, 1));
            step(60, n + "1 entrada", l -> camera(l, -now.length() / 2.0 - 6, 0, 4.2, now.length() / 2.0, 0.3, 3));
            step(60, n + "2 de frente", l -> camera(l, 0, now.length() * 0.6 + 8, 2, 0, 0, 2));
            step(60, n + "3 de cerca", l -> camera(l, -now.length() * 0.3, -13, 5, now.length() * 0.12, 0, 0));
            step(60, n + "4 desde abajo", l -> camera(l, -now.length() * 0.12, 11, n == 0 ? -1.5 : -14, now.length() * 0.1, 0, 1));
            step(60, n + "5 al anochecer", l -> {
                l.setDayTime(13200);
                camera(l, now.length() * 0.35, -now.length() * 0.3 - 9, 8, 0, 0, 1);
            });
            step(5, null, l -> l.setDayTime(2500));
        }
    }
}
