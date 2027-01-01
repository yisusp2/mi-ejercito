package com.miejercito.criatura.dragon;

import com.miejercito.MiEjercito;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Lo que pide el jinete. El servidor comprueba siempre que de verdad lleva ese dragon. */
public final class DragonNet {
    private DragonNet() {}

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(MiEjercito.ID, "dragon"), () -> "1", "1"::equals, "1"::equals);

    /** Usar (o soltar) una habilidad; -1 es el mordisco. */
    public record Use(int power, boolean pressed) {}

    /** Quiere despegar, o acaba de posarse. */
    public record Flight(boolean up) {}

    static void register() {
        CHANNEL.registerMessage(0, Use.class, (m, b) -> {
            b.writeByte(m.power());
            b.writeBoolean(m.pressed());
        }, b -> new Use(b.readByte(), b.readBoolean()), (m, c) -> handle(c, m, (d, u) -> {
            if (u.power() == -1) {
                if (u.pressed() && d.getAct().idle()) d.play(DragonAct.BITE);
            } else if (u.power() >= 0 && u.power() < Power.values().length) {
                if (u.pressed()) d.use(Power.values()[u.power()]);
                else if (u.power() == Power.BREATH.ordinal()) d.stopBreath();
            }
        }));
        CHANNEL.registerMessage(1, Flight.class, (m, b) -> b.writeBoolean(m.up()), b -> new Flight(b.readBoolean()), (m, c) -> handle(c, m, (d, f) -> {
            if (f.up()) {
                // Si ya va por el aire (se ha tirado de un risco), no hace falta agacharse
                if (!d.onGround() && d.clearance(4) > 2.5 && !d.isFlying()) d.setFlying(true);
                else d.takeOff();
            } else if (d.isFlying()) {
                d.setFlying(false);
                if (d.getAct().idle()) d.play(DragonAct.LAND);
            }
        }));
    }

    private static <T> void handle(Supplier<NetworkEvent.Context> context, T message, BiConsumer<DragonSombrio, T> action) {
        context.get().enqueueWork(() -> {
            ServerPlayer player = context.get().getSender();
            if (player != null && player.getVehicle() instanceof DragonSombrio d && d.getControllingPassenger() == player) action.accept(d, message);
        });
        context.get().setPacketHandled(true);
    }

    public static void toServer(Object message) { CHANNEL.sendToServer(message); }
}
