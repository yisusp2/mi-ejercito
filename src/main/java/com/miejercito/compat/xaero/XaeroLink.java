package com.miejercito.compat.xaero;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * La union con los mapas de Xaero. Los dos son opcionales: esta clase no nombra ninguna suya, y si alguna version futura
 * cambia por dentro se avisa en el registro y el juego sigue sin los colores en el mapa.
 */
public final class XaeroLink {
    private XaeroLink() {}

    private static boolean world = ModList.get().isLoaded("xaeroworldmap"), mini = ModList.get().isLoaded("xaerominimap") || ModList.get().isLoaded("xaerominimapfair");
    private static int clock;

    /** Cada sesion de Xaero trae listas nuevas: se mira de vez en cuando si hay que volver a apuntarse. */
    public static void tick() {
        if (!world && !mini || Minecraft.getInstance().player == null || ++clock % 20 != 0) return;
        if (world) try {
            XaeroWorld.join();
        } catch (Throwable t) {
            world = false;
            LogUtils.getLogger().warn("Xaero's World Map no admite los reinos en esta version", t);
        }
        if (mini) try {
            XaeroMini.join();
        } catch (Throwable t) {
            mini = false;
            LogUtils.getLogger().warn("Xaero's Minimap no admite los reinos en esta version", t);
        }
    }

    /** Un trozo del mapa politico ha cambiado. */
    public static void changed(int rx, int rz) {
        if (world) try {
            XaeroWorld.changed(rx, rz);
        } catch (Throwable t) {
            world = false;
            LogUtils.getLogger().warn("Xaero's World Map no admite los reinos en esta version", t);
        }
        if (mini) try {
            XaeroMini.changed(rx, rz);
        } catch (Throwable t) {
            mini = false;
            LogUtils.getLogger().warn("Xaero's Minimap no admite los reinos en esta version", t);
        }
    }

    /**
     * Los dos mapas pintan zonas con una lista de resaltadores que ellos cierran al arrancar la sesion (asi se apuntan las
     * parcelas de Open Parties and Claims). Se cambia por una copia con el nuestro. Devuelve si hizo falta.
     */
    static <T> boolean enlist(Object registry, T ours) throws ReflectiveOperationException {
        Field field = registry.getClass().getDeclaredField("highlighters");
        field.setAccessible(true);
        List<?> now = (List<?>) field.get(registry);
        if (now == null) return false;
        for (Object o : now) if (o.getClass() == ours.getClass()) return false;
        List<Object> with = new ArrayList<>(now);
        with.add(ours);
        field.set(registry, with);
        return true;
    }
}
