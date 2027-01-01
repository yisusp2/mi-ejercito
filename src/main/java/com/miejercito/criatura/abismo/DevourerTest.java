package com.miejercito.criatura.abismo;

import com.miejercito.ModWorld;
import com.miejercito.TerrainGenerator;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/** Pruebas del Devorador Abisal en un servidor de verdad (orden de operador "/reino prueba_devorador"). Escribe el resultado en el registro. */
public final class DevourerTest {
    private static final Logger LOG = LogUtils.getLogger();
    private final ServerLevel level;
    private final Map<String, BlockPos> sites = new HashMap<>();
    private DevoradorAbisal beast;
    private LivingEntity other;
    private int stage = -1, time;
    private long nanos, started, window;
    private int ticks, age, frozen;

    // Lo que se va viendo en cada prueba
    private final Map<String, Integer> moods = new LinkedHashMap<>(), acts = new LinkedHashMap<>();
    private final TreeSet<String> targets = new TreeSet<>();
    private Vec3 from, last;
    private double path, climb, fastest, turned, farthest;
    private int inRock, samples, still, longestStill, lastAct, hits;
    private float health, yaw;

    private DevourerTest(ServerLevel level) { this.level = level; }

    public static int run(ServerLevel level) {
        DevourerTest test = new DevourerTest(level);
        var geography = ((TerrainGenerator) level.getChunkSource().getGenerator()).geography();
        int[] land = geography.abyssLand(0, 0);
        for (var d : geography.depths(land[0], land[1], land[2])) test.sites.put(d.kind(), new BlockPos(d.x(), d.y(), d.z()));
        test.facts();
        MinecraftForge.EVENT_BUS.register(test);
        return 1;
    }

    private void facts() {
        TreeSet<String> homes = new TreeSet<>();
        level.registryAccess().registryOrThrow(Registries.BIOME).entrySet().forEach(e -> {
            for (MobCategory category : MobCategory.values())
                for (var s : e.getValue().getMobSettings().getMobs(category).unwrap()) if (s.type == AbyssCreatures.DEVORADOR.get()) homes.add(e.getKey().location() + " (" + category.getName() + ", grupos de " + s.minCount + " a " + s.maxCount + ")");
        });
        LOG.info("DEVORADOR biomas donde aparece: {}", homes);
        for (String id : new String[] {"squid", "dolphin", "cod", "turtle", "drowned", "guardian", "elder_guardian", "zombie", "axolotl", "cow"}) {
            var e = EntityType.byString("minecraft:" + id).orElseThrow().create(level);
            if (e instanceof LivingEntity living) LOG.info("DEVORADOR presa {}: {}", id, DevoradorAbisal.RULES.prey(living));
        }
    }

    private void load(BlockPos at, int reach, boolean on) {
        for (int x = (at.getX() - reach) >> 4; x <= (at.getX() + reach) >> 4; x++) for (int z = (at.getZ() - reach) >> 4; z <= (at.getZ() + reach) >> 4; z++) level.setChunkForced(x, z, on);
    }

    /** Los mismos sitios que sortearia el juego alrededor de un jugador que esta ahi: cuantos valdrian. */
    private void chances(String name, BlockPos player) {
        RandomSource random = RandomSource.create(5);
        int tries = 60000, good = 0, abyss = 0;
        for (int i = 0; i < tries; i++) {
            int x = player.getX() + random.nextInt(209) - 104, z = player.getZ() + random.nextInt(209) - 104;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1, y = level.getMinBuildHeight() + random.nextInt(Math.max(1, top - level.getMinBuildHeight() + 1));
            BlockPos at = new BlockPos(x, y, z);
            if (level.getBiome(at).is(ModWorld.ABYSS)) abyss++;
            if (at.distSqr(player) < 88 * 88 || !level.getFluidState(at).is(net.minecraft.tags.FluidTags.WATER)) continue;
            if (AbyssCreatures.suits(level, at)) good++;
        }
        // 289 chunks cada 400 ticks, tres grupos de unos dos intentos y medio
        double perHour = 3600.0 / 20 * 289 * 7.5 * good / tries, hours = DevourerConfig.get(DevourerConfig.RARITY) / Math.max(1e-9, perHour);
        LOG.info("DEVORADOR aparicion en {}: en el bioma {} de {}, sitios validos {} -> uno cada {} horas de media", name, abyss, tries, good, good == 0 ? "infinitas" : String.format("%.1f", hours));
    }

    private DevoradorAbisal put(Vec3 at, float yaw) {
        DevoradorAbisal b = AbyssCreatures.DEVORADOR.get().create(level);
        b.moveTo(at.x, at.y, at.z, yaw, 0);
        b.yBodyRot = b.yHeadRot = yaw;
        b.settle(BlockPos.containing(at));
        b.roam = 40;
        level.addFreshEntity(b);
        return b;
    }

    private <T extends Mob> T mob(EntityType<T> type, Vec3 at, double life, boolean ai) {
        T m = type.create(level);
        m.moveTo(at.x, at.y, at.z, 0, 0);
        m.setPersistenceRequired();
        m.setNoAi(!ai);
        if (life > 0) {
            m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(life);
            m.setHealth((float) life);
        }
        level.addFreshEntity(m);
        return m;
    }

