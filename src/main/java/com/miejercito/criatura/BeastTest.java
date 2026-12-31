package com.miejercito.criatura;

import com.miejercito.criatura.anim.Act;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Pruebas de la criatura en un servidor de verdad (orden de operador "/reino prueba_bestia"). Escribe el resultado en el registro. */
public final class BeastTest {
    private static final Logger LOG = LogUtils.getLogger();
    private final ServerLevel level;
    private final BlockPos base;
    private final List<Watch> watches = new ArrayList<>();
    private int time;
    private long nanos;

    /** Un animal vigilado: que gestos y animos ha ido teniendo, y si alguna vez apunta a quien no debe. */
    private static final class Watch {
        final String name;
        final Quebrantacumbres beast;
        final StringBuilder story = new StringBuilder();
        final LivingEntity other;
        final float health;
        Act act = Act.NONE;
        MountainBeast.Mood mood;
        boolean wrong, reached, fell;
        BlockPos goal;
        int since;
        double top;

        Watch(String name, Quebrantacumbres beast, LivingEntity other) {
            this.name = name;
            this.beast = beast;
            this.other = other;
            health = other == null ? 0 : other.getHealth();
        }
    }

    private BeastTest(ServerLevel level, BlockPos base) {
        this.level = level;
        this.base = base;
    }

    public static int run(ServerLevel level, BlockPos at) {
        BeastTest test = new BeastTest(level, new BlockPos(at.getX(), 600, at.getZ()));
        test.kinds();
        test.spawns();
        test.arenas();
        MinecraftForge.EVENT_BUS.register(test);
        return 1;
    }

