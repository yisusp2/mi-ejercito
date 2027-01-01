package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.Random;
import java.util.UUID;

/** Amores, bodas e hijos. La raza no cuenta: cuentan el trato y el caracter. */
final class Romance {
    private Romance() {}

    private static final Random RANDOM = new Random();

    /** Si esa persona puede llegar a gustarle. Sale de la identidad de los dos, asi que no cambia de un dia para otro. */
    private static boolean likes(Person a, UUID id, boolean female) {
        int taste = (int) Math.floorMod(a.id.getLeastSignificantBits() * 0x9E3779B97F4A7C15L >>> 11, 100L);
        boolean fits = taste < 88 ? a.genome.female() != female : taste < 94 || a.genome.female() == female;
        return fits && Math.floorMod((a.id.getMostSignificantBits() ^ id.getMostSignificantBits()) * 0x9E3779B97F4A7C15L >>> 13, 100L) < 55;
    }

    static boolean fancies(Person a, UUID player) {
        return Math.floorMod((a.id.getMostSignificantBits() ^ player.getLeastSignificantBits()) * 0x9E3779B97F4A7C15L >>> 13, 100L) < 40;
    }

    private static boolean free(Person p, long today) { return p.alive && p.spouse == null && p.mind.lover == null && p.adult(today); }

    static boolean sparks(Person a, Person b, long today) {
        return a.bonds.getOrDefault(b.id, 0) >= 35 && free(a, today) && free(b, today) && likes(a, b.id, b.genome.female()) && likes(b, a.id, a.genome.female());
    }

    @Nullable
    static Person crush(Census census, Person p, long today) {
        if (!free(p, today)) return null;
        Person best = null;
        int most = 34;
        for (var bond : p.bonds.entrySet()) {
            if (bond.getValue() <= most) continue;
            Person o = census.find(bond.getKey());
            if (o == null || !free(o, today) || census.closeKin(p, o) || !likes(p, o.id, o.genome.female())) continue;
            most = bond.getValue();
            best = o;
        }
        return best;
    }

    /** Despues de un buen rato juntos: de la amistad al noviazgo, del noviazgo a la boda y de la boda a los hijos. */
    static void advance(ServerLevel level, Census census, Person a, Person b, LivingEntity bodyA, LivingEntity bodyB, long today) {
        if (!SocialConfig.romance()) return;
        Chronicle chronicle = Chronicle.get(level.getServer());
        int bond = a.bonds.getOrDefault(b.id, 0);
        boolean together = b.id.equals(a.mind.lover);
        if (!together && bond >= 45 && sparks(a, b, today) && !census.closeKin(a, b) && RANDOM.nextInt(100) < 30) {
            a.mind.lover = b.id;
            b.mind.lover = a.id;
            a.mind.loverSince = b.mind.loverSince = today;
            a.history.add("Día " + today + ": empezó a salir con " + b.fullName() + ".");
            b.history.add("Día " + today + ": empezó a salir con " + a.fullName() + ".");
            chronicle.between(census, "noviazgo", today, a, b);
        } else if (together && bond >= 70 && today - a.mind.loverSince >= 2 && RANDOM.nextInt(100) < 35) {
            marry(level, census, a, b, bodyA, bodyB, today);
        } else if (b.id.equals(a.spouse) && bond >= 30 && RANDOM.nextInt(100) < SocialConfig.births()) {
            child(level, census, a, b, bodyA, bodyB, today);
        }
    }

    static void marry(ServerLevel level, Census census, Person a, Person b, @Nullable LivingEntity bodyA, @Nullable LivingEntity bodyB, long today) {
        a.mind.lover = b.mind.lover = null;
        census.marry(a, b, today);
        // Se van a vivir juntos
        if (bodyA instanceof CitizenEntity x && bodyB instanceof CitizenEntity y && a.title == Title.NONE && b.title == Title.NONE && x.hasRestriction()) {
            y.restrictTo(x.getRestrictCenter(), (int) x.getRestrictRadius());
        }
        long now = level.getGameTime();
        a.mind.feel(Mood.HAPPY, now, 24000);
        b.mind.feel(Mood.HAPPY, now, 24000);
        Chronicle.get(level.getServer()).between(census, "boda", today, a, b);
    }

    private static boolean fertile(Person p, long today) {
        long age = p.age(today);
        return age >= 18 && (p.genome.race().ancient() || p.genome.race() == Race.ELF || age < 48);
    }

    @Nullable
    static CitizenEntity child(ServerLevel level, Census census, Person a, Person b, LivingEntity bodyA, LivingEntity bodyB, long today) {
        if (a.genome.female() == b.genome.female() || !fertile(a, today) || !fertile(b, today)) return null;
        Person mother = a.genome.female() ? a : b, father = mother == a ? b : a;
        LivingEntity body = mother == a ? bodyA : bodyB;
        if (today - mother.mind.lastChild < 4 || census.children(mother).stream().filter(c -> c.alive).count() >= SocialConfig.children()) return null;
        // Una ciudad no crece sin fin
        if (level.getEntitiesOfClass(CitizenEntity.class, body.getBoundingBox().inflate(64, 24, 64)).size() >= SocialConfig.crowd()) return null;
        return born(level, census, mother, father, body, today);
    }

    /** El parto en si, sin comprobaciones. */
    static CitizenEntity born(ServerLevel level, Census census, Person mother, Person father, LivingEntity body, long today) {
        CitizenEntity baby = MiEjercito.CITIZEN.get().create(level);
        if (baby == null) return null;
        Person child = census.baby(mother, father, mother.realm != null ? mother.realm : father.realm, today);
        mother.mind.lastChild = father.mind.lastChild = today;
        child.bonds.put(mother.id, 80);
        child.bonds.put(father.id, 80);
        mother.bonds.put(child.id, 90);
        father.bonds.put(child.id, 90);
        baby.moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), 0);
        BlockPos home = body instanceof CitizenEntity c && c.hasRestriction() ? c.getRestrictCenter() : body.blockPosition();
        baby.settle(child, child.realm, home);
        level.addFreshEntity(baby);
        long now = level.getGameTime();
        mother.mind.feel(Mood.HAPPY, now, 24000);
        father.mind.feel(Mood.HAPPY, now, 24000);
        NationData nations = NationData.get(level.getServer());
        NationData.Nation nation = nations.ruledBy(mother.id) != null ? nations.ruledBy(mother.id) : nations.ruledBy(father.id);
        if (nation != null) {
            nation.heirs.add(child.id);
            nations.setDirty();
        }
        mother.history.add("Día " + today + ": nació " + child.name + ".");
        father.history.add("Día " + today + ": nació " + child.name + ".");
        Chronicle.get(level.getServer()).happened(census, "nacimiento", today, child.realm, child.name, child.genome.female(), mother.name + " y " + father.name, child.id, mother.id);
        return baby;
    }
}
