package com.miejercito.compat.xaero;

import com.miejercito.RealmNet;
import com.miejercito.client.RealmView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.map.MapProcessor;
import xaero.map.WorldMap;
import xaero.map.WorldMapSession;
import xaero.map.element.MapElementReader;
import xaero.map.element.MapElementRenderProvider;
import xaero.map.element.MapElementRenderer;
import xaero.map.element.render.ElementRenderInfo;
import xaero.map.element.render.ElementRenderLocation;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import xaero.map.highlight.AbstractHighlighter;
import xaero.map.world.MapDimension;

import java.util.Iterator;
import java.util.List;

/** Xaero's World Map: colores, fronteras, ficha al pasar el raton y nombres segun la ampliacion. */
final class XaeroWorld {
    private XaeroWorld() {}

    private static boolean named;

    static void join() throws ReflectiveOperationException {
        WorldMapSession session = WorldMapSession.getCurrentSession();
        if (session == null || session.getMapProcessor() == null) return;
        MapProcessor processor = session.getMapProcessor();
        if (XaeroLink.enlist(processor.getHighlighterRegistry(), new Colors()) && processor.getMapWorld() != null && processor.getMapWorld().getCurrentDimension() != null) {
            processor.getMapWorld().getCurrentDimension().getHighlightHandler().clearCachedHashes();
        }
        if (!named && WorldMap.mapElementRenderHandler != null) {
            WorldMap.mapElementRenderHandler.add(new Names());
            named = true;
        }
    }

