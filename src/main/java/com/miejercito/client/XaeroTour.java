package com.miejercito.client;

import com.miejercito.WorldAtlas;
import com.miejercito.mundo.atlas.Settlement;
import com.mojang.logging.LogUtils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.ModList;

/** Los mapas de Xaero con los reinos encima. Solo para las pruebas del repositorio. */
final class XaeroTour {
    private XaeroTour() {}

    static void plan() {
        if (!ModList.get().isLoaded("xaeroworldmap")) return;
        // Sobre la capital, que ya se ha recorrido
        PhotoTour.step(400, l -> {
            WorldAtlas atlas = WorldAtlas.of(l);
            Settlement s = atlas.atlas.continentAt(0, 0).settlements.stream().filter(q -> q.parent < 0 && q.realm >= 0 && q.extent > 1400 && q.coastal).max(java.util.Comparator.comparingInt(q -> q.extent)).orElseThrow();
            RealmView.show(0);
            PhotoTour.camera(l, s.x + 40, atlas.geography.column(s.x + 40, s.z - 330).top() + 60, s.z - 330, new net.minecraft.world.phys.Vec3(s.x, s.y, s.z));
        }, "e0 minimapa");
        PhotoTour.step(260, l -> Minecraft.getInstance().execute(() -> {
            PhotoTour.screens = true;
            for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals("gui.xaero_open_map")) {
                LogUtils.getLogger().info("FOTOS abre el mapa con {}", k.getKey());
                KeyMapping.click(k.getKey());
            }
        }), "e1 mapa");
        for (int n = 0; n < 2; n++) PhotoTour.step(160, l -> Minecraft.getInstance().execute(() -> {
            var screen = Minecraft.getInstance().screen;
            LogUtils.getLogger().info("FOTOS pantalla {}", screen == null ? "ninguna" : screen.getClass().getName());
            if (screen != null) for (int i = 0; i < 7; i++) screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, -1);
        }), "e" + (2 + n) + " mapa de lejos");
        PhotoTour.step(300, l -> Minecraft.getInstance().execute(() -> {
            var screen = Minecraft.getInstance().screen;
            if (screen != null) for (int i = 0; i < 6; i++) screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, -1);
        }), "e4 mapa del continente");
        PhotoTour.step(20, l -> Minecraft.getInstance().execute(() -> {
            PhotoTour.screens = false;
            Minecraft.getInstance().setScreen(null);
        }), null);
    }
}
