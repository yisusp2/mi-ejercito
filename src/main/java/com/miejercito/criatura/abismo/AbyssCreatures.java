package com.miejercito.criatura.abismo;

import com.miejercito.MiEjercito;
import com.miejercito.ModWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registro de la fauna del Abismo Eterno: entidad, sonidos, huevo y regla de aparicion. */
public final class AbyssCreatures {
    private AbyssCreatures() {}

    /** Cupo propio: uno como mucho, y el juego solo lo intenta una vez cada veinte segundos, como con los animales. */
    public static final MobCategory ABYSS = MobCategory.create("MIEJERCITO_ABISMO", "miejercito:abismo", 1, false, true, 160);

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MiEjercito.ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MiEjercito.ID);

    public static final RegistryObject<EntityType<DevoradorAbisal>> DEVORADOR = ENTITIES.register("devorador_abisal",
            () -> EntityType.Builder.of(DevoradorAbisal::new, ABYSS).sized(5.4F, 5.6F).clientTrackingRange(12).updateInterval(2).build("devorador_abisal"));

    public static final RegistryObject<SoundEvent> VOICE = sound("vocalizacion"), CHAT = sound("comunicacion"), ALERT = sound("alerta"), DETECT = sound("deteccion"),
            ATTACK = sound("ataque"), BITE = sound("mordisco"), RAM = sound("embestida"), SWIM = sound("nado"), HURT = sound("herido"), DEATH = sound("muerte");

    private static RegistryObject<SoundEvent> sound(String name) {
        String id = "devorador_abisal." + name;
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MiEjercito.ID, id)));
    }

    public static void register(IEventBus bus, DeferredRegister<Item> items) {
        items.register("huevo_devorador_abisal", () -> new ForgeSpawnEggItem(DEVORADOR, 0x1C2D40, 0x5CE2D6, new Item.Properties()));
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(DEVORADOR.get(), DevoradorAbisal.createAttributes().build()));
        bus.addListener((SpawnPlacementRegisterEvent event) -> event.register(DEVORADOR.get(), SpawnPlacements.Type.IN_WATER, Heightmap.Types.OCEAN_FLOOR,
                AbyssCreatures::mayAppear, SpawnPlacementRegisterEvent.Operation.REPLACE));
    }

    /** Aparicion natural. Primero la suerte, que no cuesta nada, y solo despues el sitio. */
    static boolean mayAppear(EntityType<DevoradorAbisal> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
        return DevourerConfig.get(DevourerConfig.APPEARS) && random.nextInt(DevourerConfig.get(DevourerConfig.RARITY)) == 0 && suits(level, pos);
    }

    /** Un sitio en el que podria vivir: en el bioma, muy hondo, con espacio, lejos de la vista de nadie y de los suyos. */
    static boolean suits(ServerLevelAccessor level, BlockPos pos) {
        if (pos.getY() > level.getLevel().getSeaLevel() - DevourerConfig.get(DevourerConfig.DEPTH) || !level.getBiome(pos).is(ModWorld.ABYSS)) return false;
        double far = DevourerConfig.get(DevourerConfig.FROM_PLAYERS);
        for (Player player : level.players()) if (!player.isSpectator() && player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < far * far) return false;
        if (!Waters.roomy(level.getLevel(), Vec3.atCenterOf(pos).add(0, 2.8, 0))) return false;
        return level.getEntitiesOfClass(DevoradorAbisal.class, new AABB(pos).inflate(DevourerConfig.get(DevourerConfig.APART))).isEmpty();
    }
}
