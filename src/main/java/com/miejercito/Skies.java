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

    /** Bajo una isla de cientos de bloques no llegaria la luz del dia: su resplandor alumbra lo que tiene debajo. */
    private static void shine(WorldGenLevel level, WorldAtlas atlas, Continent sky, int x0, int z0) {
        net.minecraft.core.BlockPos.MutableBlockPos pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        var light = net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState();
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            if (Math.floorMod(x + Math.floorDiv(z, 7) * 4, 8) != 0 || Math.floorMod(z, 7) != 0) continue;
            var c = sky.heaven.at(x, z);
            if (c == null) continue;
            if (c.edge() < 0.9 && level.getBlockState(pos.set(x, c.bottom() - 1, z)).isAir()) level.setBlock(pos, light, 2);
            // Hacia el borde ya entra claridad de fuera
            if (c.isle().r() < 24 || c.edge() > 0.95) continue;
            int y = Math.max(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, x, z), atlas.geography.column(x, z).top() + 1) + 3;
            for (int k = 0; k < 24; k++) if (level.getBlockState(pos.set(x, y + k, z)).isAir()) {
                level.setBlock(pos, light, 2);
                break;
            }
        }
    }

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
        for (Town town : atlas.skyTowns(sky, x0 + 8, z0 + 8)) {
            Towns.Mason mason = new Towns.Mason(level, ctx.random(), atlas, x0, z0, town.ground, true);
            Weave.build(town, x0, z0, mason);
            Weave.garden(town, x0, z0, mason);
        }
        shine(level, atlas, sky, x0, z0);
        return true;
    }
}
