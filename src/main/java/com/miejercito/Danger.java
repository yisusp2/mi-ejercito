package com.miejercito;

import com.miejercito.mundo.atlas.Atlas;
import com.miejercito.mundo.atlas.Politics;
import com.miejercito.mundo.atlas.Settlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * El peligro de cada region, de 1 a 10, hecho criaturas. Se trabaja sobre la aparicion natural del juego: en las tierras
 * tranquilas la mayoria de los intentos se descartan, y en las malas vienen en grupo, mejor armadas y alguna vez algo peor.
 * No toca apariciones de generadores, ordenes ni las criaturas propias del mod.
 */
@Mod.EventBusSubscriber(modid = MiEjercito.ID)
public final class Danger {
    private Danger() {}

    /** Cuantos de cada cien intentos salen adelante segun el peligro. */
    static final int[] CHANCE = {0, 7, 14, 32, 46, 66, 82, 94, 100, 100, 100};

    private record Known(int danger, long until) {}

    private static final Map<Long, Known> KNOWN = new HashMap<>();
    static int denied, allowed, groups, veterans, rare, scourges;

    static void forget() { KNOWN.clear(); }

    /** El peligro de ahora en ese punto, o 0 si aqui no cuenta. Se recuerda un rato por cuadros de 32 bloques. */
    static int at(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return 0;
        WorldAtlas atlas = WorldAtlas.of(level);
        if (atlas == null || !atlas.atlas.ready(pos.getX(), pos.getZ())) return 0;
        boolean high = pos.getY() > 270;
        long key = (long) (pos.getX() >> 5) << 33 | (pos.getZ() >> 5 & 0xffffffffL) << 1 | (high ? 1 : 0), now = level.getGameTime();
        Known known = KNOWN.get(key);
        if (known != null && known.until > now) return known.danger;
        if (KNOWN.size() > 8000) KNOWN.clear();
        Politics p = Realms.politics(level.getServer());
        Atlas.Place at = Realms.aloft(atlas, pos) ? atlas.atlas.atSky(pos.getX(), pos.getZ()) : atlas.atlas.at(pos.getX(), pos.getZ());
        Settlement town = high ? null : atlas.settlementAt(pos.getX(), pos.getZ());
        int danger = Realms.danger(atlas, p, at, town, pos.getX(), pos.getZ());
        KNOWN.put(key, new Known(danger, now + 400));
        return danger;
    }

    private static boolean counts(Mob mob, MobSpawnType type) {
        return (type == MobSpawnType.NATURAL || type == MobSpawnType.CHUNK_GENERATION) && mob.getType().getCategory() == MobCategory.MONSTER
                && !BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace().equals(MiEjercito.ID);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getResult() == Event.Result.DENY || !counts(event.getEntity(), event.getSpawnType())) return;
        ServerLevel level = event.getLevel().getLevel();
        BlockPos pos = BlockPos.containing(event.getX(), event.getY(), event.getZ());
        int danger = at(level, pos);
        if (danger == 0) return;
        WorldAtlas atlas = WorldAtlas.of(level);
        // En las calles no nacen monstruos; en el subsuelo de la ciudad, si
        boolean streets = pos.getY() > 270 ? Realms.aloft(atlas, pos) : pos.getY() > atlas.geography.column(pos.getX(), pos.getZ()).ground() - 8 && atlas.urban(pos.getX(), pos.getZ(), 0);
        if (streets || level.random.nextInt(100) >= CHANCE[danger]) {
            denied++;
            event.setResult(Event.Result.DENY);
        } else allowed++;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onSpawn(MobSpawnEvent.FinalizeSpawn event) {
        if (event.isSpawnCancelled() || !(event.getLevel() instanceof ServerLevel) || !counts(event.getEntity(), event.getSpawnType())) return;
        ServerLevel level = event.getLevel().getLevel();
        Mob mob = event.getEntity();
        int danger = at(level, mob.blockPosition());
        if (danger < 5) return;
        RandomSource r = level.random;
        float roll = r.nextFloat();
        if (danger >= 9 && roll < 0.003F * (danger - 8)) scourge(level, mob);
        else if (danger >= 7 && roll < 0.012F + 0.006F * (danger - 7)) rarity(level, mob, event);
        else if (roll < 0.03F + 0.018F * (danger - 4)) {
            veterans++;
            // Despues de que el juego lo equipe a su manera
            level.getServer().tell(new net.minecraft.server.TickTask(level.getServer().getTickCount() + 1, () -> veteran(mob, danger)));
        }
        if (danger >= 7 && r.nextFloat() < 0.14F + 0.09F * (danger - 7)) pack(level, mob, 1 + r.nextInt(danger >= 9 ? 3 : 2));
    }

