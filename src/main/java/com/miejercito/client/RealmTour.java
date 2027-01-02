package com.miejercito.client;

import com.miejercito.*;
import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.urbe.District;
import com.miejercito.mundo.urbe.Town;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Visita a los reinos: ciudades de distinta raza y tamano, palacio, cielo, guerra y mapas. Solo para las pruebas del repositorio. */
final class RealmTour {
    private RealmTour() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static WorldAtlas atlas;
    private static Town town;

    private static void step(int wait, String photo, Consumer<ServerLevel> what) { PhotoTour.step(wait, what, photo); }

    private static double ground(double x, double z) { return town.s.sky ? town.ground.height((int) x, (int) z) : Math.max(atlas.geography.column((int) x, (int) z).ground(), atlas.geography.column((int) x, (int) z).top()); }

    /** Camara en bloques desde el centro de la ciudad; las alturas, sobre el suelo de cada sitio. */
    private static void look(ServerLevel l, double x, double z, double up, double x2, double z2, double up2) {
        double a = town.x + x + 0.5, b = town.z + z + 0.5, c = town.x + x2 + 0.5, d = town.z + z2 + 0.5;
        PhotoTour.camera(l, a, ground(a, b) + up, b, new Vec3(c, ground(c, d) + up2, d));
    }

    private static int above(BlockPos at, int dx, int dz) { return Math.max(at.getY(), atlas.geography.column(at.getX() + dx, at.getZ() + dz).ground()); }

    private static Settlement pick(Continent c, java.util.function.Predicate<Settlement> test, Comparator<Settlement> order) {
        return c.settlements.stream().filter(s -> s.parent < 0 && s.realm >= 0 && test.test(s)).max(order).orElse(null);
    }

    private static void visit(String name, Function<Continent, Settlement> which) {
        step(700, null, l -> {
            Settlement s = which.apply(atlas.atlas.continentAt(0, 0));
            if (s == null) {
                LOG.info("REINOS no hay {}", name);
                return;
            }
            town = atlas.town(s);
            LOG.info("REINOS {}: {} {} de {} en {},{} ext {} casas a la vista {} obras {} torres", name, s.name, s.describe(), Peoples.NAMES[s.people()], s.x, s.z, s.extent, town.works.size(), town.towersCount());
            look(l, -Math.min(110, town.dense * 0.7), -Math.min(150, town.dense), 62, 0, 0, 4);
        });
    }

    /** En coordenadas de un edificio: a lo largo de la fachada, hacia dentro y de alto. */
    private static void inside(ServerLevel l, String type, double x, double z, double up, double x2, double z2, double up2) {
        for (Town.Building b : town.works) if (b.lot().type().equals(type)) {
            shoot(l, b, x, z, up, x2, z2, up2);
            return;
        }
        LOG.info("REINOS sin {}", type);
    }

    private static void shoot(ServerLevel l, Town.Building b, double x, double z, double up, double x2, double z2, double up2) {
        double[] p = turn(b.lot(), x, z), q = turn(b.lot(), x2, z2);
        PhotoTour.camera(l, p[0], b.y() + up, p[1], new Vec3(q[0], b.y() + up2, q[1]));
    }

    private static double[] turn(CityPlan.Lot l, double x, double z) {
        return switch (l.side()) {
            case 1 -> new double[] {l.x() + l.d() - z, l.z() + x};
            case 2 -> new double[] {l.x() + l.w() - x, l.z() + l.d() - z};
            case 3 -> new double[] {l.x() + z, l.z() + l.w() - x};
            default -> new double[] {l.x() + x, l.z() + z};
        };
    }

