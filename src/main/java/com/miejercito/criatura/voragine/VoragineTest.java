package com.miejercito.criatura.voragine;

import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;

/** Pruebas de la Gran Voragine en un servidor de verdad ("/reino prueba_voragine") y la orden que dice donde esta la mas cercana. */
public final class VoragineTest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Path RECORD = Path.of("voragine-prueba.txt");

    private record Step(int most, Runnable begin, BooleanSupplier until, Runnable end) {}

    private final ServerLevel level;
    private final VoragineWorld world;
    private final Deque<Step> steps = new ArrayDeque<>();
    private Step now;
    private int time;
    private Individual one;
    private GranVoragine v;
    private FakePlayer player;
    private BlockPos home;
    private Mob prey;
    private final Map<String, Integer> moods = new LinkedHashMap<>(), acts = new LinkedHashMap<>();
    private final List<String> story = new ArrayList<>();
    private int lastAct, outMost, peeks;
    private double path, leap, bend, tight, highest, shallow, clean, ghostGap;
    private Vec3 last;
    private String edge;
    private long nanos, ticks, began, bytes;
    private final Track ghost = new Track();
    private long print;

    private VoragineTest(ServerLevel level) {
        this.level = level;
        world = VoragineWorld.get(level);
    }

    private static void check(String what, boolean good, Object detail) { LOG.info("VORAGINE {} {}: {}", good ? "bien" : "FALLO", what, detail); }

    private static void note(String what, Object detail) { LOG.info("VORAGINE dato {}: {}", what, detail); }

    private void step(int most, Runnable begin, BooleanSupplier until, Runnable end) { steps.add(new Step(most, begin, until, end)); }

    private void step(int wait, Runnable end) { steps.add(new Step(wait, () -> {}, () -> false, end)); }

    /** Donde esta la mas cercana, para quien no quiera pasarse dias buscandola. */
    public static int find(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        VoragineWorld w = VoragineWorld.get(level);
        Individual near = w.closest(level, source.getPosition().x, source.getPosition().z, level.dimension() == net.minecraft.world.level.Level.OVERWORLD ? 7 : 0);
        if (near == null) {
            source.sendFailure(Component.translatable("msg.miejercito.voragine.ninguna"));
            return 0;
        }
        Vec3 p = near.tip();
        int y = Ground.guess(level, p.x, p.z), far = (int) p.subtract(source.getPosition()).horizontalDistance();
        source.sendSuccess(() -> Component.translatable("msg.miejercito.voragine.cerca", Mth.floor(p.x), y, Mth.floor(p.z), far, (int) (y - p.y), (int) Anatomy.length(near.rings), Component.translatable("msg.miejercito.voragine.estado_" + near.mood.name().toLowerCase(java.util.Locale.ROOT))), false);
        return 1;
    }

    public static int run(ServerLevel level) {
        VoragineTest t = new VoragineTest(level);
        t.plan();
        MinecraftForge.EVENT_BUS.register(t);
        return 1;
    }

    /** Despues de cerrar y abrir el mundo. */
    public static int reload(ServerLevel level) {
        try {
            String before = Files.readString(RECORD), after = "";
            for (Individual i : VoragineWorld.get(level).all) if (before.startsWith(i.id.toString())) after = describe(i);
            check("sigue ahi al reabrir el mundo, con su camino", !after.isEmpty() && roughly(before, after), "antes " + before + " / ahora " + after);
        } catch (IOException e) {
            check("sigue ahi al reabrir el mundo, con su camino", false, e);
        }
        LOG.info("VORAGINE FIN");
        return 1;
    }

    /** Puede haber andado algo entre el guardado y la comprobacion, pero no mucho. */
    private static boolean roughly(String a, String b) {
        String[] p = a.split(";"), q = b.split(";");
        return p[0].equals(q[0]) && p[1].equals(q[1]) && Math.abs(Double.parseDouble(p[2]) - Double.parseDouble(q[2])) < 1 && Math.hypot(Double.parseDouble(p[3]) - Double.parseDouble(q[3]), Double.parseDouble(p[4]) - Double.parseDouble(q[4])) < 120;
    }

    private static String describe(Individual i) {
        Vec3 h = i.tip();
        return i.id + ";" + i.rings + ";" + i.health + ";" + Math.round(h.x) + ";" + Math.round(h.z) + ";" + (i.track.last() - i.track.first());
    }

    private void load(BlockPos at, int reach, boolean on) { for (int x = (at.getX() - reach) >> 4; x <= (at.getX() + reach) >> 4; x++) for (int z = (at.getZ() - reach) >> 4; z <= (at.getZ() + reach) >> 4; z++) level.setChunkForced(x, z, on); }

    private <T extends Mob> T mob(EntityType<T> type, double x, double z, double life, boolean ai) {
        T m = type.create(level);
        m.moveTo(x, Ground.top(level, x, z), z, 0, 0);
        m.setPersistenceRequired();
        m.setNoAi(!ai);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(life);
        m.setHealth((float) life);
        m.addTag("prueba");
        level.addFreshEntity(m);
        return m;
    }

    // ---------- Seguimiento ----------

    private void begin() {
        moods.clear();
        acts.clear();
        story.clear();
        outMost = peeks = 0;
        path = leap = bend = highest = ghostGap = 0;
        tight = shallow = 1e9;
        last = v.head();
        lastAct = v.getActCount();
    }

    private void watch() {
        if (one != null && one.body != null && v != null && one.body != v) v = one.body;
        if (v == null || v.isRemoved() || last == null) return;
        String m = one.mood.name();
        moods.merge(m, 1, Integer::sum);
        if (story.isEmpty() || !story.get(story.size() - 1).equals(m)) story.add(m);
        if (v.getActCount() != lastAct) {
            lastAct = v.getActCount();
            acts.merge(v.getAct().name(), 1, Integer::sum);
        }
        Vec3 h = v.head();
        double step = h.distanceTo(last);
        path += step;
        leap = Math.max(leap, step);
        last = h;
        int y = Ground.top(level, h.x, h.z);
        if (y != Ground.NONE) {
            highest = Math.max(highest, h.y - y);
            double roof = y - h.y - Anatomy.HEAD_RADIUS;
            if (roof < shallow && one.mood == Mood.EXPLORING) edge = one.motion.why(level);
            shallow = Math.min(shallow, roof);
            if (roof < -4) peeks++;
        }
        int out = 0;
        for (net.minecraftforge.entity.PartEntity<?> p : v.getParts()) if (((VoraginePart) p).solid) out++;
        outMost = Math.max(outMost, out);
        if (time % 5 == 0) form();
        // Un cliente de mentira, con lo que de verdad viaja por la red
        if (!ghost.empty()) {
            ghost.glide();
            if (time > 20 && time % 7 == 0) for (double b = 0; b < one.length(); b += 9) {
                double s = ghost.head - b;
                ghostGap = Math.max(ghostGap, ghost.point(s).distanceTo(one.track.point(s)));
            }
        }
    }

    /** Lo que se doblan dos anillos seguidos y lo que se acercan dos que no lo son (1 = piel con piel). */
    private void form() {
        int n = one.rings;
        Vec3[] p = new Vec3[n];
        Vec3 before = null;
        for (int i = 0; i < n; i++) {
            double s = one.track.head - Anatomy.behind(i);
            p[i] = one.track.point(s);
            Vec3 d = one.track.way(s);
            if (before != null) bend = Math.max(bend, Math.toDegrees(Math.acos(Mth.clamp(d.dot(before), -1, 1))));
            before = d;
            for (int k = 0; k < i - 5; k++) tight = Math.min(tight, p[i].distanceTo(p[k]) / (Anatomy.girth(Anatomy.behind(i), n) + Anatomy.girth(Anatomy.behind(k), n)));
        }
    }

    private String seen() {
        return String.format(java.util.Locale.ROOT, "recorrido %.0f, mayor paso %.2f, doblez %.1f grados, separacion minima %.2f, cabeza a %.0f de alto, tierra minima %.1f, partes fuera %d de %d, desfase del cliente %.2f; estados %s; gestos %s", path, leap, bend, tight, highest, shallow, outMost, v.getParts().length, ghostGap, story.size() > 14 ? moods : story, acts);
    }

    /** Huella de los bloques de alrededor, para ver que no ha cambiado ninguno. */
    private long footprint() {
        long h = 7;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = -200; x <= 200; x += 2) for (int z = -200; z <= 200; z += 2) {
            int y = Ground.top(level, home.getX() + x, home.getZ() + z);
            if (y == Ground.NONE) continue;
            for (int k = -24; k < 1; k += 2) h = h * 31 + Block.getId(level.getBlockState(at.set(home.getX() + x, y + k, home.getZ() + z)));
            h = h * 31 + y;
        }
        return h;
    }

    private void clear() {
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(home).inflate(600, 300, 600), e -> e != v)) m.discard();
        prey = null;
    }

    /** La devuelve a su casa, bajo tierra y mirando al claro, para que cada prueba empiece igual. */
    private void stage() {
        clear();
        if (one.body != null) v = one.body;
        one.place(VoragineWorld.buried(level, home.getX() - 75, home.getZ(), -90, one.length(), 14), -90);
        v.settle(true);
        spot = open(home.getX(), home.getZ());
    }

    private void calm(Mood mood, int left) {
        v.mind.ready();
        v.mind.forget();
        v.mind.mood(mood, left);
        one.calm = 0;
        one.show = 99999;
    }

    /** Un claro cerca de ese punto. */
    private Vec3 open(double x, double z) {
        for (int i = 0; i < 400; i++) {
            double a = i * 2.4, r = 7 * Math.sqrt(i), px = x + Math.cos(a) * r, pz = z + Math.sin(a) * r;
            if (!Ground.opening(level, px, pz, 12, 8)) continue;
            Vec3 at = new Vec3(px, Ground.top(level, px, pz), pz);
            // Ni dentro de un arbol ni junto a un cactus: quien se ponga ahi se haria danio, y eso tambien se oye
            if (level.getBlockStates(new AABB(at, at).inflate(1.6, 0, 1.6).expandTowards(0, 3, 0).move(0, 0.1, 0)).noneMatch(b -> b.blocksMotion() && !b.is(net.minecraft.tags.BlockTags.SAND))) return at;
        }
        return null;
    }

    private Vec3 spot;
    private final List<String> heard = new ArrayList<>();

    private void plan() {
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        survey();
        step(900, () -> {
            one = null;
            for (Individual i : List.copyOf(world.all)) world.remove(i);
            one = world.closest(level, 0, 0, 7);
            if (one == null) {
                check("hay un ejemplar en el mundo", false, "ninguno en 7 regiones");
                steps.clear();
                return;
            }
            // Los golpes se miden en una casa llana: entre barrancos depende de por donde le toque pasar. La mas llana tiene un oasis al lado
            List<Vec3> homes = new ArrayList<>();
            for (int i = -6; i <= 6; i++) for (int j = -6; j <= 6; j++) {
                Vec3 h = VoragineWorld.home(level, i, j);
                if (h != null) homes.add(h);
            }
            homes.sort(java.util.Comparator.comparingInt(h -> VoragineWorld.rough(level, h.x, h.z)));
            StringBuilder list = new StringBuilder();
            for (Vec3 h : homes) list.append((int) h.x).append(' ').append((int) h.z).append(": ").append(VoragineWorld.rough(level, h.x, h.z)).append("; ");
            note("casas y su desnivel", list.toString());
            Vec3 flat = homes.size() > 1 ? homes.get(1) : one.home;
            if (flat != one.home) {
                one.home = flat;
                one.place(VoragineWorld.buried(level, flat.x - 75, flat.z, -90, one.length(), 14), -90);
            }
            home = BlockPos.containing(one.home.x, 70, one.home.z);
            // Lo trae a su casa para probarlo con los chunks justos
            double low = -1e9;
            for (double b = 0; b < one.length(); b += 10) low = Math.max(low, one.track.point(one.track.head - b).y + Anatomy.GIRTH - Ground.guess(level, one.track.point(one.track.head - b).x, one.track.point(one.track.head - b).z));
            check("nace entero bajo tierra", low < -4, "casa " + home.toShortString() + ", anillos " + one.rings + ", largo " + (int) Anatomy.length(one.rings) + " bloques, lo mas alto a " + (int) low + " de la superficie");
            load(home, 260, true);
        }, () -> time > 200 && time % 20 == 0 && Ground.loaded(level, home.getX() + 255, home.getZ() + 255) && Ground.loaded(level, home.getX() - 255, home.getZ() - 255) && Ground.loaded(level, home.getX() - 255, home.getZ() + 255) && level.isPositionEntityTicking(home.offset(200, 0, 200)), () -> {
            player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.fromString("22222222-1111-3333-4444-555555555555"), "sonda"));
            player.moveTo(home.getX(), 300, home.getZ(), 0, 0);
            if (!level.players().contains(player)) level.players().add(player);
            clear();
            print = footprint();
            VoragineNet.tap = data -> ghost.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(data)), ghost.empty());
        });
        // La entidad sale sola cuando hay alguien cerca
        step(200, () -> {}, () -> one.body != null, () -> {
            v = one.body;
            check("aparece la entidad cuando hay alguien cerca", v != null, v == null ? "no" : v.blockPosition().toShortString() + ", vida " + v.getHealth() + ", partes " + v.getParts().length);
            if (v == null) steps.clear();
        });
        step(900, () -> {
            calm(Mood.TRAVELLING, 2000);
            one.goal = new Vec3(home.getX() + 120, 0, home.getZ() - 90);
            FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
            one.track.write(b, true);
            note("camino entero al empezar a verla", b.readableBytes() + " bytes");
            ghost.read(b, true);
            begin();
            bytes = VoragineNet.sent;
        }, () -> {
            if (time % 300 == 0) one.goal = new Vec3(home.getX() + (time == 300 ? -130 : 60), 0, home.getZ() + (time == 300 ? -20 : 130));
            one.left = 2000;
            return false;
        }, () -> {
            check("avanza bajo tierra sin saltos", path > 280 && leap < 1.2 && shallow > 6, seen());
            check("los anillos ni se separan ni se cruzan", bend < 17 && tight > 0.95, seen());
            check("el cliente ve lo mismo que el servidor", ghostGap < 1.2, String.format("desfase %.2f bloques; %d bytes por segundo", ghostGap, (VoragineNet.sent - bytes) / 45));
        });
        step(1500, () -> {
            calm(Mood.EXPLORING, 2000);
            begin();
        }, () -> {
            one.left = 2000;
            if (one.tip().subtract(one.goal).horizontalDistance() < 40) one.goal = new Vec3(home.getX() + (level.random.nextInt(3) - 1) * 110, 0, home.getZ() + (level.random.nextInt(3) - 1) * 110);
            return false;
        }, () -> check("explora cerca de la superficie sin asomar", peeks < 30 && shallow > -14 && shallow < 16, "asoma " + peeks + " ticks de 1500; donde menos tierra, " + edge + "; " + seen()));
        // Emergencia lenta
        step(2300, () -> {
            stage();
            calm(Mood.EXPLORING, 2000);
            begin();
            if (spot != null) v.mind.emerge(spot, false);
        }, () -> (one.mood == Mood.RETREATING || one.mood == Mood.RESTING) && time > 300 && !v.exposed(), () -> {
            check("emerge despacio y se alza", moods.containsKey("ATTACKING") && highest > 20 && highest < 48, "en " + spot + "; " + seen());
            check("sale y se hunde sin aparecer de golpe", leap < 2 && !v.exposed() && bend < 24, time + " ticks; " + seen());
        });
        step(200, () -> {});
        // Emergencia rapida bajo un objetivo
        step(900, () -> {
            stage();
            if (spot == null) return;
            prey = mob(EntityType.IRON_GOLEM, spot.x, spot.z, 600, false);
            prey.setNoAi(false);
            prey.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            prey.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
            calm(Mood.STALKING, 800);
            v.mind.order(prey, 1);
            v.mind.emerge(spot, true);
            clean = 0;
            begin();
        }, () -> {
            if (prey != null) clean = Math.max(clean, prey.getY() - spot.y);
            return time > 200 && (one.mood == Mood.RETREATING || one.mood == Mood.REPOSITIONING || one.mood == Mood.STALKING) && !v.exposed();
        }, () -> {
            check("la emergencia colosal golpea y lanza", prey != null && prey.getHealth() < 592 && clean > 1, "vida " + (prey == null ? "?" : prey.getHealth()) + " de 600, subio " + String.format("%.1f", clean) + "; " + seen());
            check("el salto es un arco y vuelve a la tierra", highest > 22 && bend < 24 && leap < 2, seen());
        });
        step(260, () -> {});
        // Alzada ante una presa: mordiscos y barridos
        step(2200, () -> {
            stage();
            if (spot == null) return;
            Vec3 f = new Vec3(one.dir.x, 0, one.dir.z).normalize(), at = spot.add(f.scale(42));
            prey = mob(EntityType.IRON_GOLEM, at.x, at.z, 1000, true);
            prey.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            calm(Mood.STALKING, 800);
            v.mind.order(prey, 1);
            v.mind.emerge(spot, false);
            begin();
        }, () -> {
            if (prey != null && one.mood == Mood.ATTACKING) {
                v.mind.order(prey, 1);
                one.left = 400;
            }
            return acts.getOrDefault("BITE", 0) >= 2 && acts.getOrDefault("SWEEP", 0) >= 1 && time % 20 == 0 && v.getAct() == Act.NONE;
        }, () -> {
            check("muerde y barre", acts.containsKey("BITE") && acts.containsKey("SWEEP") && prey != null && prey.getHealth() < 1000, "vida " + (prey == null ? "?" : prey.getHealth()) + " de 1000; " + seen());
            check("sus golpes no la descoyuntan", bend < 31 && tight > 0.8, seen());
            if (one.mood == Mood.ATTACKING) v.mind.leave();
        });
        step(700, () -> {}, () -> !v.exposed(), () -> check("se entierra entera", !v.exposed(), seen()));
        // Por encima de la arena
        step(1700, () -> {
            stage();
            calm(Mood.SURFACING, 440);
            one.goal = new Vec3(home.getX() + 190, 0, home.getZ());
            begin();
        }, () -> one.mood != Mood.SURFACING && !v.exposed(), () -> check("repta por la superficie un rato y se hunde", outMost >= 8 && !v.exposed() && bend < 20, time + " ticks; " + seen()));
        // Su propia cabeza, de principio a fin: una vaca inquieta la despierta
        step(5200, () -> {
            stage();
            calm(Mood.RESTING, 9999);
            Vec3 at = open(home.getX() - 20, home.getZ() + 25);
            if (at == null) return;
            prey = mob(EntityType.COW, at.x, at.z, 900, true);
            begin();
            began = level.getGameTime();
        }, () -> {
            if (prey == null) return true;
            if (time == 40) level.gameEvent(prey, GameEvent.EXPLODE, prey.position());
            if (time < 2600 && time % 6 == 0) level.gameEvent(prey, GameEvent.STEP, prey.position());
            if (time < 2600 && time % 10 == 0) level.gameEvent(prey, GameEvent.HIT_GROUND, prey.position());
            return story.contains("RETREATING") && one.mood == Mood.RESTING;
        }, () -> {
            check("oye, investiga, acecha, ataca y se retira", story.contains("SENSING") && story.contains("INVESTIGATING") && story.contains("STALKING") && story.contains("EMERGING") && story.contains("RETREATING"), (level.getGameTime() - began) + " ticks; historia " + story + "; " + seen());
            check("en calma, no vuelve enseguida", one.calm > 600, one.calm + " ticks de calma");
        });
        step(500, () -> {
            stage();
            calm(Mood.EXPLORING, 9999);
            Vec3 at = open(one.tip().x + 40, one.tip().z);
            prey = at == null ? null : mob(EntityType.COW, at.x, at.z, 900, false);
            heard.clear();
            VoragineEvents.ear = s -> { if (heard.size() < 6) heard.add(s); };
            begin();
        }, () -> false, () -> check("sin vibraciones no ataca", !story.contains("STALKING") && !story.contains("EMERGING"), "historia " + story + "; " + v.mind.quarry() + "; ha oido " + heard));
        // Las casas no son arena
        step(10, () -> {
            clear();
            spot = open(home.getX(), home.getZ());
            boolean before = spot != null && Ground.opening(level, spot.x, spot.z, 11, 8);
            BlockPos at = BlockPos.containing(spot.x, spot.y - 1, spot.z);
            Map<BlockPos, net.minecraft.world.level.block.state.BlockState> was = new LinkedHashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, 0, -4), at.offset(4, 0, 4))) {
                was.put(p.immutable(), level.getBlockState(p));
                level.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
            Mob cow = mob(EntityType.COW, spot.x, spot.z, 20, false);
            check("no sale bajo una construccion ni ataca a quien la pisa", before && !Ground.opening(level, spot.x, spot.z, 11, 8) && !v.mind.prey(cow), "suelo de ladrillo en " + at.toShortString());
            cow.discard();
            was.forEach((p, s) -> level.setBlock(p, s, 2));
        }, () -> false, () -> check("no ha cambiado ni un bloque", footprint() == print, "huella de 400x400 bloques"));
        // Coste
        step(400, () -> {
            calm(Mood.STALKING, 9999);
            prey = mob(EntityType.COW, home.getX() + 20, home.getZ() + 20, 900, true);
            v.mind.order(prey, 0.1);
            nanos = ticks = 0;
        }, () -> {
            v.mind.order(prey, 0.1);
            return false;
        }, () -> note("tiempo de servidor con ella acechando", String.format("%.2f ms por tick", nanos / 1e6 / Math.max(1, ticks))));
        step(400, () -> {
            clear();
            player.moveTo(home.getX() + 30000, 300, home.getZ(), 0, 0);
            nanos = ticks = 0;
        }, () -> false, () -> {
            check("sin nadie cerca se queda sin entidad, pero sigue existiendo", one.body == null && world.all.contains(one), "ejemplares " + world.all.size());
            note("tiempo de servidor sin ella", String.format("%.2f ms por tick", nanos / 1e6 / Math.max(1, ticks)));
            // Un dia entero de vida lejos de todos
            Vec3 from = one.tip();
            double far = 0, walked = one.track.head;
            long t0 = System.nanoTime();
            int dry = 0;
            one.mood = Mood.TRAVELLING;
            one.left = 2000;
            for (int i = 0; i < 1200; i++) {
                one.far(level, 20);
                Vec3 p = one.tip();
                far = Math.max(far, Math.hypot(p.x - one.home.x, p.z - one.home.z));
                if (i % 10 == 0 && Ground.habitat(level, p.x, 64, p.z)) dry++;
            }
            double ms = (System.nanoTime() - t0) / 1e6, gap = 0;
            for (double b = 0; b < one.length() - 2; b += 2) gap = Math.max(gap, one.track.point(one.track.head - b).distanceTo(one.track.point(one.track.head - b - 2)));
            check("recorre el desierto lejos de todos sin cortarse", one.track.head - walked > 1500 && gap < 2.05 && far < 900 && dry > 85, String.format("en un dia recorre %.0f bloques, llega a %.0f de casa, en desierto %d de 120 veces, %.1f ms en total; estaba en %s y esta en %s", one.track.head - walked, far, dry, ms, from, one.tip()));
            CompoundTag tag = one.save();
            Individual copy = Individual.load(tag.copy());
            check("guardar y cargar", copy.save().equals(tag), tag.toString().length() / 1024 + " KB de texto");
        });
        // Muerte: otra igual, para conservar a la primera para la recarga
        step(1200, () -> {
            player.moveTo(home.getX(), 300, home.getZ(), 0, 0);
            Individual two = Individual.fresh(level.random);
            two.home = Vec3.atCenterOf(home);
            two.place(VoragineWorld.buried(level, home.getX() - 75, home.getZ(), -90, two.length(), 14), -90);
            two.region = 77;
            world.all.add(two);
            keep = one;
            one = two;
            world.appear(level, two);
            v = two.body;
            if (v == null) return;
            calm(Mood.EXPLORING, 100);
            spot = open(home.getX(), home.getZ());
            begin();
            v.mind.emerge(spot, false);
        }, () -> v == null || one.mood == Mood.ATTACKING, () -> {
            check("otro ejemplar se alza", v != null && one.mood == Mood.ATTACKING, v == null ? "sin entidad" : seen());
            if (v == null) return;
            float before = v.getHealth();
            v.getParts()[1].hurt(level.damageSources().generic(), 40);
            check("se la puede herir por el cuerpo", v.getHealth() < before, before + " -> " + v.getHealth());
            v.setLastHurtByPlayer(player);
            v.hurt(level.damageSources().genericKill(), 1e6F);
        });
        step(300, () -> {}, () -> v == null || v.isRemoved(), () -> {
            List<ItemEntity> loot = level.getEntitiesOfClass(ItemEntity.class, new AABB(home).inflate(300, 200, 300));
            boolean up = !loot.isEmpty();
            for (ItemEntity i : loot) up &= i.getY() > Ground.top(level, i.getX(), i.getZ()) - 2;
            check("muere, se hunde y deja el botin sobre la arena", v != null && v.isRemoved() && up && !world.all.contains(one), loot.size() + " objetos, " + loot.stream().map(i -> i.getItem().toString()).toList());
            one = keep;
            level.players().remove(player);
            VoragineNet.tap = null;
            load(home, 260, false);
            try {
                Files.writeString(RECORD, describe(one));
            } catch (IOException e) {
                LOG.error("VORAGINE FALLO al apuntar", e);
            }
            note("para la recarga", describe(one));
            world.setDirty();
        });
        step(20, () -> {
            LOG.info("VORAGINE FIN");
            MinecraftForge.EVENT_BUS.unregister(this);
        });
    }

    // ---------- Para el recorrido de fotos ----------

    /** Pone un ejemplar nuevo ahi, bajo tierra, y quita los demas. */
    public static GranVoragine bring(ServerLevel level, double x, double z, double deep, double yaw) {
        VoragineWorld w = VoragineWorld.get(level);
        for (Individual i : List.copyOf(w.all)) w.remove(i);
        Individual one = new Individual(java.util.UUID.randomUUID(), 38);
        one.home = new Vec3(x, 0, z);
        one.place(VoragineWorld.buried(level, x, z, yaw, one.length(), deep - Anatomy.GIRTH), yaw);
        one.show = one.left = 99999;
        one.mood = Mood.EXPLORING;
        w.all.add(one);
        return w.appear(level, one) ? one.body : null;
    }

    public static void show(GranVoragine v, String what, @javax.annotation.Nullable Vec3 at, @javax.annotation.Nullable LivingEntity prey) {
        Individual one = v.me;
        v.mind.ready();
        switch (what) {
            case "viaja", "explora" -> {
                v.mind.mood(what.equals("viaja") ? Mood.TRAVELLING : Mood.EXPLORING, 99999);
                one.goal = at;
                one.calm = 99999;
            }
            case "superficie" -> {
                v.mind.mood(Mood.SURFACING, 420);
                one.goal = at;
            }
            case "lenta", "rapida" -> {
                if (prey != null) v.mind.order(prey, 1);
                v.mind.emerge(at, what.equals("rapida"));
            }
            case "caza" -> {
                v.mind.order(prey, 1);
                v.mind.mood(Mood.STALKING, 2000);
            }
            case "seguir" -> one.left = 9999;
            case "erguida" -> v.mind.stand();
            case "enfada" -> v.mind.order(prey, 1);
            case "irse" -> v.mind.leave();
            case "morir" -> v.hurt(v.damageSources().genericKill(), 1e6F);
            default -> v.play(Act.valueOf(what));
        }
    }

    public static Vec3 open(ServerLevel level, double x, double z) {
        VoragineTest t = new VoragineTest(level);
        return t.open(x, z);
    }

    private static boolean town(ServerLevel level, BlockPos p) {
        var set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(new net.minecraft.resources.ResourceLocation("miejercito", "reinos"));
        if (set == null || !(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread)) return false;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            BlockPos at = spread.getPotentialStructureChunk(level.getSeed(), (p.getX() >> 4) + i * spread.spacing(), (p.getZ() >> 4) + j * spread.spacing()).getMiddleBlockPosition(p.getY());
            if (at.distSqr(p) < 250 * 250) return true;
        }
        return false;
    }

    /** El hogar mas llano de los primeros que hay en ese bioma. */
    public static BlockPos nearest(ServerLevel level, String biome) {
        BlockPos best = null;
        int least = 1 << 30, found = 0;
        for (int ring = 0; ring < 16 && (found < 9 || least >= 500); ring++) for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++) {
            if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
            BlockPos p = VoragineWorld.site(level, i, j);
            if (p == null || !level.getUncachedNoiseBiome(p.getX() >> 2, 16, p.getZ() >> 2).unwrapKey().map(k -> k.location().getPath().contains(biome)).orElse(false)) continue;
            found++;
            // Las ciudades tapan la vista
            int rough = VoragineWorld.rough(level, p.getX(), p.getZ()) + (town(level, p) ? 500 : 0);
            if (rough < least) {
                least = rough;
                best = p;
            }
        }
        LOG.info("FOTOS de {} sitios de {}, el mas llano tiene {} de desnivel", found, biome, least);
        return best;
    }

    public static float tallness(GranVoragine v) { return (float) (v.head().y - Ground.guess((ServerLevel) v.level(), v.head().x, v.head().z)); }

    private Individual keep;

    /** Que desiertos hay, en cuales puede vivir y como se reparten. */
    private void survey() {
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        List<String> names = new ArrayList<>();
        biomes.getTag(Ground.HABITAT).ifPresent(set -> set.forEach(b -> names.add(b.unwrapKey().map(k -> k.location().toString()).orElse("?"))));
        check("la etiqueta cubre todos los desiertos", names.containsAll(List.of("minecraft:desert", "minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands")), names);
        List<String> others = new ArrayList<>();
        biomes.holders().filter(b -> !b.is(Ground.HABITAT) && b.value().getBaseTemperature() >= 1.9F && !b.value().hasPrecipitation()).forEach(b -> others.add(b.key().location().toString()));
        note("biomas calidos y secos que quedan fuera (sabanas y otras dimensiones)", others);
        Map<String, Integer> where = new TreeMap<>();
        List<BlockPos> sites = new ArrayList<>();
        int reach = 10, cells = 0, size = VoragineConfig.get(VoragineConfig.REGION);
        long t0 = System.nanoTime();
        for (int i = -reach; i <= reach; i++) for (int j = -reach; j <= reach; j++) {
            cells++;
            BlockPos p = VoragineWorld.site(level, i, j);
            if (p == null) continue;
            sites.add(p);
            where.merge(level.getUncachedNoiseBiome(p.getX() >> 2, 16, p.getZ() >> 2).unwrapKey().map(k -> k.location().getPath()).orElse("?"), 1, Integer::sum);
        }
        double ms = (System.nanoTime() - t0) / 1e6, close = 1e9;
        for (BlockPos a : sites) for (BlockPos b : sites) if (a != b) close = Math.min(close, Math.sqrt(a.distSqr(b)));
        check("aparece, y muy de tarde en tarde", sites.size() >= 3 && sites.size() < cells * 0.5, String.format("%d en %d regiones de %d bloques; por bioma %s; los dos mas cercanos a %.0f; %.1f ms por region", sites.size(), cells, size, where, close, ms / cells));
        sites.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(BlockPos.ZERO)));
        note("los mas cercanos al origen", sites.subList(0, Math.min(6, sites.size())).stream().map(BlockPos::toShortString).toList());
        // Cuanto desierto hay de cada clase
        Map<String, Integer> land = new TreeMap<>();
        for (int i = 0; i < 20000; i++) {
            int x = (i % 200 - 100) * 200, z = (i / 200 - 50) * 400;
            var b = level.getUncachedNoiseBiome(x >> 2, 16, z >> 2);
            if (b.is(Ground.HABITAT)) land.merge(b.unwrapKey().map(k -> k.location().getPath()).orElse("?"), 1, Integer::sum);
        }
        note("desierto de cada 20000 puntos", land);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            began0 = System.nanoTime();
            return;
        }
        nanos += System.nanoTime() - began0;
        ticks++;
        try {
            if (now == null) {
                now = steps.poll();
                if (now == null) {
                    LOG.info("VORAGINE FIN");
                    MinecraftForge.EVENT_BUS.unregister(this);
                    return;
                }
                time = 0;
                now.begin.run();
                return;
            }
            time++;
            watch();
            if (now.until.getAsBoolean() || time >= now.most) {
                Step done = now;
                now = null;
                done.end.run();
            }
        } catch (RuntimeException e) {
            LOG.error("VORAGINE FALLO en la prueba", e);
            now = null;
        }
    }

    private long began0;
}
