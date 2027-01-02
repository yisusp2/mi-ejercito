package com.miejercito;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registro de las estructuras que genera el mod en el mundo. */
public final class ModWorld {
    private ModWorld() {}

    private static final DeferredRegister<StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, MiEjercito.ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, MiEjercito.ID);

    static final RegistryObject<StructureType<KingdomStructure>> KINGDOM =
            STRUCTURES.register("reino", () -> () -> KingdomStructure.CODEC);
    static final RegistryObject<StructurePieceType> CITY =
            PIECES.register("ciudad", () -> (context, tag) -> new CityPiece(tag));

    private static final DeferredRegister<net.minecraft.world.level.levelgen.placement.PlacementModifierType<?>> PLACEMENTS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.PLACEMENT_MODIFIER_TYPE, MiEjercito.ID);
    /** Los lagos de lava, las rocas y las agujas de hielo que pone el juego no caen dentro de una ciudad. */
    static final RegistryObject<net.minecraft.world.level.levelgen.placement.PlacementModifierType<Towns.Outside>> OUTSIDE =
            PLACEMENTS.register("fuera_de_poblacion", () -> () -> Towns.Outside.CODEC);
    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(ForgeRegistries.FEATURES, MiEjercito.ID);
    static final RegistryObject<Roads> ROADS =
            FEATURES.register("carreteras", () -> new Roads(NoneFeatureConfiguration.CODEC));

    static final RegistryObject<Scenery> SCENERY =
            FEATURES.register("paisaje", () -> new Scenery(NoneFeatureConfiguration.CODEC));

    /** Las poblaciones: calles, casas, murallas y huertas que rodean a las ciudades viejas. */
    static final RegistryObject<Towns> TOWNS =
            FEATURES.register("poblaciones", () -> new Towns(NoneFeatureConfiguration.CODEC));

    /** La segunda pasada: jardines y patios, cuando los arboles del mundo ya no pueden nacer encima. */
    static final RegistryObject<Towns.Gardens> GARDENS =
            FEATURES.register("jardines", () -> new Towns.Gardens(NoneFeatureConfiguration.CODEC));

    /** Las islas celestes con sus ciudades: lo ultimo, para no quitarle la vegetacion al suelo de debajo. */
    static final RegistryObject<Skies> SKIES =
            FEATURES.register("cielos", () -> new Skies(NoneFeatureConfiguration.CODEC));

    /** El bioma propio; sus datos van en worldgen/biome/cordillera_de_los_titanes.json. */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> TITANS =
            net.minecraft.resources.ResourceKey.create(Registries.BIOME,
                    new net.minecraft.resources.ResourceLocation(MiEjercito.ID, "cordillera_de_los_titanes"));

    /** El otro bioma propio: el oceano sin fondo. Datos en worldgen/biome/abismo_eterno.json. */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> ABYSS =
            net.minecraft.resources.ResourceKey.create(Registries.BIOME,
                    new net.minecraft.resources.ResourceLocation(MiEjercito.ID, "abismo_eterno"));

    private static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, MiEjercito.ID);

    static {
        GENERATORS.register("terreno", () -> TerrainGenerator.CODEC);
    }

    static void register(IEventBus bus) {
        GENERATORS.register(bus);
        FEATURES.register(bus);
        PLACEMENTS.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
    }
}
