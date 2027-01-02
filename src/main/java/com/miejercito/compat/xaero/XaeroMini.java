package com.miejercito.compat.xaero;

import com.miejercito.MiEjercito;
import com.miejercito.client.RealmView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.common.HudMod;
import xaero.common.minimap.highlight.AbstractHighlighter;
import xaero.common.minimap.highlight.DimensionHighlighterHandler;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.info.InfoDisplay;
import xaero.hud.minimap.info.InfoDisplayManager;
import xaero.hud.minimap.info.codec.InfoDisplayCommonStateCodecs;
import xaero.hud.minimap.info.render.compile.InfoDisplayCompiler;
import xaero.hud.minimap.info.widget.InfoDisplayCommonWidgetFactories;
import xaero.hud.minimap.module.MinimapSession;

import java.lang.reflect.Field;

/** Xaero's Minimap: los mismos colores, y el resumen del lugar entre las lineas de debajo del mapa. */
final class XaeroMini {
    private XaeroMini() {}

    private static final String ID = MiEjercito.ID + ":reinos";

    static void join() throws ReflectiveOperationException {
        if (HudMod.INSTANCE == null || HudMod.INSTANCE.getMinimap() == null) return;
        InfoDisplayManager lines = HudMod.INSTANCE.getMinimap().getInfoDisplays().getManager();
        if (lines.get(ID) == null) {
            InfoDisplay.Builder.<Boolean>begin().setId(ID).setName(Component.literal("Reinos: lugar y peligro")).setDefaultState(true).setCodec(InfoDisplayCommonStateCodecs.BOOLEAN)
                    .setWidgetFactory(InfoDisplayCommonWidgetFactories.OFF_ON).setCompiler((display, compiler, session, size, pos) -> {
                        if (display.getEffectiveState()) {
                            // Lo que no cabe a lo ancho del mapa baja de linea
                            int wide = Math.max(70, size);
                            for (Component line : RealmView.brief()) {
                                for (var part : net.minecraft.client.Minecraft.getInstance().font.getSplitter().splitLines(line, wide, line.getStyle())) compiler.addLine(Component.literal(part.getString()).withStyle(line.getStyle()));
                            }
                        }
                    }).setDestination(lines::add).build();
            // El orden de las lineas se calcula al cargar los ajustes: sin esto la nuestra no saldria
            lines.applyLocalConfig();
        }
        DimensionHighlighterHandler handler = handler();
        if (handler == null) return;
        Field field = DimensionHighlighterHandler.class.getDeclaredField("registry");
        field.setAccessible(true);
        // Con el mapa grande instalado, el pequenio ya copia los suyos; si no los cogio a tiempo, se ponen aqui
        if (XaeroLink.enlist(field.get(handler), new Colors())) handler.requestRefresh();
    }

    private static DimensionHighlighterHandler handler() {
        MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
        return session == null || session.getProcessor() == null || session.getProcessor().getMinimapWriter() == null ? null : session.getProcessor().getMinimapWriter().getDimensionHighlightHandler();
    }

    static void changed(int rx, int rz) {
        DimensionHighlighterHandler handler = handler();
        if (handler != null) for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) handler.requestRefresh(rx + i, rz + j);
    }

    private static final class Colors extends AbstractHighlighter {
        Colors() { super(false); }

        @Override
        public boolean regionHasHighlights(ResourceKey<Level> dimension, int rx, int rz) { return dimension == Level.OVERWORLD && RealmView.tile(rx, rz) != null && !RealmView.tile(rx, rz).entries().isEmpty(); }

        @Override
        public boolean chunkIsHighlit(ResourceKey<Level> dimension, int cx, int cz) { return dimension == Level.OVERWORLD && RealmView.paint(cx, cz) != null; }

        @Override
        public int[] getChunkHighlitColor(ResourceKey<Level> dimension, int cx, int cz) {
            int[] argb = dimension == Level.OVERWORLD ? RealmView.paint(cx, cz) : null;
            if (argb == null) return null;
            for (int i = 0; i < 256; i++) resultStore[i] = XaeroColor.pack(argb[i]);
            return resultStore;
        }

        @Override
        public void addBlockHighlightTooltips(InfoDisplayCompiler compiler, ResourceKey<Level> dimension, int x, int z, int width) {}
    }
}