    static void changed(int rx, int rz) {
        WorldMapSession session = WorldMapSession.getCurrentSession();
        if (session == null || session.getMapProcessor() == null || session.getMapProcessor().getMapWorld() == null) return;
        MapDimension dimension = session.getMapProcessor().getMapWorld().getCurrentDimension();
        if (dimension == null) return;
        // Tambien los de al lado: su frontera depende de este
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) dimension.getHighlightHandler().clearCachedHash(rx + i, rz + j);
    }

    private static final class Colors extends AbstractHighlighter {
        // Tambien donde no se ha estado: es un mapa politico, no de lo explorado
        Colors() { super(true); }

        @Override
        public int calculateRegionHash(ResourceKey<Level> dimension, int rx, int rz) {
            if (dimension != Level.OVERWORLD) return 0;
            RealmNet.Tile t = RealmView.tile(rx, rz);
            if (t == null) return 0;
            int hash = 17 + t.version() * 31 + t.entries().hashCode() + (t.sky() ? 7 : 0) + RealmView.roadsVersion(rx, rz) * 7;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) hash = hash * 31 + (RealmView.tile(rx + d[0], rz + d[1]) == null ? 0 : 1);
            return hash == 0 ? 1 : hash;
        }

        @Override
        public boolean regionHasHighlights(ResourceKey<Level> dimension, int rx, int rz) {
            if (dimension != Level.OVERWORLD) return false;
            RealmNet.Tile t = RealmView.tile(rx, rz);
            return t != null && (!t.entries().isEmpty() || RealmView.anyRoads(rx, rz));
        }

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
        public Component getBlockHighlightSubtleTooltip(ResourceKey<Level> dimension, int x, int z) {
            if (dimension != Level.OVERWORLD) return null;
            com.miejercito.RoadMap.Stroke road = RealmView.road(x, z);
            if (road != null) return Component.literal(road.title());
            RealmNet.Entry e = RealmView.entry(x, z);
            String region = RealmView.region(x, z);
            if (e == null) return region.isEmpty() ? null : Component.literal(region);
            return Component.literal(e.title() + (region.isEmpty() ? "" : " · " + region));
        }

        @Override
        public Component getBlockHighlightBluntTooltip(ResourceKey<Level> dimension, int x, int z) {
            com.miejercito.RoadMap.Stroke road = dimension == Level.OVERWORLD ? RealmView.road(x, z) : null;
            if (road != null) return Component.literal(road.title() + " · " + road.detail());
            RealmNet.Entry e = dimension == Level.OVERWORLD ? RealmView.entry(x, z) : null;
            return e == null ? null : Component.literal(e.title() + " · " + e.detail().replace("\n", " · "));
        }

        @Override
        public void addMinimapBlockHighlightTooltips(List<Component> list, ResourceKey<Level> dimension, int x, int z, int width) {}
    }

    /** Lo que comparten lector, proveedor y dibujante mientras se pinta. */
    private static final class Context {
        Iterator<RealmNet.Label> all;
        RealmNet.Label next;
        double scale = 1;
        boolean sky;
    }

    private static final class Names extends MapElementRenderer<RealmNet.Label, Context, Names> {
        Names() { super(new Context(), new Provider(), new Reader()); }

        @Override
        public void preRender(ElementRenderInfo info, MultiBufferSource.BufferSource buffers, MultiTextureRenderTypeRendererProvider renderers, boolean shadow) {
            context.scale = info.scale;
            context.sky = RealmView.aloft();
        }

        @Override
        public void postRender(ElementRenderInfo info, MultiBufferSource.BufferSource buffers, MultiTextureRenderTypeRendererProvider renderers, boolean shadow) { buffers.endBatch(); }

        @Override
        public void renderElementShadow(RealmNet.Label e, boolean hovered, float scale, double x, double y, ElementRenderInfo info, GuiGraphics g, MultiBufferSource.BufferSource buffers, MultiTextureRenderTypeRendererProvider renderers) {}

        @Override
        public boolean renderElement(RealmNet.Label e, boolean hovered, double depth, float scale, double x, double y, ElementRenderInfo info, GuiGraphics g, MultiBufferSource.BufferSource buffers, MultiTextureRenderTypeRendererProvider renderers) {
            if (info.mapDimension != Level.OVERWORLD) return false;
            var font = Minecraft.getInstance().font;
            float size = e.rank() == 0 ? 2.2F : e.rank() == 2 ? 1.3F : e.rank() == 1 ? 0.95F : 1;
            g.pose().pushPose();
            g.pose().translate(x, y, depth);
            g.pose().scale(size * scale, size * scale, 1);
            int color = e.rank() == 0 ? 0xff000000 | light(e.color()) : e.rank() == 1 ? 0xffe8d8a8 : e.rank() == 5 ? 0xff000000 | e.color() : 0xffffffff;
            String text = e.rank() == 0 ? e.name().toUpperCase(java.util.Locale.ROOT) : e.rank() == 1 ? "◆ " + e.name() : e.name();
            if (e.rank() >= 6) {
                // Estaciones, aduanas y ventas: un rombo de su color, y el nombre de cerca o al pasar el raton
                int r = e.rank() == 6 ? 4 : 3;
                for (int k = -r - 1; k <= r + 1; k++) g.fill(-(r + 1 - Math.abs(k)), k, r + 2 - Math.abs(k), k + 1, 0xff101010);
                for (int k = -r + 1; k <= r - 1; k++) g.fill(-(r - 1 - Math.abs(k)), k, r - Math.abs(k), k + 1, 0xff000000 | e.color());
                if (hovered || info.scale > (e.rank() == 6 ? 0.9 : 1.7)) g.drawString(font, e.name(), r + 4, -4, 0xffffe8c0, true);
            } else if (e.rank() >= 2 && e.rank() <= 4) {
                int r = e.rank() == 2 ? 3 : 2;
                g.fill(-r - 1, -r - 1, r + 1, r + 1, 0xff101010);
                g.fill(-r, -r, r, r, 0xff000000 | e.color());
                g.drawString(font, text, r + 4, -4, color, true);
            } else g.drawString(font, text, -font.width(text) / 2, -4, color, true);
            g.pose().popPose();
            return false;
        }

        // Las versiones antiguas de estos metodos siguen siendo obligatorias, aunque ya no se usan
        @Override
        public void beforeRender(int where, Minecraft mc, GuiGraphics g, double a, double b, double c, double d, float e, double f, double h, net.minecraft.client.renderer.texture.TextureManager t,
                                 net.minecraft.client.gui.Font font, MultiBufferSource.BufferSource buffers, MultiTextureRenderTypeRendererProvider renderers, boolean shadow) {}

        @Override
        public void afterRender(int where, Minecraft mc, GuiGraphics g, double a, double b, double c, double d, float e, double f, double h, net.minecraft.client.renderer.texture.TextureManager t,
                                net.minecraft.client.gui.Font font, MultiBufferSource.BufferSource buffers, MultiTextureRenderTypeRendererProvider renderers, boolean shadow) {}

        @Override
        public void renderElementPre(int where, RealmNet.Label l, boolean hovered, Minecraft mc, GuiGraphics g, double a, double b, double c, double d, float e, double f, double h,
                                     net.minecraft.client.renderer.texture.TextureManager t, net.minecraft.client.gui.Font font, MultiBufferSource.BufferSource buffers,
                                     MultiTextureRenderTypeRendererProvider renderers, float i, double j, double k, boolean cave, float partial) {}

        @Override
        public boolean renderElement(int where, RealmNet.Label l, boolean hovered, Minecraft mc, GuiGraphics g, double a, double b, double c, double d, float e, double f, double h,
                                     net.minecraft.client.renderer.texture.TextureManager t, net.minecraft.client.gui.Font font, MultiBufferSource.BufferSource buffers,
                                     MultiTextureRenderTypeRendererProvider renderers, int n, double depth, float i, double j, double k, boolean cave, float partial) { return false; }

        private static int light(int color) {
            int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
            return Math.min(255, r / 2 + 128) << 16 | Math.min(255, g / 2 + 128) << 8 | Math.min(255, b / 2 + 128);
        }

        @Override
        public boolean shouldRender(int where, boolean shadow) { return where == ElementRenderLocation.WORLD_MAP.getIndex() && !shadow; }
    }

    private static final class Provider extends MapElementRenderProvider<RealmNet.Label, Context> {
        @Override
        public void begin(int where, Context c) {
            c.all = RealmView.labels().iterator();
            advance(c);
        }

        private static void advance(Context c) {
            c.next = null;
            while (c.all.hasNext()) {
                RealmNet.Label l = c.all.next();
                if (l.sky() == c.sky && visible(l.rank(), c.scale)) {
                    c.next = l;
                    return;
                }
            }
        }

        @Override
        public boolean hasNext(int where, Context c) { return c.next != null; }

        @Override
        public RealmNet.Label getNext(int where, Context c) {
            RealmNet.Label l = c.next;
            advance(c);
            return l;
        }

        @Override
        public void end(int where, Context c) {}
    }

    /** De lejos, solo reinos y grandes ciudades; de cerca, todo lo demas. "scale" son pixeles por bloque. */
    private static boolean visible(int rank, double scale) {
        return switch (rank) {
            case 0 -> scale < 1.6;
            case 1 -> scale > 0.24;
            case 2 -> scale > 0.05;
            case 3 -> scale > 0.2;
            case 4 -> scale > 0.45;
            case 6 -> scale > 0.28;
            case 7 -> scale > 0.4;
            case 8 -> scale > 0.75;
            default -> scale > 0.6;
        };
    }

    private static final class Reader extends MapElementReader<RealmNet.Label, Context, Names> {
        @Override
        public boolean isHidden(RealmNet.Label e, Context c) { return false; }

        @Override
        public double getRenderX(RealmNet.Label e, Context c, float partial) { return e.x() + 0.5; }

        @Override
        public double getRenderZ(RealmNet.Label e, Context c, float partial) { return e.z() + 0.5; }

        private static int wide(RealmNet.Label e) { return Minecraft.getInstance().font.width(e.name()) * (e.rank() == 0 ? 3 : 1); }

        @Override
        public int getInteractionBoxLeft(RealmNet.Label e, Context c, float partial) { return e.rank() >= 2 && e.rank() != 5 ? -5 : -wide(e) / 2; }

        @Override
        public int getInteractionBoxRight(RealmNet.Label e, Context c, float partial) { return e.rank() >= 6 ? 6 : e.rank() >= 2 && e.rank() <= 4 ? wide(e) + 8 : wide(e) / 2; }

        @Override
        public int getInteractionBoxTop(RealmNet.Label e, Context c, float partial) { return -7; }

        @Override
        public int getInteractionBoxBottom(RealmNet.Label e, Context c, float partial) { return 7; }

        @Override
        public int getRenderBoxLeft(RealmNet.Label e, Context c, float partial) { return -wide(e) - 10; }

        @Override
        public int getRenderBoxRight(RealmNet.Label e, Context c, float partial) { return wide(e) + 12; }

        @Override
        public int getRenderBoxTop(RealmNet.Label e, Context c, float partial) { return -14; }

        @Override
        public int getRenderBoxBottom(RealmNet.Label e, Context c, float partial) { return 14; }

        @Override
        public int getLeftSideLength(RealmNet.Label e, Minecraft mc) { return 9 + mc.font.width(e.name()); }

        @Override
        public String getMenuName(RealmNet.Label e) { return e.name(); }

        @Override
        public String getFilterName(RealmNet.Label e) { return e.name(); }

        @Override
        public int getMenuTextFillLeftPadding(RealmNet.Label e) { return 0; }

        @Override
        public int getRightClickTitleBackgroundColor(RealmNet.Label e) { return 0xff000000 | e.color(); }

        @Override
        public boolean shouldScaleBoxWithOptionalScale() { return true; }

        @Override
        public xaero.lib.client.gui.widget.Tooltip getTooltip(RealmNet.Label e, Context c, boolean over) { return new xaero.lib.client.gui.widget.Tooltip(Component.literal(e.name() + " \n " + e.detail())); }
    }
}
