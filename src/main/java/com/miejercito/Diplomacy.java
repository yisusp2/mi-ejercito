package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

final class Diplomacy {
    private Diplomacy() {}

    static void act(Player player, Kingdom k, Foreign other, String action) {
        Kingdom.Relation r = k.relations[other.ordinal()];
        boolean war = r.stance == Kingdom.Stance.WAR;
        switch (action) {
            case "regalo" -> {
                if (k.treasury < 50) KingdomCommands.say(player, "Necesitas 50 monedas");
                else {
                    k.treasury -= 50;
                    r.score = Math.min(100, r.score + 10);
                    KingdomCommands.say(player, other.ruler + " agradece el regalo (" + r.score + ")");
                }
            }
            case "comercio", "alianza" -> {
                int needed = action.equals("comercio") ? 20 : 60;
                if (war || r.score < needed) {
                    KingdomCommands.say(player, "Se necesita paz y relación " + needed);
                } else {
                    r.stance = action.equals("comercio") ? Kingdom.Stance.TRADE : Kingdom.Stance.ALLIANCE;
                    KingdomCommands.say(player, other.label + " acepta");
                }
            }
            case "guerra" -> {
                r.stance = Kingdom.Stance.WAR;
                r.score = -100;
                KingdomCommands.say(player, "¡Guerra con " + other.label + "! Sus tropas atacarán tu capital cada día.");
            }
            case "paz" -> {
                if (!war || k.treasury < 200) KingdomCommands.say(player, "La paz cuesta 200 monedas");
                else {
                    k.treasury -= 200;
                    r.stance = Kingdom.Stance.PEACE;
                    r.score = -20;
                    dismissRaiders((ServerLevel) player.level(), k, other);
                    KingdomCommands.say(player, "Paz firmada con " + other.label);
                }
            }
            default -> { }
        }
    }

    private static void dismissRaiders(ServerLevel level, Kingdom k, Foreign other) {
        level.getEntitiesOfClass(SoldierEntity.class, new AABB(k.capital).inflate(128.0D),
                        s -> s.isRaider() && s.isOwnedBy(other.id))
                .forEach(SoldierEntity::discard);
    }

    /** Un grupo enemigo aparece a unos 32 bloques de la capital, si esa zona esta cargada. */
    static boolean raid(ServerLevel level, Kingdom k, Foreign other, int size) {
        if (!level.isLoaded(k.capital)) return false;
        double angle = level.random.nextDouble() * Math.PI * 2;
        int x = k.capital.getX() + (int) (Math.cos(angle) * 32);
        int z = k.capital.getZ() + (int) (Math.sin(angle) * 32);
        if (!level.isLoaded(new BlockPos(x, k.capital.getY(), z))) return false;
        for (int i = 0; i < size; i++) {
            SoldierEntity raider = MiEjercito.SOLDIER.get().create(level);
            if (raider == null) return false;
            int px = x + i % 3, pz = z + i / 3;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
            raider.moveTo(px + 0.5D, y, pz + 0.5D, 0.0F, 0.0F);
            raider.makeRaider(other.id, k.capital);
            raider.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            raider.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
            level.addFreshEntity(raider);
        }
        return true;
    }
}
