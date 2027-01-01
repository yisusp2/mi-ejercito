package com.miejercito;

import com.miejercito.client.ClientTalk;
import com.miejercito.voz.Voice;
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
            new ResourceLocation(MiEjercito.ID, "red"), () -> "2", "2"::equals, "2"::equals);

    /** Abre (o actualiza) la ventana. */
    public record Open(int entity, String name, String subtitle, int affinity, int[] actions) {}

    public record Line(int entity, String speaker, String text, int affinity) {}

    /**
     * Algo que se dice en alto.
     *
     * @param delay  ticks que espera; @param ticks lo que tarda en decirlo
     * @param target a quien mira mientras, o -1
     * @param direct si se lo dice al jugador que lo recibe (o a otro jugador) y no a un vecino
     * @param voice  con que voz, o null si solo es un aviso escrito
     */
    public record Bubble(int entity, String text, int delay, int ticks, int target, int mood, int tone, boolean direct, @javax.annotation.Nullable Voice voice) {
        Bubble(int entity, String text) { this(entity, text, 0, 60 + text.length(), -1, 0, 0, false, null); }
    }

    /** Calla a media frase. */
    public record Hush(int entity) {}

    /** Frases que se le ofrecen al jugador. */
    public record Options(int entity, String[] labels) {}

    /** La que elige. */
    public record Choose(int entity, int index) {}

    public record Say(int entity, String text) {}

    public record Act(int entity, int action) {}

    public record Close(int entity) {}

    static void register() {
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
            b.writeVarInt(m.ticks());
            b.writeInt(m.target());
            b.writeByte(m.mood());
            b.writeByte(m.tone());
            b.writeBoolean(m.direct());
            b.writeBoolean(m.voice() != null);
            if (m.voice() != null) {
                Voice v = m.voice();
                b.writeByte(v.bank());
                for (float f : new float[] {v.pitch(), v.throat(), v.speed(), v.range(), v.breath(), v.age(), v.loud()}) b.writeFloat(f);
            }
        }, b -> new Bubble(b.readVarInt(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readInt(), b.readByte(), b.readByte(), b.readBoolean(),
                b.readBoolean() ? new Voice(b.readByte(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()) : null),
                (m, c) -> client(c, () -> ClientTalk.bubble(m)));
        CHANNEL.registerMessage(6, Hush.class, (m, b) -> b.writeVarInt(m.entity()), b -> new Hush(b.readVarInt()),
                (m, c) -> client(c, () -> ClientTalk.hush(m)));
        CHANNEL.registerMessage(7, Options.class, (m, b) -> {
            b.writeVarInt(m.entity());
            b.writeVarInt(m.labels().length);
            for (String label : m.labels()) b.writeUtf(label);
        }, b -> {
            int entity = b.readVarInt();
            String[] labels = new String[Math.min(16, b.readVarInt())];
            for (int i = 0; i < labels.length; i++) labels[i] = b.readUtf();
            return new Options(entity, labels);
        }, (m, c) -> client(c, () -> ClientTalk.options(m)));
        CHANNEL.registerMessage(8, Choose.class, (m, b) -> {
            b.writeVarInt(m.entity());
            b.writeVarInt(m.index());
        }, b -> new Choose(b.readVarInt(), b.readVarInt()),
                (m, c) -> server(c, p -> Conversations.choose(p, m.entity(), m.index())));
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
