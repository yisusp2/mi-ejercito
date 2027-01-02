package com.miejercito.criatura.dragon;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Pruebas del Dragon Sombrio en un servidor de verdad (orden de operador "/reino prueba_dragon"). Escribe el resultado en el registro. */
public final class DragonTest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Path RECORD = Path.of("dragon-prueba.txt");

    private record Step(int most, Runnable begin, BooleanSupplier until, Runnable end) {}

    private final ServerLevel level;
    private final Deque<Step> steps = new ArrayDeque<>();
    private Step now;
    private int time;
    private long nanos, began;
    private BlockPos nest;
    private DragonSombrio wild, mine, cub;
    private LivingEntity prey, cow;
    private FakePlayer player;
    private BlockPos lab, eggAt;
    private final Map<String, Integer> moods = new LinkedHashMap<>(), acts = new LinkedHashMap<>();
    private final TreeSet<String> targets = new TreeSet<>();
    private int lastAct, stuck, most, flew, landings;
    private double path, farthest, highest;
    private Vec3 last;
    private boolean wasFlying;

    private DragonTest(ServerLevel level) { this.level = level; }

    private static void check(String what, boolean good, Object detail) { LOG.info("DRAGON {} {}: {}", good ? "bien" : "FALLO", what, detail); }

    private static void note(String what, Object detail) { LOG.info("DRAGON dato {}: {}", what, detail); }

    private void step(int most, Runnable begin, BooleanSupplier until, Runnable end) { steps.add(new Step(most, begin, until, end)); }

    private void step(int wait, Runnable end) { steps.add(new Step(wait, () -> {}, () -> false, end)); }

    public static int run(ServerLevel level) {
        DragonTest t = new DragonTest(level);
        t.plan();
        MinecraftForge.EVENT_BUS.register(t);
        return 1;
    }

    private void load(BlockPos at, int reach, boolean on) {
        for (int x = (at.getX() - reach) >> 4; x <= (at.getX() + reach) >> 4; x++) for (int z = (at.getZ() - reach) >> 4; z <= (at.getZ() + reach) >> 4; z++) level.setChunkForced(x, z, on);
    }

    private <T extends Mob> T mob(EntityType<T> type, Vec3 at, double life, boolean ai) {
        T m = type.create(level);
        m.moveTo(at.x, at.y, at.z, 0, 0);
        m.setPersistenceRequired();
        m.setNoAi(!ai);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(life);
        m.setHealth((float) life);
        m.addTag("prueba");
        level.addFreshEntity(m);
        return m;
    }

    private DragonSombrio dragon(Vec3 at, Stage stage, float growth, boolean female, @Nullable UUID owner, int trust) {
        DragonSombrio d = DragonContent.DRAGON.get().create(level);
        d.setAge(stage, growth);
        d.moveTo(at.x, at.y, at.z, 0, 0);
        d.finalizeSpawn(level, level.getCurrentDifficultyAt(d.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
        d.setFemale(female);
        d.setCaretaker(owner);
        d.setTrust(trust);
        level.addFreshEntity(d);
        return d;
    }

    /** El suelo de verdad, no la copa ni el tronco de un arbol. */
    private Vec3 ground(double x, double z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(Mth.floor(x), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z)) - 1, Mth.floor(z));
        for (BlockState s = level.getBlockState(at); s.isAir() || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(Blocks.MANGROVE_ROOTS) || !s.blocksMotion() && s.getFluidState().isEmpty(); s = level.getBlockState(at)) at.move(0, -1, 0);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(0, 1, 0), at.offset(0, 2, 0))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        return new Vec3(x, at.getY() + 1, z);
    }

    // ---------- Seguimiento ----------

    private void begin(DragonSombrio d) {
        moods.clear();
        acts.clear();
        targets.clear();
        stuck = most = flew = landings = 0;
        path = farthest = highest = 0;
        last = d.position();
        lastAct = d.getActCount();
        wasFlying = d.isFlying();
    }

    private void watch(DragonSombrio d) {
        moods.merge(d.getMood().name(), 1, Integer::sum);
        if (d.getActCount() != lastAct) {
            lastAct = d.getActCount();
            if (d.getAct() != DragonAct.NONE) acts.merge(d.getAct().name(), 1, Integer::sum);
        }
        if (d.getTarget() != null) targets.add(EntityType.getKey(d.getTarget().getType()).getPath());
        double step = d.position().distanceTo(last);
        path += step;
        farthest = Math.max(farthest, d.position().distanceTo(Vec3.atCenterOf(d.home())));
        highest = Math.max(highest, d.getY() - d.home().getY());
        boolean moves = d.getMood() == DragonSombrio.Mood.CHASING || d.getMood() == DragonSombrio.Mood.RETURNING || d.getMood() == DragonSombrio.Mood.EXPLORING;
        stuck = moves && step < 0.01 && d.getAct() == DragonAct.NONE ? stuck + 1 : 0;
        most = Math.max(most, stuck);
        if (d.isFlying()) flew++;
        if (wasFlying && !d.isFlying()) landings++;
        wasFlying = d.isFlying();
        last = d.position();
    }

    private String seen() { return "animos " + moods + ", gestos " + acts + ", objetivos " + targets + ", recorrido " + (int) path + ", lejos " + (int) farthest + ", alto " + (int) highest + ", volando " + flew + " ticks, " + landings + " aterrizajes, parado como mucho " + most; }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            began = System.nanoTime();
            return;
        }
        nanos += System.nanoTime() - began;
        try {
            if (now == null) {
                now = steps.poll();
                time = 0;
                if (now == null) {
                    MinecraftForge.EVENT_BUS.unregister(this);
                    LOG.info("DRAGON FIN");
                    return;
                }
                now.begin.run();
            }
            time++;
            boolean done = now.until.getAsBoolean();
            if (done || time >= now.most) {
                Step s = now;
                now = null;
                s.end.run();
            }
        } catch (RuntimeException e) {
            LOG.error("DRAGON FALLO: excepcion", e);
            now = null;
        }
    }

    // ---------- Plan ----------

    private void plan() {
        player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.fromString("11111111-2222-3333-4444-555555555555"), "Jinete"));
        nests();
        life();
        fight();
        raise();
        powers();
        travel();
        keep();
    }

    /** Cuantos nidos hay, donde, y como es uno de verdad. */
    private void nests() {
        step(5, () -> {
            var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            Structure s = structures.get(new ResourceLocation("miejercito", "nido_sombrio"));
            var set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(ResourceKey.create(Registries.STRUCTURE_SET, new ResourceLocation("miejercito", "nidos_sombrios")));
            RandomSpreadStructurePlacement place = (RandomSpreadStructurePlacement) set.placement();
            var chunks = level.getChunkSource();
            var state = chunks.getGeneratorState();
            int n = 0, cells = 0, close = 0, out = 0;
            List<BlockPos> found = new ArrayList<>();
            long t = System.nanoTime();
            java.util.Arrays.fill(NestStructure.SEEN, 0);
            for (int i = -64; i <= 64; i++) for (int j = -64; j <= 64; j++) {
                cells++;
                ChunkPos c = place.getPotentialStructureChunk(level.getSeed(), i * place.spacing(), j * place.spacing());
                if (!place.isStructureChunk(state, c.x, c.z)) {
                    out++;
                    continue;
                }
                var context = new Structure.GenerationContext(level.registryAccess(), chunks.getGenerator(), chunks.getGenerator().getBiomeSource(), chunks.randomState(), level.getStructureManager(), level.getSeed(), c, level, s.biomes()::contains);
                var stub = s.findValidGenerationPoint(context);
                if (stub.isEmpty()) continue;
                BlockPos p = stub.get().position();
                for (BlockPos q : found) if (q.distSqr(p) < 399 * 399) close++;
                found.add(p);
                n++;
            }
            double side = 129 * place.spacing() * 16;
            note("puntos mirados, en pantano, hondos, al borde, en cuesta, altos", java.util.Arrays.toString(NestStructure.SEEN));
            found.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
            check("nidos en el mundo", n > 0 && close == 0, n + " en un cuadrado de " + (int) side + " bloques (" + cells + " celdas, " + out + " junto a ciudades); uno cada " + (int) Math.sqrt(side * side / Math.max(1, n)) + " bloques de lado; demasiado juntos " + close + "; " + (System.nanoTime() - t) / 1000000 + " ms; los primeros " + found.subList(0, Math.min(6, found.size())));
            TreeSet<String> biomes = new TreeSet<>();
            for (BlockPos p : found) biomes.add(level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2, chunks.randomState().sampler()).unwrapKey().map(k -> k.location().getPath()).orElse("?"));
            check("biomas de los nidos", biomes.stream().allMatch(b -> b.contains("swamp")), biomes);
            // Las peleas se miden en un pantano abierto; entre mangles se cubren con las raices
            if (!found.isEmpty()) nest = found.stream().filter(p -> level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2, chunks.randomState().sampler()).is(net.minecraft.world.level.biome.Biomes.SWAMP)).findFirst().orElse(found.get(0));
            sexes(found);
            if (nest != null) load(nest, 96, true);
        });
        step(900, () -> {}, () -> time > 200 && nest != null && !level.getEntitiesOfClass(DragonSombrio.class, new AABB(nest).inflate(60)).isEmpty(), () -> {
            List<DragonSombrio> all = level.getEntitiesOfClass(DragonSombrio.class, new AABB(nest).inflate(80));
            wild = all.isEmpty() ? null : all.get(0);
            check("un nido, un dragon", all.size() == 1 && wild.getStage() == Stage.ADULT && wild.nested, all.size() + " en " + nest + (wild == null ? "" : ", " + (wild.isFemale() ? "hembra" : "macho") + " " + wild.temper + ", vida " + wild.getMaxHealth() + ", caja " + wild.getBbWidth() + "x" + wild.getBbHeight() + ", casa " + wild.home()));
            int solid = 0, air = 0, water = 0, dark = 0;
            Map<String, Integer> blocks = new LinkedHashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(nest.offset(-6, -1, -6), nest.offset(6, -1, 6))) {
                if (p.distSqr(nest.below()) > 36) continue;
                BlockState s = level.getBlockState(p);
                blocks.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(), 1, Integer::sum);
                if (s.blocksMotion()) solid++;
                if (s.is(DragonContent.BED)) dark++;
            }
            for (BlockPos p : BlockPos.betweenClosed(nest.offset(-8, 2, -8), nest.offset(8, 20, 8))) {
                if (level.getBlockState(p).isAir()) air++;
                if (!level.getFluidState(p).isEmpty()) water++;
            }
            check("el cuenco es firme y despejado", solid > 100 && air > 17 * 17 * 19 * 0.93 && water == 0, solid + " bloques de suelo, " + dark + " de lecho, " + air + " de " + 17 * 17 * 19 + " libres encima; " + blocks);
            if (wild != null) check("puede despegar desde el nido", wild.canTakeOff(), "despejado");
            int leaves = 0;
            for (BlockPos p : BlockPos.betweenClosed(nest.offset(-9, 1, -9), nest.offset(9, 20, 9))) if (level.getBlockState(p).is(net.minecraft.tags.BlockTags.LEAVES)) leaves++;
            check("no hay arboles dentro del nido", leaves < 6, leaves + " hojas");
        });
    }

    /** Sexo y huevo salen de la semilla de cada nido: se cuentan muchos sin generarlos. */
    private void sexes(List<BlockPos> found) {
        int f = 0, n = 4000;
        for (int i = 0; i < n; i++) {
            DragonSombrio d = DragonContent.DRAGON.get().create(level);
            d.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.ZERO), net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
            if (d.isFemale()) f++;
        }
        check("sexo al azar", Math.abs(f - n / 2) < n * 0.05, f + " hembras de " + n);
    }

    /** Un rato de su vida sin nadie cerca: ronda, duerme, vuelve. */
    private void life() {
        step(2600, () -> {
            if (wild == null) return;
            level.setDayTime(14000);
            begin(wild);
            nanos = 0;
        }, () -> {
            if (wild == null) return true;
            watch(wild);
            return false;
        }, () -> {
            if (wild == null) return;
            check("vida de noche", most < 200 && farthest < 110, seen());
            note("tiempo de servidor con un nido activo", String.format("%.2f ms por tick", nanos / 1e6 / 2600));
        });
        step(3200, () -> {
            if (wild == null) return;
            level.setDayTime(3000);
            wild.wakeful = 0;
            wild.setTarget(null);
            begin(wild);
        }, () -> {
            if (wild == null) return true;
            watch(wild);
            return time > 400 && moods.getOrDefault("SLEEPING", 0) > 200;
        }, () -> { if (wild != null) check("duerme en el nido de dia", moods.containsKey("SLEEPING") && wild.home().closerThan(wild.blockPosition(), 9), seen() + "; a " + (int) Math.sqrt(wild.distanceToSqr(Vec3.atCenterOf(wild.home()))) + " bloques del centro"); });
    }

    private void fight() {
        // Un hostil, un animal y un neutral: a los tres
        for (String kind : new String[] {"zombie", "cow", "iron_golem", "creeper"}) step(1500, () -> {
            if (wild == null) return;
            level.setDayTime(14000);
            wild.calm = 0;
            wild.setTarget(null);
            wild.wakeful = 4000;
            EntityType<?> type = EntityType.byString("minecraft:" + kind).orElseThrow();
            @SuppressWarnings("unchecked") EntityType<? extends Mob> m = (EntityType<? extends Mob>) type;
            Vec3 at = ground(nest.getX() + 20, nest.getZ() + 9);
            prey = mob(m, at.add(0, 0.1, 0), 400, true);
            begin(wild);
        }, () -> {
            if (wild == null) return true;
            watch(wild);
            return prey.getHealth() < 250 || prey.isDeadOrDying();
        }, () -> {
            if (wild == null) return;
            check("ataca a " + kind, prey.getHealth() < 400, "en " + time + " ticks le deja " + (int) prey.getHealth() + " de 400; " + seen());
            check("no se atasca persiguiendo a " + kind, most < 160, most + " ticks");
            prey.discard();
            wild.setTarget(null);
        });
        // Un objetivo en lo alto de una columna: solo volando
        step(1600, () -> {
            if (wild == null) return;
            Vec3 at = ground(nest.getX() - 22, nest.getZ() + 6);
            for (int y = 0; y < 16; y++) level.setBlock(BlockPos.containing(at).above(y), Blocks.OBSIDIAN.defaultBlockState(), 3);
            prey = mob(EntityType.ZOMBIE, at.add(0, 16.1, 0), 300, false);
            wild.calm = 0;
            wild.setTarget(prey);
            wild.provoked = 1600;
            begin(wild);
        }, () -> {
            if (wild == null) return true;
            watch(wild);
            wild.provoked = 400;
            if (wild.getTarget() == null) wild.setTarget(prey);
            return prey.getHealth() < 200;
        }, () -> {
            if (wild == null) return;
            check("ataca desde el aire a quien no alcanza", flew > 20 && prey.getHealth() < 300, "en " + time + " ticks le deja " + (int) prey.getHealth() + " de 300; " + seen());
            prey.discard();
            wild.setTarget(null);
            wild.provoked = 0;
        });
        step(1400, () -> { if (wild != null) begin(wild); }, () -> {
            if (wild == null) return true;
            watch(wild);
            return time > 60 && !wild.isFlying() && wild.home().closerThan(wild.blockPosition(), 40);
        }, () -> { if (wild != null) check("vuelve y se posa", !wild.isFlying() && wild.home().closerThan(wild.blockPosition(), 48), "en " + time + " ticks, a " + (int) Math.sqrt(wild.distanceToSqr(Vec3.atCenterOf(wild.home()))) + " bloques del nido; " + seen()); });
        // Huevo en su nido: lo guarda, no lo ataca, y se revuelve contra quien se lo lleva
        step(5, () -> {
            if (wild == null) return;
            wild.setFemale(false);
            check("los machos no ponen", wild.layEgg(level) == null && !wild.canLay(), "macho");
            wild.setFemale(true);
            wild.setTarget(null);
            eggAt = wild.layEgg(level);
            check("las hembras ponen", eggAt != null && level.getBlockEntity(eggAt) instanceof ShadowEgg, eggAt + ", otra vez puede: " + wild.canLay());
        });
        step(2400, () -> { if (wild != null) begin(wild); }, () -> {
            if (wild == null) return true;
            watch(wild);
            return false;
        }, () -> {
            if (wild == null || eggAt == null) return;
            boolean there = level.getBlockEntity(eggAt) instanceof ShadowEgg;
            int near = moods.getOrDefault("BROODING", 0) + moods.getOrDefault("GUARDING", 0) + moods.getOrDefault("SLEEPING", 0);
            check("no se aparta del huevo", there && near > 1200 && farthest < 60, "a " + (int) Math.sqrt(wild.distanceToSqr(Vec3.atCenterOf(eggAt))) + " bloques; " + seen());
            if (there) check("el huevo avanza con su madre", ((ShadowEgg) level.getBlockEntity(eggAt)).getProgress() > 0, ((ShadowEgg) level.getBlockEntity(eggAt)).getProgress());
        });
        step(5, () -> {
            if (wild == null || eggAt == null) return;
            // La cria salvaje y su madre
            DragonSombrio born = ((ShadowEgg) level.getBlockEntity(eggAt)).born(level, eggAt);
            cub = born;
            check("nace en el nido con su madre", born != null && wild.getUUID().equals(born.mother) && born.getOwnerUUID() == null && wild.kin(born) && !wild.canAttack(born), born == null ? "nada" : born.getStage() + ", hembra " + born.isFemale());
        });
        step(1800, () -> { if (wild != null && cub != null) begin(wild); }, () -> {
            if (wild == null || cub == null) return true;
            watch(wild);
            if (time == 300) for (int i = 0; i < 20; i++) cub.eat(-1);
            return acts.containsKey("NUZZLE") && acts.containsKey("FEED");
        }, () -> {
            if (wild == null || cub == null) return;
            check("la madre atiende a su cria", cub.isAlive() && (acts.containsKey("NUZZLE") || acts.containsKey("FEED")), seen() + "; cria con vida " + cub.getHealth() + ", comida " + cub.getFood() + ", animo " + cub.getMood());
            cub.discard();
        });
    }

    private void platform(int y) {
        lab = new BlockPos(nest == null ? 0 : nest.getX() + 40, y, nest == null ? 0 : nest.getZ());
        // Donde el clima de los cinco huevos sea el del pantano
        BlockPos first = lab;
        double warm = -9;
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) {
            BlockPos at = first.offset(i * 12 - 40, 0, j * 12);
            double low = 9;
            for (int k = 0; k < 5; k++) low = Math.min(low, level.getBiome(at.offset(-20 + k * 8, 1, -18)).value().getBaseTemperature());
            if (low > 1 || low <= warm) continue;
            warm = low;
            lab = at;
        }
        for (BlockPos p : BlockPos.betweenClosed(lab.offset(-26, -1, -26), lab.offset(26, -1, 26))) level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
    }

    /** Camara de incubar: cerrada o abierta, con o sin lecho, calor y agua. */
    private ShadowEgg nursery(int i, boolean roof, boolean bed, boolean water, @Nullable BlockState heat) {
        BlockPos c = lab.offset(-20 + i * 8, 1, -18);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-3, -1, -3), c.offset(3, 3, 3))) {
            boolean wall = Math.abs(p.getX() - c.getX()) == 3 || Math.abs(p.getZ() - c.getZ()) == 3 || p.getY() == c.getY() - 1 || p.getY() == c.getY() + 3 && roof;
            level.setBlock(p, (wall ? bed && p.getY() == c.getY() - 1 ? Blocks.MUD : Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState(), 2);
        }
        if (water) level.setBlock(c.offset(2, -1, 2), Blocks.WATER.defaultBlockState(), 2);
        if (heat != null) level.setBlock(c.offset(0, -2, 0), heat, 2);
        level.setBlock(c, DragonContent.EGG.get().defaultBlockState(), 3);
        ShadowEgg egg = (ShadowEgg) level.getBlockEntity(c);
        egg.adoptedBy(player);
        return egg;
    }

    private final List<ShadowEgg> eggs = new ArrayList<>();
    private UUID id;
    private boolean sex;

    private void raise() {
        step(5, () -> {
            platform(210);
            level.setDayTime(5000);
            eggs.add(nursery(0, true, true, true, null));
            eggs.add(nursery(1, false, true, true, null));
            eggs.add(nursery(2, true, false, false, null));
            eggs.add(nursery(3, true, true, true, Blocks.LAVA.defaultBlockState()));
            eggs.add(nursery(4, true, true, true, Blocks.BLUE_ICE.defaultBlockState()));
            for (int i = 0; i < 2; i++) eggs.get(i).soak(24000);
            BlockPos cold = lab.offset(-20 + 4 * 8, 1, -18);
            for (BlockPos p : BlockPos.betweenClosed(cold.offset(-2, -1, -2), cold.offset(2, -1, 2))) level.setBlock(p, Blocks.BLUE_ICE.defaultBlockState(), 2);
        });
        step(400, () -> {
            StringBuilder b = new StringBuilder();
            String[] names = {"a favor", "a la luz", "sin lecho ni agua ni veneno", "sin veneno, con lava debajo", "sobre hielo azul"};
            for (int i = 0; i < 5; i++) b.append(names[i]).append(": ").append(eggs.get(i).getState()).append(" ritmo ").append(String.format("%.2f", eggs.get(i).getRate())).append(" avance ").append(String.format("%.5f", eggs.get(i).getProgress())).append(" (").append(Incubation.at(level, eggs.get(i).getBlockPos(), true)).append("); ");
            check("condiciones del huevo", eggs.get(0).getRate() == 1 && eggs.get(0).getProgress() > 0 && eggs.get(1).getRate() == 0 && eggs.get(1).getProgress() == 0 && eggs.get(2).getRate() > 0 && eggs.get(2).getRate() < 0.3 && eggs.get(4).getRate() == 0, b);
            double days = 1 / (eggs.get(0).getProgress() / 380 * 24000);
            check("tarda lo configurado", Math.abs(days - DragonConfig.get(DragonConfig.INCUBATION_DAYS)) < 0.6, String.format("%.2f dias", days));
            // Recogerlo y volver a ponerlo no pierde nada
            ShadowEgg e = eggs.get(0);
            e.setProgress(0.5);
            id = e.getEggId();
            BlockPos at = e.getBlockPos();
            List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(level.getBlockState(at), level, at, e);
            level.removeBlock(at, false);
            player.setItemInHand(InteractionHand.MAIN_HAND, drops.get(0).copy());
            level.setBlock(at, DragonContent.EGG.get().defaultBlockState(), 3);
            DragonContent.EGG.get().setPlacedBy(level, at, level.getBlockState(at), player, drops.get(0));
            ShadowEgg again = (ShadowEgg) level.getBlockEntity(at);
            CompoundTag tag = again.saveWithFullMetadata();
            ShadowEgg copy = new ShadowEgg(at, level.getBlockState(at));
            copy.load(tag);
            check("recogerlo y guardarlo conserva todo", drops.size() == 1 && id.equals(again.getEggId()) && again.getProgress() == 0.5 && id.equals(copy.getEggId()) && copy.getProgress() == 0.5 && copy.saveWithFullMetadata().equals(tag), "avance " + again.getProgress() + ", identidad " + again.getEggId());
            again.soak(24000);
            again.setProgress(0.79);
            eggs.set(0, again);
        });
        step(5, () -> player.moveTo(lab.getX() - 20, lab.getY() + 1, lab.getZ() - 12, 0, 0));
        step(30, () -> eggs.get(0).setProgress(0.85));
        step(30, () -> {
            check("se agrieta poco a poco", level.getBlockState(eggs.get(0).getBlockPos()).getValue(ShadowEggBlock.CRACKS) == 1, level.getBlockState(eggs.get(0).getBlockPos()));
            eggs.get(0).setProgress(0.99999);
        });
        step(400, () -> {}, () -> !level.getBlockState(eggs.get(0).getBlockPos()).is(DragonContent.EGG.get()), () -> {
            List<DragonSombrio> born = level.getEntitiesOfClass(DragonSombrio.class, new AABB(eggs.get(0).getBlockPos()).inflate(8));
            cub = born.isEmpty() ? null : born.get(0);
            check("nace una cria", born.size() == 1 && cub.getStage() == Stage.HATCHLING && cub.getUUID().equals(id) && player.getUUID().equals(cub.getOwnerUUID()), "en " + time + " ticks: " + born.size() + (cub == null ? "" : ", confianza " + cub.getTrust() + ", " + cub.temper + ", caja " + cub.getBbWidth() + "x" + cub.getBbHeight()));
            // El mismo huevo otra vez, como si una recarga lo hubiera repetido
            BlockPos at = eggs.get(1).getBlockPos();
            CompoundTag tag = eggs.get(1).saveWithFullMetadata();
            tag.putUUID("Egg", id);
            eggs.get(1).load(tag);
            DragonSombrio twin = eggs.get(1).born(level, at);
            check("un huevo repetido no da otra cria", twin == null && !level.getBlockState(at).is(DragonContent.EGG.get()), "gemelo: " + twin);
        });
        step(60, () -> {
            if (cub == null) return;
            sex = cub.isFemale();
            // Comida, caricias y tiempo: la confianza sube poco a poco
            int t0 = cub.getTrust();
            cub.eat(-12);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SPIDER_EYE, 8));
            cub.interact(player, InteractionHand.MAIN_HAND);
            int t1 = cub.getTrust();
            check("darle de comer", t1 > t0 && t1 < DragonSombrio.OBEYS && cub.getFood() > 5 && player.getMainHandItem().getCount() == 7, "confianza " + t0 + " -> " + t1 + ", comida " + cub.getFood());
            check("no se deja montar de cria", !player.startRiding(cub), "no");
            check("no obedece todavia", !cub.obeys(), cub.bondName());
        });
        step(80, () -> {
            if (cub == null) return;
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            int t1 = cub.getTrust();
            cub.interact(player, InteractionHand.MAIN_HAND);
            int t2 = cub.getTrust();
            cub.interact(player, InteractionHand.MAIN_HAND);
            check("acariciarlo cuenta, pero no sin parar", t2 > t1 && cub.getTrust() == t2, t1 + " -> " + t2 + " -> " + cub.getTrust());
            cub.hurt(level.damageSources().playerAttack(player), 1);
            check("pegarle se paga", cub.getTrust() < t2 && cub.getTarget() != player, cub.getTrust());
        });
        step(300, () -> {
            if (cub == null) return;
            begin(cub);
            if (!level.players().contains(player)) level.players().add(player);
            cub.moveTo(lab.getX() - 6, lab.getY(), lab.getZ() + 6, 0, 0);
            player.moveTo(lab.getX() + 10, lab.getY(), lab.getZ() + 6, 0, 0);
            player.setOnGround(true);
        }, () -> {
            if (cub == null) return true;
            watch(cub);
            return cub.distanceTo(player) < 6;
        }, () -> { if (cub != null) check("la cria sigue a su cuidador", cub.distanceTo(player) < 9, "a " + (int) cub.distanceTo(player) + " bloques en " + time + " ticks; " + seen()); });
        step(40, () -> {
            if (cub == null) return;
            // Crece hasta adulta sin dejar de ser ella
            StringBuilder b = new StringBuilder();
            float before = cub.getBbWidth();
            boolean smooth = true;
            cub.setTrust(700);
            for (int i = 0; i < 4000 && !(cub.getStage() == Stage.ADULT && cub.getGrowth() >= 1); i++) {
                Stage s = cub.getStage();
                cub.grow(2400 / 8.0);
                if (cub.getBbWidth() > before * 1.12F || cub.getBbWidth() < before * 0.93F) {
                    smooth = false;
                    b.append("salto de ").append(before).append(" a ").append(cub.getBbWidth()).append("; ");
                }
                before = cub.getBbWidth();
                if (s != cub.getStage()) b.append(s.file).append(" -> ").append(cub.getStage().file).append(String.format(" a los %.1f dias, ancho %.2f, vida %.0f; ", i * 300 / 24000.0, before, cub.getMaxHealth()));
            }
            check("crece por etapas sin saltos", smooth && cub.getStage() == Stage.ADULT, b);
            check("al crecer conserva lo suyo", cub.getUUID().equals(id) && cub.isFemale() == sex && player.getUUID().equals(cub.getOwnerUUID()) && cub.getTrust() == 700, "sexo, cuidador, confianza " + cub.getTrust() + ", " + cub.temper + ", vida " + cub.getHealth() + "/" + cub.getMaxHealth() + ", ancho " + cub.getBbWidth());
            mine = cub;
        });
    }

    private Vec3 stand(int x, int z) { return new Vec3(lab.getX() + x + 0.5, lab.getY(), lab.getZ() + z + 0.5); }

    private void powers() {
        step(40, () -> {
            if (mine == null) return;
            if (mine.isFlying()) mine.setFlying(false);
            mine.moveTo(lab.getX(), lab.getY(), lab.getZ() + 2, 0, 0);
            mine.play(DragonAct.NONE);
            player.moveTo(lab.getX() + 3, lab.getY(), lab.getZ() + 2, 0, 0);
        });
        step(40, () -> {
            if (mine == null) return;
            FakePlayer other = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.fromString("99999999-2222-3333-4444-555555555555"), "Otro"));
            other.moveTo(lab.getX() - 3, lab.getY(), lab.getZ() + 2, 0, 0);
            check("no lo monta cualquiera", !other.startRiding(mine), "otro jugador");
            mine.setTrust(500);
            check("ni sin confianza", !player.startRiding(mine), "confianza 500");
            mine.setTrust(900);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            mine.interact(player, InteractionHand.MAIN_HAND);
            check("su cuidador si", player.getVehicle() == mine && mine.ridden(), "montado; asiento a " + String.format("%.2f", player.getY() - mine.getY()) + " bloques del suelo");
        });
        for (Power p : Power.values()) step(p == Power.BREATH ? 130 : 75, () -> {
            if (mine == null) return;
            mine.moveTo(lab.getX(), lab.getY(), lab.getZ() - 6, 0, 0);
            mine.yHeadRot = 0;
            player.setYRot(0);
            player.setXRot(4);
            cow = mob(EntityType.HUSK, stand(0, 8).add(0, 0.1, 0), 300, false);
            prey = mob(EntityType.COW, stand(0, 9).add(3, 0.1, 0), 300, false);
            player.setHealth(20);
            check("puede usar " + p, mine.use(p), "fuerza " + mine.getEnergy());
        }, () -> mine == null, () -> {
            if (mine == null) return;
            boolean ok = switch (p) {
                case BREATH -> prey.getHealth() < 300 && prey.hasEffect(MobEffects.POISON);
                case WAVE -> cow.getHealth() < 300 && cow.hasEffect(MobEffects.DARKNESS);
                case ROAR -> cow.hasEffect(MobEffects.WEAKNESS);
                case VEIL -> mine.isVeiled();
            };
            check("efecto de " + p, ok, "zombi " + (int) cow.getHealth() + " " + cow.getActiveEffects().stream().map(e -> e.getEffect().getDescriptionId()).toList() + ", vaca " + (int) prey.getHealth() + " " + prey.getActiveEffects().stream().map(e -> e.getEffect().getDescriptionId() + "x" + (e.getAmplifier() + 1)).toList());
            check("al jinete no le toca " + p, player.getHealth() == 20 && player.getActiveEffects().isEmpty() && mine.getHealth() > 0, "vida " + player.getHealth());
            check("descansa despues de " + p, !mine.use(p), "espera " + mine.rest[p.ordinal()] + " ticks");
            cow.discard();
            prey.discard();
            if (mine.getAct().breath()) mine.play(DragonAct.NONE);
        });
        step(5, () -> {
            if (mine == null) return;
            float h = mine.getHealth();
            mine.invulnerableTime = 0;
            mine.hurt(level.damageSources().generic(), 40);
            float veiled = h - mine.getHealth();
            check("el manto protege", mine.isVeiled() && veiled > 0 && veiled < 30, "de 40 le llegan " + veiled);
            player.stopRiding();
        });
    }

    /** Ir lejos y posarse, y defender a su cuidador. */
    private void travel() {
        step(1600, () -> {
            if (mine == null) return;
            mine.setOrder(DragonSombrio.Order.GUARD);
            mine.settle(nest, false);
            begin(mine);
            player.moveTo(nest.getX(), 320, nest.getZ(), 0, 0);
            if (wild != null) wild.discard();
        }, () -> {
            if (mine == null) return true;
            watch(mine);
            return time > 100 && !mine.isFlying() && mine.onGround() && mine.position().distanceTo(Vec3.atCenterOf(nest)) < 12;
        }, () -> { if (mine != null) check("baja volando de la plataforma al nido", mine.position().distanceTo(Vec3.atCenterOf(nest)) < 16 && landings > 0, "en " + time + " ticks, a " + (int) mine.position().distanceTo(Vec3.atCenterOf(nest)) + " bloques; " + seen()); });
        step(900, () -> {
            if (mine == null) return;
            level.setDayTime(14000);
            mine.setTarget(null);
            mine.calm = 0;
            prey = mob(EntityType.ZOMBIE, ground(nest.getX() - 15, nest.getZ() + 3).add(0, 0.1, 0), 200, true);
            cow = mob(EntityType.COW, ground(nest.getX() - 13, nest.getZ() - 5).add(0, 0.1, 0), 20, true);
            begin(mine);
        }, () -> {
            if (mine == null) return true;
            watch(mine);
            return prey.getHealth() < 120 && time > 100;
        }, () -> {
            if (mine == null) return;
            check("de guardia ataca a los monstruos y no al ganado", prey.getHealth() < 200 && !targets.contains("cow"), "zombi " + (int) prey.getHealth() + " en " + prey.blockPosition() + ", vaca " + cow.getHealth() + ", nido " + nest + "; " + seen());
            prey.discard();
            cow.discard();
        });
    }

    /** Lo que se guarda, y la muerte. */
    private void keep() {
        step(20, () -> {
            level.players().remove(player);
            if (mine == null) return;
            mine.setOrder(DragonSombrio.Order.STAY);
            CompoundTag a = mine.saveWithoutId(new CompoundTag());
            DragonSombrio copy = DragonContent.DRAGON.get().create(level);
            copy.load(a);
            CompoundTag b = copy.saveWithoutId(new CompoundTag());
            List<String> bad = new ArrayList<>();
            for (String k : new String[] {"Stage", "Growth", "Female", "Trust", "Order", "Temper", "Food", "Energy", "Rests", "Home", "Nested", "Caretaker", "Flying", "Veil"}) if (a.get(k) == null || !a.get(k).equals(b.get(k))) bad.add(k + " " + a.get(k) + "/" + b.get(k));
            check("guardar y cargar", bad.isEmpty() && copy.getHealth() == mine.getHealth() && Math.abs(copy.getBbWidth() - mine.getBbWidth()) < 0.01, bad + " vida " + copy.getHealth() + "/" + mine.getHealth());
        });
        step(160, () -> {
            wild = dragon(ground(nest.getX() + 20, nest.getZ() + 20), Stage.ADULT, 1, false, null, 0);
            wild.hurt(level.damageSources().genericKill(), 1e6F);
        }, () -> wild.isRemoved(), () -> {
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, new AABB(wild.blockPosition()).inflate(14));
            check("muere y deja botin", wild.isRemoved() && !items.isEmpty(), "en " + time + " ticks: " + items.stream().map(i -> i.getItem().toString()).toList());
            items.forEach(Entity::discard);
        });
        step(20, () -> {
            if (mine == null) return;
            // Un huevo a medias y el dragon criado: se comprueban al volver a abrir el mundo
            BlockPos at = lab.offset(20, 0, 20);
            level.setBlock(at, DragonContent.EGG.get().defaultBlockState(), 3);
            ShadowEgg egg = (ShadowEgg) level.getBlockEntity(at);
            egg.adoptedBy(player);
            egg.setProgress(0.4);
            eggAt = at;
        });
        step(40, () -> {
            if (mine == null) return;
            ShadowEgg egg = (ShadowEgg) level.getBlockEntity(eggAt);
            try {
                Files.writeString(RECORD, mine.getUUID() + "\n" + digest(mine) + "\n" + eggAt.asLong() + "\n" + egg.getEggId() + "\n" + mine.blockPosition().asLong());
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            note("para la recarga", digest(mine) + "; huevo " + egg.getEggId() + " " + egg.getProgress());
        });
    }

    private static String digest(DragonSombrio d) { return d.getStage() + " " + String.format("%.3f", d.getGrowth()) + " hembra=" + d.isFemale() + " confianza=" + d.getTrust() / 20 + " " + d.getOrder() + " " + d.temper + " cuidador=" + d.getOwnerUUID() + " casa=" + d.home().toShortString(); }

    /** Con el mundo cerrado y vuelto a abrir. */
    public static int reload(ServerLevel level) {
        try {
            List<String> was = Files.readAllLines(RECORD);
            BlockPos egg = BlockPos.of(Long.parseLong(was.get(2))), at = BlockPos.of(Long.parseLong(was.get(4)));
            DragonTest t = new DragonTest(level);
            t.load(at, 48, true);
            t.load(egg, 16, true);
            t.step(600, () -> {}, () -> t.time > 60 && level.getEntity(UUID.fromString(was.get(0))) != null, () -> {
                List<? extends DragonSombrio> all = level.getEntities(DragonContent.DRAGON.get(), d -> d.getUUID().toString().equals(was.get(0)));
                check("el dragon sigue ahi al reabrir", all.size() == 1 && digest(all.get(0)).equals(was.get(1)), all.size() + ": " + (all.isEmpty() ? "" : digest(all.get(0))) + " / antes " + was.get(1));
                check("el huevo sigue ahi al reabrir", level.getBlockEntity(egg) instanceof ShadowEgg e && e.getEggId().toString().equals(was.get(3)) && e.getProgress() >= 0.4, level.getBlockEntity(egg) instanceof ShadowEgg e ? e.getEggId() + " " + e.getProgress() : "no esta");
            });
            MinecraftForge.EVENT_BUS.register(t);
        } catch (IOException e) {
            LOG.error("DRAGON FALLO: no hay con que comparar", e);
        }
        return 1;
    }
}
