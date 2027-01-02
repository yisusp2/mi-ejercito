package com.miejercito;

import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.urbe.Town;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

import java.util.List;

/** Comprobaciones de los reinos dentro del juego. Las lanza la prueba del repositorio y tambien una orden de operador. */
public final class RealmTest {
    private RealmTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    public static BlockPos camp, field;
    private static Politics.War war;

    public static String report(ServerLevel level) {
        WorldAtlas atlas = WorldAtlas.of(level);
        if (atlas == null) return "este mundo no tiene atlas";
        Continent c = atlas.atlas.continentAt(0, 0);
        Politics p = Realms.politics(level.getServer());
        long n = Math.max(1, Towns.CHUNKS.get());
        return String.format("%s: %d reinos, %d dominios, %d casas, %d regiones, %d poblaciones; dia %d, %d tratos, %d guerras; chunks de poblacion %d, media %.1f ms, el peor %.0f ms, vecinos %d",
                c.name, c.realms.size(), c.domains.size(), c.houses.size(), c.regions.size(), c.settlements.size(), p.day, p.bonds.size(), p.wars.size(), Towns.CHUNKS.get(), Towns.NANOS.get() / 1e6 / n,
                Towns.SLOWEST.get() / 1e6, Towns.PEOPLE.get());
    }

    /** Un animal cruza el arco del cielo y tiene que salir junto al de la tierra. */
    public static void gate(ServerLevel level, WorldAtlas atlas, Settlement s) {
        Town.Building b = atlas.town(s).works.stream().filter(w -> w.lot().type().equals("portal")).findFirst().orElse(null);
        BlockPos out = atlas.exit(s);
        if (b == null || out == null) {
            LOG.info("REINOS FALLO la capital del cielo no tiene paso");
            return;
        }
        int[] at = com.miejercito.mundo.CityPlan.turn(b.lot(), 5, 5);
        BlockPos gate = new BlockPos(at[0], b.y() + 3, at[1]);
        boolean there = level.getBlockState(gate).is(ModBlocks.GATE.get());
        Entity pig = EntityType.PIG.create(level);
        pig.moveTo(gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5);
        level.addFreshEntity(pig);
        level.getBlockState(gate).entityInside(level, gate, pig);
        boolean down = pig.blockPosition().closerThan(out, 4);
        BlockPos twin = null;
        level.getChunk(out);
        for (BlockPos q : BlockPos.betweenClosed(out.offset(-6, -3, -6), out.offset(6, 6, 6))) if (level.getBlockState(q).is(ModBlocks.GATE.get())) twin = q.immutable();
        LOG.info("REINOS {} paso celestial: arco {}, sale en {} ({}), arco gemelo {}", there && down && twin != null ? "bien" : "FALLO", there, pig.blockPosition().toShortString(), s.gate.name, twin);
        pig.discard();
    }

    /** Un sitio de frontera entre dos reinos del continente, para montar alli una guerra. */
    public static BlockPos front(ServerLevel level, WorldAtlas atlas) {
        Continent c = atlas.atlas.continentAt(0, 0);
        Politics p = Realms.politics(level.getServer());
        p.activate(c);
        for (Domain d : c.domains) {
            if (!d.border) continue;
            for (int o : p.borders(c).getOrDefault(d.index, java.util.Set.of())) {
                String a = p.owner(c, d.index), b = p.owner(c, o);
                if (a.equals(b)) continue;
                war = p.provoke(a, b, "una prueba", c, d.index);
                Settlement s = c.settlements.get(d.settlement);
                Settlement t = c.settlements.get(c.domains.get(o).settlement);
                double n = Math.hypot(t.x - s.x, t.z - s.z), r = s.radius() + 90;
                int x = s.x + (int) ((t.x - s.x) / n * r), z = s.z + (int) ((t.z - s.z) / n * r);
                if (atlas.geography.column(x, z).wet() || atlas.urban(x, z, 40)) continue;
                LOG.info("REINOS guerra de {} contra {} en {} {}", p.name(a), p.name(b), x, z);
                return new BlockPos(x, atlas.geography.column(x, z).ground() + 1, z);
            }
        }
        LOG.info("REINOS FALLO no hay fronteras");
        return null;
    }

