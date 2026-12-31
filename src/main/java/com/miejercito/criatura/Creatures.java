package com.miejercito.criatura;

import com.miejercito.MiEjercito;
import com.miejercito.ModWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registro de las criaturas de la montania: entidades, sonidos, huevos y reglas de aparicion. */
public final class Creatures {
    private Creatures() {}

    /**
     * Cupo propio de aparicion, aparte del de los monstruos: pocas a la vez, de dia o de noche, y sin quitar sitio a los demas.
     * Tambien es la marca de "criatura hostil de este mod".
     */
    public static final MobCategory HEIGHTS = MobCategory.create("MIEJERCITO_CUMBRES", "miejercito:cumbres", 5, false, false, 128);

    /** Suelos en los que se encuentra a gusto. */
    public static final TagKey<Block> ROCKY = TagKey.create(Registries.BLOCK, new ResourceLocation(MiEjercito.ID, "suelo_de_cumbres"));

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MiEjercito.ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MiEjercito.ID);

    public static final RegistryObject<EntityType<Quebrantacumbres>> QUEBRANTACUMBRES = ENTITIES.register("quebrantacumbres",
            () -> EntityType.Builder.of(Quebrantacumbres::new, HEIGHTS).sized(1.4F, 1.55F).clientTrackingRange(8).updateInterval(2)
                    .build("quebrantacumbres"));

    public static final RegistryObject<SoundEvent> BREATH = sound("respiracion"), STEP = sound("paso"), GROWL = sound("grunido"), ROAR = sound("rugido"),
            SNIFF = sound("olfateo"), CHARGE = sound("embestida"), IMPACT = sound("impacto"), SWIPE = sound("zarpazo"), BITE = sound("mordisco"),
            HURT = sound("herido"), DEATH = sound("muerte"), REST = sound("descanso"), SCRATCH = sound("rascar");

    private static RegistryObject<SoundEvent> sound(String name) {
        String id = "quebrantacumbres." + name;
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MiEjercito.ID, id)));
    }

    public static void register(IEventBus bus, DeferredRegister<Item> items) {
        items.register("huevo_quebrantacumbres", () -> new ForgeSpawnEggItem(QUEBRANTACUMBRES, 0x6E675F, 0xD97818, new Item.Properties()));
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        bus.addListener(Creatures::attributes);
        bus.addListener(Creatures::placements);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(QUEBRANTACUMBRES.get(), Quebrantacumbres.createAttributes().build());
    }

    private static void placements(SpawnPlacementRegisterEvent event) {
        event.register(QUEBRANTACUMBRES.get(), SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Creatures::onTheHeights, SpawnPlacementRegisterEvent.Operation.REPLACE);
    }

    /** Aparicion natural: solo en la Cordillera de los Titanes, a cielo abierto, sobre roca firme y mejor en laderas. */
    static <T extends Mob> boolean onTheHeights(EntityType<T> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        if (reason != MobSpawnType.NATURAL && reason != MobSpawnType.CHUNK_GENERATION) return true;
        if (!level.getBiome(pos).is(ModWorld.TITANS) || !level.canSeeSky(pos)) return false;
        if (!rocky(level, pos)) return false;
        // Tiene que caber: apoyo casi llano justo debajo
        int y = height(level, pos, 0, 0);
        if (Math.abs(y - pos.getY()) > 1) return false;
        for (int[] d : AROUND) if (Math.abs(height(level, pos, d[0], d[1]) - y) > 1) return false;
        int relief = 0;
        for (int[] d : AROUND) relief = Math.max(relief, Math.abs(height(level, pos, d[0] * 8, d[1] * 8) - y));
        // El fondo llano de los valles no es lo suyo
        if (relief < 4 && random.nextInt(6) != 0) return false;
        int near = 0, close = 0;
        for (MountainBeast other : level.getEntitiesOfClass(MountainBeast.class, new AABB(pos).inflate(64, 40, 64))) {
            near++;
            if (other.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) < 20 * 20) close++;
        }
        if (near >= 3) return false;
        // Los que vienen en grupo se admiten juntos; un grupo nuevo, solo de vez en cuando
        return close > 0 || near == 0 && random.nextInt(3) == 0;
    }

    private static final int[][] AROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private static int height(ServerLevelAccessor level, BlockPos pos, int dx, int dz) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX() + dx, pos.getZ() + dz);
    }

    /** Roca, o nieve con roca debajo. */
    static boolean rocky(net.minecraft.world.level.LevelReader level, BlockPos feet) {
        BlockPos.MutableBlockPos at = feet.mutable();
        for (int i = 0; i < 4; i++) {
            var state = level.getBlockState(at.move(0, -1, 0));
            if (state.is(ROCKY)) return true;
            if (!state.is(net.minecraft.tags.BlockTags.SNOW)) return false;
        }
        return true;
    }
}
