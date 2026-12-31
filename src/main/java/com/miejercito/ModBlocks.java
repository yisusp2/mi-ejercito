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

/** Los bloques del mod: los huesos de los titanes. Sus objetos salen en la pestana del creativo. */
public final class ModBlocks {
    private ModBlocks() {}

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MiEjercito.ID);

    /** El amarillento y agrietado, el que se volvio piedra y el macizo del interior. */
    public static final RegistryObject<Block> ANCESTRAL_BONE = bone("hueso_ancestral", MapColor.SAND, 2.0F, 4.0F);
    public static final RegistryObject<Block> FOSSIL_BONE = bone("hueso_fosilizado", MapColor.TERRACOTTA_LIGHT_GRAY, 2.5F, 6.0F);
    public static final RegistryObject<Block> COLOSSAL_BONE = bone("hueso_colosal", MapColor.TERRACOTTA_WHITE, 4.0F, 9.0F);

    private static RegistryObject<Block> bone(String name, MapColor color, float hardness, float resistance) {
        RegistryObject<Block> block = BLOCKS.register(name, () -> new Block(BlockBehaviour.Properties.of().mapColor(color)
                .instrument(NoteBlockInstrument.XYLOPHONE).requiresCorrectToolForDrops().strength(hardness, resistance)
                .sound(SoundType.BONE_BLOCK)));
        MiEjercito.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    static void register(IEventBus bus) { BLOCKS.register(bus); }
}
