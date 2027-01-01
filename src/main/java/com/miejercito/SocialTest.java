package com.miejercito;

import com.miejercito.charla.*;
import com.miejercito.reino.*;
import com.miejercito.voz.Synth;
import com.miejercito.voz.Voice;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Bateria de conversaciones, voces, razas y familias en un servidor de verdad: /reino prueba_sociedad. Solo comprueba lo de esta parte del mod. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class SocialTest {
    private SocialTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos FLOOR = new BlockPos(8, 200, 8);
    private static final Path NOTES = Path.of("prueba_sociedad.txt");
    private static final UUID NATION = UUID.nameUUIDFromBytes("prueba:sociedad".getBytes());
    private static final Deque<Runnable> STEPS = new ArrayDeque<>();
    private static int wait;
    private static ServerLevel level;
    private static FakePlayer player;
    private static final Random RANDOM = new Random(99);

    private static void check(String what, boolean ok, String detail) { LOG.info("SOCIEDAD {} {}: {}", ok ? "bien" : "FALLO", what, detail); }

    private static void step(int ticks, Runnable action) {
        STEPS.add(() -> {
            wait = ticks;
            try {
                action.run();
            } catch (RuntimeException e) {
                LOG.error("SOCIEDAD FALLO excepcion", e);
            }
        });
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || STEPS.isEmpty() || wait-- > 0) return;
        STEPS.poll().run();
        if (STEPS.isEmpty()) LOG.info("SOCIEDAD FIN");
    }

    /** Un suelo limpio en lo alto y, si hace falta, las fichas de un reino de prueba. */
    public static void stage(ServerLevel l) {
        for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
            l.setBlock(FLOOR.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
            for (int y = 0; y < 6; y++) l.setBlock(FLOOR.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private static CompoundTag origin(String role, BlockPos at) {
        CompoundTag t = new CompoundTag();
        t.putUUID("Nation", NATION);
        t.putString("NationName", "Aldoria");
        t.putString("House", "Montenegro");
        t.putInt("Race", -1);
        t.putString("City", "Valdemar");
        t.putInt("Size", 1);
        t.putLong("Center", FLOOR.asLong());
        t.putString("Role", role);
        t.putLong("Home", at.asLong());
        return t;
    }

    /** Un vecino hecho a medida. Tambien lo usan las fotos. */
    public static CitizenEntity citizen(ServerLevel l, BlockPos at, Race race, boolean female, int age, int tails, @Nullable CitizenEntity.Job job, String role, long looks) {
        MinecraftServer server = l.getServer();
        Person p = Population.register(server, origin(role, at));
        Genome g = Genome.random(new Random(looks)).withSex(female).withRace(race);
        Traits t = g.traits();
        p.genome = new Genome(female, g.size(), g.width(), g.breast(), g.melanin(), g.hemoglobin(), g.eumelanin(), g.pheomelanin(), g.eyes(), g.face(), g.style(), race,
                new Traits(t.ears(), t.tail(), t.horns(), t.wings(), t.plume(), t.pattern(), t.glow(), tails > 0 ? tails : t.tails(), t.marks(), race));
        p.genome = Genome.unpack(p.genome.pack(), p.genome.packTraits());
        p.surname = Stories.surname(race, new HashMap<>(), new Random(looks + 9));
        p.name = Stories.firstName(race, female, new HashMap<>(), new Random(looks + 5));
        p.birthDay = Census.today(server) - age;
        CitizenEntity c = MiEjercito.CITIZEN.get().create(l);
        c.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        c.settle(p, NATION, at);
        if (job != null) c.setJob(job);
        l.addFreshEntity(c);
        return c;
    }

    static Person person(LivingEntity e) { return Census.get(e.getServer()).find(People.idOf(e)); }

    public static void mood(LivingEntity e, Mood mood, int ticks) {
        Person p = person(e);
        p.mind.moodDay = Census.today(e.getServer());
        p.mind.calm();
        p.mind.feel(mood, e.level().getGameTime(), ticks);
    }

    /** Una charla de un tema concreto, ya mismo. */
    public static boolean talk(LivingEntity a, LivingEntity b, @Nullable String topic) {
        ServerLevel l = (ServerLevel) a.level();
        return Social.talk(l, Census.get(l.getServer()), person(a), person(b), a, b, Census.today(l.getServer()), topic) != null;
    }

    public static void bond(LivingEntity a, LivingEntity b, int value) {
        person(a).bonds.put(b instanceof net.minecraft.world.entity.player.Player ? b.getUUID() : person(b).id, value);
        if (!(b instanceof net.minecraft.world.entity.player.Player)) person(b).bonds.put(person(a).id, value);
    }

    public static void open(net.minecraft.server.level.ServerPlayer p, CitizenEntity c) { Conversations.open(p, c); }

    private static String notes(Person p) {
        Voice v = Voices.of(p, Census.today(level.getServer()));
        return p.id + "|" + p.genome.pack() + "|" + p.genome.packTraits() + "|" + p.genome.race() + "|" + v + "|" + p.mind.memories().size() + "|" + p.mind.recall("plan", player.getUUID()) + "|"
                + p.spouse + "|" + p.mind.words().save().length + "|" + Attitude.of(p, p.age(Census.today(level.getServer())));
    }

    /** Segunda parte, tras cerrar y volver a abrir el mundo. */
    static int reload(ServerLevel l) {
        level = l;
        player = FakePlayerFactory.get(l, new GameProfile(UUID.nameUUIDFromBytes("yisus".getBytes()), "Yisus"));
        try {
            int same = 0, all = 0;
            for (String line : Files.readAllLines(NOTES)) {
                all++;
                Person p = Census.get(l.getServer()).find(UUID.fromString(line.substring(0, 36)));
                String now = p == null ? "ya no esta" : notes(p);
                if (now.equals(line)) same++;
                else LOG.info("SOCIEDAD distinto: {} -> {}", line, now);
            }
            check("guardar y cargar", same == all && all > 0, same + " de " + all + " fichas identicas (voz, genes, rasgos, recuerdos, pareja, actitud); noticias guardadas " + Chronicle.get(l.getServer()).all().size());
        } catch (java.io.IOException e) {
            check("guardar y cargar", false, e.toString());
        }
        LOG.info("SOCIEDAD FIN");
        return 1;
    }

    static int run(ServerLevel l) {
        level = l;
        MinecraftServer server = l.getServer();
        Census census = Census.get(server);
        l.setDayTime(l.getDayTime() / 24000 * 24000 + 24000 * 20 + 3000);
        stage(l);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) l.setChunkForced(x, z, true);
        player = FakePlayerFactory.get(l, new GameProfile(UUID.nameUUIDFromBytes("yisus".getBytes()), "Yisus"));
        player.moveTo(FLOOR.getX() + 4.5, FLOOR.getY(), FLOOR.getZ() + 0.5, 0, 0);
        l.addNewPlayer(player);

        step(5, SocialTest::texts);
        step(5, SocialTest::genes);
        step(5, SocialTest::hierarchy);
        step(5, SocialTest::characters);
        step(5, SocialTest::voices);
        step(5, SocialTest::gifts);

        // Una charla de verdad, con sus turnos
        CitizenEntity[] pair = new CitizenEntity[2];
        long[] began = new long[1];
        step(5, () -> {
            pair[0] = citizen(l, FLOOR, Race.ANGEL, true, 30, 0, CitizenEntity.Job.LIBRARIAN, "citizen", 5);
            pair[1] = citizen(l, FLOOR.offset(2, 0, 0), Race.DEMON, false, 32, 0, CitizenEntity.Job.WEAPONSMITH, "citizen", 6);
            pair[0].setNoAi(true);
            pair[1].setNoAi(true);
        });
        step(900, () -> {
            Talks.LOG.clear();
            began[0] = l.getGameTime();
            check("charla en marcha", talk(pair[0], pair[1], "guerra_cruce") && Talks.busy(pair[0]), "angel y demonio hablan de la Gran Guerra; una actitud cada uno: "
                    + Attitude.of(person(pair[0]), 30) + " y " + Attitude.of(person(pair[1]), 32));
        });
        step(0, () -> {
            List<String> said = List.copyOf(Talks.LOG);
            said.forEach(s -> LOG.info("SOCIEDAD   {}", s));
            check("turnos", said.size() >= 3 && !Talks.busy(pair[0]), said.size() + " intervenciones, terminada en menos de " + (l.getGameTime() - began[0]) + " ticks");
        });
        step(30, () -> {
            Talks.LOG.clear();
            talk(pair[0], pair[1], "anecdota");
        });
        step(5, () -> pair[1].hurt(l.damageSources().generic(), 1));
        step(0, () -> check("interrupcion", !Talks.busy(pair[0]), "al recibir un golpe la charla se corta"));

        // El jugador habla, se marcha y vuelve al dia siguiente
        step(5, () -> Conversations.open(player, pair[0]));
        step(5, () -> Conversations.say(player, pair[0].getId(), "Me llamo Yisus y soy nuevo aquí"));
        step(5, () -> Conversations.say(player, pair[0].getId(), "Mañana voy a vencer a mi dragón con mi espada"));
        step(5, () -> {
            Chat chat = Conversations.chat(player.getUUID());
            check("frases para elegir", chat != null && chat.options.size() >= 3, chat == null ? "sin conversacion" : chat.options.stream().map(Chat.Option::label).toList().toString());
            Conversations.choose(player, pair[0].getId(), 0);
        });
        step(5, () -> {
            Mind mind = person(pair[0]).mind;
            check("recuerda", mind.recall("nombre", player.getUUID()) != null && mind.recall("plan", player.getUUID()) != null, String.valueOf(mind.recall("plan", player.getUUID())));
            Conversations.close(player, pair[0].getId());
            l.setDayTime(l.getDayTime() + 24000);
            Talks.LOG.clear();
        });
        step(5, () -> Conversations.open(player, pair[0]));
        step(5, () -> {
            String said = String.join(" / ", Talks.LOG);
            check("retoma lo pendiente", said.contains("dragón"), said);
            Talks.LOG.clear();
            Conversations.say(player, pair[0].getId(), "Lo conseguí");
        });
        step(5, () -> {
            check("cierra lo pendiente", person(pair[0]).mind.recall("plan", player.getUUID()) == null, String.join(" / ", Talks.LOG));
            Conversations.say(player, pair[0].getId(), "Eres idiota");
        });
        step(5, () -> {
            check("se ofende", person(pair[0]).mind.recall("ofensa", player.getUUID()) != null && person(pair[0]).mind.mood(l.getGameTime()) == Mood.ANGRY, String.join(" / ", Talks.LOG));
            Conversations.say(player, pair[0].getId(), "Mañana tengo que construir un faro en la costa");
        });
        step(5, () -> Conversations.close(player, pair[0].getId()));

        step(5, () -> family(pair));
        step(5, SocialTest::gossip);
        step(5, SocialTest::mourning);
        step(5, SocialTest::cost);
        step(600, () -> {
            // Vida normal: treinta vecinos sueltos charlando solos delante de alguien
            Talks.LOG.clear();
            for (int i = 0; i < 30; i++) {
                CitizenEntity c = citizen(l, FLOOR.offset(RANDOM.nextInt(18) - 9, 0, RANDOM.nextInt(18) - 9), Race.values()[i % 9], i % 2 == 0, 20 + i, 0, null, "citizen", 100 + i);
                c.restrictTo(FLOOR, 9);
            }
            began[0] = System.nanoTime();
        });
        step(0, () -> {
            Set<String> voices = new HashSet<>();
            Talks.LOG.forEach(s -> voices.add(s.split("\\|")[0]));
            check("charlan solos", Talks.LOG.size() > 5, Talks.LOG.size() + " frases de " + voices.size() + " vecinos en 600 ticks; " + Math.round(l.getServer().getAverageTickTime() * 100) / 100.0
                    + " ms de trabajo por tick; charlas a la vez ahora " + Talks.count());
            l.getEntitiesOfClass(CitizenEntity.class, new net.minecraft.world.phys.AABB(FLOOR).inflate(60)).forEach(CitizenEntity::discard);
            Talks.LOG.stream().limit(14).forEach(s -> LOG.info("SOCIEDAD   {}", s));
            List<String> lines = new ArrayList<>();
            for (Person p : census.all()) if (NATION.equals(p.realm)) lines.add(notes(p));
            try {
                Files.write(NOTES, lines);
            } catch (java.io.IOException e) {
                LOG.error("SOCIEDAD FALLO notas", e);
            }
            census.setDirty();
            l.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
        return 1;
    }

    private static Who who(Race race, boolean female, String role, CitizenEntity.Job job, long looks) {
        CitizenEntity c = citizen(level, FLOOR.offset(0, 0, 9), race, female, 30, 0, job, role, looks);
        Who w = Profiles.of(level.getServer(), person(c), c);
        c.discard();
        return w;
    }

    private static void texts() {
        Library lib = TalkLibrary.get();
        double bodies = 0;
        for (Library.Topic t : lib.topics.values()) bodies += lib.count(t);
        double opening = lib.grammar.count("saludo") * lib.grammar.count("saludo.vuelta"), closing = lib.grammar.count("despedida") * lib.grammar.count("despedida.vuelta");
        check("textos", lib.errors().isEmpty() && lib.topics.size() > 60, lib.grammar.lines() + " frases base, " + lib.topics.size() + " temas; cuerpos de charla posibles sin contar nombres ni muletillas: "
                + String.format(Locale.ROOT, "%.3g", bodies) + "; con saludos y despedidas: " + String.format(Locale.ROOT, "%.3g", bodies * opening * closing));
        // Muchas charlas entre todo tipo de gente: que no falte nada y que casi ninguna se repita
        List<Who> people = new ArrayList<>();
        for (int i = 0; i < 60; i++) people.add(who(Race.values()[i % 9], i % 2 == 0, i % 11 == 0 ? "noble" : i % 17 == 0 ? "king" : "citizen", CitizenEntity.Job.values()[i % CitizenEntity.Job.values().length], i));
        Set<String> seen = new HashSet<>(), missing = new TreeSet<>();
        int n = 20000, repeated = 0, empty = 0, odd = 0;
        Recent around = new Recent(400);
        long start = System.nanoTime();
        for (int i = 0; i < n; i++) {
            Who a = people.get(RANDOM.nextInt(60)), b = people.get(RANDOM.nextInt(60));
            if (a == b) continue;
            Map<String, String> data = new HashMap<>(Map.of("noticia", "boda", "na", "Elvira", "na_f", "1", "nb", "Tello", "cuando", "ayer", "jugador", "Yisus"));
            Script s = Script.write(lib, a, b, new Tie(RANDOM.nextInt(140) - 50, "", Set.of()), new Tie(RANDOM.nextInt(140) - 50, "", Set.of()),
                    new HashSet<>(List.of(List.of("manana", "tarde", "noche").get(RANDOM.nextInt(3)), RANDOM.nextInt(5) == 0 ? "hay_noticia" : "nada", RANDOM.nextInt(6) == 0 ? "lluvia" : "nada")),
                    data, true, List.of(), new Recent(96), new Recent(96), around, RANDOM);
            if (s == null) {
                empty++;
                continue;
            }
            missing.addAll(s.missing);
            StringBuilder all = new StringBuilder();
            for (Script.Turn t : s.turns) {
                all.append(t.text()).append('|');
                if (t.text().matches(".*([<>{}$@#%\\[\\]|]|  |\\b(de el|a el) \\p{Lu}?\\p{Ll}).*") || !Character.isLetterOrDigit(t.text().codePointAt(0)) && "¡¿.(".indexOf(t.text().charAt(0)) < 0) {
                    odd++;
                    if (odd < 6) LOG.info("SOCIEDAD   rara: {}", t.text());
                }
            }
            if (!seen.add(all.toString())) repeated++;
        }
        check("variedad", repeated < n / 20 && empty == 0 && missing.isEmpty() && odd == 0, n + " charlas: " + repeated + " repetidas, " + empty + " sin tema, " + odd + " con signos raros, faltan " + missing
                + "; " + (System.nanoTime() - start) / 1000 / n + " microsegundos cada una");
    }

    private static void genes() {
        Random r = new Random(4);
        int bad = 0;
        int[] tails = new int[9], races = new int[9];
        for (int i = 0; i < 100000; i++) {
            Genome g = Genome.random(r), back = Genome.unpack(g.pack(), g.packTraits());
            if (back.race() != g.race() || back.traits().tails() != g.traits().tails() || back.pack() != g.pack() || back.packTraits() != g.packTraits() || back.traits().blood() != g.traits().blood()) bad++;
            races[g.race().ordinal()]++;
            if (g.race() == Race.KITSUNE) tails[g.traits().tails()]++;
        }
        check("genes", bad == 0, "100000 ida y vuelta sin perdidas (" + bad + " mal)");
        StringBuilder text = new StringBuilder();
        for (Race race : Race.values()) text.append(race).append(' ').append(races[race.ordinal()] / 1000.0).append("% ");
        int total = Arrays.stream(tails).sum();
        for (int i = 1; i < 9; i++) text.append("| ").append(i).append(i == 1 ? " cola " : " colas ").append(tails[i] * 1000 / total / 10.0).append('%');
        check("reparto", tails[1] > tails[2] && tails[2] > tails[4] && tails[4] > tails[6] && tails[6] > tails[8], text.toString());
        // Herencia: un angel y una demonio, y dos kitsune de tres y cinco colas
        Genome angel = Genome.random(r).withRace(Race.ANGEL), demon = Genome.random(r).withRace(Race.DEMON);
        int a = 0, d = 0, mixed = 0, same = 0;
        Set<Long> kinds = new HashSet<>();
        for (int i = 0; i < 2000; i++) {
            Genome c = Genome.child(angel, demon, r);
            if (c.race() == Race.ANGEL) a++;
            if (c.race() == Race.DEMON) d++;
            if (c.traits().blood() != c.race()) mixed++;
            if (c.pack() == angel.pack() || c.pack() == demon.pack()) same++;
            kinds.add(c.packTraits());
        }
        check("herencia mixta", a + d == 2000 && a > 800 && d > 800 && mixed == 2000 && same == 0 && kinds.size() > 1900, a + " angeles y " + d + " demonios, todos con sangre del otro lado, " + kinds.size() + " combinaciones de rasgos");
        int[] kits = new int[9];
        Genome k3 = tailed(Genome.random(r).withRace(Race.KITSUNE), 3), k5 = tailed(Genome.random(r).withRace(Race.KITSUNE), 5);
        for (int i = 0; i < 2000; i++) kits[Genome.child(k3, k5, r).traits().tails()]++;
        check("herencia de colas", kits[7] + kits[8] + kits[1] == 0 && kits[3] > 500 && kits[5] > 200, "de padres con 3 y 5: " + Arrays.toString(kits));
        // Las partidas de antes: genes sin rasgos
        long old = Genome.random(r).withRace(Race.WOLF).pack();
        check("partidas anteriores", Genome.unpack(old).race() == Race.WOLF && Genome.unpack(old).packTraits() == Genome.unpack(old, 0).packTraits(), "un lobo de la 7.1 sigue siendo lobo, con rasgos siempre iguales");
    }

    private static Genome tailed(Genome g, int n) {
        Traits t = g.traits();
        return new Genome(g.female(), g.size(), g.width(), g.breast(), g.melanin(), g.hemoglobin(), g.eumelanin(), g.pheomelanin(), g.eyes(), g.face(), g.style(), g.race(),
                new Traits(t.ears(), t.tail(), t.horns(), t.wings(), t.plume(), t.pattern(), t.glow(), n, t.marks(), t.blood()));
    }

    private static String sample(Who a, Who b, int affinity, String topic, Set<String> notes, int count) {
        Library one = new Library();
        one.share(TalkLibrary.get(), topic);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < count; i++) {
            Script s = Script.write(one, a, b, new Tie(affinity, "", notes), new Tie(affinity, "", notes), new HashSet<>(Set.of("tarde")), new HashMap<>(), false, List.of(), new Recent(96), new Recent(96), new Recent(50), RANDOM);
            if (s != null) s.turns.stream().filter(Script.Turn::first).forEach(t -> out.append(t.text()).append(' '));
        }
        return out.toString();
    }

    private static void hierarchy() {
        Who king = who(Race.HUMAN, false, "king", CitizenEntity.Job.NONE, 70), farmer = who(Race.HUMAN, true, "citizen", CitizenEntity.Job.FARMER, 71), duke = who(Race.ELF, false, "duke", CitizenEntity.Job.NONE, 72);
        String toKing = sample(farmer, king, 5, "ante_rey", Set.of(), 30), toDuke = sample(farmer, duke, 5, "ante_noble", Set.of(), 30), toNeighbour = sample(farmer, who(Race.HUMAN, true, "citizen", CitizenEntity.Job.BUTCHER, 73), 50, "estado", Set.of(), 30);
        check("tratamientos", toKing.toLowerCase(Locale.ROOT).contains("majestad") && toDuke.toLowerCase(Locale.ROOT).contains("excelencia") && !toNeighbour.toLowerCase(Locale.ROOT).contains("majestad")
                && !toKing.matches("(?iu).*(?<!\\p{L})(tú|tienes|eres|contigo)(?!\\p{L}).*"), "al rey: " + toKing.substring(0, Math.min(150, toKing.length())) + "... al duque: " + toDuke.substring(0, Math.min(110, toDuke.length())));
    }

    /** El mismo tema dicho por ocho caracteres. */
    private static void characters() {
        Map<Persona.Trait, String> voices = new EnumMap<>(Persona.Trait.class);
        Who other = who(Race.HUMAN, true, "citizen", CitizenEntity.Job.BUTCHER, 80);
        for (int i = 0; i < 400 && voices.size() < 8; i++) {
            Who w = who(Race.HUMAN, false, "citizen", CitizenEntity.Job.MASON, 1000 + i);
            voices.computeIfAbsent(w.persona().trait(), k -> sample(w, other, 30, "tiempo_sol", Set.of(), 2));
        }
        voices.forEach((k, v) -> LOG.info("SOCIEDAD   {}: {}", k, v));
        check("caracteres", new HashSet<>(voices.values()).size() == 8, "ocho caracteres hablan del buen tiempo de ocho maneras");
    }

    private static void voices() {
        Set<String> all = new HashSet<>();
        int n = 0;
        boolean steady = true;
        for (Person p : Census.get(level.getServer()).all()) {
            Voice v = Voices.of(p, 100);
            steady &= v.equals(Voices.of(p, 100));
            all.add(v.toString());
            n++;
        }
        UUID id = UUID.randomUUID();
        Genome g = Genome.random(RANDOM).withRace(Race.HUMAN).withSex(false);
        StringBuilder ages = new StringBuilder();
        float last = 99;
        boolean falls = true;
        for (int age : new int[] {1, 6, 11, 15, 25}) {
            Voice v = Voices.of(id, g, Persona.Trait.LOYAL, age);
            float real = v.pitch() * (v.bank() < 2 ? 110 : 200);
            falls &= real < last + 1 || last == 99;
            last = real;
            ages.append(age).append(" años ").append(Math.round(real)).append(" Hz, ");
        }
        check("voces", steady && all.size() == n && falls, n + " personas, " + all.size() + " voces distintas; el mismo niño al crecer: " + ages + "una frase de 60 letras dura "
                + String.format(Locale.ROOT, "%.1f", Synth.seconds(Voices.of(id, g, Persona.Trait.LOYAL, 30), com.miejercito.voz.Tone.CALM, "La cosecha de este año ha sido muy buena, gracias a la lluvia")) + " s");
    }

    private static void gifts() {
        CitizenEntity angel = citizen(level, FLOOR.offset(-6, 0, -6), Race.ANGEL, true, 30, 0, null, "citizen", 21), demon = citizen(level, FLOOR.offset(-4, 0, -6), Race.DEMON, true, 30, 0, null, "citizen", 22),
                human = citizen(level, FLOOR.offset(-2, 0, -6), Race.HUMAN, true, 30, 0, null, "citizen", 23);
        for (CitizenEntity c : List.of(angel, demon, human)) {
            c.causeFallDamage(12, 1, level.damageSources().fall());
        }
        float fallen = angel.getHealth(), other = human.getHealth();
        demon.setHealth(20);
        human.setHealth(20);
        demon.invulnerableTime = human.invulnerableTime = 0;
        demon.hurt(level.damageSources().inFire(), 10);
        human.hurt(level.damageSources().inFire(), 10);
        check("dones", fallen == 20 && other < 20 && demon.getHealth() > human.getHealth(), "tras caer de 12 bloques: angel " + fallen + ", humano " + other + "; con fuego 10: demonio " + demon.getHealth() + ", humano " + human.getHealth());
        for (CitizenEntity c : List.of(angel, demon, human)) c.discard();
    }

    private static void family(CitizenEntity[] pair) {
        MinecraftServer server = level.getServer();
        Census census = Census.get(server);
        long today = Census.today(server);
        Person a = person(pair[0]), b = person(pair[1]);
        bond(pair[0], pair[1], 90);
        a.mind.lover = b.id;
        b.mind.lover = a.id;
        Romance.marry(level, census, a, b, pair[0], pair[1], today);
        CitizenEntity child = Romance.born(level, census, a, b, pair[0], today);
        Person c = person(child);
        check("familia mixta", b.id.equals(a.spouse) && c != null && a.id.equals(c.mother) && b.id.equals(c.father) && child.isBaby() && (c.genome.race() == Race.ANGEL || c.genome.race() == Race.DEMON) && c.genome.traits().blood() != c.genome.race(),
                a.fullName() + " (ángel) y " + b.fullName() + " (demonio) se casan y nace " + c.fullName() + ", " + c.genome.race() + " con sangre de " + c.genome.traits().blood());
        Talks.LOG.clear();
        talk(pair[0], child, null);
        check("actitud de un mestizo", Attitude.of(c, 20).warmth >= 0, Attitude.of(c, 20).tag);
        // De amigos a novios sin empujarlos: muchas parejas al azar con buena amistad
        int sparks = 0, crossed = 0, all = 0;
        List<Person> adults = census.all().stream().filter(p -> p.alive && NATION.equals(p.realm) && p.adult(today) && p.spouse == null).limit(70).toList();
        for (Person x : adults) for (Person y : adults) {
            if (x == y) continue;
            Integer old = x.bonds.get(y.id);
            x.bonds.put(y.id, 60);
            all++;
            if (Romance.sparks(x, y, today)) {
                sparks++;
                if (x.genome.race() != y.genome.race()) crossed++;
            }
            if (old == null) x.bonds.remove(y.id);
            else x.bonds.put(y.id, old);
        }
        check("amores entre razas", sparks > 0 && crossed > 0, sparks + " de " + all + " parejas posibles se gustan, " + crossed + " de razas distintas");
        Map<Attitude, Integer> views = new EnumMap<>(Attitude.class);
        for (int i = 0; i < 4000; i++) {
            Person p = new Person();
            p.id = new UUID(RANDOM.nextLong(), RANDOM.nextLong());
            p.surname = "x" + i;
            p.genome = Genome.random(RANDOM).withRace(i % 2 == 0 ? Race.ANGEL : Race.DEMON);
            views.merge(Attitude.of(p, 30), 1, Integer::sum);
        }
        check("actitudes", views.size() == 9, "reparto entre 4000 angeles y demonios: " + views);
    }

    private static void gossip() {
        MinecraftServer server = level.getServer();
        Census census = Census.get(server);
        long today = Census.today(server);
        CitizenEntity a = citizen(level, FLOOR.offset(5, 0, 5), Race.KITSUNE, true, 25, 4, null, "citizen", 31), b = citizen(level, FLOOR.offset(7, 0, 5), Race.DOG, false, 25, 0, null, "citizen", 32);
        a.setNoAi(true);
        b.setNoAi(true);
        Chronicle.News n = Chronicle.get(server).happened(census, "boda", today, NATION, "Elvira Soler", true, "Tello Abad", null, null);
        person(a).mind.learn(n.id());
        boolean before = person(b).mind.knows(n.id());
        Talks.LOG.clear();
        // Con una sola noticia en el aire, acaba contandosela
        for (int i = 0; i < 12 && !person(b).mind.knows(n.id()); i++) {
            Talks.stop(a);
            Social.meet(a, b);
        }
        check("las noticias corren", !before && person(b).mind.knows(n.id()), "de boca en boca");
        Talks.stop(a);
        a.discard();
        b.discard();
    }

    private static void mourning() {
        MinecraftServer server = level.getServer();
        CitizenEntity a = citizen(level, FLOOR.offset(5, 0, -5), Race.ELF, true, 40, 0, null, "citizen", 41), b = citizen(level, FLOOR.offset(7, 0, -5), Race.HUMAN, false, 42, 0, null, "citizen", 42);
        Census.get(server).marry(person(a), person(b), Census.today(server));
        b.kill();
        Person widow = person(a);
        check("duelo", widow.spouse == null && widow.mind.mood(level.getGameTime()) == Mood.SAD && widow.mind.recall("duelo", null) != null, "pierde a su marido: " + widow.mind.mood(level.getGameTime()) + ", recuerda a " + widow.mind.recall("duelo", null).text());
        Mind grief = new Mind();
        grief.feel(Mood.SAD, 0, 48000);
        grief.feel(Mood.HAPPY, 50, 600);
        boolean deep = grief.mood(60) == Mood.SAD;
        grief.feel(Mood.ANGRY, 100, 2400);
        check("la pena queda debajo", deep && grief.mood(200) == Mood.ANGRY && grief.mood(3000) == Mood.SAD && grief.mood(50000) == Mood.CALM, "un enfado la tapa un rato y luego vuelve");
        Talks.LOG.clear();
        Conversations.open(player, a);
        LOG.info("SOCIEDAD   {}", String.join(" / ", Talks.LOG));
        Conversations.close(player, a.getId());
        a.discard();
    }

    private static void cost() {
        CitizenEntity a = citizen(level, FLOOR.offset(5, 0, 8), Race.CAT, true, 25, 0, null, "citizen", 51), b = citizen(level, FLOOR.offset(7, 0, 8), Race.WOLF, false, 25, 0, null, "citizen", 52);
        long t = System.nanoTime();
        int n = 300;
        for (int i = 0; i < n; i++) {
            Talks.stop(a);
            Social.meet(a, b);
        }
        double ms = (System.nanoTime() - t) / 1e6 / n;
        check("coste", ms < 8, String.format(Locale.ROOT, "%.2f ms cada encuentro completo, con %d personas en el censo", ms, Census.get(level.getServer()).all().size()));
        Talks.stop(a);
        a.discard();
        b.discard();
    }
}
