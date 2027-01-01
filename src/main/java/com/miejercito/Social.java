package com.miejercito;

import com.miejercito.charla.*;
import com.miejercito.reino.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.*;

/** Lo que pasa cuando dos NPC se paran a charlar: cambia su relacion, corren las noticias y, si hay alguien cerca, se les oye. */
final class Social {
    private Social() {}

    private static final Random RANDOM = new Random();

    /** Ticks durante los que se quedan parados. */
    static int meet(LivingEntity first, LivingEntity second) {
        if (!(first.level() instanceof ServerLevel level) || Talks.busy(first) || Talks.busy(second)) return 0;
        Census census = Census.get(level.getServer());
        Person a = census.find(People.idOf(first)), b = census.find(People.idOf(second));
        if (a == null || b == null) return 0;
        long today = Census.today(level.getServer());
        boolean heard = level.players().stream().anyMatch(p -> p.distanceToSqr(first) < Talks.REACH * Talks.REACH) && Talks.room(first);
        Script script = heard ? talk(level, census, a, b, first, second, today, null) : null;
        settle(level, census, a, b, first, second, today, script);
        return script == null ? 100 : 20 * 60;
    }

    /** Escribe la charla y la pone en marcha. */
    @Nullable
    static Script talk(ServerLevel level, Census census, Person a, Person b, LivingEntity first, LivingEntity second, long today, @Nullable String only) {
        Who whoA = Profiles.of(level.getServer(), a, first), whoB = Profiles.of(level.getServer(), b, second);
        Set<String> scene = Profiles.scene(level, first, a);
        Map<String, String> data = new HashMap<>();
        Chronicle chronicle = Chronicle.get(level.getServer());
        Chronicle.News news = chronicle.fresh(a, b, today);
        if (news != null) Profiles.news(news, today, scene, data, "hay_noticia");
        else {
            // Ya la saben los dos, pero da para hablar otra vez
            Chronicle.News old = chronicle.all().stream().filter(n -> today - n.day() < 6 && a.mind.knows(n.id()) && b.mind.knows(n.id())
                    && !a.id.equals(n.first()) && !b.id.equals(n.first()) && !a.id.equals(n.second()) && !b.id.equals(n.second())).reduce((x, y) -> y).orElse(null);
            if (old != null) Profiles.news(old, today, scene, data, "recuerda_noticia");
        }
        level.players().stream().filter(p -> Math.abs(a.bonds.getOrDefault(p.getUUID(), 0)) >= 10 && p.distanceToSqr(first) > 36).findFirst().ifPresent(p -> {
            scene.add("conoce_jugador");
            scene.add(a.bonds.get(p.getUUID()) > 0 ? "quiere_jugador" : "odia_jugador");
            data.put("jugador", p.getGameProfile().getName());
        });
        List<String> worn = new ArrayList<>(a.mind.topics);
        worn.addAll(b.mind.topics);
        Library library = only == null ? TalkLibrary.get() : only(only);
        Script script = Script.write(library, whoA, whoB, Profiles.tie(census, a, b, today), Profiles.tie(census, b, a, today), scene, data, news != null && news.female(),
                worn, a.mind.words(), b.mind.words(), Profiles.AROUND, RANDOM);
        if (script == null) return null;
        a.mind.talked(script.topic);
        b.mind.talked(script.topic);
        long now = level.getGameTime();
        if (script.firstMood != null) a.mind.feel(script.firstMood, now, 2400);
        if (script.secondMood != null) b.mind.feel(script.secondMood, now, 2400);
        if (script.topic.equals("discusion")) {
            a.mind.remember("discusion", "", b.id, today);
            b.mind.remember("discusion", "", a.id, today);
        }
        if (script.topic.equals("reproche") && script.turns.size() > 3) {
            a.mind.forget("discusion", b.id);
            b.mind.forget("discusion", a.id);
        }
        if (news != null && script.topic.equals("noticia")) b.mind.learn(news.id());
        Talks.start(first, second, Voices.of(a, today), Voices.of(b, today), script);
        return script;
    }

    private static Library only(String topic) {
        Library all = TalkLibrary.get(), one = new Library();
        // Las mismas reglas, un solo tema: lo usan las pruebas
        one.share(all, topic);
        return one;
    }

