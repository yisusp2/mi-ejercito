package com.miejercito.criatura.voragine;

import com.miejercito.MiEjercito;
import com.mojang.serialization.Codec;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Todo lo que la Gran Voragine anade al registro. */
public final class VoragineContent {
    private VoragineContent() {}

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MiEjercito.ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MiEjercito.ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MiEjercito.ID);

    public static final RegistryObject<EntityType<GranVoragine>> VORAGINE = ENTITIES.register("gran_voragine",
            () -> EntityType.Builder.of(GranVoragine::new, MobCategory.MISC).sized(4, 4).fireImmune().clientTrackingRange(32).updateInterval(10).setShouldReceiveVelocityUpdates(false).build("gran_voragine"));

    /** Nube de polvo del color de la tierra de la que sale. */
    public static final RegistryObject<ParticleType<BlockParticleOption>> DUST = PARTICLES.register("polvareda", () -> new ParticleType<>(true, BlockParticleOption.DESERIALIZER) {
        @Override
        public Codec<BlockParticleOption> codec() { return BlockParticleOption.codec(this); }
    });

    public static final RegistryObject<SoundEvent> UNDERGROUND = sound("bajo_tierra", 96), CRAWL = sound("reptar", 96), RUMBLE = sound("vibracion", 320), SAND = sound("arena", 96), ROAR = sound("rugido", 460), BELLOW = sound("bramido", 260), JAWS = sound("mandibula", 160),
            BITE = sound("mordisco", 260), EMERGE = sound("emergencia", 400), SINK = sound("hundimiento", 300), PLATES = sound("placas", 220), SENSORS = sound("sensores", 170), SWEEP = sound("barrido", 260), HURT = sound("herida", 200), DEATH = sound("muerte", 400);

    /** 'far' es a cuantos bloques se manda; lo que se atenua por el camino depende del volumen. */
    private static RegistryObject<SoundEvent> sound(String name, float far) {
        String id = "gran_voragine." + name;
        return SOUNDS.register(id, () -> SoundEvent.createFixedRangeEvent(new ResourceLocation(MiEjercito.ID, id), far));
    }

    public static void register(IEventBus bus, DeferredRegister<Item> items) {
        items.register("huevo_gran_voragine", () -> new ForgeSpawnEggItem(VORAGINE, 0x947A50, 0x46271E, new Item.Properties()));
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        PARTICLES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(VORAGINE.get(), GranVoragine.createAttributes().build()));
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, VoragineConfig.SPEC, VoragineConfig.FILE);
        VoragineNet.register();
    }
}
