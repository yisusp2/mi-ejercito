package com.miejercito;

import com.miejercito.mundo.terreno.Caverns;
import com.miejercito.mundo.terreno.GeoConfig;
import com.miejercito.mundo.terreno.Geography;
import com.miejercito.mundo.terreno.Geography.ChunkGeo;
import com.miejercito.mundo.terreno.Geography.Column;
import com.miejercito.mundo.terreno.Rock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * De que esta hecho el Abismo Eterno. Arriba manda la piedra gris; mas abajo, pizarra y toba; y en lo hondo, roca abisal,
 * basalto y piedra negra, siempre en estratos ondulados. En los llanos se posan sedimento, grava y arcilla.
 */
final class AbyssRocks {
    private AbyssRocks() {}

    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState(), DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState(),
            BEDROCK = Blocks.BEDROCK.defaultBlockState(), GRAVEL = Blocks.GRAVEL.defaultBlockState(), CLAY = Blocks.CLAY.defaultBlockState(),
            BLACKSTONE = Blocks.BLACKSTONE.defaultBlockState(), MAGMA = Blocks.MAGMA_BLOCK.defaultBlockState(), OBSIDIAN = Blocks.OBSIDIAN.defaultBlockState();

    /** Las rocas de las paredes: cuatro por piso de profundidad. Se crean al primer uso, con los bloques ya registrados. */
    private static final class Walls {
        static final BlockState ROCK = ModBlocks.ABYSSAL_ROCK.get().defaultBlockState(), SILT = ModBlocks.ABYSSAL_SILT.get().defaultBlockState();
        static final BlockState[] FACES = {Blocks.STONE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), DEEPSLATE,
                DEEPSLATE, Blocks.TUFF.defaultBlockState(), ROCK, Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
                ROCK, DEEPSLATE, Blocks.SMOOTH_BASALT.defaultBlockState(), BLACKSTONE,
                BLACKSTONE, ROCK, ROCK, Blocks.SMOOTH_BASALT.defaultBlockState()};
    }

    /** Lo que vale para toda una columna: que se posa en ella, cuanto hay que pintar de pared y si es un volcan. */
    record Bed(Rock.Paint paint, int sediment, int painted, double volcano) {}

    static boolean covers(ChunkGeo geo, int x, int z) { return geo.abyss(x, z) > 0.02; }

    static Bed bed(Geography geography, ChunkGeo geo, int x, int z) {
        int wx = geo.x * 16 + x, wz = geo.z * 16 + z, slope = geo.slope(x, z);
        return new Bed(geography.paint(wx, wz), geography.sediment(wx, wz, geo.at(x, z).ground(), slope), slope > 1 ? Math.min(slope, 200) + 52 : 9, geography.volcanic(wx, wz));
    }

    static BlockState block(Bed bed, Column c, int code, int x, int y, int z) {
        if (y < GeoConfig.DEEP_Y + 5 && y <= GeoConfig.DEEP_Y + (x * 7349 ^ z * 9151 ^ y * 6521) % 5) return BEDROCK;
        int down = c.ground() - y;
        if (code == Caverns.WATER || code == Caverns.AIR || down < 0 && code == Caverns.ROCK) return y <= GeoConfig.WATER ? WATER : AIR;
        if (down >= 0 && down < 3) {
            if (bed.volcano > 1) return Math.floorMod(x * 31 + z * 17 + x * z, 11) < 3 && down == 0 ? MAGMA : down == 0 && (x + z & 3) == 0 ? OBSIDIAN : BLACKSTONE;
            switch (bed.sediment) {
                case Geography.SILT: return Walls.SILT;
                case Geography.GRAVEL: return GRAVEL;
                case Geography.CLAY: return down < 2 ? CLAY : Walls.SILT;
                case Geography.ASH: return down == 0 && (x * 13 ^ z * 7) % 5 == 0 ? Blocks.BASALT.defaultBlockState() : BLACKSTONE;
                default: break;
            }
        }
        if (down > bed.painted) return DEEPSLATE;
        if (bed.volcano > 0.3) return (Rock.face(x, y, z) & 3) == 0 ? Walls.ROCK : Rock.face(x, y, z) < 5 ? Blocks.SMOOTH_BASALT.defaultBlockState() : BLACKSTONE;
        return Walls.FACES[Rock.band(bed.paint, x, y, z)];
    }
}