    public static void war(ServerLevel level, WorldAtlas atlas) {
        Politics p = Realms.politics(level.getServer());
        BlockPos at = level.players().isEmpty() ? null : level.players().get(0).blockPosition();
        if (war == null || at == null) return;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() + 30, at.getZ() + 30);
        camp = new BlockPos(at.getX() + 40, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() + 40, at.getZ() + 40), at.getZ() + 40);
        Fronts.pitch(level, atlas, p, camp, war.attacker, war.front.isEmpty() ? "prueba" : war.front, war.id);
        field = new BlockPos(at.getX() + 5, y, at.getZ() + 48);
        Fronts.clash(level, atlas, p, war, field, 7);
        long soldiers = level.getEntitiesOfClass(SoldierEntity.class, new net.minecraft.world.phys.AABB(at).inflate(140)).size();
        LOG.info("REINOS {} guerra: campamento en {}, {} soldados, estado {}", soldiers >= 12 ? "bien" : "FALLO", camp.toShortString(), soldiers, p.state(war.attacker, war.defender));
    }

    /** Los de un bando y otro se han visto y se han pegado. */
    public static void clash(ServerLevel level) {
        int fighters = 0, hurt = 0;
        if (field != null) for (SoldierEntity s : level.getEntitiesOfClass(SoldierEntity.class, new net.minecraft.world.phys.AABB(field).inflate(60))) {
            if (s.getTarget() instanceof SoldierEntity) fighters++;
            if (s.getHealth() < s.getMaxHealth()) hurt++;
        }
        LOG.info("REINOS {} escaramuza: {} con enemigo a la vista, {} heridos", fighters + hurt > 0 ? "bien" : "FALLO", fighters, hurt);
    }

    /** Cuantas apariciones salen adelante en una tierra tranquila y en una mala, preguntando a los mismos avisos que usa el juego. */
    public static void spawns(ServerLevel level, WorldAtlas atlas) {
        Continent c = atlas.atlas.continentAt(0, 0);
        int[] result = new int[11], seen = new int[11];
        for (Region g : c.regions) {
            if (g.env.water() || g.sectors < 4 || atlas.urban(g.x, g.z, 20)) continue;
            BlockPos at = new BlockPos(g.x, atlas.geography.column(g.x, g.z).ground() + 1, g.z);
            int danger = Danger.at(level, at);
            if (seen[danger] >= 400) continue;
            Zombie z = EntityType.ZOMBIE.create(level);
            z.moveTo(at.getX(), at.getY(), at.getZ());
            for (int n = 0; n < 100; n++) {
                seen[danger]++;
                var e = new net.minecraftforge.event.entity.living.MobSpawnEvent.PositionCheck(z, level, MobSpawnType.NATURAL, null);
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
                if (e.getResult() != net.minecraftforge.eventbus.api.Event.Result.DENY) result[danger]++;
            }
        }
        StringBuilder out = new StringBuilder();
        for (int d = 1; d <= 10; d++) if (seen[d] > 0) out.append(d).append(": ").append(result[d] * 100 / seen[d]).append("%  ");
        LOG.info("REINOS apariciones segun el peligro: {}", out);
    }

    /** Lo guardado se recupera igual, y lo dicho de un lugar no cambia al volver a preguntarlo. */
    public static void keep(ServerLevel level) {
        WorldAtlas atlas = WorldAtlas.of(level);
        Politics p = Realms.politics(level.getServer()), q = new Politics(atlas.atlas);
        List<String> lines = p.dump();
        q.restore(lines);
        LOG.info("REINOS {} guardado: {} lineas; {}", q.dump().equals(lines) ? "bien" : "FALLO", lines.size(), report(level));
        BlockPos at = level.players().get(0).blockPosition();
        RealmNet.Zone z = Realms.zone(atlas, p, level, at);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i + 1 < z.lines().size(); i += 2) out.append(z.lines().get(i)).append(": ").append(z.lines().get(i + 1)).append(" | ");
        LOG.info("REINOS ficha {}", out);
    }
}
