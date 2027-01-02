package com.miejercito;

import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.urbe.Town;
import net.minecraft.Util;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Consumer;

/** Lo que viaja entre servidor y cliente sobre los reinos: donde se esta, y los mapas. */
public final class RealmNet {
    private RealmNet() {}

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(MiEjercito.ID, "reinos"), () -> "1", s -> true, s -> true);

    /**
     * La ficha del lugar.
     *
     * @param lines etiqueta y valor, alternados; el bioma viaja como clave de traduccion
     */
    public record Zone(String key, int color, String realm, String region, String town, String quarter, int danger, boolean sky, List<String> lines) {}

    /** Un nombre en el mapa. "rank": 0 reino, 1 dominio, 2 gran ciudad, 3 pueblo, 4 aldea, 5 region, 6 estacion, 7 aduana, 8 venta o torre. */
    public record Label(int x, int z, int rank, int color, String name, String detail, boolean sky) {}

    public record Labels(int version, List<Label> all) {}

    /** El cliente pide el mapa politico de una region de 512 bloques. */
    public record Ask(int rx, int rz, boolean sky) {}

    /** Un dominio en la leyenda de un mapa: color del reino, del noble, quien lo ocupa (o -1) y como va la guerra. */
    public record Entry(int realm, int color, int shade, int occupier, int strife, String title, String detail) {}

    /** Mapa de 64x64 casillas de 8 bloques: que dominio y que region hay en cada una. */
    public record Tile(int rx, int rz, boolean sky, int version, List<Entry> entries, List<String> regions, byte[] domains, byte[] places) {}

    static void write(FriendlyByteBuf o, Label l) {
        o.writeInt(l.x);
        o.writeInt(l.z);
        o.writeByte(l.rank);
        o.writeInt(l.color);
        o.writeUtf(l.name);
        o.writeUtf(l.detail);
        o.writeBoolean(l.sky);
    }

    static Label read(FriendlyByteBuf o) { return new Label(o.readInt(), o.readInt(), o.readByte(), o.readInt(), o.readUtf(), o.readUtf(), o.readBoolean()); }

    /** Cambia cuando lo que se ve en los mapas deja de valer: fronteras, rutas descubiertas o un dia mas de desgaste. */
    static int version(WorldAtlas atlas, Politics p, net.minecraft.server.MinecraftServer server) {
        return (int) ((p.version * 7919L + atlas.ways().version * 31L + Math.max(0, Transit.store(server).day)) & 0x7fffffff);
    }

    static void register() {
        Voyages.register(CHANNEL);
        RoadMap.register(CHANNEL);
        CHANNEL.registerMessage(0, Zone.class, (m, b) -> {
            b.writeUtf(m.key);
            b.writeInt(m.color);
            b.writeUtf(m.realm);
            b.writeUtf(m.region);
            b.writeUtf(m.town);
            b.writeUtf(m.quarter);
            b.writeByte(m.danger);
            b.writeBoolean(m.sky);
            b.writeCollection(m.lines, FriendlyByteBuf::writeUtf);
        }, b -> new Zone(b.readUtf(), b.readInt(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readByte(), b.readBoolean(), b.readList(FriendlyByteBuf::readUtf)),
                (m, c) -> client(c, () -> () -> com.miejercito.client.RealmView.zone(m)), Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, Labels.class, (m, b) -> {
            b.writeVarInt(m.version);
            b.writeCollection(m.all, RealmNet::write);
        }, b -> new Labels(b.readVarInt(), b.readList(RealmNet::read)),
                (m, c) -> client(c, () -> () -> com.miejercito.client.RealmView.labels(m)), Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2, Ask.class, (m, b) -> {
            b.writeInt(m.rx);
            b.writeInt(m.rz);
            b.writeBoolean(m.sky);
        }, b -> new Ask(b.readInt(), b.readInt(), b.readBoolean()), (m, c) -> {
            c.get().enqueueWork(() -> answer(c.get().getSender(), m));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(3, Tile.class, (m, b) -> {
            b.writeInt(m.rx);
            b.writeInt(m.rz);
            b.writeBoolean(m.sky);
            b.writeVarInt(m.version);
            b.writeCollection(m.entries, (o, e) -> {
                o.writeInt(e.realm);
                o.writeInt(e.color);
                o.writeInt(e.shade);
                o.writeInt(e.occupier);
                o.writeByte(e.strife);
                o.writeUtf(e.title);
                o.writeUtf(e.detail);
            });
            b.writeCollection(m.regions, FriendlyByteBuf::writeUtf);
            pack(b, m.domains);
            pack(b, m.places);
        }, b -> new Tile(b.readInt(), b.readInt(), b.readBoolean(), b.readVarInt(), b.readList(o -> new Entry(o.readInt(), o.readInt(), o.readInt(), o.readInt(), o.readByte(), o.readUtf(), o.readUtf())),
                b.readList(FriendlyByteBuf::readUtf), unpack(b), unpack(b)), (m, c) -> client(c, () -> () -> com.miejercito.client.RealmView.tile(m)), Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /** Casi todo el mapa son franjas iguales: se mandan seguidas. */
    private static void pack(FriendlyByteBuf b, byte[] cells) {
        for (int i = 0; i < cells.length; ) {
            int n = 1;
            while (i + n < cells.length && n < 255 && cells[i + n] == cells[i]) n++;
            b.writeByte(n);
            b.writeByte(cells[i]);
            i += n;
        }
    }

    private static byte[] unpack(FriendlyByteBuf b) {
        byte[] out = new byte[4096];
        for (int i = 0; i < out.length; ) {
            int n = b.readUnsignedByte();
            byte v = b.readByte();
            for (int k = 0; k < n && i < out.length; k++) out[i++] = v;
        }
        return out;
    }

    static void client(java.util.function.Supplier<net.minecraftforge.network.NetworkEvent.Context> context, java.util.function.Supplier<DistExecutor.SafeRunnable> run) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> run.get().run()));
        context.get().setPacketHandled(true);
    }

    static void send(ServerPlayer player, Object message) { CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message); }

    public static void toServer(Object message) { CHANNEL.sendToServer(message); }

    public static void ask(int rx, int rz, boolean sky) { CHANNEL.sendToServer(new Ask(rx, rz, sky)); }

    // ---------- Mapas ----------

    private static final Map<UUID, long[]> QUOTA = new HashMap<>();

    private static void answer(@Nullable ServerPlayer player, Ask m) {
        if (player == null || player.level().dimension() != Level.OVERWORLD) return;
        WorldAtlas atlas = WorldAtlas.of(player.serverLevel());
        // Solo lo que el jugador puede tener explorado a su alrededor, y sin prisas
        if (atlas == null || Math.abs(m.rx * 512L - player.getX()) > 60000 || Math.abs(m.rz * 512L - player.getZ()) > 60000) return;
        long[] quota = QUOTA.computeIfAbsent(player.getUUID(), k -> new long[2]);
        long second = player.level().getGameTime() / 20;
        if (quota[0] != second) {
            quota[0] = second;
            quota[1] = 0;
        }
        if (++quota[1] > 60) return;
        Politics p = Realms.politics(player.server);
        int version = version(atlas, p, player.server);
        RoadMap.send(player, atlas, m, version);
        Util.backgroundExecutor().execute(() -> {
            try {
                Tile tile = draw(atlas, m, version, player.server, p);
                player.server.execute(() -> send(player, tile));
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("No se pudo dibujar el mapa politico {} {}", m.rx, m.rz, e);
            }
        });
    }

    private static Tile draw(WorldAtlas atlas, Ask m, int version, net.minecraft.server.MinecraftServer server, Politics p) {
        byte[] domains = new byte[4096], places = new byte[4096];
        Map<String, Integer> known = new LinkedHashMap<>(), named = new LinkedHashMap<>();
        List<Object[]> rows = new ArrayList<>();
        List<String> regions = new ArrayList<>();
        for (int i = 0; i < 64; i++) for (int j = 0; j < 64; j++) {
            int x = m.rx * 512 + i * 8 + 4, z = m.rz * 512 + j * 8 + 4, k = i * 64 + j;
            Atlas.Place at = m.sky ? atlas.atlas.atSky(x, z) : atlas.atlas.at(x, z);
            if (at == null) continue;
            Region g = at.regionOrNull();
            if (g != null) {
                int n = named.computeIfAbsent(Politics.tag(at.continent()) + g.index, q -> {
                    regions.add(g.name + " · peligro " + g.danger + "/10");
                    return regions.size();
                });
                places[k] = (byte) Math.min(n, 127);
            }
            if (at.domain() < 0 || !m.sky && (g == null || g.env.water())) continue;
            int n = known.computeIfAbsent(Politics.key(at.continent(), at.domain()), q -> {
                rows.add(new Object[] {at.continent(), at.domain()});
                return rows.size();
            });
            domains[k] = (byte) Math.min(n, 127);
        }
        // Lo que cambia se consulta en el hilo del juego
        List<Entry> entries = server.submit(() -> {
            List<Entry> out = new ArrayList<>();
            for (Object[] row : rows) out.add(entry(atlas, p, (Continent) row[0], (int) row[1]));
            return out;
        }).join();
        return new Tile(m.rx, m.rz, m.sky, version, entries, regions, domains, places);
    }

    private static Entry entry(WorldAtlas atlas, Politics p, Continent c, int domain) {
        Domain d = c.domains.get(domain);
        String owner = p.owner(c, domain), occupier = p.occupier(c, domain);
        Realm r = atlas.atlas.realm(owner), o = occupier == null ? null : atlas.atlas.realm(occupier);
        House h = c.houses.get(d.house);
        String lord = p.suzerain(owner);
        Settlement seat = c.settlements.get(d.settlement);
        int[] people = p.percent(c, seat);
        return new Entry(owner.hashCode(), r.color, shade(r.color, domain), o == null ? -1 : o.color, p.strife(c, domain),
                r.name + (lord == null ? "" : " (vasallo de " + p.name(lord) + ")") + (o == null ? "" : ", ocupado por " + o.name),
                d.name(seat.name) + " · Casa " + h.name + "\n" + Peoples.describe(people, 3) + " · " + Realms.standing(p, owner));
    }

    private static int shade(int color, int n) {
        float[] q = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
        return java.awt.Color.HSBtoRGB(q[0] + (n % 5 - 2) * 0.012F, Math.max(0, Math.min(1, q[1] + (n % 3 - 1) * 0.14F)), Math.max(0.35F, Math.min(1, q[2] + (n * 7 % 5 - 2) * 0.06F))) & 0xffffff;
    }

    /** Los nombres de un continente y de su cielo. */
    static Labels labels(WorldAtlas atlas, Politics p, Continent here, @Nullable Continent sky, int version) {
        List<Label> out = new ArrayList<>();
        for (Continent c : sky == null ? List.of(here) : List.of(here, sky)) {
            boolean high = c.heaven != null;
            for (Realm r : c.realms) {
                // El centro de lo que gobierna hoy, no de lo que fue
                double x = 0, z = 0, w = 0;
                for (Domain d : c.domains) {
                    if (!p.owner(c, d.index).equals(r.key())) continue;
                    Settlement s = c.settlements.get(d.settlement);
                    x += s.x * (double) d.sectors;
                    z += s.z * (double) d.sectors;
                    w += d.sectors;
                }
                if (w == 0) continue;
                out.add(new Label((int) (x / w), (int) (z / w), 0, r.color, r.name, r.size.label + " · " + r.government + " · " + Peoples.describe(r.percent, 3) + " · " + Realms.standing(p, r.key()), high));
            }
            for (Domain d : c.domains) {
                Settlement s = c.settlements.get(d.settlement);
                House h = c.houses.get(d.house);
                int color = atlas.atlas.realm(p.owner(c, d.index)).color;
                if (d.title.ordinal() > 1 && d.title.ordinal() < 5) out.add(new Label(s.x, s.z - Math.max(90, s.radius() / 2), 1, color, d.name(s.name), "Casa " + h.name, high));
                out.add(new Label(s.x, s.z, s.extent >= 1400 || d.title.ordinal() <= 1 ? 2 : s.extent >= 420 ? 3 : 4, color, s.name,
                        s.describe() + " · " + String.format(Locale.GERMAN, "%,d", p.population(c, s)) + " hab. · economía " + s.wealth + "/10 · " + Peoples.describe(p.percent(c, s), 3)
                                + (s.gate == null ? "" : " · paso " + (s.sky ? "a la tierra" : "al cielo")), high));
            }
            if (!high) for (Region g : c.regions) if (g.sectors > 5) out.add(new Label(g.x, g.z, 5, g.env.water() ? 0x9cc8ff : 0xe8e0b0, g.name, g.env.label + " · peligro " + g.danger + "/10", false));
        }
        return new Labels(version, out);
    }
}
