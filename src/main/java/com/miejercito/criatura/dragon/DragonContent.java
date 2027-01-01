package com.miejercito.criatura.dragon;

import com.miejercito.MiEjercito;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registro de todo lo del Dragon Sombrio: entidad, huevo, nido, sonidos, particulas, mensajes y ajustes. */
public final class DragonContent {
    private DragonContent() {}

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MiEjercito.ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MiEjercito.ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MiEjercito.ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MiEjercito.ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MiEjercito.ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(Registries.STRUCTURE_TYPE, MiEjercito.ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, MiEjercito.ID);

    /** Lo que come, lo que ademas le sabe a veneno, lo que le sirve de lecho al huevo y lo que le da calor o frio. */
    public static final TagKey<Item> FOOD = item("comida_dragon_sombrio"), VENOMOUS = item("comida_venenosa");
    public static final TagKey<Block> BED = block("lecho_sombrio"), WARM = block("calor_suave"), HOT = block("calor_fuerte"), COLD = block("frio");

    private static TagKey<Item> item(String name) { return TagKey.create(Registries.ITEM, new ResourceLocation(MiEjercito.ID, name)); }

    private static TagKey<Block> block(String name) { return TagKey.create(Registries.BLOCK, new ResourceLocation(MiEjercito.ID, name)); }

    public static final RegistryObject<EntityType<DragonSombrio>> DRAGON = ENTITIES.register("dragon_sombrio",
            () -> EntityType.Builder.of(DragonSombrio::new, MobCategory.MISC).sized(3.42F, 4.0F).clientTrackingRange(12).updateInterval(2).build("dragon_sombrio"));

    public static final RegistryObject<Block> EGG = BLOCKS.register("huevo_sombrio", () -> new ShadowEggBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2.5F, 1200)
            .sound(SoundType.DEEPSLATE).noOcclusion().pushReaction(PushReaction.BLOCK).lightLevel(s -> s.getValue(ShadowEggBlock.CRACKS) > 0 ? 3 : 1)));
    public static final RegistryObject<BlockEntityType<ShadowEgg>> EGG_ENTITY = BLOCK_ENTITIES.register("huevo_sombrio", () -> BlockEntityType.Builder.of(ShadowEgg::new, EGG.get()).build(null));

    public static final RegistryObject<SimpleParticleType> VENOM = PARTICLES.register("niebla_venenosa", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SMOKE = PARTICLES.register("humo_sombrio", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SPARK = PARTICLES.register("pavesa_violeta", () -> new SimpleParticleType(false));

    static final RegistryObject<StructureType<NestStructure>> NEST = STRUCTURES.register("nido_sombrio", () -> () -> NestStructure.CODEC);
    static final RegistryObject<StructurePieceType> NEST_PIECE = PIECES.register("nido_sombrio", () -> (context, tag) -> new NestPiece(tag));

    public static final RegistryObject<SoundEvent> BREATHING = sound("respiracion"), GROWL = sound("grunido"), ROAR = sound("rugido"), THREAT = sound("amenaza"), STEP = sound("paso"), FLAP = sound("aleteo"),
            TAKEOFF = sound("despegue"), LANDING = sound("aterrizaje"), CHARGE = sound("carga"), BREATH = sound("aliento"), BITE = sound("mordisco"), CLAW = sound("zarpazo"), TAIL = sound("coletazo"),
            DARKNESS = sound("oscuridad"), VEIL = sound("manto"), HURT = sound("herido"), DEATH = sound("muerte"), PURR = sound("ronroneo"), SNIFF = sound("olfateo"), CUB_CALL = sound("cria_piar"),
            CUB_HAPPY = sound("cria_contenta"), CUB_WHINE = sound("cria_queja"), CUB_ROAR = sound("cria_rugido"), CUB_HURT = sound("cria_herida"), EGG_BEAT = sound("latido"), EGG_CRACK = sound("grieta"), EGG_HATCH = sound("eclosion");

    private static RegistryObject<SoundEvent> sound(String name) {
        String id = "dragon_sombrio." + name;
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MiEjercito.ID, id)));
    }

    public static void register(IEventBus bus, DeferredRegister<Item> items) {
        items.register("huevo_sombrio", () -> new ShadowEggBlock.EggItem(EGG.get(), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
        items.register("huevo_dragon_sombrio", () -> new ForgeSpawnEggItem(DRAGON, 0x141926, 0x8FE21A, new Item.Properties()));
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        PARTICLES.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(DRAGON.get(), DragonSombrio.createAttributes().build()));
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, DragonConfig.SPEC, DragonConfig.FILE);
        DragonNet.register();
    }
}
