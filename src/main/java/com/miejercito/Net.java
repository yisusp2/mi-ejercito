package com.miejercito;

import com.miejercito.client.ClientPlanning;
import com.miejercito.client.ClientTalk;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Mensajes entre cliente y servidor para la ventana de conversacion y los bocadillos. */
public final class Net {
    private Net() {}

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MiEjercito.ID, "red"), () -> "1", "1"::equals, "1"::equals);

    /** Abre (o actualiza) la ventana. */
    public record Open(int entity, String name, String subtitle, int affinity, int[] actions) {}

    public record Line(int entity, String speaker, String text, int affinity) {}

    public record Bubble(int entity, String text, int delay) {}

    public record Say(int entity, String text) {}

    public record Act(int entity, int action) {}

    public record Close(int entity) {}

    public record Catalog(boolean auto, int treasury, int wood, int stone, String project, String queue) {}

    public record Order(int building, BlockPos origin, int rotation) {}

    public record Plan(int command) {}

    static void register() {
        CHANNEL.registerMessage(6, Catalog.class, (m, b) -> {
            b.writeBoolean(m.auto());
            b.writeInt(m.treasury());
            b.writeInt(m.wood());
            b.writeInt(m.stone());
            b.writeUtf(m.project());
            b.writeUtf(m.queue());
        }, b -> new Catalog(b.readBoolean(), b.readInt(), b.readInt(), b.readInt(), b.readUtf(), b.readUtf()),
                (m, c) -> client(c, () -> ClientPlanning.open(m)));
        CHANNEL.registerMessage(7, Order.class, (m, b) -> {
            b.writeVarInt(m.building());
            b.writeBlockPos(m.origin());
            b.writeVarInt(m.rotation());
        }, b -> new Order(b.readVarInt(), b.readBlockPos(), b.readVarInt()),
                (m, c) -> server(c, p -> Planning.order(p, m.building(), m.origin(), m.rotation())));
        CHANNEL.registerMessage(8, Plan.class, (m, b) -> b.writeVarInt(m.command()), b -> new Plan(b.readVarInt()),
                (m, c) -> server(c, p -> Planning.command(p, m.command())));
        CHANNEL.registerMessage(0, Open.class, (m, b) -> {
            b.writeVarInt(m.entity());
            b.writeUtf(m.name());
            b.writeUtf(m.subtitle());
            b.writeInt(m.affinity());
            b.writeVarIntArray(m.actions());
        }, b -> new Open(b.readVarInt(), b.readUtf(), b.readUtf(), b.readInt(), b.readVarIntArray()),
                (m, c) -> client(c, () -> ClientTalk.open(m)));
        CHANNEL.registerMessage(1, Line.class, (m, b) -> {
            b.writeVarInt(m.entity());
            b.writeUtf(m.speaker());
            b.writeUtf(m.text());
            b.writeInt(m.affinity());
        }, b -> new Line(b.readVarInt(), b.readUtf(), b.readUtf(), b.readInt()),
                (m, c) -> client(c, () -> ClientTalk.line(m)));
        CHANNEL.registerMessage(2, Bubble.class, (m, b) -> {
            b.writeVarInt(m.entity());
            b.writeUtf(m.text());
            b.writeVarInt(m.delay());
        }, b -> new Bubble(b.readVarInt(), b.readUtf(), b.readVarInt()),
                (m, c) -> client(c, () -> ClientTalk.bubble(m)));
        CHANNEL.registerMessage(3, Say.class, (m, b) -> {
            b.writeVarInt(m.entity());
            b.writeUtf(m.text(), 256);
        }, b -> new Say(b.readVarInt(), b.readUtf(256)),
                (m, c) -> server(c, p -> Conversations.say(p, m.entity(), m.text())));
        CHANNEL.registerMessage(4, Act.class, (m, b) -> {
            b.writeVarInt(m.entity());
            b.writeVarInt(m.action());
        }, b -> new Act(b.readVarInt(), b.readVarInt()),
                (m, c) -> server(c, p -> Conversations.act(p, m.entity(), m.action())));
        CHANNEL.registerMessage(5, Close.class, (m, b) -> b.writeVarInt(m.entity()),
                b -> new Close(b.readVarInt()),
                (m, c) -> server(c, p -> Conversations.close(p, m.entity())));
    }

    private static void client(Supplier<NetworkEvent.Context> context, Runnable action) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> action.run()));
        context.get().setPacketHandled(true);
    }

    private static void server(Supplier<NetworkEvent.Context> context, java.util.function.Consumer<ServerPlayer> action) {
        context.get().enqueueWork(() -> {
            ServerPlayer player = context.get().getSender();
            if (player != null) action.accept(player);
        });
        context.get().setPacketHandled(true);
    }

    static void send(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static void toServer(Object message) { CHANNEL.sendToServer(message); }
}
