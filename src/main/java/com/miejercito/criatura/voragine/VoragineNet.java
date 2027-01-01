package com.miejercito.criatura.voragine;

import com.miejercito.MiEjercito;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/** El camino, en trozos: diez veces por segundo viaja solo lo que ha cambiado, normalmente uno o dos puntos. */
public final class VoragineNet {
    private VoragineNet() {}

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(MiEjercito.ID, "gran_voragine"), () -> "1", "1"::equals, "1"::equals);
    /** Bytes enviados, para medirlo en las pruebas. */
    static long sent;
    /** Copia de lo que se envia, para las pruebas. */
    @javax.annotation.Nullable
    static java.util.function.Consumer<byte[]> tap;

    public record Step(int id, byte[] data) {}

    static void register() {
        CHANNEL.registerMessage(0, Step.class, (m, b) -> {
            b.writeVarInt(m.id());
            b.writeByteArray(m.data());
        }, b -> new Step(b.readVarInt(), b.readByteArray()), (m, c) -> {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.miejercito.client.VoragineView.step(m)));
            c.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void step(GranVoragine v) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer(64));
        v.track().write(b, false);
        v.track().sent();
        byte[] data = new byte[b.readableBytes()];
        b.readBytes(data);
        b.release();
        sent += data.length;
        if (tap != null) tap.accept(data);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> v), new Step(v.getId(), data));
    }

    /** Lo aplica el cliente. */
    public static void apply(Level level, Step m) { if (level != null && level.getEntity(m.id()) instanceof GranVoragine v) v.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(m.data()))); }
}
