package com.miejercito.compat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CuriosCompat {
    private CuriosCompat() {}

    private static final String API = "top.theillusivec4.curios.api.";
    private static final List<String> ORDER = List.of(
            "head", "necklace", "back", "body", "belt", "hands", "ring", "charm", "feet", "spellbook");

    /** Ranuras Curios de la criatura (nombre de ranura -> contenido). Vacio si no esta Curios. */
    public static Map<String, IItemHandlerModifiable> slots(LivingEntity entity) {
        Map<String, IItemHandlerModifiable> result = new LinkedHashMap<>();
        if (!ModList.get().isLoaded("curios")) return result;
        try {
            Object lazy = Reflect.call(API + "CuriosApi", null, "getCuriosInventory", entity);
            Optional<?> inventory = ((LazyOptional<?>) lazy).resolve();
            if (inventory.isEmpty()) return result;
            Map<?, ?> curios = (Map<?, ?>) Reflect.call(API + "type.capability.ICuriosItemHandler",
                    inventory.get(), "getCurios");
            for (String id : ORDER) {
                Object handler = curios.get(id);
                if (handler == null) continue;
                result.put(id, (IItemHandlerModifiable) Reflect.call(
                        API + "type.inventory.ICurioStacksHandler", handler, "getStacks"));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn("No se pudo leer Curios", e);
        }
        return result;
    }
}
