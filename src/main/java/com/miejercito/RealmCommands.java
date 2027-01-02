package com.miejercito;

import com.miejercito.mundo.atlas.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Las ordenes de /reino que cuentan como va el mundo: el lugar, las ciudades cercanas, los reinos y las noticias. */
final class RealmCommands {
    private RealmCommands() {}

    @Nullable
    private static WorldAtlas atlas(ServerPlayer player) {
        WorldAtlas atlas = player.level().dimension() == Level.OVERWORLD ? WorldAtlas.of(player.serverLevel()) : null;
        if (atlas == null) Diplomacy.say(player, "Aquí no hay reinos del atlas: solo los tienen los mundos creados desde la versión 8.0, y en la superficie.");
        return atlas;
    }

    static int place(ServerPlayer player) {
        WorldAtlas atlas = atlas(player);
        if (atlas == null) return 0;
        List<String> lines = Realms.zone(atlas, Realms.politics(player.server), player.level(), player.blockPosition()).lines();
        for (int i = 0; i + 1 < lines.size(); i += 2) {
            MutableComponent value = lines.get(i).equals("Bioma") ? Component.translatable(lines.get(i + 1)) : Component.literal(lines.get(i + 1));
            player.sendSystemMessage(Component.literal(lines.get(i) + ": ").withStyle(ChatFormatting.GOLD).append(value.withStyle(ChatFormatting.WHITE)));
        }
        return 1;
    }

    private static void line(ServerPlayer player, WorldAtlas atlas, Settlement s) {
        int y = s.sky ? s.y + 2 : atlas.geography.column(s.x, s.z).top() + 2;
        MutableComponent text = Component.literal(s.name).withStyle(ChatFormatting.GOLD).append(Component.literal(", " + s.describe().toLowerCase() + ", a "
                + (int) Math.hypot(s.x - player.getX(), s.z - player.getZ()) + " bloques (" + s.x + ", " + s.z + ") ").withStyle(ChatFormatting.WHITE));
        if (player.hasPermissions(2)) text.append(KingdomCommands.button("ir", "/tp @s " + s.x + " " + y + " " + s.z));
        player.sendSystemMessage(text);
    }

    static int cities(ServerPlayer player) {
        WorldAtlas atlas = atlas(player);
        if (atlas == null) return 0;
        Comparator<Settlement> near = Comparator.comparingDouble(s -> Math.hypot(s.x - player.getX(), s.z - player.getZ()));
        List<Settlement> all = new ArrayList<>(atlas.atlas.continentAt(player.getBlockX(), player.getBlockZ()).settlements);
        all.removeIf(s -> s.parent >= 0 || s.realm < 0);
        all.sort(near);
        all.stream().limit(6).forEach(s -> line(player, atlas, s));
        all.stream().filter(s -> s.extent >= 1400).limit(2).forEach(s -> line(player, atlas, s));
        // El cielo mas proximo
        int ci = (int) Math.round(player.getX() / atlas.atlas.land.cell()), cj = (int) Math.round(player.getZ() / atlas.atlas.land.cell());
        List<Settlement> sky = new ArrayList<>();
        for (int i = ci - 1; i <= ci + 1; i++) for (int j = cj - 1; j <= cj + 1; j++) {
            Continent h = atlas.atlas.heaven(i, j);
            if (h != null) for (Realm r : h.realms) sky.add(h.settlements.get(r.capital));
        }
        sky.stream().min(near).ifPresent(s -> {
            line(player, atlas, s);
            if (s.gate != null) Diplomacy.say(player, "  Su paso a la tierra está en " + s.gate.name + " (" + s.gate.x + ", " + s.gate.z + ").");
        });
        return 1;
    }

    static int realms(ServerPlayer player) {
        WorldAtlas atlas = atlas(player);
        if (atlas == null) return 0;
        Politics p = Realms.politics(player.server);
        Continent c = Realms.aloft(atlas, player.blockPosition()) ? atlas.atlas.sky(player.getBlockX(), player.getBlockZ()) : atlas.atlas.continentAt(player.getBlockX(), player.getBlockZ());
        player.sendSystemMessage(Component.literal(c.name + ": " + c.realms.size() + " reinos, " + c.width + " x " + c.depth + " bloques").withStyle(ChatFormatting.GOLD));
        for (Realm r : c.realms) {
            player.sendSystemMessage(Component.literal("• " + r.name).withStyle(s -> s.withColor(r.color)).append(Component.literal(" (" + r.size.label.toLowerCase() + ", "
                    + Peoples.describe(r.percent, 2) + "): " + Realms.standing(p, r.key())).withStyle(ChatFormatting.WHITE)));
        }
        return c.realms.size();
    }

    static int news(ServerPlayer player) {
        WorldAtlas atlas = atlas(player);
        if (atlas == null) return 0;
        Politics p = Realms.politics(player.server);
        List<Politics.News> all = p.news;
        if (all.isEmpty()) Diplomacy.say(player, "No hay noticias todavía.");
        for (Politics.News n : all.subList(Math.max(0, all.size() - 14), all.size())) Diplomacy.say(player, "Día " + n.day() + ": " + n.text());
        for (Politics.War w : p.wars) Diplomacy.say(player, "Guerra: " + p.name(w.attacker) + " contra " + p.name(w.defender) + " por " + w.cause + " (" + w.battles + " batallas).");
        return 1;
    }
}