    /** Lo que queda de ese rato, se haya oido o no. */
    private static void settle(ServerLevel level, Census census, Person a, Person b, LivingEntity first, LivingEntity second, long today, @Nullable Script script) {
        Persona pa = Persona.of(a), pb = Persona.of(b);
        boolean family = census.closeKin(a, b) || b.id.equals(a.spouse);
        int change = Persona.compatibility(pa.trait(), pb.trait()) + RANDOM.nextInt(7) - 3 + (family ? 2 : 0) + (script == null ? 0 : script.affinity);
        if (Attitude.concerned(a.genome.race(), b.genome.race())) {
            // La historia pesa, pero menos cuanto mas se conocen
            int known = Math.abs(a.bonds.getOrDefault(b.id, 0));
            change += (Attitude.of(a, a.age(today)).warmth + Attitude.of(b, b.age(today)).warmth) * (100 - Math.min(80, known)) / 300;
            Attitude.lived(a, change, today);
            Attitude.lived(b, change, today);
        }
        // Un mal dia se paga con quien se tenga delante
        long now = level.getGameTime();
        if (a.mind.mood(now) == Mood.ANGRY || b.mind.mood(now) == Mood.ANGRY) change -= 3;
        int before = a.bonds.getOrDefault(b.id, 0), after = Math.max(-100, Math.min(100, before + change));
        a.bonds.put(b.id, after);
        b.bonds.put(a.id, after);
        Chronicle chronicle = Chronicle.get(level.getServer());
        if (before < 40 && after >= 40) {
            remember(a, b, today, "se hizo amigo de");
            chronicle.between(census, "amistad", today, a, b);
        }
        if (before > -40 && after <= -40) {
            remember(a, b, today, "se enemistó con");
            chronicle.between(census, "pelea", today, a, b);
        }
        // Las noticias pasan de uno a otro aunque nadie los oiga
        Chronicle.News toB = chronicle.fresh(a, b, today), toA = chronicle.fresh(b, a, today);
        if (toB != null && (script == null || RANDOM.nextBoolean())) b.mind.learn(toB.id());
        if (toA != null && RANDOM.nextBoolean()) a.mind.learn(toA.id());
        if (change >= 3 && RANDOM.nextInt(4) == 0) a.mind.feel(Mood.HAPPY, now, 1200);
        Romance.advance(level, census, a, b, first, second, today);
        census.setDirty();
        level.sendParticles(change >= 0 ? ParticleTypes.HEART : ParticleTypes.ANGRY_VILLAGER,
                first.getX(), first.getEyeY() + 0.6D, first.getZ(), 1, 0.1D, 0.1D, 0.1D, 0.0D);
    }

    private static void remember(Person a, Person b, long today, String what) {
        a.history.add("Día " + today + ": " + what + " " + b.fullName() + ".");
        b.history.add("Día " + today + ": " + what + " " + a.fullName() + ".");
    }

    /** Se levantan de un humor o de otro; y a veces cambia solo. */
    static void morning(Person p, long today, long now) {
        if (p.mind.moodDay == today) return;
        p.mind.moodDay = today;
        int roll = RANDOM.nextInt(100), length = 4000 + RANDOM.nextInt(8000);
        Persona.Trait t = Persona.of(p).trait();
        Persona.Manner m = Persona.manner(p.id);
        int happy = t == Persona.Trait.CHEERFUL ? 30 : 12, angry = t == Persona.Trait.GRUMPY ? 16 : 4, sad = m == Persona.Manner.GLOOMY ? 16 : 5;
        if (roll < happy) p.mind.feel(Mood.HAPPY, now, length);
        else if (roll < happy + angry) p.mind.feel(Mood.ANGRY, now, length / 2);
        else if (roll < happy + angry + sad) p.mind.feel(Mood.SAD, now, length);
        else if (roll < happy + angry + sad + 8) p.mind.feel(Mood.CURIOUS, now, length);
    }

    /** Se entera de una muerte: la familia y los amigos lo lloran, y los demas lo cuentan. */
    static void mourn(ServerLevel level, Census census, Person dead, long today) {
        Chronicle.get(level.getServer()).happened(census, "muerte", today, dead.realm, dead.fullName(), dead.genome.female(), "", dead.id, null);
        long now = level.getGameTime();
        for (Person p : census.all()) {
            if (!p.alive || p == dead) continue;
            boolean close = census.closeKin(p, dead) || p.id.equals(dead.spouse) || dead.id.equals(p.mind.lover);
            if (!close && p.bonds.getOrDefault(dead.id, 0) < 60) continue;
            p.mind.feel(Mood.SAD, now, close ? 48000 : 18000);
            p.mind.remember("duelo", dead.name, dead.id, today);
            if (dead.id.equals(p.mind.lover)) p.mind.lover = null;
            for (Chronicle.News n : Chronicle.get(level.getServer()).all()) if (n.kind().equals("muerte") && dead.id.equals(n.first())) p.mind.learn(n.id());
        }
    }
}