    /** Agua amplia cerca de un sitio. */
    private Vec3 water(BlockPos at, int up) {
        RandomSource random = RandomSource.create(9);
        for (int i = 0; i < 4000; i++) {
            Vec3 p = new Vec3(at.getX() + random.nextInt(81) - 40, at.getY() + up + random.nextInt(40), at.getZ() + random.nextInt(81) - 40);
            if (Waters.roomy(level, p.add(0, 3, 0))) return p;
        }
        LOG.error("DEVORADOR FALLO: no hay agua amplia en {}", at);
        return Vec3.atCenterOf(at).add(0, up, 0);
    }

    private void begin() {
        moods.clear();
        acts.clear();
        targets.clear();
        from = last = beast.position();
        path = climb = fastest = turned = farthest = 0;
        frozen = 0;
        inRock = samples = still = longestStill = hits = 0;
        lastAct = beast.getActCount();
        nanos = 0;
        yaw = beast.getYRot();
    }

    private void watch() {
        // Fuera de los chunks activos el juego congela a cualquier criatura: eso no es un atasco
        if (beast.tickCount == age) {
            frozen++;
            return;
        }
        age = beast.tickCount;
        if (stage == 1 && other != null) other.setDeltaMovement(0.1, 0, 0);
        moods.merge(beast.getMood().name(), 1, Integer::sum);
        if (beast.getActCount() != lastAct) {
            lastAct = beast.getActCount();
            if (beast.getAct() != DevourerAct.NONE) acts.merge(beast.getAct().name(), 1, Integer::sum);
        }
        if (beast.landed) {
            hits++;
            if (beast.getAct() != DevourerAct.RAM) beast.landed = beast.getActTime() < beast.getAct().to;
        }
        if (beast.getTarget() != null) targets.add(EntityType.getKey(beast.getTarget().getType()).getPath());
        Vec3 now = beast.position();
        double d = now.distanceTo(last);
        path += d;
        fastest = Math.max(fastest, d);
        climb = Math.max(climb, Math.abs(now.y - from.y));
        farthest = Math.max(farthest, now.distanceTo(from));
        turned = Math.max(turned, Math.abs(net.minecraft.util.Mth.wrapDegrees(beast.getYRot() - yaw)));
        yaw = beast.getYRot();
        still = d < 0.02 && beast.getMood() != DevoradorAbisal.Mood.RESTING ? still + 1 : 0;
        longestStill = Math.max(longestStill, still);
        last = now;
        if (time % 5 == 0) {
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (DevourerPart part : beast.body()) {
                samples++;
                Vec3 c = part.centre();
                if (!Waters.open(level, at, c.x, c.y, c.z)) inRock++;
            }
        }
    }

