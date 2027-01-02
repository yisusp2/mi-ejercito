package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.RoadPlan;
import com.miejercito.mundo.Walls;
import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.terreno.Geography;
import com.miejercito.mundo.terreno.Survey;
import com.miejercito.mundo.urbe.District;
import com.miejercito.mundo.urbe.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** El atlas de este mundo y las poblaciones que salen de el. Todo lo que es geografia politica pasa por aqui. */
public final class WorldAtlas {
    private static final ConcurrentHashMap<Geography, WorldAtlas> KNOWN = new ConcurrentHashMap<>();

    public final Atlas atlas;
    public final Geography geography;
    private final ConcurrentHashMap<String, Town> towns = new ConcurrentHashMap<>();
    private volatile Structure.GenerationContext roads;

    private final Ways ways;

    private WorldAtlas(Geography geography, boolean woven) {
        this.geography = geography;
        atlas = new Atlas(new Survey(geography));
        ways = new Ways(this, woven);
    }

    /** El atlas de ese generador, o null si el mundo es anterior o no usa el terreno del mod. */
    @Nullable
    public static WorldAtlas of(ChunkGenerator generator) {
        if (!(generator instanceof TerrainGenerator terrain) || !terrain.political) return null;
        Geography geography = terrain.geography();
        WorldAtlas known = KNOWN.get(geography);
        return known != null ? known : KNOWN.computeIfAbsent(geography, g -> new WorldAtlas(g, terrain.woven));
    }

    @Nullable
    public static WorldAtlas of(Level level) {
        return level instanceof ServerLevel server && level.dimension() == Level.OVERWORLD ? of(server.getChunkSource().getGenerator()) : null;
    }

    static void forget() { KNOWN.clear(); }

    /** La red de carreteras, mares y cielos de este mundo. */
    public Ways ways() { return ways; }

    Structure.GenerationContext context() { return roads; }

    /** Hace falta el contexto del generador para saber por donde pasan las carreteras: antes de eso no se traza ninguna poblacion. */
    void meet(Structure.GenerationContext context) { if (roads == null) roads = context; }

    void meet(ServerLevel level) { if (roads == null) roads = KingdomStructure.context(level, new ChunkPos(0, 0)); }

    // ---------- Poblaciones ----------

    private static String key(Settlement s) { return s.si + ":" + s.sj + (s.sky ? "c" : ""); }

    public Town town(Settlement s) {
        Town known = towns.get(key(s));
        if (known != null) return known;
        if (towns.size() > 160) towns.clear();
        // Los pasos al cielo se reparten al levantar cada cielo: antes hay que conocer los de alrededor
        int ci = (int) Math.round(s.x / atlas.land.cell()), cj = (int) Math.round(s.z / atlas.land.cell());
        for (int i = ci - 1; i <= ci + 1; i++) for (int j = cj - 1; j <= cj + 1; j++) atlas.heaven(i, j);
        return towns.computeIfAbsent(key(s), k -> new Town(s, geography.worldSeed, ground(s)));
    }

    private Town.Ground ground(Settlement s) {
        if (s.sky) {
            Heaven h = atlas.sky(s.x, s.z).heaven;
            return new Town.Ground() {
                @Override
                public int height(int x, int z) {
                    Heaven.Column c = h.at(x, z);
                    return c == null ? s.y : c.top();
                }

                @Override
                public int water(int x, int z) { return -999; }

                @Override
                public boolean docks() { return ways.woven; }

                @Override
                public boolean busy(int x, int z) {
                    Heaven.Column c = h.at(x, z);
                    return c == null || c.edge() > 0.94 || h.bridge(x, z) != null;
                }
            };
        }
        // Las vecinas con las que puede tocarse: cada una manda en lo que le queda mas cerca
        List<Settlement> others = new ArrayList<>();
        for (Settlement o : atlas.near(s.x, s.z, s.radius() + 90)) if (!(o.si == s.si && o.sj == s.sj) && o.parent < 0) others.add(o);
        return new Town.Ground() {
            @Override
            public int height(int x, int z) { return geography.column(x, z).ground(); }

            @Override
            public boolean docks() { return ways.woven; }

            @Override
            public int water(int x, int z) {
                Geography.Column c = geography.column(x, z);
                return c.wet() ? c.top() : -999;
            }

            @Override
            public boolean busy(int x, int z) {
                if (!others.isEmpty()) {
                    double mine = Math.hypot(x - s.x, z - s.z) - s.radius();
                    if (mine > -60) for (Settlement o : others) if (Math.hypot(x - o.x, z - o.z) - o.radius() < mine) return true;
                }
                return roads != null && Roads.corridor(roads, x, z);
            }
        };
    }

