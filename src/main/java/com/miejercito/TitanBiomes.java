package com.miejercito;

import com.miejercito.mundo.terreno.GeoConfig;
import com.miejercito.mundo.terreno.Geography;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;

import java.lang.reflect.Field;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * El reparto de biomas del juego (con los que le anadan otros mods) mas los dos propios, la Cordillera de los Titanes
 * y el Abismo Eterno, que no salen del clima sino de la geografia. Sigue siendo un {@link MultiNoiseBiomeSource}: asi TerraBlender lo reconoce.
 */
final class TitanBiomes extends MultiNoiseBiomeSource {
    /** Lo que hay que bajar desde la superficie para salir del bioma y entrar en los de las cuevas. */
    private static final int DEEP = 72;

    private final Holder<Biome> titans, abyss;
    private final Supplier<Geography> geography;

    private TitanBiomes(Either<Climate.ParameterList<Holder<Biome>>, Holder<MultiNoiseBiomeSourceParameterList>> parameters,
                        Holder<Biome> titans, Holder<Biome> abyss, Supplier<Geography> geography) {
        super(parameters);
        this.titans = titans;
        this.abyss = abyss;
        this.geography = geography;
    }

    /** Anade la cordillera a un reparto de biomas; si no es del tipo normal del juego, lo deja como esta. */
    @SuppressWarnings("unchecked")
    static BiomeSource with(BiomeSource source, Holder<Biome> titans, Holder<Biome> abyss, Supplier<Geography> geography) {
        if (!(source instanceof MultiNoiseBiomeSource) || source instanceof TitanBiomes) return source;
        // El campo es privado y su nombre cambia entre desarrollo y juego: se reconoce por el tipo
        for (Field field : MultiNoiseBiomeSource.class.getDeclaredFields()) {
            if (field.getType() != Either.class) continue;
            try {
                field.setAccessible(true);
                return new TitanBiomes((Either<Climate.ParameterList<Holder<Biome>>, Holder<MultiNoiseBiomeSourceParameterList>>)
                        field.get(source), titans, abyss, geography);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("No se puede leer el reparto de biomas", e);
            }
        }
        return source;
    }

    private static final class Last {
        int x, z;
        TitanBiomes owner;
        Holder<Biome> biome;
    }

    private static final ThreadLocal<Last> LAST = ThreadLocal.withInitial(Last::new);

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(super.collectPossibleBiomes(), Stream.of(titans, abyss));
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        Geography known = geography.get();
        if (known != null && known.config.abyss().on()) {
            if (known.climate(x << 2, z << 2, Geography.ABYSS) > 0.05) return abyss;
            // Por debajo del mundo de siempre solo hay roca: vale el ultimo bioma, sin volver a buscarlo en cada piso
            if (y << 2 < GeoConfig.MIN_Y) {
                Last last = LAST.get();
                if (last.biome == null || last.x != x || last.z != z || last.owner != this) {
                    last.x = x;
                    last.z = z;
                    last.owner = this;
                    last.biome = super.getNoiseBiome(x, GeoConfig.MIN_Y >> 2, z, sampler);
                }
                return last.biome;
            }
        }
        if (known != null && known.climate(x << 2, z << 2, Geography.TITAN) > 0.5
                && (y << 2) > Math.max(0, known.surface((x << 2) + 2, (z << 2) + 2) - DEEP)) return titans;
        return super.getNoiseBiome(x, y, z, sampler);
    }
}
