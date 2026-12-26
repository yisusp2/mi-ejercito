package com.miejercito;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public enum Squad {
    NONE("ninguno", ChatFormatting.WHITE), INFANTRY("infanteria", ChatFormatting.RED),
    CAVALRY("caballeria", ChatFormatting.YELLOW), ARCHERS("arqueros", ChatFormatting.GREEN),
    ARTILLERY("artilleros", ChatFormatting.GRAY), MAGES("magos", ChatFormatting.LIGHT_PURPLE);

    public final String key;
    public final ChatFormatting color;

    Squad(String key, ChatFormatting color) {
        this.key = key;
        this.color = color;
    }

    public static Squad byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }

    public Component displayName() {
        return Component.translatable("escuadron.miejercito." + key).withStyle(color);
    }
}
