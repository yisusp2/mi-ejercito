package com.miejercito;

import com.miejercito.charla.Recent;
import com.miejercito.charla.Tie;
import com.miejercito.charla.Who;
import com.miejercito.charla.Words;
import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;

import javax.annotation.Nullable;
import java.util.*;

/** Traduce lo que sabe el juego (fichas, oficios, reinos, hora, lugar) a lo que entiende el motor de conversaciones. */
final class Profiles {
    private Profiles() {}

    /** Las ultimas piezas oidas por aqui, para que dos vecinos no digan lo mismo seguido. */
    static final Recent AROUND = new Recent(400);

    private static String trade(CitizenEntity.Job job) {
        return switch (job) {
            case NONE, COACHMAN, CAPTAIN, PILOT -> "";
            case FARMER -> "granjero";
            case FISHER -> "pescador";
            case SHEPHERD -> "pastor";
            case FLETCHER -> "flechero";
            case LIBRARIAN -> "bibliotecario";
            case CARTOGRAPHER -> "cartografo";
            case CLERIC -> "clerigo";
            case ARMORER -> "armero";
            case WEAPONSMITH -> "herrero";
            case TOOLSMITH -> "herramientas";
            case BUTCHER -> "carnicero";
            case LEATHERWORKER -> "peletero";
            case MASON -> "albanil";
        };
    }

    static Who of(MinecraftServer server, Person p, @Nullable Entity body) {
        Census census = Census.get(server);
        long today = Census.today(server), age = p.age(today), now = server.overworld().getGameTime();
        Set<String> extra = new HashSet<>();
        Map<String, String> facts = new HashMap<>();
        String job = "", label = "";
        if (body instanceof CitizenEntity c && !c.isBaby()) {
            job = trade(c.getJob());
            label = c.getJob() == CitizenEntity.Job.NONE ? "" : c.getJob().label(p.genome.female()).toLowerCase(Locale.ROOT);
            if (job.equals("clerigo")) extra.add("clero");
            if (!job.isEmpty()) extra.addAll(List.of("con_oficio", "vende"));
            else if (p.title == Title.NONE && !heir(server, p)) extra.add("sin_oficio");
        } else if (body instanceof SoldierEntity s) {
            job = s.getSquad() == Squad.ARCHERS ? "arquero" : s.nation() != null ? "guardia" : "recluta";
            label = s.nation() != null ? "guardia" : "soldado";
            extra.addAll(List.of("soldado", "con_oficio"));
        } else if (body != null && !(body instanceof Identified)) {
            job = label = "aldeano";
        }
        boolean heir = heir(server, p);

        // Los suyos
        name(facts, census.find(p.mother), "madre");
        name(facts, census.find(p.father), "padre");
        if (facts.containsKey("madre") && facts.containsKey("padre")) extra.add("tiene_padres");
        Random stable = new Random(p.id.getLeastSignificantBits() + today);
        List<Person> siblings = census.siblings(p).stream().filter(o -> o.alive).toList(), children = census.children(p).stream().filter(o -> o.alive).toList();
        if (!siblings.isEmpty()) {
            name(facts, siblings.get(stable.nextInt(siblings.size())), "hermano");
            extra.add("tiene_hermanos");
        }
        if (!children.isEmpty()) {
            name(facts, children.get(stable.nextInt(children.size())), "hijo");
            extra.add("tiene_hijos");
        }
        Person spouse = census.find(p.spouse), lover = census.find(p.mind.lover);
        if (spouse != null && spouse.alive) {
            name(facts, spouse, "pareja");
            extra.add("tiene_pareja");
        } else if (lover != null && lover.alive) {
            name(facts, lover, "amado");
            extra.add("tiene_novio");
        } else {
            Person crush = Romance.crush(census, p, today);
            if (crush != null) {
                name(facts, crush, "amado");
                extra.add("enamorado");
            }
        }
        Person friend = null, rival = null;
        int most = 39, least = -19;
        for (var bond : p.bonds.entrySet()) {
            if (bond.getValue() > most || bond.getValue() < least) {
                Person o = census.find(bond.getKey());
                if (o == null || !o.alive || o == spouse || o == lover || siblings.contains(o) || children.contains(o)) continue;
                if (bond.getValue() > most) {
                    most = bond.getValue();
                    friend = o;
                } else {
                    least = bond.getValue();
                    rival = o;
                }
            }
        }
        if (friend != null) extra.add("tiene_amigo");
        if (rival != null) extra.add("tiene_rival");
        name(facts, friend, "amigo");
        name(facts, rival, "rival");
        Mind.Memory loss = p.mind.recall("duelo", null);
        if (loss != null && today - loss.day() <= 10) {
            facts.put("difunto", loss.text());
            extra.add("de_luto");
        }

        // Donde vive
        NationData nations = NationData.get(server);
        NationData.Nation nation = nations.byId(p.realm);
        if (nation != null) {
            extra.add("con_reino");
            facts.put("reino", nation.name);
            facts.put("casa_real", nation.house);
            Person ruler = census.find(nation.ruler);
            if (ruler != null && ruler != p) {
                facts.put("rey", (ruler.genome.female() ? "la reina " : "el rey ") + ruler.name);
                facts.put("rey_f", ruler.genome.female() ? "1" : "0");
                extra.add("con_rey");
            }
            NationData.City city = body == null ? null : nation.cities.values().stream().min(Comparator.comparingDouble(c -> c.center.distSqr(body.blockPosition()))).orElse(null);
            if (city != null && city.center.distSqr(body.blockPosition()) < 200 * 200) {
                extra.add("en_ciudad");
                facts.put("ciudad", city.name);
                Person lord = census.find(city.lord);
                if (lord != null && lord != p) {
                    name(facts, lord, "cacique");
                    extra.add("con_cacique");
                }
                facts.put("senior", lord != null && lord != p ? lord.fullName() : "la corona");
            } else facts.put("senior", "la corona");
        }
        if (p.genome.race() == Race.ANGEL || p.genome.race() == Race.DEMON) extra.add("hacia_" + Attitude.of(p, age).tag);
        return new Who(p.id, p.name, p.surname, p.genome.female(), false, age, p.genome.race(), p.genome.traits().blood(), Persona.of(p), Persona.manner(p.id), job, label,
                p.title, heir, p.mind.mood(now), facts, extra);
    }

