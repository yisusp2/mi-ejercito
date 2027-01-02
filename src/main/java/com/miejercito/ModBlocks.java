package com.miejercito;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Los bloques del mod: los huesos de los titanes y las rocas del Abismo. Sus objetos salen en la pestana del creativo. */
public final class ModBlocks {
    private ModBlocks() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MiEjercito.ID);

    /** El amarillento y agrietado, el que se volvio piedra y el macizo del interior. */
    public static final RegistryObject<Block> ANCESTRAL_BONE = bone("hueso_ancestral", MapColor.SAND, 2.0F, 4.0F);
    public static final RegistryObject<Block> FOSSIL_BONE = bone("hueso_fosilizado", MapColor.TERRACOTTA_LIGHT_GRAY, 2.5F, 6.0F);
    public static final RegistryObject<Block> COLOSSAL_BONE = bone("hueso_colosal", MapColor.TERRACOTTA_WHITE, 4.0F, 9.0F);

    /** Lo que forma las paredes hondas del Abismo Eterno, y lo que se posa en sus llanuras. */
    public static final RegistryObject<Block> ABYSSAL_ROCK = plain("roca_abisal", BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
            .instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(3.5F, 7.0F).sound(SoundType.DEEPSLATE));
    public static final RegistryObject<Block> ABYSSAL_SILT = plain("sedimento_abisal", BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY)
            .instrument(NoteBlockInstrument.SNARE).strength(0.6F).sound(SoundType.MUD));

    /** La luz de los arcos que unen el cielo y la tierra. No se fabrica ni se recoge. */
    public static final RegistryObject<Block> GATE = BLOCKS.register("portal_celestial", CelestialGate::new);

    private static RegistryObject<Block> plain(String name, BlockBehaviour.Properties properties) {
        RegistryObject<Block> block = BLOCKS.register(name, () -> new Block(properties));
        MiEjercito.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    private static RegistryObject<Block> bone(String name, MapColor color, float hardness, float resistance) {
        RegistryObject<Block> block = BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.of().mapColor(color)
                .instrument(NoteBlockInstrument.XYLOPHONE).requiresCorrectToolForDrops().strength(hardness, resistance)
                .sound(SoundType.BONE_BLOCK)));
        MiEjercito.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    static void register(IEventBus bus) { BLOCKS.register(bus); }
}
