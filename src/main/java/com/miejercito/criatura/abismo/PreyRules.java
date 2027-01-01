package com.miejercito.criatura.abismo;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.TargetRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * Que puede ser presa de un cazador del mar: lo que diga su etiqueta, los jugadores si se quiere y lo que se anada en los ajustes.
 * Una especie nueva solo necesita otra etiqueta. Nada entra por ser hostil ni por ser de otro mod.
 */
public final class PreyRules {
    public static final TagKey<EntityType<?>> ABYSSAL = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(MiEjercito.ID, "criaturas/presas_abisales"));

    private final TagKey<EntityType<?>> tag;

    public PreyRules(TagKey<EntityType<?>> tag) { this.tag = tag; }

    public boolean prey(LivingEntity e) {
        EntityType<?> type = e.getType();
        if (type.is(TargetRules.UNTOUCHABLE) || listed(DevourerConfig.SPARED, type)) return false;
        if (e instanceof Player player) return DevourerConfig.get(DevourerConfig.HUNTS_PLAYERS) && !player.isCreative() && !player.isSpectator();
        return type.is(tag) || listed(DevourerConfig.PREY, type);
    }

    /** De quien se defiende cuando le hacen danio: de cualquiera al que se pueda tocar. */
    public boolean foe(LivingEntity e) {
        return !e.getType().is(TargetRules.UNTOUCHABLE) && !(e instanceof DevoradorAbisal) && !(e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    private static boolean listed(ForgeConfigSpec.ConfigValue<List<? extends String>> list, EntityType<?> type) {
        ResourceLocation id = null;
        for (String s : DevourerConfig.get(list)) {
            ResourceLocation named = ResourceLocation.tryParse(s.startsWith("#") ? s.substring(1) : s);
            if (named == null) continue;
            if (s.startsWith("#") ? type.is(TagKey.create(Registries.ENTITY_TYPE, named)) : named.equals(id == null ? id = ForgeRegistries.ENTITY_TYPES.getKey(type) : id)) return true;
        }
        return false;
    }
}