    static void plan() {
        PhotoTour.step(20, l -> {
            var run = l.getServer().createCommandSourceStack();
            for (String s : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false"}) l.getServer().getCommands().performPrefixedCommand(run, s);
            l.setDayTime(3000);
            atlas = WorldAtlas.of(l);
            RealmView.show(0);
            PhotoTour.patience = 15;
            LOG.info("REINOS {}", RealmTest.report(l));
        }, null);
        visit("capital", c -> pick(c, s -> s.extent > 1400 && s.coastal, Comparator.comparingInt(s -> s.extent)));
        step(260, "a0 capital", l -> look(l, -110, -235, 95, 0, -20, 0));
        step(40, "a1 plaza", l -> {
            int[] p = town.plaza(0);
            if (p != null) look(l, p[0] - town.x - p[2] - 3, p[1] - town.z - p[2] - 3, 7, p[0] - town.x + 4, p[1] - town.z + 4, 1);
        });
        step(300, "a2 palacio", l -> inside(l, "palacio", 20, -34, 24, 46, 30, 8));
        step(40, "a3 trono", l -> inside(l, "palacio", 44.5, 55, 5, 44.5, 75, 5));
        step(40, "a4 banquete", l -> inside(l, "palacio", 20, 30, 5, 30, 46, 2));
        step(300, "a5 puerta de la muralla", l -> look(l, 5, -town.dense - 46, 12, 0, -town.dense, 9));
        step(60, "a6 calle", l -> look(l, 3, -town.dense + 60, 2.6, 0, -town.dense + 130, 3));
        step(300, "a7 huertas", l -> look(l, -town.radius * 0.8, -town.dense * 0.3, 34, -town.radius * 0.8 - 110, -town.dense * 0.3 + 60, 0));
        step(30, "b0 casa por dentro", l -> {
            for (Town.Building b : town.houses(town.x, town.z - town.dense + 90, 60)) if (b.spec().rank() == 2 && b.spec().use().equals("casa")) {
                shoot(l, b, b.lot().w() / 2.0, 3.2, 3.2, b.lot().w() / 2.0 + 1, 12, 1.5);
                return;
            }
        });
        visit("villa de otra raza", c -> pick(c, s -> s.extent > 600 && s.people() == Peoples.DWARF, Comparator.comparingInt(s -> s.extent)));
        step(200, "b1 enanos", l -> look(l, -130, -190, 70, 0, -20, 0));
        visit("ciudad de gatos", c -> pick(c, s -> s.extent > 600 && s.people() == Peoples.CAT, Comparator.comparingInt(s -> s.extent)));
        step(200, "b2 gente gato", l -> look(l, -130, -200, 70, 0, -20, 0));
        visit("aldea", c -> pick(c, s -> s.extent < 240 && s.kind == Settlement.Kind.FARMING, Comparator.comparingInt(s -> s.wealth)));
        step(120, "b3 aldea", l -> look(l, -80, -95, 42, 0, 0, 0));
        visit("sierra", c -> pick(c, s -> s.reach == 0 && s.extent > 350 && !s.coastal, Comparator.comparingInt(s -> s.extent)));
        step(160, "b4 villa en ladera", l -> look(l, -90, -130, 60, 0, 0, 0));
        // El cielo
        step(900, null, l -> {
            Continent sky = atlas.atlas.heaven(0, 0);
            town = atlas.town(sky.settlements.get(sky.realms.get(0).capital));
            LOG.info("REINOS cielo {}: {} islas, {} puentes, capital {} en {},{},{}", sky.name, sky.heaven.isles.size(), sky.heaven.spans.size(), town.s.name, town.x, town.s.y, town.z);
            look(l, -150, -190, 70, 0, 0, 0);
        });
        step(400, "c0 reino celeste", l -> look(l, -190, -230, 90, 0, 0, -10));
        step(200, "c1 desde abajo", l -> PhotoTour.camera(l, town.x - 170, town.s.y - 70, town.z - 190, new Vec3(town.x, town.s.y - 10, town.z)));
        step(160, "c2 puente", l -> {
            Heaven.Span s = atlas.atlas.heaven(0, 0).heaven.spans.stream().filter(q -> q.half() == 4).min(Comparator.comparingDouble(q -> Math.hypot(q.ax() - town.x, q.az() - town.z))).orElse(null);
            if (s == null) return;
            double ux = s.bx() - s.ax(), uz = s.bz() - s.az(), n = Math.hypot(ux, uz);
            PhotoTour.camera(l, s.ax() - ux / n * 7 - uz / n * 5, s.ay() + 7, s.az() - uz / n * 7 + ux / n * 5, new Vec3(s.bx(), s.by() + 4, s.bz()));
        });
        step(40, "c3 paso celestial", l -> inside(l, "portal", 2, -5, 5, 5.5, 5, 4));
        step(100, null, l -> RealmTest.gate(l, atlas, town.s));
        // La guerra
        step(500, null, l -> {
            BlockPos at = RealmTest.front(l, atlas);
            if (at != null) PhotoTour.camera(l, at.getX() - 30, above(at, -30, -30) + 18, at.getZ() - 30, Vec3.atCenterOf(at));
        });
        step(30, null, l -> RealmTest.war(l, atlas));
        step(60, "d0 campamento", l -> {
            BlockPos at = RealmTest.camp;
            if (at != null) PhotoTour.camera(l, at.getX() + 4, above(at, 4, -20) + 14, at.getZ() - 20, Vec3.atCenterOf(at));
        });
        step(50, "d1 escaramuza", l -> {
            BlockPos at = RealmTest.field;
            if (at != null) PhotoTour.camera(l, at.getX() - 15, above(at, -15, -15) + 7, at.getZ() - 15, Vec3.atCenterOf(at));
        });
        step(200, "d2 combate", l -> {
            PhotoTour.gui = true;
            RealmView.show(2);
        });
        step(5, null, l -> RealmTest.clash(l));
        XaeroTour.plan();
        step(5, null, l -> RealmTest.spawns(l, atlas));
        step(60, null, l -> RealmTest.keep(l));
    }
}
