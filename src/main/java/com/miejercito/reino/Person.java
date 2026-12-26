package com.miejercito.reino;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ficha del censo. Se conserva aunque la persona muera. */
public class Person {
    public UUID id = UUID.randomUUID();
    public String name = "";
    public String surname = "";
    public Genome genome = new Genome(false, 0, 0, 0, 0);
    public long birthDay;
    public boolean alive = true;
    @Nullable public UUID mother, father, spouse, realm;
    public Title title = Title.NONE;
    public final List<String> history = new ArrayList<>();

    public String fullName() { return name + " " + surname; }

    public long age(long today) { return today - birthDay; }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Name", name);
        tag.putString("Surname", surname);
        tag.putInt("Genome", genome.pack());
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
        return tag;
    }

    public static Person load(CompoundTag tag) {
        Person p = new Person();
        p.id = tag.getUUID("Id");
        p.name = tag.getString("Name");
        p.surname = tag.getString("Surname");
        p.genome = Genome.unpack(tag.getInt("Genome"));
        p.birthDay = tag.getLong("Birth");
        p.alive = tag.getBoolean("Alive");
        if (tag.hasUUID("Mother")) p.mother = tag.getUUID("Mother");
        if (tag.hasUUID("Father")) p.father = tag.getUUID("Father");
        if (tag.hasUUID("Spouse")) p.spouse = tag.getUUID("Spouse");
        if (tag.hasUUID("Realm")) p.realm = tag.getUUID("Realm");
        p.title = Title.valueOf(tag.getString("Title"));
        ListTag list = tag.getList("History", 8);
        for (int i = 0; i < list.size(); i++) p.history.add(list.getString(i));
        return p;
    }
}
