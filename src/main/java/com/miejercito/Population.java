package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;

import java.util.Random;

/**
 * Los habitantes de las ciudades. Al generar el mundo solo se crea el cuerpo con sus datos;
 * la ficha del censo se anota despues, ya en el hilo del servidor.
 */
final class Population {
    private Population() {}

    static void spawn(WorldGenLevel level, BlockPos pos, String role, CompoundTag info) {
        CompoundTag origin = info.copy();
        origin.putString("Role", role);
        origin.putLong("Home", pos.asLong());
        if (role.startsWith("work:")) {
            origin.putString("Role", "citizen");
            origin.putString("Job", role.substring(5));
        }
        if (role.equals("guard") || role.startsWith("archer")) {
            SoldierEntity guard = MiEjercito.SOLDIER.get().create(level.getLevel());
            if (guard == null) return;
            guard.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
            guard.enlist(origin);
            arm(guard);
            // Los arqueros de muralla miran hacia fuera: "archer:<giro>"
            if (role.startsWith("archer")) guard.post(Float.parseFloat(role.substring(7)));
            level.addFreshEntity(guard);
            return;
        }
        CitizenEntity citizen = MiEjercito.CITIZEN.get().create(level.getLevel());
        if (citizen == null) return;
        citizen.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        citizen.arrive(origin);
        if (role.equals("king") || role.equals("queen")) {
            citizen.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        }
        level.addFreshEntity(citizen);
    }

    /** Equipo de serie de la guardia: armadura y espada de hierro. */
    static void arm(SoldierEntity guard) {
        guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        guard.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        guard.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        guard.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        guard.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
    }

    /** Anota en el censo a un habitante recien generado y le da su sitio en el reino. */
    static Person register(net.minecraft.server.MinecraftServer server, CompoundTag origin) {
        NationData data = NationData.get(server);
        NationData.Nation nation = data.discover(origin);
        Census census = Census.get(server);
        long today = Census.today(server);
        Random random = new Random();
        String role = origin.getString("Role");
        boolean royal = role.equals("king") || role.equals("queen") || role.equals("prince");

        boolean female = switch (role) {
            case "king" -> false;
            case "queen" -> true;
            default -> random.nextBoolean();
        };
        boolean woven = origin.contains("Races"), lord = role.equals("cacique") || role.equals("duke") && !origin.getBoolean("Seat");
        Race race = woven ? Race.values()[royal ? origin.getInt("Crown") : lord ? origin.getInt("LordRace")
                : com.miejercito.mundo.atlas.Peoples.draw(origin.getIntArray("Races"), random.nextDouble())] : nation.race >= 0 ? Race.values()[nation.race]
                : random.nextBoolean() ? Race.HUMAN : Race.values()[random.nextInt(Race.values().length)];
        // Uno de cada doce angeles y demonios ha visto pasar los siglos
        boolean ancient = race.ancient() && !royal && random.nextInt(12) == 0;
        int age = ancient ? 3020 + random.nextInt(900) : role.equals("prince") ? 8 + random.nextInt(14) : role.equals("king") || role.equals("queen")
                ? 30 + random.nextInt(25) : 18 + random.nextInt(35);
        if (woven && lord) female = origin.getBoolean("LordLady");
        Person person = census.resident(nation.id, female, race, royal ? nation.house : woven && lord ? origin.getString("LordHouse") : null, age, today);
        person.title = switch (role) {
            case "king", "queen" -> Title.KING;
            case "cacique" -> Title.CACIQUE;
            case "duke" -> Title.DUKE;
            case "noble" -> random.nextBoolean() ? Title.BARON : Title.COUNT;
            default -> Title.NONE;
        };

        boolean head = woven && royal && !role.equals("prince") && female == origin.getBoolean("CrownLady");
        if (woven) {
            if (head) person.name = origin.getString("CrownHead");
            if (royal && !role.equals("prince") && origin.getBoolean("Empire")) person.title = Title.EMPEROR;
            if (lord && nation.cities.values().stream().noneMatch(c -> c.lord != null && c.name.equals(origin.getString("City")))) {
                // El senor del dominio, con su casa y su titulo
                person.name = origin.getString("LordHead");
                person.title = switch (com.miejercito.mundo.atlas.House.Title.valueOf(origin.getString("LordTitle"))) {
                    case DUKE -> Title.DUKE;
                    case MARQUIS -> Title.MARQUIS;
                    case COUNT -> Title.COUNT;
                    case VISCOUNT -> Title.VISCOUNT;
                    case BARON -> Title.BARON;
                    case LORD -> Title.LORD;
                    default -> Title.CACIQUE;
                };
            }
        }
        BlockPos center = BlockPos.of(origin.getLong("Center"));
        NationData.City city = nation.cities.computeIfAbsent(center.asLong(), key -> {
            NationData.City c = new NationData.City();
            c.name = origin.getString("City");
            c.center = center;
            c.size = origin.getInt("Size");
            return c;
        });
        if (woven ? origin.getBoolean("Seat") : city.size == com.miejercito.mundo.CityPlan.Size.CAPITAL.ordinal()) nation.capital = center;

        switch (role) {
            case "king" -> {
                nation.king = person.id;
                if (!woven || head) {
                    nation.ruler = person.id;
                    nation.rulerName = person.fullName();
                }
            }
            case "queen" -> {
                nation.queen = person.id;
                if (head) {
                    nation.ruler = person.id;
                    nation.rulerName = person.fullName();
                }
            }
            case "prince" -> nation.heirs.add(person.id);
            case "cacique", "duke" -> {
                if (role.equals("duke") && !lord || city.lord != null) break;
                city.lord = person.id;
                city.lordName = person.fullName();
            }
            default -> {}
        }
        if (royal) family(census, nation, today);
        if (city.lord != null && person.title == Title.NONE) {
            person.history.add("Vive en " + city.name + ", bajo el mando de " + city.lordName + ".");
        }
        person.history.add("Súbdito de " + nation.name + ", ciudad de " + city.name + ".");
        census.setDirty();
        data.setDirty();
        return person;
    }

    /** La familia real se une segun van apareciendo. */
    private static void family(Census census, NationData.Nation nation, long today) {
        Person king = census.find(nation.king), queen = census.find(nation.queen);
        if (king != null && queen != null && king.spouse == null) census.marry(king, queen, today);
        for (java.util.UUID id : nation.heirs) {
            Person heir = census.find(id);
            if (heir == null) continue;
            if (king != null) heir.father = king.id;
            if (queen != null) heir.mother = queen.id;
        }
    }

    /** Al morir un rey o un cacique, su heredero ocupa el puesto. */
    static void succession(net.minecraft.server.MinecraftServer server, Person dead, Person heir) {
        NationData data = NationData.get(server);
        NationData.Nation nation = data.byId(dead.realm);
        if (nation == null) return;
        if (dead.id.equals(nation.ruler)) {
            nation.ruler = heir == null ? null : heir.id;
            nation.rulerName = heir == null ? "" : heir.fullName();
        }
        for (NationData.City city : nation.cities.values()) {
            if (!dead.id.equals(city.lord)) continue;
            city.lord = heir == null ? null : heir.id;
            city.lordName = heir == null ? "" : heir.fullName();
        }
        data.setDirty();
    }
}