    private static void name(Map<String, String> facts, @Nullable Person p, String key) {
        if (p == null) return;
        facts.put(key, p.name);
        facts.put(key + "_f", p.genome.female() ? "1" : "0");
    }

    private static boolean heir(MinecraftServer server, Person p) {
        NationData.Nation n = NationData.get(server).byId(p.realm);
        return n != null && !p.title.crowned() && n.heirs.contains(p.id);
    }

    static Who of(ServerPlayer player) {
        return new Who(player.getUUID(), player.getGameProfile().getName(), "", Chronicle.get(player.server).woman(player.getUUID()), true, 25, Race.HUMAN, Race.HUMAN, null, null,
                "", "", Title.NONE, false, Mood.CALM, Map.of(), Set.of());
    }

    /** Lo que une a dos vecinos, visto por el primero. */
    static Tie tie(Census census, Person a, Person b, long today) {
        Set<String> notes = new HashSet<>();
        String kin = "";
        if (b.id.equals(a.spouse)) kin = "conyuge";
        else if (b.id.equals(a.mind.lover)) kin = "pareja";
        else if (b.id.equals(a.mother)) kin = "madre";
        else if (b.id.equals(a.father)) kin = "padre";
        else if (a.id.equals(b.mother) || a.id.equals(b.father)) kin = "hijo";
        else if (a.mother != null && a.mother.equals(b.mother) || a.father != null && a.father.equals(b.father)) kin = "hermano";
        Mind.Memory quarrel = a.mind.recall("discusion", b.id);
        if (quarrel != null && today - quarrel.day() <= 4) notes.add("discutieron");
        if (kin.isEmpty() && Romance.sparks(a, b, today)) notes.add("se_ama");
        return new Tie(a.bonds.getOrDefault(b.id, 0), kin, notes);
    }

    /** Y lo que une a un vecino con un jugador. */
    static Tie tie(Person a, ServerPlayer player, boolean commands, long today) {
        Set<String> notes = new HashSet<>();
        UUID id = player.getUUID();
        int affinity = a.bonds.getOrDefault(id, 0);
        if (commands) notes.add("manda");
        if (a.mind.recall("nombre", id) != null) notes.add("sabe_nombre");
        Mind.Memory seen = a.mind.recall("visto", id), offence = a.mind.recall("ofensa", id);
        if (seen == null) notes.add("primera_vez");
        else if (today - seen.day() >= 5) notes.add("hace_mucho");
        if (offence != null && today - offence.day() <= 3) notes.add("discutieron");
        Mind.Memory plan = a.mind.recall("plan", id), fighter = a.mind.recall("luchador", id);
        if (plan != null && today > plan.day()) notes.add("recuerda_plan");
        if (a.mind.recall("comida", id) != null) notes.add("sabe_comida");
        if (fighter != null && fighter.text().equals("si")) notes.add("sabe_luchador");
        Mind.Memory pair = a.mind.recall("pareja", id);
        boolean free = a.spouse == null && a.mind.lover == null && a.adult(today);
        if (pair != null && pair.text().equals("si") && free) notes.add("se_ama");
        else if (pair == null && free && affinity >= 78 && Romance.fancies(a, id)) notes.add("enamorado_de_ti");
        return new Tie(affinity, "", notes);
    }

    /** La hora, el tiempo, el lugar y lo que esta pasando. */
    static Set<String> scene(ServerLevel level, LivingEntity npc, @Nullable Person person) {
        Set<String> t = new HashSet<>();
        long hour = level.getDayTime() % 24000L;
        t.add(hour >= 23000 || hour < 1500 ? "amanecer" : hour < 5500 ? "manana" : hour < 7500 ? "mediodia" : hour < 12800 ? "tarde" : "noche");
        BlockPos at = npc.blockPosition();
        if (level.isRaining() && level.getBiome(at).value().getPrecipitationAt(at) != net.minecraft.world.level.biome.Biome.Precipitation.NONE) t.add(level.isThundering() ? "tormenta" : "lluvia");
        if (npc instanceof CitizenEntity c && c.plaza() != null && c.plaza().distSqr(at) < 14 * 14) t.add("plaza");
        if (!level.getEntitiesOfClass(Monster.class, npc.getBoundingBox().inflate(12, 5, 12), m -> m.isAlive()).isEmpty()) t.add("peligro");
        if (person != null && person.realm != null && Chronicle.get(level.getServer()).all().stream()
                .filter(n -> person.realm.equals(n.realm()) && (n.kind().equals("guerra") || n.kind().equals("paz"))).reduce((x, y) -> y).map(n -> n.kind().equals("guerra")).orElse(false)) t.add("en_guerra");
        return t;
    }

    /** Pone una noticia al alcance de los textos. */
    static void news(Chronicle.News n, long today, Set<String> scene, Map<String, String> data, String tag) {
        scene.add(tag);
        data.put("noticia", n.kind());
        data.put("na", n.a());
        data.put("na_f", n.female() ? "1" : "0");
        data.put("nb", n.b());
        data.put("cuando", Words.ago(today - n.day()));
    }
}
