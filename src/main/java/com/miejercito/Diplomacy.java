package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Comercio, alianzas y guerras de cada jugador con los reinos del mundo. */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Diplomacy {
    private Diplomacy() {}

    static final int GIFT = 8, PEACE_PRICE = 32;

    static String stance(Embassy.Stance stance) {
        return switch (stance) {
            case PEACE -> "paz";
            case TRADE -> "pacto comercial";
            case ALLIANCE -> "alianza";
            case WAR -> "GUERRA";
        };
    }

    static void act(ServerPlayer player, NationData.Nation other, String action) {
        Embassy.Relation r = Embassy.get(player.server).of(player.getUUID()).relation(other.id);
        boolean war = r.stance == Embassy.Stance.WAR;
        String ruler = other.rulerName.isEmpty() ? "La corona de " + other.name : other.rulerName;
        switch (action) {
            case "regalo" -> {
                // Se entrega el material valioso de la mano secundaria o, si no, esmeraldas de la mochila
                ItemStack held = player.getOffhandItem();
                int value = Wealth.value(held);
                if (value >= GIFT) {
                    if (!player.getAbilities().instabuild) held.setCount(0);
                } else if (Wealth.pay(player, GIFT)) {
                    value = GIFT;
                } else {
                    say(player, "Un obsequio digno vale " + GIFT + " esmeraldas (o su valor en oro, hierro, diamante...)");
                    return;
                }
                r.score = Math.min(100, r.score + Math.min(30, value * 10 / GIFT));
                say(player, ruler + " agradece el obsequio (relación " + r.score + ")");
            }
            case "comercio", "alianza" -> {
                int needed = action.equals("comercio") ? 20 : 60;
                if (war || r.score < needed) {
                    say(player, "Se necesita paz y relación " + needed + " (ahora " + r.score + ")");
                } else {
                    r.stance = action.equals("comercio") ? Embassy.Stance.TRADE : Embassy.Stance.ALLIANCE;
                    say(player, ruler + " acepta: " + stance(r.stance) + " con " + other.name);
                    if (r.stance == Embassy.Stance.ALLIANCE) news(player, other, "alianza");
                }
            }
            case "guerra" -> {
                if (!war) declare(player, other);
            }
            case "paz" -> {
                if (!war) say(player, "No estáis en guerra");
                else if (!Wealth.pay(player, PEACE_PRICE)) say(player, "La paz cuesta " + PEACE_PRICE + " esmeraldas");
                else {
                    r.stance = Embassy.Stance.PEACE;
                    r.score = -20;
                    dismissRaiders(player, other.id);
                    say(player, "Paz firmada con " + other.name);
                    news(player, other, "paz");
                }
            }
            default -> { }
        }
    }

    /** Los subditos de ese reino hablaran de ello. */
    private static void news(ServerPlayer player, NationData.Nation nation, String kind) {
        var server = player.server;
        com.miejercito.reino.Chronicle chronicle = com.miejercito.reino.Chronicle.get(server);
        com.miejercito.reino.Census census = com.miejercito.reino.Census.get(server);
        long today = com.miejercito.reino.Census.today(server);
        chronicle.happened(census, kind, today, nation.id, player.getGameProfile().getName(), chronicle.woman(player.getUUID()), "", player.getUUID(), null);
        chronicle.spread(census, today, new java.util.Random());
    }

    static void say(Player player, String text) { player.sendSystemMessage(net.minecraft.network.chat.Component.literal(text)); }

    /** Empieza la guerra; los aliados envian refuerzos. */
    private static void declare(ServerPlayer player, NationData.Nation enemy) {
        Embassy.Envoy envoy = Embassy.get(player.server).of(player.getUUID());
        Embassy.Relation r = envoy.relation(enemy.id);
        r.stance = Embassy.Stance.WAR;
        r.score = -100;
        news(player, enemy, "guerra");
        say(player, "¡Guerra con " + enemy.name + "! Sus soldados te atacarán y cada día enviarán tropas contra ti.");
        ServerLevel level = player.serverLevel();
        for (NationData.Nation ally : NationData.get(player.server).list()) {
            if (envoy.relation(ally.id).stance != Embassy.Stance.ALLIANCE) continue;
            for (int i = 0; i < 3; i++) {
                SoldierEntity soldier = soldier(level, player.blockPosition().offset(i - 1, 0, 2));
                if (soldier == null) continue;
                soldier.setOwner(player);
                soldier.follow();
                level.addFreshEntity(soldier);
            }
            say(player, "Tu aliado " + ally.name + " te envía tres soldados.");
        }
    }

    private static SoldierEntity soldier(ServerLevel level, BlockPos pos) {
        SoldierEntity soldier = MiEjercito.SOLDIER.get().create(level);
        if (soldier == null) return null;
        soldier.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, 0.0F, 0.0F);
        Population.arm(soldier);
        return soldier;
    }

    private static void dismissRaiders(ServerPlayer player, UUID nation) {
        player.serverLevel().getEntitiesOfClass(SoldierEntity.class,
                        new AABB(player.blockPosition()).inflate(128.0D), s -> s.isRaider() && s.isOwnedBy(nation))
                .forEach(SoldierEntity::discard);
    }

    /** Un grupo enemigo aparece a unos 32 bloques del jugador. */
    static boolean raid(ServerPlayer player, UUID nation, int size) {
        ServerLevel level = player.serverLevel();
        BlockPos target = player.blockPosition();
        double angle = level.random.nextDouble() * Math.PI * 2;
        int x = target.getX() + (int) (Math.cos(angle) * 32);
        int z = target.getZ() + (int) (Math.sin(angle) * 32);
        if (!level.isLoaded(new BlockPos(x, target.getY(), z))) return false;
        for (int i = 0; i < size; i++) {
            int px = x + i % 3, pz = z + i / 3;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
            SoldierEntity raider = soldier(level, new BlockPos(px, y, pz));
            if (raider == null) return false;
            raider.makeRaider(nation, target);
            level.addFreshEntity(raider);
        }
        return true;
    }

    /** Una vez al dia: envios de socios y aliados, y ataques de los enemigos. */
    static void newDay(ServerPlayer player, Embassy.Envoy envoy) {
        NationData nations = NationData.get(player.server);
        envoy.relations.forEach((id, r) -> {
            NationData.Nation other = nations.byId(id);
            if (other == null) return;
            switch (r.stance) {
                case TRADE -> {
                    Wealth.give(player, Items.EMERALD, 3);
                    say(player, "Llega una caravana de " + other.name + ": 3 esmeraldas.");
                }
                case ALLIANCE -> {
                    Wealth.give(player, Items.EMERALD, 5);
                    Wealth.give(player, Items.GOLD_INGOT, 2);
                    Wealth.give(player, Items.IRON_INGOT, 4);
                    say(player, "Tu aliado " + other.name + " te envía esmeraldas, oro y hierro.");
                }
                case WAR -> {
                    if (player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD
                            && raid(player, id, 3 + player.getRandom().nextInt(3))) {
                        say(player, "¡Tropas de " + other.name + " vienen a por ti!");
                    }
                }
                default -> r.score = Math.max(-100, Math.min(100, r.score + player.getRandom().nextInt(7) - 3));
            }
        });
    }

    // ---------- Quien es enemigo de quien ----------

    static boolean hostile(SoldierEntity soldier, LivingEntity other) {
        if (soldier.isRaider() || soldier.level().isClientSide) return false;
        Embassy embassy = Embassy.get(soldier.level().getServer());
        UUID nation = soldier.nation();
        if (nation != null) {
            if (other instanceof Player player) return embassy.stance(player.getUUID(), nation) == Embassy.Stance.WAR;
            // Dos reinos en guerra entre ellos
            if (other instanceof SoldierEntity s && s.nation() != null) return !s.isRaider() && Realms.atWar(nation, s.nation());
            return other instanceof SoldierEntity s && s.nation() == null && !s.isRaider()
                    && embassy.stance(s.owner(), nation) == Embassy.Stance.WAR;
        }
        return other instanceof SoldierEntity s && s.nation() != null
                && embassy.stance(soldier.owner(), s.nation()) == Embassy.Stance.WAR;
    }

    /** Atacar a la gente de un reino empeora las relaciones y alerta a su guardia. */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        UUID nationId = event.getEntity() instanceof SoldierEntity s ? s.nation()
                : event.getEntity() instanceof CitizenEntity c ? c.getRealmId() : null;
        NationData.Nation nation = NationData.get(player.server).byId(nationId);
        if (nation == null) return;
        Embassy.Relation r = Embassy.get(player.server).of(player.getUUID()).relation(nation.id);
        if (r.stance != Embassy.Stance.WAR) {
            r.score = Math.max(-100, r.score - 8);
            if (r.stance != Embassy.Stance.PEACE) {
                r.stance = Embassy.Stance.PEACE;
                say(player, nation.name + " rompe sus pactos contigo.");
            }
            if (r.score <= -50) declare(player, nation);
        }
        player.level().getEntitiesOfClass(SoldierEntity.class, player.getBoundingBox().inflate(20.0D),
                        g -> nation.id.equals(g.nation()) && g.getTarget() == null)
                .forEach(g -> g.setTarget(player));
    }
}