    /** Las poblaciones que llegan a ese chunk, de mayor a menor. */
    List<Town> townsNear(int x, int z, int margin) {
        List<Town> found = new ArrayList<>();
        for (Settlement s : atlas.near(x, z, margin + 50)) if (s.parent < 0) found.add(town(s));
        found.sort(Comparator.comparingInt((Town t) -> -t.s.extent).thenComparingInt(t -> t.x).thenComparingInt(t -> t.z));
        return found;
    }

    List<Town> skyTowns(Continent sky, int x, int z) {
        List<Town> found = new ArrayList<>();
        for (Settlement s : sky.settlements) if (Math.abs(s.x - x) < s.radius() * 1.35 + 20 && Math.abs(s.z - z) < s.radius() * 1.35 + 20) found.add(town(s));
        return found;
    }

    /** La poblacion a la que pertenece el arco que hay en ese bloque. */
    @Nullable
    Settlement gateAt(BlockPos pos) {
        Continent sky = atlas.sky(pos.getX(), pos.getZ());
        if (sky != null && pos.getY() > 290) {
            for (Settlement s : sky.settlements) if (s.gate != null && Math.hypot(s.x - pos.getX(), s.z - pos.getZ()) < s.radius() * 1.3) return s;
            return null;
        }
        Settlement best = null;
        double near = 1e9;
        for (Settlement s : atlas.near(pos.getX(), pos.getZ(), 20)) {
            double d = Math.hypot(s.x - pos.getX(), s.z - pos.getZ());
            if (s.gate == null || d >= near) continue;
            near = d;
            best = s;
        }
        return best;
    }

    /** Adonde se sale al cruzar el paso de esa poblacion: delante del arco de la de destino. */
    @Nullable
    public BlockPos exit(Settlement s) {
        if (s.gate == null) return null;
        Town t = town(s.gate);
        for (Town.Building b : t.works) {
            if (!b.lot().type().equals("portal")) continue;
            int[] at = CityPlan.turn(b.lot(), 5, 2);
            return new BlockPos(at[0], b.y() + 2, at[1]);
        }
        return null;
    }

    /** Si cerca de ahi hay calles. No levanta el trazado: basta con las distancias. */
    public boolean urban(int x, int z, int margin) {
        for (Settlement s : atlas.near(x, z, margin)) {
            if (s.parent >= 0) continue;
            double core = s.reach > 0 ? Town.coreSize(s).radius + 10 : 50;
            if (Math.hypot(s.x - x, s.z - z) < Math.max(s.dense() * 1.15, core) + margin) return true;
        }
        return false;
    }

    private final java.util.Set<Long> warming = ConcurrentHashMap.newKeySet();

    /** Si ya se conocen los continentes de alrededor. Si no, los levanta aparte, sin parar el juego, y de momento dice que no. */
    public boolean warm(int x, int z) {
        boolean ready = true;
        for (int k = 0; k < 4 && ready; k++) ready = atlas.ready(x + (k % 2 * 2 - 1) * 3100, z + (k / 2 * 2 - 1) * 3100);
        long key = (long) (x >> 9) << 32 | (z >> 9) & 0xffffffffL;
        if (!ready && warming.add(key)) net.minecraft.Util.backgroundExecutor().execute(() -> {
            try {
                atlas.near(x, z, 200);
            } finally {
                warming.remove(key);
            }
        });
        return ready;
    }

    /** Si hay una poblacion, con sus huertas, a menos de esa distancia. */
    public boolean settled(double x, double z, int margin) {
        for (Settlement s : atlas.near((int) x, (int) z, margin)) if (Math.hypot(s.x - x, s.z - z) < s.radius() + margin) return true;
        return false;
    }

