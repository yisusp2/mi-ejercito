package com.miejercito;

import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.via.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Los viajes que paga un jugador: lo que se le ofrece en cada estacion, el precio, el cobro, y llevarlo hasta su destino. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Voyages {
    private Voyages() {}

    // ---------- Lo que se dicen servidor y cliente ----------

    /** Un destino de la lista. "modes" lleva un bit por cada medio que hace falta; "closed", por que no se puede ir. */
    public record Place(String key, String name, String kind, String realm, int color, int distance, int price, int seconds, int modes, String closed) {}

    /** Lo que ofrece una estacion. "ticket" es el viaje que ya se tiene pagado, o nada. */
    public record Offer(String town, int mode, List<Place> places, String ticket, int refund, boolean more) {}

    public record Ask(String to, int service, int wish) {}

    public record Leg(int mode, String from, String to, String via, String vehicle, String state, int length, int seconds, int fare) {}

    /** El precio de un viaje concreto; si no se puede hacer, "problem" dice por que y no hay numero. */
    public record Quote(int id, String to, String problem, List<Leg> legs, int fare, int toll, String borders, int total, int seconds, int risk, boolean enough) {}

    public record Buy(int id) {}

    public record Cancel() {}

    static void register(SimpleChannel net) {
        net.registerMessage(10, Offer.class, (m, b) -> {
            b.writeUtf(m.town);
            b.writeByte(m.mode);
            b.writeCollection(m.places, (o, p) -> {
                o.writeUtf(p.key);
                o.writeUtf(p.name);
                o.writeUtf(p.kind);
                o.writeUtf(p.realm);
                o.writeInt(p.color);
                o.writeVarInt(p.distance);
                o.writeVarInt(p.price);
                o.writeVarInt(p.seconds);
                o.writeByte(p.modes);
                o.writeUtf(p.closed);
            });
            b.writeUtf(m.ticket);
            b.writeVarInt(m.refund);
            b.writeBoolean(m.more);
        }, b -> new Offer(b.readUtf(), b.readByte(), b.readList(o -> new Place(o.readUtf(), o.readUtf(), o.readUtf(), o.readUtf(), o.readInt(), o.readVarInt(), o.readVarInt(), o.readVarInt(), o.readByte(), o.readUtf())), b.readUtf(), b.readVarInt(), b.readBoolean()),
                (m, c) -> RealmNet.client(c, () -> () -> com.miejercito.client.TravelScreen.open(m)), Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        net.registerMessage(11, Ask.class, (m, b) -> {
            b.writeUtf(m.to);
            b.writeByte(m.service);
            b.writeByte(m.wish);
        }, b -> new Ask(b.readUtf(), b.readByte(), b.readByte()), (m, c) -> {
            c.get().enqueueWork(() -> ask(c.get().getSender(), m));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        net.registerMessage(12, Quote.class, (m, b) -> {
            b.writeInt(m.id);
            b.writeUtf(m.to);
            b.writeUtf(m.problem);
            b.writeCollection(m.legs, (o, l) -> {
                o.writeByte(l.mode);
                o.writeUtf(l.from);
                o.writeUtf(l.to);
                o.writeUtf(l.via);
                o.writeUtf(l.vehicle);
                o.writeUtf(l.state);
                o.writeVarInt(l.length);
                o.writeVarInt(l.seconds);
                o.writeVarInt(l.fare);
            });
            b.writeVarInt(m.fare);
            b.writeVarInt(m.toll);
            b.writeUtf(m.borders);
            b.writeVarInt(m.total);
            b.writeVarInt(m.seconds);
            b.writeByte(m.risk);
            b.writeBoolean(m.enough);
        }, b -> new Quote(b.readInt(), b.readUtf(), b.readUtf(), b.readList(o -> new Leg(o.readByte(), o.readUtf(), o.readUtf(), o.readUtf(), o.readUtf(), o.readUtf(), o.readVarInt(), o.readVarInt(), o.readVarInt())),
                b.readVarInt(), b.readVarInt(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readByte(), b.readBoolean()),
                (m, c) -> RealmNet.client(c, () -> () -> com.miejercito.client.TravelScreen.quote(m)), Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        net.registerMessage(13, Buy.class, (m, b) -> b.writeInt(m.id), b -> new Buy(b.readInt()), (m, c) -> {
            c.get().enqueueWork(() -> buy(c.get().getSender(), m.id));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        net.registerMessage(14, Cancel.class, (m, b) -> {}, b -> new Cancel(), (m, c) -> {
            c.get().enqueueWork(() -> cancel(c.get().getSender()));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    static String time(double seconds) {
        int s = (int) Math.round(seconds);
        return s < 60 ? Math.max(1, s) + " s" : s < 3600 ? s / 60 + " min" + (s % 60 >= 30 && s < 600 ? " y medio" : "") : s / 3600 + " h " + s / 60 % 60 + " min";
    }

    static void say(ServerPlayer player, String text) { player.sendSystemMessage(Component.literal("⚑ ").withStyle(ChatFormatting.GOLD).append(Component.literal(text).withStyle(ChatFormatting.WHITE))); }

    private static void hint(ServerPlayer player, String text) { player.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.YELLOW), true); }

    // ---------- El billete ----------

    static final class Ticket {
        String from = "", to = "";
        final List<List<String>> legs = new ArrayList<>();
        int[] paid = {};
        int stage, service;
        boolean aboard, free;
        double s;

        @Nullable List<Traffic.Stage> stages;
        @Nullable Path path;
        @Nullable CompletableFuture<Path> tracing;
        @Nullable VehicleEntity car;
        long left, told;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("From", from);
            t.putString("To", to);
            ListTag all = new ListTag();
            for (List<String> one : legs) all.add(StringTag.valueOf(String.join(" ", one)));
            t.put("Legs", all);
            t.putIntArray("Paid", paid);
            t.putInt("Stage", stage);
            t.putInt("Service", service);
            t.putBoolean("Aboard", aboard);
            t.putBoolean("Free", free);
            t.putDouble("S", s);
            return t;
        }

        static Ticket load(CompoundTag t) {
            Ticket q = new Ticket();
            q.from = t.getString("From");
            q.to = t.getString("To");
            for (Tag one : t.getList("Legs", Tag.TAG_STRING)) q.legs.add(List.of(one.getAsString().split(" ")));
            q.paid = t.getIntArray("Paid");
            q.stage = t.getInt("Stage");
            q.service = t.getInt("Service");
            q.aboard = t.getBoolean("Aboard");
            q.free = t.getBoolean("Free");
            q.s = t.getDouble("S");
            return q;
        }

        /** Lo que queda sin usar. */
        int unused() {
            int n = 0;
            if (!free) for (int i = stage + (aboard ? 1 : 0); i < paid.length; i++) n += paid[i];
            return n;
        }

        Traffic.Stage now() { return stages.get(stage); }

        Planner.Service service() { return Planner.Service.values()[service]; }
    }

    private record Desk(Ways.Stop stop, long until) {}

    private record Pending(UUID player, Ways.Stop stop, List<Traffic.Stage> stages, List<Path> paths, int[] price, int total, Planner.Service service, Settlement to, long until) {}

    private static final Map<UUID, Desk> DESKS = new HashMap<>();
    private static final Map<Integer, Pending> QUOTES = new HashMap<>();
    private static final Map<UUID, Integer> ASKED = new HashMap<>();
    private static int next = 1;

    static void forget() {
        DESKS.clear();
        QUOTES.clear();
        ASKED.clear();
    }

    static Rig.Kind vehicle(Link.Mode mode, Planner.Service service) {
        boolean fine = service == Planner.Service.PRIVATE || service == Planner.Service.NOBLE;
        return switch (mode) {
            case ROAD -> !fine ? Rig.Kind.COACH : service == Planner.Service.NOBLE ? Rig.Kind.ROYAL : Rig.Kind.CARRIAGE;
            case SEA -> fine ? Rig.Kind.YACHT : Rig.Kind.FERRY;
            case SKY -> fine ? Rig.Kind.SKIFF : Rig.Kind.AIRSHIP;
        };
    }

    // ---------- En el mostrador ----------

    @Nullable
    private static WorldAtlas atlas(ServerPlayer player) { return player.level().dimension() == Level.OVERWORLD ? WorldAtlas.of(player.serverLevel()) : null; }

    /** Abre la ventana de viajes con quien atiende una estacion. Falso si ahi no hay ninguna. */
    static boolean offer(ServerPlayer player, CitizenEntity agent) {
        WorldAtlas atlas = atlas(player);
        if (atlas == null) return false;
        Ways.Stop best = null;
        double near = 1e9;
        for (Ways.Stop s : Transit.near(atlas, agent.getX(), agent.getY(), agent.getZ(), 60)) {
            if (Transit.trade(s.mode()) != agent.getJob()) continue;
            double d = Math.hypot(s.waitX() - agent.getX(), s.waitZ() - agent.getZ());
            if (d < near) {
                near = d;
                best = s;
            }
        }
        if (best == null) return false;
        offer(player, atlas, best);
        return true;
    }

    /** Los tramos desde una estacion: el primero, con quien se esta hablando. */
    private static java.util.function.Function<Settlement, List<Link>> net(WorldAtlas atlas, Ways.Stop stop) {
        return s -> {
            List<Link> all = atlas.ways().net(s);
            return s == stop.town() ? all.stream().filter(l -> l.mode == stop.mode()).toList() : all;
        };
    }

    static void offer(ServerPlayer player, WorldAtlas atlas, Ways.Stop stop) {
        Transit.Store st = Transit.store(player.server);
        DESKS.put(player.getUUID(), new Desk(stop, player.level().getGameTime() + 6000));
        Transit.Law law = new Transit.Law(player.serverLevel(), atlas, player);
        Settlement from = stop.town();
        Planner.Reach reach = Planner.explore(net(atlas, stop), from, null, law, Planner.Wish.FAST);
        List<Place> out = new ArrayList<>();
        for (Settlement s : reach.places()) {
            if (s == from) continue;
            List<Link> way = reach.way(s);
            double sec = 0, fare = 0;
            int modes = 0, toll = 0;
            Link last = null;
            for (Link l : way) {
                sec += Planner.seconds(l, law, Planner.Service.STANDARD) + (last != null && last.mode != l.mode ? Planner.CHANGE : 0);
                fare += Planner.fare(l, law, Planner.Service.STANDARD);
                toll += law.toll(l);
                modes |= 1 << l.mode.ordinal();
                last = l;
            }
            out.add(place(atlas, law, s, from, (int) Math.max(1, Math.ceil(fare)) + toll, (int) sec, modes, ""));
        }
        out.sort(Comparator.comparingInt(Place::seconds));
        if (out.size() > 240) out = new ArrayList<>(out.subList(0, 240));
        // Lo que esta cerca y hoy no se alcanza, con su motivo
        Continent here = atlas.continent(from);
        List<Settlement> shut = new ArrayList<>();
        for (Settlement s : here.settlements) if (s != from && s.parent < 0 && s.realm >= 0 && !reach.places().contains(s)) shut.add(s);
        shut.sort(Comparator.comparingDouble(s -> Math.hypot(s.x - from.x, s.z - from.z)));
        for (Settlement s : shut.subList(0, Math.min(20, shut.size()))) {
            String why = reach.barred.entrySet().stream().filter(e -> e.getKey().has(s)).map(Map.Entry::getValue).findFirst().orElse(reach.barred.isEmpty() ? "no hay ruta desde aquí" : "el camino está cortado");
            out.add(place(atlas, law, s, from, 0, 0, 0, why));
        }
        Ticket t = st.tickets.get(player.getUUID());
        boolean more = stop.mode() == Link.Mode.SEA && !atlas.ways().surveyed(here);
        RealmNet.send(player, new Offer(from.name, stop.mode().ordinal(), out, t == null ? "" : name(atlas, t.to), t == null ? 0 : t.unused(), more));
    }

    private static Place place(WorldAtlas atlas, Transit.Law law, Settlement s, Settlement from, int price, int sec, int modes, String closed) {
        Realm r = atlas.atlas.realm(law.ruler(s));
        return new Place(Ways.key(s, atlas), s.name, s.kind.label + (s.sky ? " · en el cielo" : ""), r.name, r.color, (int) Math.hypot(s.x - from.x, s.z - from.z), price, sec, modes, closed);
    }

    private static String name(WorldAtlas atlas, String key) {
        Settlement s = atlas.ways().open(key.substring(0, key.indexOf('/'))) ? atlas.ways().place(key) : null;
        return s == null ? "tu destino" : s.name;
    }

    @Nullable
    private static Desk desk(ServerPlayer player) {
        Desk d = DESKS.get(player.getUUID());
        if (d == null || d.until < player.level().getGameTime()) return null;
        Ways.Stop s = d.stop;
        return Math.min(player.distanceToSqr(s.x(), s.y(), s.z()), player.distanceToSqr(s.waitX(), s.waitY(), s.waitZ())) < 48 * 48 ? d : null;
    }

    static void ask(@Nullable ServerPlayer player, Ask m) {
        if (player == null || m.service < 0 || m.service > 3 || m.wish < 0 || m.wish > 2) return;
        WorldAtlas atlas = atlas(player);
        Desk d = desk(player);
        if (atlas == null || d == null) {
            refuse(player, "", "Acércate a la estación para hablar del viaje.");
            return;
        }
        Settlement to = atlas.ways().open(m.to.contains("/") ? m.to.substring(0, m.to.indexOf('/')) : "t0:0") ? atlas.ways().place(m.to) : null;
        if (to == null || to == d.stop.town()) return;
        int turn = ASKED.merge(player.getUUID(), 1, Integer::sum);
        prepare(player, atlas, d.stop, to, Planner.Service.values()[m.service], Planner.Wish.values()[m.wish], new Transit.Law(player.serverLevel(), atlas, player), 0, turn);
    }

    private static void refuse(ServerPlayer player, String to, String why) { RealmNet.send(player, new Quote(0, to, why, List.of(), 0, 0, "", 0, 0, 0, false)); }

    /** Busca la ruta, la traza entera para saber que existe y lo que mide, y solo entonces dice el precio. */
    private static void prepare(ServerPlayer player, WorldAtlas atlas, Ways.Stop stop, Settlement to, Planner.Service service, Planner.Wish wish, Transit.Law law, int tries, int turn) {
        Planner.Reach reach = Planner.explore(net(atlas, stop), stop.town(), to, law, wish);
        List<Link> way = reach.way(to);
        if (way == null || way.isEmpty() || tries > 6) {
            String why = reach.barred.values().stream().findFirst().orElse("desde aquí no sale ninguna vía hacia allí");
            refuse(player, to.name, "No hay ruta hasta " + to.name + ": " + why + ".");
            return;
        }
        List<Traffic.Stage> stages = Traffic.stages(stop.town(), way);
        List<CompletableFuture<Path>> all = new ArrayList<>();
        for (Traffic.Stage s : stages) all.add(atlas.ways().trace(s.from(), s.links()));
        CompletableFuture.allOf(all.toArray(new CompletableFuture[0])).thenRunAsync(() -> {
            if (player.hasDisconnected() || ASKED.getOrDefault(player.getUUID(), 0) != turn) return;
            List<Path> paths = new ArrayList<>();
            boolean bad = false;
            for (int i = 0; i < all.size(); i++) {
                Path p = all.get(i).join();
                paths.add(p);
                if (p != null) continue;
                bad = true;
                List<Link> links = stages.get(i).links();
                List<Link> dead = links.stream().filter(l -> atlas.ways().course(l).isEmpty()).toList();
                law.useless.addAll(dead.isEmpty() ? links.subList(0, 1) : dead);
            }
            if (bad) prepare(player, atlas, stop, to, service, wish, law, tries + 1, turn);
            else quote(player, atlas, stop, to, service, law, stages, paths);
        }, player.server);
    }

    private static void quote(ServerPlayer player, WorldAtlas atlas, Ways.Stop stop, Settlement to, Planner.Service service, Transit.Law law, List<Traffic.Stage> stages, List<Path> paths) {
        // Donde el comercio florece hay mas coches y se cobra menos
        double local = 1 - 0.12 * Transit.trade(player.server, atlas, stop.town());
        double sum = 0, seconds = 0, risk = 0;
        int toll = 0, charged = 0;
        int[] price = new int[stages.size()];
        List<Leg> legs = new ArrayList<>();
        Set<String> borders = new LinkedHashSet<>();
        for (int i = 0; i < stages.size(); i++) {
            Traffic.Stage g = stages.get(i);
            double length = 0, sec = 0, fare = 0, worn = 0;
            int tolls = 0;
            List<String> via = new ArrayList<>();
            for (Link l : g.links()) {
                double n = law.length(l);
                length += n;
                sec += Planner.seconds(l, law, service);
                fare += Planner.fare(l, law, service);
                worn += law.wear(l) * n;
                risk = Math.max(risk, law.risk(l));
                int q = law.toll(l);
                tolls += q;
                if (q > 0) borders.add(law.p.name(law.ruler(l.a)) + " – " + law.p.name(law.ruler(l.b)));
                via.add(Transit.name(l));
            }
            double real = paths.get(i).length() / Math.max(1, length);
            fare *= real * local;
            sec = sec * real + (i > 0 ? Planner.CHANGE : 0);
            sum += fare;
            toll += tolls;
            seconds += sec;
            int until = Math.max(1, (int) Math.ceil(sum - 1e-9)) + toll;
            price[i] = until - charged;
            charged = until;
            legs.add(new Leg(g.mode().ordinal(), g.from().name, g.to().name, String.join(", ", via.subList(0, Math.min(3, via.size()))) + (via.size() > 3 ? "…" : ""), vehicle(g.mode(), service).label,
                    g.mode() == Link.Mode.ROAD ? Ways.STATES[Ways.state(worn / Math.max(1, length))].toLowerCase() : "", (int) paths.get(i).length(), (int) sec, price[i]));
        }
        int id = next++;
        QUOTES.values().removeIf(q -> q.player.equals(player.getUUID()) || q.until < player.level().getGameTime());
        QUOTES.put(id, new Pending(player.getUUID(), stop, stages, paths, price, charged, service, to, player.level().getGameTime() + 2400));
        int owned = 0;
        for (ItemStack s : player.getInventory().items) owned += Wealth.value(s);
        RealmNet.send(player, new Quote(id, to.name, "", legs, charged - toll, toll, String.join("; ", borders), charged, (int) seconds, (int) Math.round(risk * 10), player.getAbilities().instabuild || owned >= charged));
    }

    /** El numero de presupuesto vale una sola vez: aunque llegue repetido, no se cobra dos veces. */
    static boolean buy(@Nullable ServerPlayer player, int id) {
        if (player == null) return false;
        Pending q = QUOTES.remove(id);
        WorldAtlas atlas = atlas(player);
        if (atlas == null || q == null || !q.player.equals(player.getUUID()) || q.until < player.level().getGameTime() || desk(player) == null) {
            if (q != null) say(player, "Ese precio ya no vale: vuelve a preguntar.");
            return false;
        }
        Transit.Store st = Transit.store(player.server);
        if (st.tickets.containsKey(player.getUUID())) {
            say(player, "Ya tienes un viaje pagado. Termínalo o cancélalo antes de comprar otro.");
            return false;
        }
        Transit.Law law = new Transit.Law(player.serverLevel(), atlas, player);
        for (Traffic.Stage g : q.stages) for (Link l : g.links()) {
            String why = law.closed(l);
            if (why == null) continue;
            say(player, "El viaje ya no se puede hacer: " + why + ". No se te ha cobrado nada.");
            return false;
        }
        if (!Wealth.pay(player, q.total)) {
            say(player, "No te alcanza: el viaje cuesta " + q.total + " esmeraldas (también valen oro, hierro y diamantes).");
            return false;
        }
        Ticket t = new Ticket();
        t.from = Ways.key(q.stop.town(), atlas);
        t.to = Ways.key(q.to, atlas);
        for (Traffic.Stage g : q.stages) t.legs.add(g.links().stream().map(l -> l.key).toList());
        t.paid = q.price;
        t.service = q.service.ordinal();
        t.free = player.getAbilities().instabuild;
        t.stages = q.stages;
        t.path = q.paths.get(0);
        st.tickets.put(player.getUUID(), t);
        st.setDirty();
        player.playNotifySound(SoundEvents.VILLAGER_YES, net.minecraft.sounds.SoundSource.NEUTRAL, 1, 1);
        say(player, (t.free ? "Viaje a " : "Pagadas " + q.total + " esmeraldas. Viaje a ") + q.to.name + ". Sube con clic derecho: " + vehicle(q.stages.get(0).mode(), q.service).label.toLowerCase() + ".");
        prepareCar(player.serverLevel(), atlas, player, t);
        return true;
    }

    static void cancel(@Nullable ServerPlayer player) {
        if (player == null) return;
        Ticket t = Transit.store(player.server).tickets.get(player.getUUID());
        if (t == null) {
            say(player, "No tienes ningún viaje pagado.");
            return;
        }
        if (t.aboard && t.car != null && t.car.path != null && t.now().mode() != Link.Mode.ROAD) {
            say(player, "No se puede cancelar en plena travesía: espera a llegar.");
            return;
        }
        end(player, t, "Viaje cancelado.");
    }

    /** Cierra el billete y devuelve lo que no se ha usado. */
    private static void end(ServerPlayer player, Ticket t, String why) {
        Transit.Store st = Transit.store(player.server);
        int back = t.unused();
        st.tickets.remove(player.getUUID());
        st.setDirty();
        if (t.car != null && !t.car.isRemoved()) t.car.retire();
        t.car = null;
        say(player, why + (back > 0 ? " Se te devuelven " + back + " esmeraldas." : ""));
        if (back > 0) Wealth.give(player, Items.EMERALD, back);
    }

    // ---------- Subir ----------

    /** Clic en un vehiculo o en su gente. */
    static void touch(ServerPlayer player, VehicleEntity v) {
        WorldAtlas atlas = atlas(player);
        if (atlas == null) return;
        Ticket t = Transit.store(player.server).tickets.get(player.getUUID());
        if (v.ticket != null) {
            if (v.ticket.equals(player.getUUID()) && t != null) board(player, t);
            else hint(player, "Este viaje está reservado para otra persona");
            return;
        }
        if (v.trip != 0) {
            for (Entity e : v.getPassengers()) if (e instanceof CitizenEntity c) {
                Traffic.talk(player, c);
                return;
            }
            return;
        }
        for (Ways.Stop s : Transit.near(atlas, v.getX(), v.getY(), v.getZ(), 30)) {
            if (s.mode() != v.kind().mode) continue;
            if (t != null && t.stages != null && !t.aboard && t.now().from() == s.town() && t.now().mode() == s.mode()) {
                prepareCar(player.serverLevel(), atlas, player, t);
                board(player, t);
            } else offer(player, atlas, s);
            return;
        }
    }

    private static void board(ServerPlayer player, Ticket t) {
        if (t.car == null || t.car.isRemoved() || player.getVehicle() == t.car) return;
        if (player.startRiding(t.car)) {
            t.aboard = true;
            t.left = 0;
            Transit.store(player.server).setDirty();
        }
    }

    /** Deja listo en la estacion el vehiculo de este trecho. */
    private static void prepareCar(ServerLevel level, WorldAtlas atlas, ServerPlayer player, Ticket t) {
        if (t.car != null && !t.car.isRemoved()) return;
        Traffic.Stage g = t.now();
        Ways.Stop s = atlas.ways().known(g.from(), g.mode());
        if (s == null || !level.isPositionEntityTicking(BlockPos.containing(s.x(), s.y(), s.z()))) return;
        Rig.Kind kind = vehicle(g.mode(), t.service());
        VehicleEntity v;
        if (kind == Transit.common(g.mode())) {
            v = Transit.park(level, atlas, s);
            if (v == null) return;
            Transit.claim(atlas, s);
            // En los coches de linea suele ir alguien mas
            if (v.getPassengers().size() < 2) Traffic.seat(level, v, s.town(), v.rig().seats.size() > 5 ? 2 : 1, CitizenEntity.Job.NONE, "", new Random(v.getId()));
        } else {
            Transit.clear(atlas, s);
            v = Transit.place(level, atlas, s, kind);
            if (v == null) return;
        }
        v.ticket = player.getUUID();
        v.claimed = level.getGameTime();
        t.car = v;
    }

    // ---------- El viaje ----------

    static void tick(ServerLevel level, WorldAtlas atlas, Transit.Store st) {
        long now = level.getGameTime();
        for (UUID id : new ArrayList<>(st.tickets.keySet())) {
            Ticket t = st.tickets.get(id);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player == null) {
                if (t.car != null && !t.car.isRemoved()) t.car.retire();
                t.car = null;
                continue;
            }
            if (!player.isAlive()) continue;
            if (player.level() != level) {
                end(player, t, "Te has ido a otra dimensión: el viaje a " + name(atlas, t.to) + " queda cancelado.");
                continue;
            }
            if (t.stages == null && !resolve(atlas, t)) {
                // Mientras se recuerda por donde iba, nadie se cae del cielo
                if (t.aboard) hold(player);
                if (now % 100 == 3) hint(player, "Preparando tu viaje…");
                continue;
            }
            if (t.path == null) {
                if (t.tracing == null) t.tracing = atlas.ways().trace(t.now().from(), t.now().links());
                if (t.tracing.isDone()) {
                    t.path = t.tracing.join();
                    t.tracing = null;
                    if (t.path == null) {
                        end(player, t, "La ruta ha dejado de existir.");
                        continue;
                    }
                }
            }
            if (t.aboard) ride(level, atlas, st, player, t, now);
            else await(level, atlas, player, t, now);
        }
        for (Iterator<Map.Entry<UUID, Integer>> it = st.debts.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Integer> e = it.next();
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(e.getKey());
            if (player == null || !player.isAlive()) continue;
            Wealth.give(player, Items.EMERALD, e.getValue());
            say(player, "Se te devuelven " + e.getValue() + " esmeraldas del viaje que no terminaste.");
            it.remove();
            st.setDirty();
        }
    }

    private static boolean resolve(WorldAtlas atlas, Ticket t) {
        Ways ways = atlas.ways();
        if (!(ways.open(t.from.substring(0, t.from.indexOf('/'))) & ways.open(t.to.substring(0, t.to.indexOf('/'))))) return false;
        Settlement at = ways.place(t.from);
        List<Traffic.Stage> out = new ArrayList<>();
        for (List<String> one : t.legs) {
            List<Link> links = new ArrayList<>();
            Settlement start = at;
            for (String key : one) {
                Link l = ways.find(key);
                if (l == null || at == null) return false;
                links.add(l);
                at = l.other(at);
            }
            out.add(new Traffic.Stage(links.get(0).mode, start, at, links));
        }
        t.stages = out;
        return true;
    }

    private static void hold(ServerPlayer player) {
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.resetFallDistance();
        player.teleportTo(player.getX(), player.getY(), player.getZ());
    }

    private static double lane(WorldAtlas atlas, Traffic.Stage g) { return g.mode() == Link.Mode.ROAD ? Transit.lane(atlas, g.links().get(0)) : g.mode() == Link.Mode.SEA ? 9 : 8; }

    private static void ride(ServerLevel level, WorldAtlas atlas, Transit.Store st, ServerPlayer player, Ticket t, long now) {
        Traffic.Stage g = t.now();
        if (t.path == null) {
            if (t.car == null) hold(player);
            return;
        }
        Transit.Law law = new Transit.Law(level, atlas, player);
        double sec = 0, sum = 0;
        for (Link l : g.links()) {
            sec += Planner.seconds(l, law, t.service());
            sum += law.length(l);
        }
        double cruise = sum / Math.max(1, sec) / 20;
        if (t.car == null || t.car.isRemoved()) {
            // Vuelve a estar donde iba: tras cerrar el juego, o si algo ha quitado el vehiculo
            double[] p = t.path.at(t.s);
            if (player.distanceToSqr(p[0], p[1], p[2]) > 12 * 12) player.teleportTo(p[0], p[1] + 1, p[2]);
            hold(player);
            if (!level.isPositionEntityTicking(BlockPos.containing(p[0], p[1], p[2]))) return;
            VehicleEntity v = MiEjercito.VEHICLE.get().create(level);
            if (v == null) return;
            Settlement from = g.from();
            v.build(vehicle(g.mode(), t.service()), from.people(), from.style, Math.floorMod(from.index * 131 + g.mode().ordinal(), 4096), "");
            v.ticket = player.getUUID();
            v.claimed = now;
            v.drive(t.path, t.s, t.path.length(), cruise, lane(atlas, g));
            level.addFreshEntity(v);
            Traffic.seat(level, v, from, 1, Transit.trade(g.mode()), "", new Random(from.index));
            t.car = v;
            player.startRiding(v, true);
            return;
        }
        VehicleEntity v = t.car;
        v.claimed = now;
        boolean on = player.getVehicle() == v;
        if (v.path == null) {
            if (on) v.drive(t.path, t.s, t.path.length(), cruise, lane(atlas, g));
            else t.aboard = false;
            return;
        }
        v.cruise = cruise;
        v.held = !on;
        t.s = v.along;
        st.setDirty();
        Ways.Stop goal = atlas.ways().known(g.to(), g.mode());
        if (goal != null && v.left() < 70) Transit.clear(atlas, goal);
        if (v.arrived()) {
            t.stage++;
            t.aboard = false;
            t.s = 0;
            t.path = null;
            t.car = null;
            if (on) player.stopRiding();
            if (goal != null) {
                player.teleportTo(goal.waitX() + 0.5, goal.waitY(), goal.waitZ() + 0.5);
                Transit.settle(atlas, goal, v, now);
            } else v.retire();
            player.playNotifySound(SoundEvents.BELL_BLOCK, net.minecraft.sounds.SoundSource.NEUTRAL, 1, 1);
            if (t.stage >= t.stages.size()) {
                st.tickets.remove(player.getUUID());
                Transit.prosper(st, atlas, g.to(), 0.01);
                say(player, "Has llegado a " + g.to().name + ".");
            } else say(player, "Has llegado a " + g.to().name + ". " + onward(t));
            return;
        }
        if (!on) {
            if (t.left == 0) t.left = now;
            if (now - t.left > 1200) end(player, t, "El viaje sigue sin ti.");
            else if (now % 40 == 3) hint(player, "Te esperan: vuelve a subir (" + (1200 - (now - t.left)) / 20 + " s)");
            return;
        }
        t.left = 0;
        if (now % 40 == 3) hint(player, "Hacia " + g.to().name + " · faltan " + (int) v.left() + " bloques, " + time(v.left() / 20 / Math.max(0.05, cruise)));
    }

    private static String onward(Ticket t) {
        Traffic.Stage g = t.now();
        return "Ahora toca " + switch (g.mode()) {
            case ROAD -> "el carruaje: ve a la parada";
            case SEA -> "el barco: ve al muelle";
            case SKY -> "la nave celeste: ve al embarcadero";
        } + ", ya está pagado.";
    }

    private static final String[] WINDS = {"sur", "suroeste", "oeste", "noroeste", "norte", "noreste", "este", "sureste"};

    private static void await(ServerLevel level, WorldAtlas atlas, ServerPlayer player, Ticket t, long now) {
        Traffic.Stage g = t.now();
        if (now % 100 == 3) {
            Transit.Law law = new Transit.Law(level, atlas, player);
            for (Link l : g.links()) {
                String why = law.closed(l);
                if (why == null) continue;
                end(player, t, "No se puede seguir el viaje: " + why + ".");
                return;
            }
        }
        Ways.Stop s = atlas.ways().known(g.from(), g.mode());
        if (s == null) return;
        double dx = s.waitX() + 0.5 - player.getX(), dz = s.waitZ() + 0.5 - player.getZ(), d = Math.hypot(dx, dz);
        if (d < 72) prepareCar(level, atlas, player, t);
        if (t.car != null) {
            if (d > 130) {
                t.car.retire();
                t.car = null;
            } else t.car.claimed = now;
        }
        if (now % 40 != 3) return;
        String what = vehicle(g.mode(), t.service()).label;
        if (d < 14 && t.car != null) hint(player, what + " a " + g.to().name + ": sube con clic derecho");
        else hint(player, what + " a " + g.to().name + ": a " + (int) d + " bloques al " + WINDS[Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(-dx, dz)) / 45), 8)]);
    }

    /** Donde se baja un jugador: en la estacion si se esta en ella. */
    @Nullable
    static Vec3 landing(VehicleEntity v, LivingEntity who) {
        if (!(who instanceof ServerPlayer player) || v.ticket == null) return null;
        WorldAtlas atlas = atlas(player);
        Ticket t = atlas == null ? null : Transit.store(player.server).tickets.get(player.getUUID());
        if (t == null || t.stages == null || t.stage >= t.stages.size()) return null;
        boolean start = v.path == null || v.along < 6;
        if (!start && v.left() > 4) return null;
        Ways.Stop s = atlas.ways().known(start ? t.now().from() : t.now().to(), t.now().mode());
        return s == null ? null : new Vec3(s.waitX() + 0.5, s.waitY(), s.waitZ() + 0.5);
    }

    // ---------- Interrupciones ----------

    /** En pleno vuelo no se baja nadie por su pie. */
    @SubscribeEvent
    public static void onDismount(EntityMountEvent event) {
        if (!event.isDismounting() || !(event.getEntityMounting() instanceof ServerPlayer player) || !(event.getEntityBeingMounted() instanceof VehicleEntity v)) return;
        if (!player.isShiftKeyDown() || !player.isAlive() || v.isRemoved() || v.path == null || v.kind().mode != Link.Mode.SKY || v.along < 2 || v.left() < 2) return;
        event.setCanceled(true);
        hint(player, "En pleno vuelo no se puede bajar");
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isCanceled()) return;
        Transit.Store st = Transit.store(player.server);
        Ticket t = st.tickets.remove(player.getUUID());
        if (t == null) return;
        if (t.unused() > 0) st.debts.merge(player.getUUID(), t.unused(), Integer::sum);
        if (t.car != null && !t.car.isRemoved()) t.car.retire();
        st.setDirty();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        DESKS.remove(player.getUUID());
        Ticket t = Transit.store(player.server).tickets.get(player.getUUID());
        if (t == null || t.car == null) return;
        if (t.car.path != null) t.s = t.car.along;
        if (!t.car.isRemoved()) t.car.retire();
        t.car = null;
        Transit.store(player.server).setDirty();
    }

    // ---------- Ordenes ----------

    /** Como va el viaje que se tiene, o que estaciones hay cerca. */
    static int status(ServerPlayer player) {
        WorldAtlas atlas = atlas(player);
        if (atlas == null) {
            say(player, "Aquí no hay red de transporte: solo en la superficie de los mundos con reinos.");
            return 0;
        }
        Ticket t = Transit.store(player.server).tickets.get(player.getUUID());
        if (t != null && t.stages != null) {
            say(player, "Viaje a " + name(atlas, t.to) + ": trecho " + (t.stage + 1) + " de " + t.stages.size() + ". " + (t.aboard ? "Vas en camino." : onward(t)));
            player.sendSystemMessage(KingdomCommands.button("cancelar", "/reino viaje cancelar"));
        }
        List<Ways.Stop> all = new ArrayList<>();
        for (Settlement s : atlas.atlas.continentAt(player.getBlockX(), player.getBlockZ()).settlements) {
            if (s.parent >= 0 || s.realm < 0 || Math.hypot(s.x - player.getX(), s.z - player.getZ()) > 1500) continue;
            for (Link.Mode m : Link.Mode.values()) {
                Ways.Stop q = atlas.ways().known(s, m);
                if (q != null) all.add(q);
            }
        }
        all.sort(Comparator.comparingDouble(s -> Math.hypot(s.x() - player.getX(), s.z() - player.getZ())));
        if (all.isEmpty()) say(player, "Todavía no se conocen estaciones cerca: vuelve a preguntar en un momento.");
        for (Ways.Stop s : all.subList(0, Math.min(6, all.size()))) {
            net.minecraft.network.chat.MutableComponent line = Component.literal((s.mode() == Link.Mode.ROAD ? "Parada de carruajes de " : s.mode() == Link.Mode.SEA ? "Puerto de " : "Embarcadero celeste de ") + s.town().name + ", a "
                    + (int) Math.hypot(s.x() - player.getX(), s.z() - player.getZ()) + " bloques (" + s.waitX() + ", " + s.waitY() + ", " + s.waitZ() + ") ");
            if (player.hasPermissions(2)) line.append(KingdomCommands.button("ir", "/tp @s " + s.waitX() + " " + s.waitY() + " " + s.waitZ()));
            player.sendSystemMessage(line);
        }
        return all.size();
    }
}
