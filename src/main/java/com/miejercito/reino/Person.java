package com.miejercito.reino;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

/** Ficha del censo. Se conserva aunque la persona muera. */
public class Person {
    public UUID id = UUID.randomUUID();
    public String name = "";
    public String surname = "";
    public Genome genome = Genome.unpack(0L);
    public long birthDay;
    /** Nacido dentro del mundo: crece mas deprisa (18 anios en 2 dias). */
    public boolean bornHere;
    public boolean alive = true;
    @Nullable public UUID mother, father, spouse, realm;
    public Title title = Title.NONE;
    public final List<String> history = new ArrayList<>();
    /** Afinidad con otras personas: de -100 (enemigos) a 100 (inseparables). */
    public final Map<UUID, Integer> bonds = new HashMap<>();
    public Mind mind = new Mind();

    public String fullName() { return name + " " + surname; }

    public long age(long today) { return (today - birthDay) * (bornHere ? 9 : 1); }

    public boolean adult(long today) { return age(today) >= 18; }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Name", name);
        tag.putString("Surname", surname);
        tag.putLong("Genes", genome.pack());
        tag.putLong("Traits", genome.packTraits());
        tag.putBoolean("BornHere", bornHere);
        tag.putLong("Birth", birthDay);
        tag.putBoolean("Alive", alive);
        if (mother != null) tag.putUUID("Mother", mother);
        if (father != null) tag.putUUID("Father", father);
        if (spouse != null) tag.putUUID("Spouse", spouse);
        if (realm != null) tag.putUUID("Realm", realm);
        tag.putString("Title", title.name());
        ListTag list = new ListTag();
        history.forEach(line -> list.add(StringTag.valueOf(line)));
        tag.put("History", list);
        CompoundTag bondTag = new CompoundTag();
        bonds.forEach((other, value) -> bondTag.putInt(other.toString(), value));
        tag.put("Bonds", bondTag);
        tag.put("Mind", mind.save());
        return tag;
    }

    public static Person load(CompoundTag tag) {
        Person p = new Person();
        p.id = tag.getUUID("Id");
        p.name = tag.getString("Name");
        p.surname = tag.getString("Surname");
        if (tag.contains("Genes")) {
            p.genome = Genome.unpack(tag.getLong("Genes"), tag.getLong("Traits"));
        } else {
            // Partidas anteriores: genes nuevos, conservando el sexo
            p.genome = Genome.random(new java.util.Random(p.id.getLeastSignificantBits()))
                    .withSex((tag.getInt("Genome") & 1) != 0).withRace(Race.HUMAN);
        }
        p.bornHere = tag.getBoolean("BornHere");
        p.birthDay = tag.getLong("Birth");
        p.alive = tag.getBoolean("Alive");
        if (tag.hasUUID("Mother")) p.mother = tag.getUUID("Mother");
        if (tag.hasUUID("Father")) p.father = tag.getUUID("Father");
        if (tag.hasUUID("Spouse")) p.spouse = tag.getUUID("Spouse");
        if (tag.hasUUID("Realm")) p.realm = tag.getUUID("Realm");
        p.title = Title.valueOf(tag.getString("Title"));
        ListTag list = tag.getList("History", 8);
        for (int i = 0; i < list.size(); i++) p.history.add(list.getString(i));
        CompoundTag bondTag = tag.getCompound("Bonds");
        for (String key : bondTag.getAllKeys()) p.bonds.put(UUID.fromString(key), bondTag.getInt(key));
        p.mind = Mind.load(tag.getCompound("Mind"));
        return p;
    }
}
