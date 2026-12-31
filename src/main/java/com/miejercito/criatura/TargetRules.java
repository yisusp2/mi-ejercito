package com.miejercito.criatura;

import com.miejercito.Identified;
import com.miejercito.MiEjercito;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;
import java.util.Set;

/**
 * A quien puede atacar una criatura. Primero se clasifica al otro por lo que es (no por su nombre, asi que vale para mobs de
 * cualquier mod) y luego cada especie dice que clases caza. Los datapacks corrigen casos sueltos con las etiquetas
 * miejercito:criaturas/hostiles, no_hostiles e intocables.
 */
public final class TargetRules {
    public enum Kind { PLAYER, HOSTILE, TAMED, PEOPLE, NEUTRAL, PASSIVE, OTHER }

    public static final TagKey<EntityType<?>> HOSTILE = tag("hostiles"), NOT_HOSTILE = tag("no_hostiles"), UNTOUCHABLE = tag("intocables");

    private final Set<Kind> prey;

    private TargetRules(Set<Kind> prey) { this.prey = prey; }

    /** Caza de todo menos a otras criaturas hostiles. */
    public static TargetRules predator() {
        return new TargetRules(EnumSet.complementOf(EnumSet.of(Kind.HOSTILE)));
    }

    public static TargetRules only(Kind first, Kind... rest) { return new TargetRules(EnumSet.of(first, rest)); }

    private static TagKey<EntityType<?>> tag(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(MiEjercito.ID, "criaturas/" + name));
    }

    public static Kind kindOf(LivingEntity entity) {
        EntityType<?> type = entity.getType();
        if (type.is(HOSTILE)) return Kind.HOSTILE;
        if (entity instanceof Player) return Kind.PLAYER;
        if (!type.is(NOT_HOSTILE)) {
            // Enemy es la marca comun de los monstruos (tambien slimes, fantasmas o el dragon); la categoria cubre a los de otros mods
            MobCategory category = type.getCategory();
            if (entity instanceof Enemy || category == MobCategory.MONSTER || category == Creatures.HEIGHTS) return Kind.HOSTILE;
        }
        if (entity instanceof OwnableEntity pet && pet.getOwnerUUID() != null || entity instanceof AbstractHorse horse && horse.isTamed()) return Kind.TAMED;
        if (entity instanceof Identified || entity instanceof AbstractVillager) return Kind.PEOPLE;
        if (entity instanceof NeutralMob) return Kind.NEUTRAL;
        if (entity instanceof Animal || entity instanceof WaterAnimal || entity instanceof AmbientCreature) return Kind.PASSIVE;
        return Kind.OTHER;
    }

    public boolean allows(LivingEntity target) {
        return !target.getType().is(UNTOUCHABLE) && prey.contains(kindOf(target));
    }

    /** Quien molesta si se acerca (los animales sueltos no: esos solo se cazan con hambre). */
    public boolean intruder(LivingEntity target) {
        Kind kind = kindOf(target);
        return allows(target) && (kind == Kind.PLAYER || kind == Kind.PEOPLE || kind == Kind.TAMED || kind == Kind.OTHER && target instanceof net.minecraft.world.entity.Mob
                || target instanceof net.minecraft.world.entity.animal.IronGolem);
    }

    /** Lo que se come: animales sueltos, no peces, murcielagos ni golems. */
    public boolean food(LivingEntity target) {
        Kind kind = kindOf(target);
        return allows(target) && target instanceof Animal && (kind == Kind.PASSIVE || kind == Kind.NEUTRAL);
    }
}
