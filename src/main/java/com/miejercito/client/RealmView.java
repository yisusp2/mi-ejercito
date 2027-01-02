package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.RealmNet;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Lo que el cliente sabe de los reinos: la ficha del lugar, el aviso al cambiar de tierra y los mapas que va pidiendo. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID, value = Dist.CLIENT)
public final class RealmView {
    private RealmView() {}

    public static final KeyMapping KEY = new KeyMapping("key.miejercito.reinos", InputConstants.KEY_H, "key.categories.miejercito");

    @Mod.EventBusSubscriber(modid = MiEjercito.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) { event.register(KEY); }

        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent event) { event.registerAboveAll("reinos", (gui, graphics, partial, width, height) -> draw(graphics, width, height)); }
    }

    // ---------- La ficha ----------

    @Nullable
    private static RealmNet.Zone zone;
    private static String title = "", under = "";
    private static int titleColor;
    private static long titled = -100000;
    /** 0 nada, 1 resumen, 2 ficha entera. */
    private static int mode = -1;

    private static boolean minimap() { return ModList.get().isLoaded("xaerominimap") || ModList.get().isLoaded("xaerominimapfair"); }

    @Nullable
    public static RealmNet.Zone zone() { return zone; }

    public static void zone(RealmNet.Zone now) {
        RealmNet.Zone old = zone;
        zone = now;
        if (mode < 0) mode = minimap() ? 0 : 1;
        // Solo se anuncia lo que de verdad cambia: primero la ciudad, luego el reino y luego la comarca
        if (old != null && !now.town().isEmpty() && !now.town().equals(old.town())) announce(now.town(), now.realm(), now.color());
        else if (old == null || !now.realm().equals(old.realm())) announce(now.realm().isEmpty() ? now.region() : now.realm(), now.realm().isEmpty() ? "Tierra sin dueño" : now.region(), now.color());
        else if (!now.region().equals(old.region()) && now.town().isEmpty()) announce(now.region(), now.realm(), now.color());
        else if (!now.quarter().equals(old.quarter()) && !now.quarter().isEmpty()) announce("", now.quarter(), now.color());
    }

    private static void announce(String what, String below, int color) {
        if (what.isEmpty() && below.isEmpty()) return;
        title = what;
        under = below;
        titleColor = bright(color);
        titled = net.minecraft.Util.getMillis();
    }

    static int bright(int color) {
        float[] q = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        return java.awt.Color.HSBtoRGB(q[0], Math.min(q[1], 0.6F), 1) & 0xffffff;
    }

    private static final int[] DANGER = {0xffffff, 0x7be07b, 0x8fe06a, 0xb8e05a, 0xd8dc50, 0xf0d048, 0xf4b040, 0xf48c38, 0xf06430, 0xe03c2c, 0xc02060};

    /** Las lineas del resumen: lo que cabe debajo de un minimapa. */
    public static List<Component> brief() {
        List<Component> out = new ArrayList<>();
        RealmNet.Zone z = zone;
        if (z == null) return out;
        if (!z.realm().isEmpty()) out.add(Component.literal(z.realm()).withStyle(s -> s.withColor(bright(z.color()))));
        else if (!z.region().isEmpty()) out.add(Component.literal("Tierra sin dueño").withStyle(net.minecraft.ChatFormatting.GRAY));
        if (!z.town().isEmpty()) out.add(Component.literal(z.town() + (z.quarter().isEmpty() ? "" : " · " + cut(z.quarter(), 30))));
        out.add(Component.literal(cut(z.region(), 34)));
        out.add(Component.literal("Peligro " + z.danger() + "/10").withStyle(s -> s.withColor(DANGER[Mth.clamp(z.danger(), 0, 10)])));
        return out;
    }

    private static String cut(String s, int most) { return s.length() <= most ? s : s.substring(0, most - 1) + "…"; }

    private static void draw(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.options.renderDebug || mc.player == null || zone == null) return;
        Font font = mc.font;
        banner(g, font, width);
        if (mode == 2) card(g, font, width, height);
        else if (mode == 1) {
            int y = 4;
            for (Component line : brief()) {
                g.fill(3, y - 1, 7 + font.width(line), y + 9, 0x60000000);
                g.drawString(font, line, 5, y, 0xffffff, true);
                y += 10;
            }
        }
    }

    private static void banner(GuiGraphics g, Font font, int width) {
        long age = net.minecraft.Util.getMillis() - titled;
        if (age > 4200) return;
        float alpha = Mth.clamp(Math.min(age / 400F, (4200 - age) / 900F), 0, 1);
        int a = (int) (alpha * 255);
        if (a < 8) return;
        int y = 34;
        g.pose().pushPose();
        if (!title.isEmpty()) {
            float scale = Math.min(2F, (width - 20F) / Math.max(1, font.width(title)));
            g.pose().translate(width / 2F, y, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, title, -font.width(title) / 2, 0, titleColor | a << 24, true);
            g.pose().popPose();
            g.pose().pushPose();
            y += 20;
            int half = Math.min(width / 2 - 20, 90);
            g.fillGradient(width / 2 - half, y, width / 2 + half, y + 1, titleColor | a / 2 << 24, titleColor | a / 2 << 24);
            y += 4;
        }
        if (!under.isEmpty()) g.drawString(font, under, (width - font.width(under)) / 2, y, 0xe8e8e8 | a << 24, true);
        g.pose().popPose();
    }

    private static void card(GuiGraphics g, Font font, int width, int height) {
        List<String> lines = zone.lines();
        int inner = Math.min(230, width - 24), y = 8, x = 8;
        // Con minimapa la ficha va al otro lado, que arriba a la izquierda esta el
        boolean right = minimap();
        List<FormattedCharSequence> rows = new ArrayList<>();
        for (int i = 0; i + 1 < lines.size(); i += 2) {
            String label = lines.get(i), value = lines.get(i + 1);
            if (label.equals("Bioma")) value = I18n.get(value);
            int danger = zone.danger(), color = label.equals("Peligro") ? DANGER[Mth.clamp(danger, 0, 10)] : label.equals("Reino") ? bright(zone.color()) : 0xffffff;
            Component row = Component.literal(label.toUpperCase(java.util.Locale.ROOT) + ": ").withStyle(s -> s.withColor(0xd8b860)).append(Component.literal(value).withStyle(s -> s.withColor(color)));
            rows.addAll(font.split(row, inner));
        }
        // Si no cabe a lo alto se encoge
        float scale = Math.min(1, (height - 16F) / (rows.size() * 10 + 8));
        g.pose().pushPose();
        if (right) g.pose().translate(width - (inner + 16) * scale, 0, 0);
        g.pose().scale(scale, scale, 1);
        g.fill(x - 5, y - 5, x + inner + 5, y + rows.size() * 10 + 3, 0xb0100c08);
        g.renderOutline(x - 5, y - 5, inner + 10, rows.size() * 10 + 8, 0xff000000 | zone.color());
        for (FormattedCharSequence row : rows) {
            g.drawString(font, row, x, y, 0xffffff, true);
            y += 10;
        }
        g.pose().popPose();
    }

    static void show(int which) { mode = which; }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) { while (KEY.consumeClick()) mode = (Math.max(0, mode) + 1) % 3; }

    // ---------- Mapas ----------

    private static final Map<Long, RealmNet.Tile> TILES = new ConcurrentHashMap<>();
    private static final Map<Long, Long> ASKED = new ConcurrentHashMap<>();
    private static final java.util.Queue<long[]> WANTED = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static volatile List<RealmNet.Label> labels = List.of(), named = List.of();

    /** Las vias de una region: cada bloque pintado apunta a su trazo. */
    private record Roads(com.miejercito.RoadMap.Lines lines, Map<Integer, byte[]> cells) {}

    private static final Map<Long, Roads> ROADS = new ConcurrentHashMap<>();
    private static volatile int version;

    /** A quien avisar cuando cambia un trozo de mapa. */
    public interface Listener { void changed(int rx, int rz); }

    static final List<Listener> LISTENERS = new ArrayList<>(List.of(com.miejercito.compat.xaero.XaeroLink::changed));

    private static long key(int rx, int rz, boolean sky) { return ((long) rx << 32 | rz & 0xffffffffL) << 1 | (sky ? 1 : 0); }

    /** Si el mapa debe ensenar los reinos del cielo: cuando se esta en ellos. */
    public static boolean aloft() { return zone != null && zone.sky(); }

    public static int version() { return version; }

    public static List<RealmNet.Label> labels() { return named; }

    public static void labels(RealmNet.Labels m) {
        labels = List.copyOf(m.all());
        rename();
        if (version != m.version()) {
            version = m.version();
            // Las fronteras han podido moverse: se vuelven a pedir segun se miren
            ASKED.clear();
        }
    }

    private static void rename() {
        List<RealmNet.Label> all = new ArrayList<>(labels);
        for (Roads r : ROADS.values()) all.addAll(r.lines.labels());
        named = List.copyOf(all);
    }

    public static void lines(com.miejercito.RoadMap.Lines m) {
        Map<Integer, byte[]> cells = new java.util.HashMap<>();
        int n = Math.min(127, m.strokes().size());
        for (int i = 0; i < n; i++) {
            com.miejercito.RoadMap.Stroke s = m.strokes().get(i);
            int[] p = s.points();
            double run = 0, half = s.wide() / 2.0;
            for (int k = 0; k + 3 < p.length; k += 2) {
                double dx = p[k + 2] - p[k], dz = p[k + 3] - p[k + 1], d = Math.hypot(dx, dz);
                for (double t = 0; t < d; t += 0.8, run += 0.8) {
                    if (s.dash() > 0 && run % s.dash() > s.dash() * 0.6) continue;
                    double x = p[k] + 0.5 + dx * t / d, z = p[k + 1] + 0.5 + dz * t / d;
                    for (int a = (int) Math.ceil(-half); a <= half; a++) for (int b = (int) Math.ceil(-half); b <= half; b++) {
                        if (a * a + b * b > half * half + 0.3) continue;
                        int bx = Mth.floor(x) + a - m.rx() * 512, bz = Mth.floor(z) + b - m.rz() * 512;
                        if (bx < 0 || bz < 0 || bx > 511 || bz > 511) continue;
                        byte[] c = cells.computeIfAbsent(bx >> 4 << 5 | bz >> 4, q -> new byte[256]);
                        int at = (bz & 15) << 4 | bx & 15, old = c[at];
                        if (old == 0 || m.strokes().get(old - 1).rank() < s.rank()) c[at] = (byte) (i + 1);
                    }
                }
            }
        }
        ROADS.put(key(m.rx(), m.rz(), m.sky()), new Roads(m, cells));
        rename();
        for (Listener l : LISTENERS) l.changed(m.rx(), m.rz());
    }

    /** Lo que hay que mirar para saber si las vias de una region han cambiado; 0 si aun no han llegado. */
    public static int roadsVersion(int rx, int rz) {
        Roads r = ROADS.get(key(rx, rz, aloft()));
        return r == null ? 0 : 1 + r.lines.version() * 31 + r.lines.strokes().size();
    }

    public static boolean anyRoads(int rx, int rz) {
        Roads r = ROADS.get(key(rx, rz, aloft()));
        return r != null && !r.cells.isEmpty();
    }

    /** La via que pasa por un bloque del mapa, o null. */
    @Nullable
    public static com.miejercito.RoadMap.Stroke road(int wx, int wz) {
        Roads r = ROADS.get(key(wx >> 9, wz >> 9, aloft()));
        byte[] c = r == null ? null : r.cells.get((wx >> 4 & 31) << 5 | wz >> 4 & 31);
        int n = c == null ? 0 : c[(wz & 15) << 4 | wx & 15];
        return n == 0 ? null : r.lines.strokes().get(n - 1);
    }

    /** El trozo de mapa que toca, si ya llego; si no, se pide. Se llama desde cualquier hilo. */
    @Nullable
    public static RealmNet.Tile tile(int rx, int rz) {
        boolean sky = aloft();
        long key = key(rx, rz, sky), now = net.minecraft.Util.getMillis();
        RealmNet.Tile tile = TILES.get(key);
        if ((tile == null || tile.version() != version) && ASKED.getOrDefault(key, 0L) < now - 15000) {
            ASKED.put(key, now);
            WANTED.add(new long[] {rx, rz, sky ? 1 : 0});
        }
        return tile;
    }

    public static void tile(RealmNet.Tile m) {
        TILES.put(key(m.rx(), m.rz(), m.sky()), m);
        for (Listener l : LISTENERS) l.changed(m.rx(), m.rz());
    }

    private static boolean wasAloft;

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null || mc.getConnection() == null) return;
        com.miejercito.compat.xaero.XaeroLink.tick();
        for (int n = 0; n < 2; n++) {
            long[] w = WANTED.poll();
            if (w != null && zone != null) RealmNet.ask((int) w[0], (int) w[1], w[2] == 1);
        }
        if (wasAloft != aloft()) {
            wasAloft = aloft();
            for (Listener l : LISTENERS) for (long k : TILES.keySet()) l.changed((int) (k >> 33), (int) (k >> 1));
        }
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        TILES.clear();
        ROADS.clear();
        named = List.of();
        ASKED.clear();
        WANTED.clear();
        labels = List.of();
        zone = null;
        version = 0;
    }

    /**
     * Los colores de un chunk del mapa, bloque a bloque en orden [z][x], o null si no hay nada que pintar. La frontera de los
     * reinos va gruesa; la de los dominios nobles, fina; las tierras ocupadas, a rayas del color del ocupante.
     */
    @Nullable
    public static int[] paint(int cx, int cz) {
        RealmNet.Tile t = tile(cx >> 5, cz >> 5);
        if (t == null) return null;
        int[] out = new int[256];
        boolean any = false;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            int wx = cx * 16 + x, wz = cz * 16 + z;
            RealmNet.Entry e = entry(t, wx, wz);
            if (e == null) continue;
            any = true;
            int alpha = 68, color = e.shade();
            if (e.occupier() != -1 && Math.floorMod(wx + wz, 12) < 6) {
                color = e.occupier();
                alpha = 110;
            } else if (e.strife() == 3 && Math.floorMod(wx - wz, 12) < 2) {
                color = 0xd02020;
                alpha = 120;
            }
            int edge = 0;
            for (int k = 1; k <= 3 && edge == 0; k++) for (int[] d : new int[][] {{k, 0}, {-k, 0}, {0, k}, {0, -k}}) {
                // De lo que aun no ha llegado no se sabe si es frontera
                if ((wx + d[0] >> 9 != t.rx() || wz + d[1] >> 9 != t.rz()) && !TILES.containsKey(key(wx + d[0] >> 9, wz + d[1] >> 9, t.sky()))) continue;
                RealmNet.Entry o = entry(t, wx + d[0], wz + d[1]);
                if (o == null || o.realm() != e.realm()) edge = 2;
                else if (o != e && k == 1 && !o.equals(e) && edge == 0) edge = 1;
            }
            if (edge == 2) {
                color = e.strife() >= 2 ? 0xe02828 : e.color();
                alpha = 235;
            } else if (edge == 1) {
                color = 0xffffff;
                alpha = 105;
            }
            out[z << 4 | x] = alpha << 24 | color & 0xffffff;
        }
        Roads roads = ROADS.get(key(cx >> 5, cz >> 5, t.sky()));
        byte[] line = roads == null ? null : roads.cells.get((cx & 31) << 5 | cz & 31);
        if (line != null) for (int k = 0; k < 256; k++) if (line[k] != 0) {
            out[k] = 0xf0000000 | roads.lines.strokes().get(line[k] - 1).color() & 0xffffff;
            any = true;
        }
        return any ? out : null;
    }

    @Nullable
    public static RealmNet.Entry entry(int wx, int wz) {
        RealmNet.Tile t = tile(wx >> 9, wz >> 9);
        return t == null ? null : entry(t, wx, wz);
    }

    @Nullable
    private static RealmNet.Entry entry(RealmNet.Tile t, int wx, int wz) {
        if (wx >> 9 != t.rx() || wz >> 9 != t.rz()) {
            t = TILES.get(key(wx >> 9, wz >> 9, t.sky()));
            if (t == null) return null;
        }
        int n = t.domains()[(wx >> 3 & 63) << 6 | wz >> 3 & 63];
        return n <= 0 || n > t.entries().size() ? null : t.entries().get(n - 1);
    }

    public static String region(int wx, int wz) {
        RealmNet.Tile t = tile(wx >> 9, wz >> 9);
        if (t == null) return "";
        int n = t.places()[(wx >> 3 & 63) << 6 | wz >> 3 & 63];
        return n <= 0 || n > t.regions().size() ? "" : t.regions().get(n - 1);
    }
}