    private void report(String name) {
        // Una pausa dura como mucho doscientos ticks
        if (longestStill > 280) LOG.error("DEVORADOR FALLO: atascado {} ticks en {}", longestStill, name);
        LOG.info("DEVORADOR {}: vida {}/{}, recorrido {} bloques, lejos {}, desnivel {}, velocidad maxima {} b/s, giro maximo {} grados/tick, parado como mucho {} ticks, congelado {}, cuerpo en la roca {} de {} muestras, animos {}, gestos {}, objetivos {}",
                name, (int) beast.getHealth(), (int) beast.getMaxHealth(), (int) path, (int) farthest, (int) climb, String.format("%.1f", fastest * 20), String.format("%.1f", turned), longestStill, frozen, inRock, samples, moods, acts, targets);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            started = System.nanoTime();
            return;
        }
        nanos += System.nanoTime() - started;
        window += System.nanoTime() - started;
        if (++ticks % 200 == 0) {
            LOG.info("DEVORADOR ritmo: prueba {}, tick {}, {} ms por tick", stage, ticks, window / 200000000.0);
            window = 0;
        }
        try {
            step();
        } catch (RuntimeException e) {
            LOG.error("DEVORADOR FALLO: excepcion", e);
            end();
        }
    }

    private void end() {
        MinecraftForge.EVENT_BUS.unregister(this);
        LOG.info("DEVORADOR FIN");
    }

    private void next() {
        if (beast != null) beast.discard();
        if (other != null) other.discard();
        beast = null;
        other = null;
        stage++;
        time = 0;
    }

    private void step() {
        time++;
        BlockPos plain = sites.get("llanura"), canyon = sites.get("canon"), trench = sites.get("fosa");
        switch (stage) {
            case -1 -> {
                if (time == 1) load(plain, 144, true);
                if (time == 600) {
                    chances("la llanura abisal, con el jugador a media agua", plain.above(70));
                    chances("la superficie del Abismo", new BlockPos(plain.getX(), 63, plain.getZ()));
                    next();
                }
            }
            // Nado libre en la llanura
            case 0 -> {
                if (time == 1) {
                    beast = put(water(plain, 25), 40);
                    beast.hunger = 2390;
                    begin();
                }
                if (time > 1) watch();
                if (time == 2400) {
                    report("patrulla en la llanura");
                    LOG.info("DEVORADOR tiempo de servidor con uno activo: {} ms por tick", String.format("%.2f", nanos / 1e6 / time));
                    next();
                }
            }
            // Caza: calamares con mucha vida, y dos hostiles a los que no debe hacer caso
            case 1 -> {
                if (time == 1) {
                    Vec3 p = water(plain, 25);
                    beast = put(p, 0);
                    beast.hunger = 0;
                    other = mob(EntityType.SQUID, p.add(4, 4, 30), 900, false);
                    mob(EntityType.DROWNED, p.add(12, 3, 16), 0, false);
                    mob(EntityType.GUARDIAN, p.add(-12, 3, 16), 0, false);
                    begin();
                    health = other.getHealth();
                }
                if (time > 1) watch();
                if (time == 2400) {
                    report("caza de un calamar quieto");
                    LOG.info("DEVORADOR danio hecho al calamar: {} (le queda {})", health - other.getHealth(), other.getHealth());
                    if (other.getHealth() >= health) LOG.error("DEVORADOR FALLO: no llega a herir a su presa");
                    if (targets.contains("drowned") || targets.contains("guardian")) LOG.error("DEVORADOR FALLO: ataca a un hostil sin motivo");
                    next();
                }
            }
            // Le ataca algo por detras: se defiende con la cola
            case 2 -> {
                if (time == 1) {
                    Vec3 p = water(plain, 25);
                    beast = put(p, 0);
                    beast.hunger = 99999;
                    other = mob(EntityType.DROWNED, p.add(5, 3, -17), 900, false);
                    begin();
                    health = other.getHealth();
                }
                if (time > 1) watch();
                if (time == 30) beast.tail2.hurt(level.damageSources().mobAttack(other), 20);
                if (time == 1200) {
                    report("defensa ante un ataque por detras");
                    LOG.info("DEVORADOR danio hecho al atacante: {}", health - other.getHealth());
                    if (!acts.containsKey("TAIL_LEFT") && !acts.containsKey("TAIL_RIGHT")) LOG.error("DEVORADOR FALLO: no usa la cola");
                    next();
                }
            }
            // Presas de verdad que se mueven y mueren: tiene que dejar de cazar al saciarse
            case 3 -> {
                if (time == 1) {
                    Vec3 p = water(plain, 25);
                    beast = put(p, 0);
                    beast.hunger = 0;
                    for (int i = 0; i < 4; i++) mob(EntityType.GLOW_SQUID, p.add(i * 5 - 8, 3, 26 + i * 3), 0, true);
                    begin();
                }
                if (time > 1) watch();
                if (time == 2000) {
                    report("caza de calamares brillantes");
                    LOG.info("DEVORADOR hambre al acabar: {} ticks hasta volver a cazar; quedan {} calamares", beast.hunger, level.getEntitiesOfClass(net.minecraft.world.entity.GlowSquid.class, beast.getBoundingBox().inflate(120)).size());
                    next();
                }
            }
            // Terreno dificil: un canion y una fosa
            case 4 -> {
                if (time == 1) load(canyon, 144, true);
                if (time == 300) {
                    beast = put(water(canyon, 10), 130);
                    beast.hunger = 2390;
                    begin();
                    time = 300;
                }
                if (time > 300) watch();
                if (time == 5100) {
                    report("patrulla en el canion");
                    load(canyon, 144, false);
                    next();
                }
            }
            case 5 -> {
                if (time == 1) load(trench, 144, true);
                if (time == 300) {
                    beast = put(water(trench, 30), 220);
                    beast.hunger = 2390;
                    begin();
                    time = 300;
                }
                if (time > 300) watch();
                if (time == 2700) {
                    report("patrulla en la fosa");
                    beast.setHealth(60);
                    LivingEntity foe = mob(EntityType.DROWNED, beast.position().add(0, 3, 20), 0, false);
                    beast.hurt(level.damageSources().mobAttack(foe), 20);
                    begin();
                    time = 2700;
                }
                if (time == 2760) {
                    LOG.info("DEVORADOR malherido: animo {}", beast.getMood());
                    if (beast.getMood() != DevoradorAbisal.Mood.RETREATING) LOG.error("DEVORADOR FALLO: no se retira");
                    beast.hurt(level.damageSources().genericKill(), 1e6F);
                }
                if (time == 2860) LOG.info("DEVORADOR muriendo: gesto {}, sigue en el mundo {}", beast.getAct(), !beast.isRemoved());
                if (time == 2920) {
                    LOG.info("DEVORADOR muerto: retirado {}, botin {}", beast.isRemoved(), level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, beast.getBoundingBox().inflate(40)).stream().map(i -> i.getItem().toString()).toList());
                    if (!beast.isRemoved()) LOG.error("DEVORADOR FALLO: no desaparece al morir");
                    load(trench, 144, false);
                    load(plain, 144, false);
                    next();
                    end();
                }
            }
            default -> end();
        }
    }
}
