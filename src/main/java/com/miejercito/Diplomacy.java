package com.miejercito;

import com.miejercito.reino.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.UUID;

/** Comercio, alianzas y guerras con los reinos del mundo. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Diplomacy {
    private Diplomacy() {}

    static String stance(Kingdom.Stance stance) {
        return switch (stance) {
            case PEACE -> "paz";
            case TRADE -> "pacto comercial";
            case ALLIANCE -> "alianza";
            case WAR -> "GUERRA";
        };
    }

    static void act(Player player, Kingdom k, NationData.Nation other, String action) {
        Kingdom.Relation r = k.relation(other.id);
        boolean war = r.stance == Kingdom.Stance.WAR;
        String ruler = other.rulerName.isEmpty() ? "La corona de " + other.name : other.rulerName;
        switch (action) {
            case "regalo" -> {
                if (k.treasury < 50) KingdomCommands.say(player, "Necesitas 50 monedas en el tesoro");
                else {
                    k.treasury -= 50;
                    r.score = Math.min(100, r.score + 10);
                    KingdomCommands.say(player, ruler + " agradece el regalo (relación " + r.score + ")");
                }
            }
            case "comercio", "alianza" -> {
                int needed = action.equals("comercio") ? 20 : 60;
                if (war || r.score < needed) {
                    KingdomCommands.say(player, "Se necesita paz y relación " + needed + " (ahora " + r.score + ")");
                } else {
                    r.stance = action.equals("comercio") ? Kingdom.Stance.TRADE : Kingdom.Stance.ALLIANCE;
                    KingdomCommands.say(player, ruler + " acepta: " + stance(r.stance) + " con " + other.name);
                }
            }
            case "guerra" -> {
                if (war) return;
                declare(player, k, other);
            }
            case "paz" -> {
                if (!war || k.treasury < 200) KingdomCommands.say(player, "La paz cuesta 200 monedas");
                else {
                    k.treasury -= 200;
                    r.stance = Kingdom.Stance.PEACE;
                    r.score = -20;
                    dismissRaiders((ServerLevel) player.level(), k, other.id);
                    KingdomCommands.say(player, "Paz firmada con " + other.name);
                }
            }
            default -> { }
        }
        Realm.get(player.getServer()).setDirty();
    }

    /** Empieza la guerra; los aliados envian refuerzos. */
    private static void declare(Player player, Kingdom k, NationData.Nation enemy) {
        Kingdom.Relation r = k.relation(enemy.id);
        r.stance = Kingdom.Stance.WAR;
        r.score = -100;
        KingdomCommands.say(player, "¡Guerra con " + enemy.name + "! Sus soldados te atacarán, y cada día "
                + "enviarán tropas contra tu capital.");
        ServerLevel level = player.getServer().overworld();
        for (NationData.Nation ally : NationData.get(player.getServer()).list()) {
            Kingdom.Relation other = k.relations.get(ally.id);
            if (other == null || other.stance != Kingdom.Stance.ALLIANCE || !level.isLoaded(k.capital)) continue;
            for (int i = 0; i < 3; i++) {
                SoldierEntity soldier = soldier(level, k.capital.offset(i - 1, 1, 2));
                if (soldier == null) continue;
                soldier.setOwner(player);
                soldier.free(k.capital);
                level.addFreshEntity(soldier);
            }
            KingdomCommands.say(player, "Tu aliado " + ally.name + " te envía tres soldados a la capital.");
        }
    }

    @Nullable
    private static SoldierEntity soldier(ServerLevel level, BlockPos pos) {
        SoldierEntity soldier = MiEjercito.SOLDIER.get().create(level);
        if (soldier == null) return null;
        soldier.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        soldier.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModContent.SWORD.get()));
        soldier.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModContent.CHESTPLATE.get()));
        return soldier;
    }

    private static void dismissRaiders(ServerLevel level, Kingdom k, UUID nation) {
        level.getEntitiesOfClass(SoldierEntity.class, new AABB(k.capital).inflate(128.0D),
                        s -> s.isRaider() && s.isOwnedBy(nation))
                .forEach(SoldierEntity::discard);
    }

    /** Un grupo enemigo aparece a unos 32 bloques de la capital, si esa zona esta cargada. */
    static boolean raid(ServerLevel level, Kingdom k, UUID nation, int size) {
        if (!level.isLoaded(k.capital)) return false;
        double angle = level.random.nextDouble() * Math.PI * 2;
        int x = k.capital.getX() + (int) (Math.cos(angle) * 32);
        int z = k.capital.getZ() + (int) (Math.sin(angle) * 32);
        if (!level.isLoaded(new BlockPos(x, k.capital.getY(), z))) return false;
        for (int i = 0; i < size; i++) {
            int px = x + i % 3, pz = z + i / 3;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
            SoldierEntity raider = soldier(level, new BlockPos(px, y, pz));
            if (raider == null) return false;
            raider.makeRaider(nation, k.capital);
            level.addFreshEntity(raider);
        }
        return true;
    }

    // ---------- Quien es enemigo de quien ----------

    /** El reino jugador de ese monarca esta en guerra con ese reino del mundo. */
    private static boolean atWar(Realm realm, @Nullable UUID monarch, UUID nation) {
        Kingdom k = realm.of(monarch);
        Kingdom.Relation r = k == null ? null : k.relations.get(nation);
        return r != null && r.stance == Kingdom.Stance.WAR;
    }

    static boolean hostile(SoldierEntity soldier, LivingEntity other) {
        if (soldier.isRaider() || soldier.level().isClientSide) return false;
        Realm realm = Realm.get(soldier.level().getServer());
        UUID nation = soldier.nation();
        if (nation != null) {
            if (other instanceof Player player) return atWar(realm, player.getUUID(), nation);
            return other instanceof SoldierEntity s && s.nation() == null && !s.isRaider()
                    && atWar(realm, s.owner(), nation);
        }
        return other instanceof SoldierEntity s && s.nation() != null && atWar(realm, soldier.owner(), s.nation());
    }

    /** Atacar a la gente de un reino empeora las relaciones y alerta a su guardia. */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        UUID nationId = event.getEntity() instanceof SoldierEntity s ? s.nation()
                : event.getEntity() instanceof CitizenEntity c ? c.getRealmId() : null;
        NationData.Nation nation = NationData.get(player.server).byId(nationId);
        if (nation == null) return;
        Kingdom k = Realm.get(player.server).of(player.getUUID());
        if (k != null && k.relation(nation.id).stance != Kingdom.Stance.WAR) {
            Kingdom.Relation r = k.relation(nation.id);
            r.score = Math.max(-100, r.score - 8);
            if (r.stance != Kingdom.Stance.PEACE) {
                r.stance = Kingdom.Stance.PEACE;
                KingdomCommands.say(player, nation.name + " rompe sus pactos contigo.");
            }
            if (r.score <= -50) declare(player, k, nation);
            Realm.get(player.server).setDirty();
        }
        player.level().getEntitiesOfClass(SoldierEntity.class, player.getBoundingBox().inflate(20.0D),
                        g -> nation.id.equals(g.nation()) && g.getTarget() == null)
                .forEach(g -> g.setTarget(player));
    }
}
