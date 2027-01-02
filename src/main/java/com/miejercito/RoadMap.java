package com.miejercito;

import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.via.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lo que se ve de la red en los mapas: las vias por donde van de verdad, las rutas de mar y aire, y las estaciones. */
public final class RoadMap {
    private RoadMap() {}

    /** Un trazo: color, grosor en bloques, a trazos o no, y por que puntos pasa (x, z seguidos). "rank" decide quien va encima. */
    public record Stroke(int color, int wide, int dash, int rank, String title, String detail, int[] points) {}

    public record Lines(int rx, int rz, boolean sky, int version, List<Stroke> strokes, List<RealmNet.Label> labels) {}

    /** Trazar carreteras lleva su tiempo: lo de los mapas se hace aqui, de uno en uno, para no quitarle sitio al terreno. */
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "miejercito-mapas");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    static void register(SimpleChannel net) {
        net.registerMessage(15, Lines.class, (m, b) -> {
            b.writeInt(m.rx);
            b.writeInt(m.rz);
            b.writeBoolean(m.sky);
            b.writeVarInt(m.version);
            b.writeCollection(m.strokes, (o, s) -> {
                o.writeInt(s.color);
                o.writeByte(s.wide);
                o.writeByte(s.dash);
                o.writeByte(s.rank);
                o.writeUtf(s.title);
                o.writeUtf(s.detail);
                o.writeVarInt(s.points.length);
                for (int k = 0; k < s.points.length; k++) {
                    int v = s.points[k] - (k < 2 ? 0 : s.points[k - 2]);
                    o.writeVarInt(v << 1 ^ v >> 31);
                }
            });
            b.writeCollection(m.labels, RealmNet::write);
        }, b -> new Lines(b.readInt(), b.readInt(), b.readBoolean(), b.readVarInt(), b.readList(o -> {
            int color = o.readInt(), wide = o.readByte(), dash = o.readByte(), rank = o.readByte();
            String title = o.readUtf(), detail = o.readUtf();
            int[] p = new int[Math.min(4096, o.readVarInt())];
            for (int k = 0; k < p.length; k++) {
                int v = o.readVarInt();
                p[k] = (v >>> 1 ^ -(v & 1)) + (k < 2 ? 0 : p[k - 2]);
            }
            return new Stroke(color, wide, dash, rank, title, detail, p);
        }), b.readList(RealmNet::read)), (m, c) -> RealmNet.client(c, () -> () -> com.miejercito.client.RealmView.lines(m)), Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void send(ServerPlayer player, WorldAtlas atlas, RealmNet.Ask m, int version) {
        WORK.execute(() -> {
            try {
                if (player.hasDisconnected()) return;
                Lines lines = draw(atlas, m, version, player.server);
                if (lines != null) player.server.execute(() -> RealmNet.send(player, lines));
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("No se pudieron dibujar las vias de {} {}", m.rx(), m.rz(), e);
            }
        });
    }

    private record Found(Link link, List<int[]> parts) {}

    private static Lines draw(WorldAtlas atlas, RealmNet.Ask m, int version, MinecraftServer server) {
        Ways ways = atlas.ways();
        int x0 = m.rx() * 512, z0 = m.rz() * 512, x1 = x0 + 511, z1 = z0 + 511;
        List<Link> all = new ArrayList<>();
        Set<Settlement> towns = new LinkedHashSet<>();
        Continent sky = atlas.atlas.sky(x0 + 256, z0 + 256);
        if (!m.sky()) for (Continent c : ways.around(x0 + 256, z0 + 256, 1900)) {
            if (!ways.open(c)) continue;
            all.addAll(ways.web(c).links);
            all.addAll(ways.fleet(c));
            for (Settlement s : c.settlements) if (s.x >= x0 - 300 && s.x <= x1 + 300 && s.z >= z0 - 300 && s.z <= z1 + 300) towns.add(s);
        }
        else if (sky != null) for (Settlement s : sky.settlements) towns.add(s);
        all.addAll(ways.flights(sky));
        List<Found> found = new ArrayList<>();
        List<RealmNet.Label> labels = new ArrayList<>();
        Map<Link, List<Wayside.Post>> posts = new LinkedHashMap<>();
        for (Link l : all) {
            int pad = l.mode == Link.Mode.ROAD ? 520 : l.mode == Link.Mode.SEA ? 2600 : 500;
            if (Math.max(l.a.x, l.b.x) + pad < x0 || Math.min(l.a.x, l.b.x) - pad > x1 || Math.max(l.a.z, l.b.z) + pad < z0 || Math.min(l.a.z, l.b.z) - pad > z1) continue;
            List<int[]> parts = clip(ways.course(l), x0, z0, x1, z1);
            if (parts.isEmpty()) continue;
            found.add(new Found(l, parts));
            if (l.mode == Link.Mode.ROAD && ways.woven) for (Wayside.Post p : ways.furniture(l).posts()) {
                if (p.roadX() >= x0 && p.roadX() <= x1 && p.roadZ() >= z0 && p.roadZ() <= z1) posts.computeIfAbsent(l, k -> new ArrayList<>()).add(p);
            }
        }
        for (Settlement s : towns) {
            if (s.parent >= 0 || s.realm < 0) continue;
            for (Link.Mode mode : Link.Mode.values()) {
                // Un puerto que aun no se ha comprobado se pinta cuando se sepa
                if (mode == Link.Mode.SEA && (m.sky() || ways.fleet(atlas.atlas.continentAt(s.x, s.z)).stream().noneMatch(l -> l.has(s))) || mode == Link.Mode.ROAD && m.sky() || mode == Link.Mode.SKY && !s.sky && s.gate == null) continue;
                Ways.Stop q = ways.stop(s, mode);
                if (q == null || q.x() < x0 || q.x() > x1 + 1 || q.z() < z0 || q.z() > z1 + 1) continue;
                labels.add(new RealmNet.Label((int) q.x(), (int) q.z(), 6, mode == Link.Mode.ROAD ? 0xf0b040 : mode == Link.Mode.SEA ? 0x58b8f0 : 0xd8c0ff,
                        mode == Link.Mode.ROAD ? "Parada de " + s.name : mode == Link.Mode.SEA ? "Puerto de " + s.name : "Embarcadero celeste de " + s.name,
                        (mode == Link.Mode.ROAD ? "Carruajes" : mode == Link.Mode.SEA ? "Barcos" : "Naves celestes") + " a " + String.join(", ", near(ways, s, mode)), m.sky()));
            }
        }
        // Quien manda y como esta cada via se mira en el hilo del juego
        List<Stroke> strokes = server.submit(() -> {
            List<Stroke> out = new ArrayList<>();
            Transit.Law law = new Transit.Law(server.overworld(), atlas, null);
            for (Found f : found) {
                Link l = f.link;
                String shut = law.closed(l), a = law.p.name(law.ruler(l.a)), b = law.p.name(law.ruler(l.b));
                int state = Ways.state(law.wear(l)), color = l.mode == Link.Mode.SEA ? 0x58b8f0 : l.mode == Link.Mode.SKY ? 0xe8d8ff : l.military && !l.trade ? 0xc86048 : l.grade.color;
                boolean road = l.mode == Link.Mode.ROAD;
                String title = Transit.name(l) + " · " + (road ? l.grade.label + (l.trade ? " · ruta comercial" : "") + (l.military ? " · vía militar" : "") : l.mode == Link.Mode.SEA ? "Ruta marítima" : "Ruta celeste");
                String detail = l.a.name + " ↔ " + l.b.name + " · " + (a.equals(b) ? a : a + " / " + b) + (road ? " · estado: " + Ways.STATES[state].toLowerCase() : "") + " · " + (int) law.length(l) + " bloques" + (shut == null ? "" : " · CERRADA: " + shut);
                int wide = !road ? 3 : switch (l.grade) {
                    case IMPERIAL -> 9;
                    case MAIN -> 7;
                    case SECONDARY -> 5;
                    case RURAL -> 3;
                };
                int dash = shut != null ? 10 : !road ? 16 : state >= 4 ? 9 : state == 3 ? 22 : 0;
                for (int[] p : f.parts) out.add(new Stroke(shut != null ? 0xe02020 : color, wide, dash, road ? 4 - l.grade.ordinal() : 0, title, detail, p));
            }
            posts.forEach((l, some) -> {
                for (Wayside.Post p : some) {
                    String use = p.house().spec() == null ? p.house().lot().type() : p.house().spec().use();
                    String name = switch (use) {
                        case "posada" -> "Venta";
                        case "aduana" -> "Aduana";
                        case "torre" -> "Torre de vigilancia";
                        case "almacen" -> "Posta";
                        case "santuario" -> "Santuario";
                        case "acampada" -> "Campamento de mercaderes";
                        default -> null;
                    };
                    if (name == null) continue;
                    boolean border = use.equals("aduana");
                    String a = law.ruler(l.a), b = law.ruler(l.b);
                    labels.add(new RealmNet.Label(p.roadX(), p.roadZ(), border ? 7 : 8, border ? law.p.atWar(a, b) ? 0xe02020 : 0xf0e060 : 0xc8b898, name, (border ? law.p.name(a) + " – " + law.p.name(b) + " · " + (law.p.atWar(a, b) ? "cerrada por la guerra" : law.toll(l) == 0 ? "paso libre" : "peaje de " + law.toll(l) + " esmeraldas") + " · " : "") + Transit.name(l), false));
                }
            });
            return out;
        }).join();
        return new Lines(m.rx(), m.rz(), m.sky(), version, strokes, labels);
    }

    private static List<String> near(Ways ways, Settlement s, Link.Mode mode) {
        List<String> out = new ArrayList<>();
        for (Link l : ways.links(s)) if (l.mode == mode && out.size() < 6) out.add(l.other(s).name);
        if (out.isEmpty()) out.add("los alrededores");
        return out;
    }

    /** Los trozos de un recorrido que pisan el cuadro, con los puntos justos. */
    private static List<int[]> clip(List<double[]> way, int x0, int z0, int x1, int z1) {
        List<int[]> out = new ArrayList<>();
        List<Integer> now = new ArrayList<>();
        double lx = 0, lz = 0;
        for (int i = 0; i < way.size(); i++) {
            double[] p = way.get(i);
            double[] a = way.get(Math.max(0, i - 1)), b = way.get(Math.min(way.size() - 1, i + 1));
            boolean in = Math.max(p[0], Math.max(a[0], b[0])) >= x0 - 8 && Math.min(p[0], Math.min(a[0], b[0])) <= x1 + 8 && Math.max(p[2], Math.max(a[2], b[2])) >= z0 - 8 && Math.min(p[2], Math.min(a[2], b[2])) <= z1 + 8;
            if (in) {
                if (now.isEmpty() || Math.hypot(p[0] - lx, p[2] - lz) >= 7 || i == way.size() - 1) {
                    now.add((int) Math.floor(p[0]));
                    now.add((int) Math.floor(p[2]));
                    lx = p[0];
                    lz = p[2];
                }
            }
            if ((!in || i == way.size() - 1) && !now.isEmpty()) {
                if (!in) {
                    now.add((int) Math.floor(p[0]));
                    now.add((int) Math.floor(p[2]));
                }
                if (now.size() >= 4 && now.size() <= 4096) out.add(now.stream().mapToInt(Integer::intValue).toArray());
                now.clear();
            }
        }
        return out;
    }
}
