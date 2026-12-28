package com.miejercito;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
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

    static void register(IEventBus bus) {
        STRUCTURES.register(bus);
        PIECES.register(bus);
    }
}
