package com.miejercito.reino;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.*;

/** Registro de todas las personas del mundo y sus lazos de sangre. */
public class Census extends SavedData {
    private final Map<UUID, Person> people = new LinkedHashMap<>();
    private final Random random = new Random();

    public static Census get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Census::load, Census::new, "miejercito_censo");
    }

    public static long today(MinecraftServer server) {
        return server.overworld().getDayTime() / 24000L;
    }

    private static Census load(CompoundTag tag) {
        Census census = new Census();
        ListTag list = tag.getList("People", 10);
        for (int i = 0; i < list.size(); i++) {
            Person p = Person.load(list.getCompound(i));
            census.people.put(p.id, p);
        }
        return census;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        people.values().forEach(p -> list.add(p.save()));
        tag.put("People", list);
        return tag;
    }

    @Nullable
    public Person find(@Nullable UUID id) { return id == null ? null : people.get(id); }

    public Collection<Person> all() { return people.values(); }

    /** Un adulto que llega de fuera. A veces es pariente de alguien del mismo reino. */
    public Person newcomer(@Nullable UUID realm, long today) {
        List<Person> kin = people.values().stream()
                .filter(p -> p.alive && realm != null && realm.equals(p.realm) && p.mother != null && p.father != null)
                .toList();
        if (!kin.isEmpty() && random.nextInt(100) < 35) {
            Person sibling = kin.get(random.nextInt(kin.size()));
            Person mother = find(sibling.mother), father = find(sibling.father);
            if (mother != null && father != null) return born(mother, father, realm, today - adultAge());
        }
        // Sin parientes: se anotan tambien sus padres, ya fallecidos
        Genome first = Genome.random(random).withSex(true);
        Person mother = create(first, Stories.surname(first.race(), surnames(), random), null, today - 200);
        Genome other = Genome.random(random).withSex(false);
        // Casi siempre los dos padres son de la misma raza
        if (random.nextInt(100) < 85) other = other.withRace(mother.genome.race());
        Person father = create(other, Stories.surname(other.race(), surnames(), random), null, today - 200);
        mother.alive = father.alive = false;
        mother.spouse = father.id;
        father.spouse = mother.id;
        return born(mother, father, realm, today - adultAge());
    }

    private int adultAge() { return 18 + random.nextInt(25); }

    /** Un habitante de un reino del mundo; el apellido es opcional. */
    public Person resident(UUID realm, boolean female, Race race, @Nullable String surname, int age, long today) {
        Person person = create(Genome.random(random).withSex(female).withRace(race),
                surname != null ? surname : Stories.surname(race, surnames(), random), realm, today - age);
        setDirty();
        return person;
    }

    /** Un bebe nacido en el mundo. */
    public Person baby(Person mother, Person father, @Nullable UUID realm, long today) {
        Person child = born(mother, father, realm, today);
        child.bornHere = true;
        return child;
    }

    public Person born(Person mother, Person father, @Nullable UUID realm, long birthDay) {
        Person child = create(Genome.child(mother.genome, father.genome, random), father.surname, realm, birthDay);
        child.mother = mother.id;
        child.father = father.id;
        setDirty();
        return child;
    }

    private Person create(Genome genome, String surname, @Nullable UUID realm, long birthDay) {
        Person p = new Person();
        // Con la misma precision con la que se guarda: asi nada cambia al recargar
        p.genome = Genome.unpack(genome.pack(), genome.packTraits());
        p.name = Stories.firstName(genome.race(), genome.female(), firstNames(), random);
        p.surname = surname;
        p.realm = realm;
        p.birthDay = birthDay;
        p.history.add(Stories.past(random));
        people.put(p.id, p);
        setDirty();
        return p;
    }

    private Map<String, Integer> firstNames() {
        Map<String, Integer> used = new HashMap<>();
        people.values().forEach(p -> used.merge(p.name, p.alive ? 2 : 1, Integer::sum));
        return used;
    }

    private Map<String, Integer> surnames() {
        Map<String, Integer> used = new HashMap<>();
        people.values().forEach(p -> used.merge(p.surname, p.alive ? 2 : 1, Integer::sum));
        return used;
    }

    public List<Person> children(Person parent) {
        return people.values().stream()
                .filter(p -> parent.id.equals(p.mother) || parent.id.equals(p.father)).toList();
    }

    public List<Person> siblings(Person person) {
        return people.values().stream()
                .filter(p -> p != person && ((person.mother != null && person.mother.equals(p.mother))
                        || (person.father != null && person.father.equals(p.father)))).toList();
    }

    public boolean closeKin(Person a, Person b) {
        return siblings(a).contains(b) || a.id.equals(b.mother) || a.id.equals(b.father)
                || b.id.equals(a.mother) || b.id.equals(a.father);
    }

    public void marry(Person a, Person b, long today) {
        a.spouse = b.id;
        b.spouse = a.id;
        a.history.add("Día " + today + ": se casó con " + b.fullName() + ".");
        b.history.add("Día " + today + ": se casó con " + a.fullName() + ".");
        setDirty();
    }

    /** El titulo pasa al hijo mayor, si no a un hermano y si no al conyuge. */
    @Nullable
    public Person died(Person person, long today, String cause) {
        person.alive = false;
        person.history.add("Día " + today + ": murió (" + cause + ").");
        Person spouse = find(person.spouse);
        if (spouse != null) spouse.spouse = null;
        setDirty();
        if (person.title == Title.NONE) return null;
        Person heir = children(person).stream().filter(p -> p.alive)
                .min(Comparator.comparingLong(p -> p.birthDay))
                .or(() -> siblings(person).stream().filter(p -> p.alive).findFirst())
                .orElse(spouse != null && spouse.alive ? spouse : null);
        if (heir != null && heir.title.ordinal() < person.title.ordinal()) {
            heir.title = person.title;
            heir.history.add("Día " + today + ": heredó el título de " + person.fullName() + ".");
        }
        return heir;
    }
}