    /** Clasifica todas las criaturas instaladas. */
    private void kinds() {
        Map<TargetRules.Kind, TreeSet<String>> kinds = new EnumMap<>(TargetRules.Kind.class);
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES) {
            Entity e;
            try {
                e = type.create(level);
            } catch (RuntimeException broken) {
                continue;
            }
            if (e instanceof LivingEntity living) kinds.computeIfAbsent(TargetRules.kindOf(living), k -> new TreeSet<>()).add(ForgeRegistries.ENTITY_TYPES.getKey(type).toString());
        }
        kinds.forEach((kind, names) -> LOG.info("BESTIA clase {}: {} {}", kind, names.size(), names));
    }

    /** Solo un bioma la tiene, y en el solo se admite en roca a cielo abierto. */
    private void spawns() {
        TreeSet<String> homes = new TreeSet<>();
        level.registryAccess().registryOrThrow(Registries.BIOME).entrySet().forEach(e -> {
            for (var category : net.minecraft.world.entity.MobCategory.values()) {
                if (e.getValue().getMobSettings().getMobs(category).unwrap().stream().anyMatch(s -> s.type == Creatures.QUEBRANTACUMBRES.get())) homes.add(e.getKey().location() + " (" + category.getName() + ")");
            }
        });
        LOG.info("BESTIA biomas donde aparece: {}", homes);
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (BlockPos p : BlockPos.betweenClosed(base.offset(x0, y0, z0), base.offset(x1, y1, z1))) level.setBlock(p, block.defaultBlockState(), 2);
    }

    private <T extends Mob> T put(EntityType<T> type, double x, double z, int y) {
        T mob = type.create(level);
        mob.moveTo(base.getX() + x, base.getY() + y, base.getZ() + z, 0, 0);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        return mob;
    }

    private Quebrantacumbres beast(double x, double z, int y) {
        Quebrantacumbres b = put(Creatures.QUEBRANTACUMBRES.get(), x, z, y);
        b.settle(b.blockPosition());
        return b;
    }

    private void arenas() {
        level.setDayTime(6000);
        // Cinco recintos de 24 x 24, separados por muros
        for (int i = 0; i < 5; i++) {
            int x = i * 26;
            fill(x, 0, 0, x + 25, 0, 25, Blocks.STONE);
            fill(x, 1, 0, x + 25, 6, 0, Blocks.STONE);
            fill(x, 1, 25, x + 25, 6, 25, Blocks.STONE);
            fill(x, 1, 0, x, 6, 25, Blocks.STONE);
            fill(x + 25, 1, 0, x + 25, 6, 25, Blocks.STONE);
        }
        // 1: hambriento con una vaca
        var cow = put(EntityType.COW, 18, 18, 1);
        Watch hunt = new Watch("caza", beast(5, 5, 1), cow);
        hunt.beast.hunger = 0;
        watches.add(hunt);
        // 2: rodeado de monstruos que ademas le pegan
        Quebrantacumbres calm = beast(26 + 12, 12, 1);
        calm.hunger = 0;
        for (EntityType<? extends Mob> type : List.of(EntityType.ZOMBIE, EntityType.SPIDER, EntityType.SLIME, EntityType.HUSK, EntityType.WITCH, EntityType.PIGLIN_BRUTE)) {
            Mob m = put(type, 26 + 9 + level.random.nextInt(7), 9 + level.random.nextInt(7), 1);
            m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        }
        watches.add(new Watch("hostiles", calm, null));
        // 3: un aldeano quieto a nueve bloques: aviso, paciencia y ataque
        var villager = put(EntityType.VILLAGER, 52 + 14, 14, 1);
        villager.setNoAi(true);
        watches.add(new Watch("aviso", beast(52 + 7, 9, 1), villager));
        // 4: pelea con un golem
        var golem = put(EntityType.IRON_GOLEM, 78 + 18, 18, 1);
        Quebrantacumbres fighter = beast(78 + 5, 5, 1);
        fighter.setTarget(golem);
        watches.add(new Watch("golem", fighter, golem));
        // 5: circuito con repecho de dos bloques, grieta de dos y otra de tres, sobre el vacio
        fill(104, 0, 0, 129, 6, 25, Blocks.AIR);
        fill(104, 0, 0, 109, 0, 5, Blocks.STONE);
        fill(110, 0, 0, 115, 2, 5, Blocks.STONE);
        fill(118, 2, 0, 122, 2, 5, Blocks.STONE);
        fill(118, 2, 9, 122, 2, 14, Blocks.STONE);
        Watch climb = new Watch("circuito", beast(106, 3, 1), null);
        climb.goal = base.offset(120, 3, 12);
        climb.beast.sleepy = false;
        watches.add(climb);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            nanos -= System.nanoTime();
            return;
        }
        if (nanos == 0) return;
        nanos += System.nanoTime();
        time++;
        for (Watch w : watches) {
            Quebrantacumbres b = w.beast;
            if (w.goal != null) {
                if (!w.reached && time % 20 == 5 && b.getNavigation().isDone() && b.onGround()) {
                    b.calm = 100;
                    boolean ok = b.getNavigation().moveTo(w.goal.getX() + 0.5, w.goal.getY(), w.goal.getZ() + 0.5, 0.8);
                    var path = b.getNavigation().getPath();
                    if (w.since++ < 4) LOG.info("BESTIA circuito: ruta {} llega {} nodos {} desde {}", ok, path != null && path.canReach(), path == null ? 0 : path.getNodeCount(), b.blockPosition().subtract(base).toShortString());
                }
                if (!w.reached && b.blockPosition().closerThan(w.goal, 2.5)) {
                    w.reached = true;
                    w.story.append(" llega en ").append(time);
                }
                if (b.getY() < base.getY() - 2 && !w.fell) {
                    w.fell = true;
                    w.story.append(" SE CAE en ").append(time).append(" en ").append(b.blockPosition().subtract(base).toShortString());
                }
                w.top = Math.max(w.top, b.getDeltaMovement().horizontalDistance());
            }
            if (w.name.equals("hostiles") && time % 60 == 30) {
                for (Mob m : level.getEntitiesOfClass(Mob.class, b.getBoundingBox().inflate(12), m -> m != b)) b.hurt(level.damageSources().mobAttack(m), 1);
                b.setHealth(b.getMaxHealth());
            }
            if (b.getTarget() != null && TargetRules.kindOf(b.getTarget()) == TargetRules.Kind.HOSTILE) w.wrong = true;
            if (b.getAct() != w.act || b.getMood() != w.mood) {
                w.act = b.getAct();
                w.mood = b.getMood();
                if (w.story.length() < 1500) w.story.append(' ').append(time).append(':').append(w.mood).append('/').append(w.act);
            }
        }
        if (time == 700) {
            for (Watch w : watches) {
                LOG.info("BESTIA prueba {}: vida {} de {}; rival {}; apunta a hostil {}; {}", w.name, w.beast.getHealth(), w.beast.getMaxHealth(),
                        w.other == null ? "-" : w.other.getHealth() + " de " + w.health, w.wrong, w.story);
            }
            LOG.info("BESTIA tiempo medio por tick del servidor: {} ms", nanos / 1000 / time / 1000.0);
            MinecraftForge.EVENT_BUS.unregister(this);
            LOG.info("BESTIA FIN");
        }
    }

    /** Cuantos sitios al azar de la zona admiten la aparicion natural. */
    public static int places(ServerLevel level, BlockPos at) {
        RandomSource random = level.random;
        int tried = 0, good = 0;
        Map<String, Integer> biomes = new TreeMap<>();
        int low = 999, high = -999;
        for (int i = 0; i < 3000; i++) {
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset(random.nextInt(129) - 64, 0, random.nextInt(129) - 64));
            tried++;
            if (!Creatures.onTheHeights(Creatures.QUEBRANTACUMBRES.get(), level, MobSpawnType.NATURAL, p, random)) continue;
            good++;
            low = Math.min(low, p.getY());
            high = Math.max(high, p.getY());
            biomes.merge(level.getBiome(p).unwrapKey().map(k -> k.location().getPath()).orElse("?"), 1, Integer::sum);
        }
        LOG.info("BESTIA sitios en {}: {} de {} admiten aparicion, alturas {} a {}, biomas {}; bioma del centro {}", at.toShortString(), good, tried, low, high, biomes,
                level.getBiome(level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, at)).unwrapKey().map(k -> k.location().getPath()).orElse("?"));
        return good;
    }
}