    /** Mas de los mismos, sin pasarse de los que caben. */
    private static void pack(ServerLevel level, Mob leader, int n) {
        if (level.getEntitiesOfClass(Monster.class, leader.getBoundingBox().inflate(40), m -> true).size() > 16) return;
        groups++;
        for (int i = 0; i < n; i++) add(level, leader.getType(), leader.blockPosition().offset(level.random.nextInt(7) - 3, 0, level.random.nextInt(7) - 3), leader);
    }

    private static Entity add(ServerLevel level, EntityType<?> type, BlockPos pos, Mob near) {
        if (!(type.create(level) instanceof Mob mob)) return null;
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos at = pos.above(dy);
            mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
            if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP) || !level.noCollision(mob) || level.getMaxLocalRawBrightness(at) > 7) continue;
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.REINFORCEMENT, null, null);
            level.addFreshEntityWithPassengers(mob);
            return mob;
        }
        mob.discard();
        return null;
    }

    private static void wear(Mob mob, ArmorMaterials what, boolean sharp) {
        boolean iron = what == ArmorMaterials.IRON;
        Item[] set = what == ArmorMaterials.DIAMOND ? new Item[] {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.IRON_LEGGINGS, Items.DIAMOND_BOOTS}
                : iron ? new Item[] {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.IRON_BOOTS}
                : new Item[] {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) mob.setItemSlot(slots[i], new ItemStack(set[i]));
        if (mob instanceof Zombie) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(sharp ? Items.DIAMOND_AXE : Items.IRON_SWORD));
    }

    /** Uno poco comun: con armadura, o mas rapido y fuerte que los suyos. */
    private static void veteran(Mob mob, int danger) {
        if (!mob.isAlive()) return;
        if (mob instanceof Zombie || mob instanceof AbstractSkeleton) wear(mob, danger >= 8 ? ArmorMaterials.IRON : ArmorMaterials.CHAIN, false);
        else {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, -1, 0, false, false));
            mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, -1, danger >= 8 ? 1 : 0, false, false));
        }
        raise(mob, Attributes.MAX_HEALTH, 1.25 + 0.05 * danger);
        mob.setHealth(mob.getMaxHealth());
    }

    private static void raise(Mob mob, net.minecraft.world.entity.ai.attributes.Attribute what, double times) {
        AttributeInstance a = mob.getAttribute(what);
        if (a != null) a.setBaseValue(a.getBaseValue() * times);
    }

    /** En su lugar viene algo que no suele verse por ahi. */
    private static void rarity(ServerLevel level, Mob mob, MobSpawnEvent.FinalizeSpawn event) {
        boolean deep = mob.getY() < 40;
        EntityType<?>[] kinds = deep ? new EntityType<?>[] {EntityType.CAVE_SPIDER, EntityType.WITCH, EntityType.SILVERFISH, EntityType.STRAY} : new EntityType<?>[] {EntityType.VINDICATOR, EntityType.WITCH, EntityType.PILLAGER, EntityType.STRAY, EntityType.HUSK};
        if (add(level, kinds[level.random.nextInt(kinds.length)], mob.blockPosition(), mob) == null) return;
        rare++;
        event.setSpawnCancelled(true);
    }

    /** Lo excepcional: un azote con nombre, que no desaparece y deja buen botin. */
    private static void scourge(ServerLevel level, Mob mob) {
        scourges++;
        level.getServer().tell(new net.minecraft.server.TickTask(level.getServer().getTickCount() + 1, () -> {
            if (!mob.isAlive()) return;
            WorldAtlas atlas = WorldAtlas.of(level);
            Atlas.Place at = atlas.atlas.at(mob.getBlockX(), mob.getBlockZ());
            String land = at.regionOrNull() == null ? "las Sombras" : at.regionOrNull().name;
            if (mob instanceof Zombie || mob instanceof AbstractSkeleton) wear(mob, ArmorMaterials.DIAMOND, true);
            for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.3F);
            raise(mob, Attributes.MAX_HEALTH, 4);
            raise(mob, Attributes.ATTACK_DAMAGE, 1.9);
            raise(mob, Attributes.FOLLOW_RANGE, 1.6);
            mob.setHealth(mob.getMaxHealth());
            mob.setCustomName(Component.literal("Azote de " + land).withStyle(net.minecraft.ChatFormatting.DARK_RED));
            mob.setPersistenceRequired();
        }));
    }
}
