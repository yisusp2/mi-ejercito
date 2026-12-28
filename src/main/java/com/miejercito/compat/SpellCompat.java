package com.miejercito.compat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/** Puente con Iron's Spells 'n Spellbooks. */
public final class SpellCompat {
    private SpellCompat() {}

    private static final String API = "io.redspace.ironsspellbooks.api.";

    /** Un hechizo guardado en un libro, pergamino u objeto imbuido. */
    public record Spell(Object handle, String id, int level, int cooldown, ItemStack source) {
        public boolean isScroll() {
            var key = ForgeRegistries.ITEMS.getKey(source.getItem());
            return key != null && key.toString().equals("irons_spellbooks:scroll");
        }
    }

    public static boolean loaded() {
        return ModList.get().isLoaded("irons_spellbooks");
    }

    public static List<Spell> read(ItemStack stack) {
        List<Spell> result = new ArrayList<>();
        if (!loaded() || stack.isEmpty()) return result;
        try {
            String container = API + "spells.ISpellContainer";
            if (!(Boolean) Reflect.call(container, null, "isSpellContainer", stack)) return result;
            Object spells = Reflect.call(container, null, "get", stack);
            if (spells == null) return result;
            for (Object data : (List<?>) Reflect.call(container, spells, "getActiveSpells")) {
                // Segun la version es un SpellData o un SpellSlot: los dos tienen estos metodos
                Object spell = Reflect.call(data.getClass().getName(), data, "getSpell");
                int level = (Integer) Reflect.call(data.getClass().getName(), data, "getLevel");
                String id = (String) Reflect.call(API + "spells.AbstractSpell", spell, "getSpellId");
                int cooldown = (Integer) Reflect.call(API + "spells.AbstractSpell", spell, "getSpellCooldown");
                result.add(new Spell(spell, id.substring(id.indexOf(':') + 1), level, cooldown, stack));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
        return result;
    }

    /** Un pergamino con ese hechizo (para la prueba de compatibilidad). */
    public static ItemStack scroll(Spell spell) {
        var item = ForgeRegistries.ITEMS.getValue(new net.minecraft.resources.ResourceLocation("irons_spellbooks", "scroll"));
        ItemStack stack = new ItemStack(item);
        try {
            Reflect.call(API + "spells.ISpellContainer", null, "createScrollContainer", spell.handle(), 1, stack);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
        return stack;
    }

    /** Todos los hechizos activados, a nivel 1 (para la prueba de compatibilidad). */
    public static List<Spell> all() {
        List<Spell> result = new ArrayList<>();
        if (!loaded()) return result;
        try {
            for (Object spell : (List<?>) Reflect.call(API + "registry.SpellRegistry", null, "getEnabledSpells")) {
                String id = (String) Reflect.call(API + "spells.AbstractSpell", spell, "getSpellId");
                result.add(new Spell(spell, id.substring(id.indexOf(':') + 1), 1, 20, ItemStack.EMPTY));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(e);
        }
        return result;
    }

    /** Lanzamiento en curso: replica los pasos que siguen los magos de Iron's Spells. */
    public static final class Cast {
        private final LivingEntity caster;
        private final Spell spell;
        private final Object magic;
        private final boolean continuous;

        private Cast(LivingEntity caster, Spell spell, Object magic, boolean continuous) {
            this.caster = caster;
            this.spell = spell;
            this.magic = magic;
            this.continuous = continuous;
        }

        /** Devuelve null si el hechizo no se puede lanzar ahora. */
        public static Cast start(LivingEntity caster, Spell spell) {
            try {
                String type = API + "spells.AbstractSpell";
                String data = API + "magic.MagicData";
                Level level = caster.level();
                Object magic = Reflect.call(data, null, "getPlayerMagicData", caster);
                // Desde la 3.x los datos de una criatura llegan sin su parte sincronizada: hay que ponerla
                String synced = "io.redspace.ironsspellbooks.capabilities.magic.SyncedSpellData";
                Reflect.call(data, magic, "setSyncedData",
                        Class.forName(synced).getConstructor(LivingEntity.class).newInstance(caster));
                if (!(Boolean) Reflect.call(type, spell.handle(), "checkPreCastConditions",
                        level, spell.level(), caster, magic)) return null;
                Object castType = Reflect.call(type, spell.handle(), "getCastType");
                int time = (Integer) Reflect.call(type, spell.handle(), "getEffectiveCastTime", spell.level(), caster);
                Object source = Class.forName(API + "spells.CastSource").getField("MOB").get(null);
                Reflect.call(data, magic, "initiateCast", spell.handle(), spell.level(), time, source, "mainhand");
                Reflect.call(type, spell.handle(), "onServerPreCast", level, spell.level(), caster, magic);
                return new Cast(caster, spell, magic, ((Enum<?>) castType).name().equals("CONTINUOUS"));
            } catch (ReflectiveOperationException | RuntimeException e) {
                warn(e);
                return null;
            }
        }

        /** Avanza un tick. Devuelve true cuando ha terminado. */
        public boolean tick() {
            try {
                String type = API + "spells.AbstractSpell";
                String data = API + "magic.MagicData";
                Level level = caster.level();
                Reflect.call(data, magic, "handleCastDuration");
                Reflect.call(type, spell.handle(), "onServerCastTick", level, spell.level(), caster, magic);
                int left = (Integer) Reflect.call(data, magic, "getCastDurationRemaining");
                if (left <= 0) {
                    if (!continuous) release();
                    finish(false);
                    if (spell.isScroll()) spell.source().shrink(1);
                    return true;
                }
                if (continuous && (left + 1) % 10 == 0) release();
                return false;
            } catch (ReflectiveOperationException | RuntimeException e) {
                warn(e);
                return true;
            }
        }

        private void release() throws ReflectiveOperationException {
            Object source = Class.forName(API + "spells.CastSource").getField("MOB").get(null);
            Reflect.call(API + "spells.AbstractSpell", spell.handle(), "onCast",
                    caster.level(), spell.level(), caster, source, magic);
        }

        public void finish(boolean cancelled) {
            try {
                Reflect.call(API + "spells.AbstractSpell", spell.handle(), "onServerCastComplete",
                        caster.level(), spell.level(), caster, magic, cancelled);
            } catch (ReflectiveOperationException | RuntimeException e) {
                warn(e);
            }
        }
    }

    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Cada fallo distinto se anota una sola vez: el juego nunca se detiene por la magia. */
    private static void warn(Exception e) {
        Throwable cause = e.getCause() == null ? e : e.getCause();
        if (!WARNED.add(cause.toString())) return;
        com.mojang.logging.LogUtils.getLogger().warn("Error al usar Iron's Spells", e);
    }
}