    /** La poblacion en la que esta un punto, o null. */
    @Nullable
    public Settlement settlementAt(int x, int z) {
        Settlement best = null;
        double near = 0;
        for (Settlement s : atlas.near(x, z, 10)) {
            if (s.parent >= 0) continue;
            double d = Math.hypot(s.x - x, s.z - z) - s.radius();
            if (d < near) {
                near = d;
                best = s;
            }
        }
        return best;
    }

    /** Las ciudades a las que llegan carreteras en un cuadro de la malla, la mayor primero. */
    List<RoadPlan.City> cities(int i0, int j0, int span) {
        List<Settlement> found = new ArrayList<>();
        int cell = Geography.CITY_SPACING * 16;
        // Las que no estan en un llano preparado tampoco tienen casilla en la geografia: se buscan por zona
        java.util.Set<Settlement> seen = new java.util.LinkedHashSet<>();
        for (int a = 0; a <= 2; a++) for (int b = 0; b <= 2; b++) seen.addAll(atlas.continentAt(i0 * cell + a * span * cell / 2, j0 * cell + b * span * cell / 2).settlements);
        for (Settlement s : seen) if (s.si >= i0 && s.sj >= j0 && s.si < i0 + span && s.sj < j0 + span && s.parent < 0 && s.realm >= 0) found.add(s);
        found.sort(Comparator.comparingInt((Settlement s) -> -s.extent).thenComparingInt(s -> s.si).thenComparingInt(s -> s.sj));
        List<RoadPlan.City> out = new ArrayList<>();
        for (Settlement s : found) {
            CityPlan.Size size = Town.coreSize(s);
            out.add(s.reach > 0 ? new RoadPlan.City(s.x, s.y, s.z, size.radius, Walls.MARGIN) : new RoadPlan.City(s.x, geography.column(s.x, s.z).ground(), s.z, 10, 2));
        }
        return out;
    }

    /** La ciudad vieja de una casilla, con todo lo que necesita para levantarse; null si ahi no toca ninguna. */
    @Nullable
    CompoundTag oldTown(int si, int sj, int x, int z) {
        Settlement s = atlas.settlement(si, sj);
        if (s == null || s.x != x || s.z != z || s.parent >= 0 || s.realm < 0 || s.reach == 0) return null;
        CompoundTag info = origin(s);
        info.putInt("Style", s.style);
        info.putInt("Place", s.setting);
        info.putInt("Culture", s.people());
        info.putLong("Seed", s.style * 31L + geography.worldSeed);
        info.putBoolean("Courtless", town(s).works.stream().anyMatch(b -> b.lot().type().equals("palacio")));
        return info;
    }

    // ---------- Gente ----------

    /** De donde es un habitante de esa poblacion: reino, casa, ciudad y mezcla de pueblos. */
    CompoundTag origin(Settlement s) {
        Continent c = continent(s);
        Realm r = c.realms.get(s.realm);
        Domain d = c.domains.get(s.domain);
        House royal = c.houses.get(r.house), house = c.houses.get(d.house);
        CompoundTag info = new CompoundTag();
        info.putUUID("Nation", r.uuid());
        info.putString("NationName", r.name);
        info.putString("House", royal.name);
        info.putInt("Race", r.percent[r.people()] >= 90 ? r.people() : -1);
        info.putInt("Crown", r.rulerRace);
        info.putString("CrownHead", royal.head);
        info.putBoolean("CrownLady", royal.female);
        info.putBoolean("Empire", r.empire);
        info.putString("LordHouse", house.name);
        info.putString("LordHead", house.head);
        info.putBoolean("LordLady", house.female);
        info.putInt("LordRace", house.race);
        info.putString("LordTitle", d.title.name());
        info.putIntArray("Races", s.percent);
        info.putString("City", s.name);
        info.putInt("Size", s.reach > 0 ? Town.coreSize(s).ordinal() : 0);
        info.putBoolean("Seat", r.capital == s.index);
        info.putLong("Center", new BlockPos(s.x, s.reach > 0 || s.sky ? s.y : geography.column(s.x, s.z).ground(), s.z).asLong());
        return info;
    }

    CompoundTag origin(Settlement s, District d) {
        CompoundTag info = origin(s);
        info.putIntArray("Races", d.percent);
        info.putInt("Wealth", d.wealth);
        return info;
    }

    public Continent continent(Settlement s) { return s.sky ? atlas.sky(s.x, s.z) : atlas.continentAt(s.x, s.z); }
}
