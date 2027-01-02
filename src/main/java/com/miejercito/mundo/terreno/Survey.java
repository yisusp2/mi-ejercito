package com.miejercito.mundo.terreno;

import com.miejercito.mundo.atlas.Land;

import static com.miejercito.mundo.terreno.Noise.*;

/**
 * La geografia vista de lejos, para el atlas. Usa las mismas formulas que el generador (con la misma semilla
 * salen los mismos continentes, montanas y rios), pero sin el detalle que solo hace falta para poner bloques.
 */
public class Survey implements Land {
    protected final Geography geography;
    private final int seed;
    private final Continents continents;
    private final Climate climate;
    private final Relief relief;
    private final Rivers rivers;

    public Survey(Geography geography) {
        this.geography = geography;
        long s = geography.worldSeed, h = (s ^ s >>> 32) * 0x9E3779B97F4A7C15L;
        seed = (int) (h ^ h >>> 32);
        continents = new Continents(geography.config, seed);
        climate = new Climate(seed, geography.config);
        relief = new Relief(geography.config, seed, continents, climate);
        rivers = new Rivers(seed, new Drainage(seed, relief));
    }

    @Override
    public long seed() { return geography.worldSeed; }

    @Override
    public Spot spot(int x, int z) {
        Continents.Macro m = new Continents.Macro();
        double height = relief.base(x, z, m);
        boolean river = false, lake = false;
        if (m.c > 0) {
            Rivers.Cut cut = new Rivers.Cut();
            rivers.cut(x, z, height, 0, 9999, m.c, false, cut);
            river = cut.shore < 60;
            lake = river && cut.wide > 52;
        }
        return new Spot(m.c * 0.6, height, Math.max(m.mountain + 2 * m.cone, m.titan * 260), river, lake, m.abyss);
    }

    @Override
    public Kind kind(int x, int z) {
        Continents.Macro m = new Continents.Macro();
        double height = relief.base(x, z, m), heat = climate.heat(x, z) - Math.max(0, height - 112) / 330, rain = climate.rain(x, z);
        if (m.titan > 0.3) return Kind.TITANS;
        if (m.cone > 22) return Kind.VOLCANO;
        if (m.mountain > 85) return Kind.MOUNTAINS;
        if (heat < -0.42) return rain > 0 ? Kind.TAIGA : Kind.TUNDRA;
        if (Climate.arid(heat, rain) > 0.4) return relief.mesaAt(x, z) != null || wave(seed + 77, x, z, 2600) > 0.22 ? Kind.BADLANDS : Kind.DESERT;
        if (heat > 0.2 && rain > 0.25) return Kind.JUNGLE;
        if (heat > 0.2 && rain < -0.05) return Kind.SAVANNA;
        if (rain > 0.42) return height < 80 ? Kind.SWAMP : Kind.DENSE;
        return rain > 0.08 ? Kind.FOREST : rain > -0.15 ? Kind.MEADOW : Kind.PLAINS;
    }

    @Override
    public int ground(int x, int z) { return geography.column(x, z).ground(); }

    @Override
    public int setting(int x, int z) { return geography.setting(x, z); }

    @Override
    public Geography.Site site(int i, int j) { return geography.site(i, j).orElse(null); }

    @Override
    public double cell() { return 12600 * geography.config.continentScale(); }

    @Override
    public double[] continent(int i, int j) {
        // El mismo sorteo que Continents.gather
        int s = seed + 11;
        boolean home = i == 0 && j == 0;
        double cell = cell(), wander = home ? 0.12 : 0.27;
        double x = (i + (rand(s, i, j, 1) - 0.5) * 2 * wander) * cell, z = (j + (rand(s, i, j, 2) - 0.5) * 2 * wander) * cell;
        if (!home && rand(s, i, j, 0) > geography.config.continentChance()) return new double[] {x, z, 0};
        return new double[] {x, z, cell * (home ? 0.33 + 0.09 * rand(s, i, j, 3) : 0.21 + 0.21 * rand(s, i, j, 3)) * geography.config.continentSize()};
    }
}
