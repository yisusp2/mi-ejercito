package com.miejercito;

import com.miejercito.mundo.atlas.Continent;
import com.miejercito.mundo.urbe.SkyWeave;
import com.miejercito.mundo.urbe.Town;
import com.miejercito.mundo.urbe.Weave;
import com.mojang.serialization.Codec;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Los reinos celestes: islas, puentes y ciudades suspendidas sobre el continente, sin tocar el terreno de abajo. */
public class Skies extends Feature<NoneFeatureConfiguration> {
    public Skies(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        WorldAtlas atlas = WorldAtlas.of(ctx.chunkGenerator());
        if (atlas == null) return false;
        atlas.meet(level.getLevel());
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        Continent sky = atlas.atlas.sky(x0 + 8, z0 + 8);
        if (sky == null) return false;
        SkyWeave.build(sky.heaven, x0, z0, new Towns.Mason(level, ctx.random(), atlas, x0, z0, null, true));
        for (Town town : atlas.skyTowns(sky, x0 + 8, z0 + 8)) Weave.build(town, x0, z0, new Towns.Mason(level, ctx.random(), atlas, x0, z0, town.ground, true));
        return true;
    }
}
