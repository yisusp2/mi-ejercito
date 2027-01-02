package com.miejercito;

import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.atlas.*;
import com.miejercito.mundo.urbe.District;
import com.miejercito.mundo.urbe.Town;
import com.miejercito.mundo.urbe.Weave;
import com.miejercito.mundo.urbe.Works;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/**
 * La guerra vista de cerca. Solo hay tropas donde hay alguien para verlas: escaramuzas en el frente, patrullas en las
 * fronteras, campamentos y casas castigadas. Lo que pasa en una batalla presenciada cuenta para la guerra de verdad.
 */
final class Fronts {
    private Fronts() {}

    /** Tope de soldados de campania cerca de un jugador. */
    private static final int MOST = 22;

    private static final class Clash {
        final List<SoldierEntity> one = new ArrayList<>(), two = new ArrayList<>();
        final String a, b;
        final int war;
        final BlockPos at;
        final long born;
        boolean over;

        Clash(String a, String b, int war, BlockPos at, long born) {
            this.a = a;
            this.b = b;
            this.war = war;
            this.at = at;
            this.born = born;
        }

        int alive(List<SoldierEntity> side) { return (int) side.stream().filter(s -> s.isAlive() && !s.isRemoved()).count(); }
    }

    private static final List<Clash> CLASHES = new ArrayList<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    static void forget() {
        CLASHES.clear();
        NEXT.clear();
    }

    static void tick(ServerLevel level, WorldAtlas atlas, Politics p) {
        long now = level.getGameTime();
        for (Iterator<Clash> it = CLASHES.iterator(); it.hasNext(); ) if (settle(level, p, it.next(), now)) it.remove();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || NEXT.getOrDefault(player.getUUID(), now + 200) > now) {
                NEXT.putIfAbsent(player.getUUID(), now + 200);
                continue;
            }
            NEXT.put(player.getUUID(), now + 300 + level.random.nextInt(300));
            BlockPos pos = player.blockPosition();
            if (pos.getY() > 270 || !atlas.atlas.ready(pos.getX(), pos.getZ())) continue;
            Atlas.Place at = atlas.atlas.at(pos.getX(), pos.getZ());
            if (at.domain() < 0) continue;
            int strife = p.strife(at.continent(), at.domain());
            if (strife >= 2) {
                if (strife == 3) {
                    camp(level, atlas, p, at, pos);
                    ruin(level, atlas, p, at, pos);
                }
                if (level.random.nextInt(strife == 3 ? 3 : 7) == 0 && skirmish(level, atlas, p, at, player, strife)) NEXT.put(player.getUUID(), now + 3600 + level.random.nextInt(2400));
            } else if (at.domainOrNull().border && level.random.nextInt(22) == 0) patrol(level, atlas, p, at, pos);
        }
    }

    // ---------- Tropas ----------

    private static int troops(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(SoldierEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(110, 60, 110), s -> s.getTags().contains("campania")).size();
    }

    /** Un sitio llano, cargado y fuera de las calles a esa distancia. */
    private static BlockPos field(ServerLevel level, WorldAtlas atlas, BlockPos from, int near, int far, int half, int steep) {
        RandomSource random = level.random;
        for (int n = 0; n < 14; n++) {
            double a = random.nextDouble() * Math.PI * 2, d = near + random.nextDouble() * (far - near);
            int x = from.getX() + (int) (Math.cos(a) * d), z = from.getZ() + (int) (Math.sin(a) * d);
            if (!level.hasChunksAt(x - half - 2, z - half - 2, x + half + 2, z + half + 2) || atlas.urban(x, z, half)) continue;
            int low = 9999, high = -9999;
            boolean dry = true;
            for (int i = -1; i <= 1 && dry; i++) for (int j = -1; j <= 1 && dry; j++) {
                int px = x + i * half, pz = z + j * half, y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
                dry = level.getFluidState(new BlockPos(px, y - 1, pz)).isEmpty();
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
            if (!dry || high - low > steep || Math.abs(low - atlas.geography.column(x, z).ground()) > 24) continue;
            return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        }
        return null;
    }

    private static CompoundTag colors(WorldAtlas atlas, String realm, BlockPos home) {
        Realm r = atlas.atlas.realm(realm);
        Continent c = atlas.atlas.continent(r.ci, r.cj);
        CompoundTag info = atlas.origin(c.settlements.get(r.capital));
        info.putLong("Home", home.asLong());
        return info;
    }

    private static SoldierEntity soldier(ServerLevel level, WorldAtlas atlas, String realm, BlockPos at, BlockPos home, int n) {
        SoldierEntity s = MiEjercito.SOLDIER.get().create(level);
        if (s == null) return null;
        int x = at.getX() + n % 4 * 2 - 3, z = at.getZ() + n / 4 * 2, y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        s.moveTo(x + 0.5, y, z + 0.5, level.random.nextFloat() * 360, 0);
        Realms.discover(level.getServer(), colors(atlas, realm, home));
        s.enlist(colors(atlas, realm, home));
        Population.arm(s);
        RandomSource r = level.random;
        // Cada bando lleva el color de su reino
        int color = atlas.atlas.realm(realm).color;
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.CHEST, EquipmentSlot.LEGS}) {
            if (r.nextInt(3) == 0) continue;
            ItemStack leather = new ItemStack(slot == EquipmentSlot.CHEST ? Items.LEATHER_CHESTPLATE : Items.LEATHER_LEGGINGS);
            ((net.minecraft.world.item.DyeableLeatherItem) leather.getItem()).setColor(leather, color);
            s.setItemSlot(slot, leather);
        }
        if (r.nextInt(3) == 0) s.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        for (EquipmentSlot slot : EquipmentSlot.values()) s.setDropChance(slot, 0.03F);
        s.addTag("campania");
        level.addFreshEntity(s);
        return s;
    }

    private static boolean skirmish(ServerLevel level, WorldAtlas atlas, Politics p, Atlas.Place at, ServerPlayer player, int strife) {
        Continent c = at.continent();
        String mine = p.owner(c, at.domain()), key = Politics.key(c, at.domain());
        Politics.War war = null;
        for (Politics.War w : p.wars) if (w.has(mine) && (war == null || w.front.equals(key))) war = w;
        if (war == null || troops(level, player.blockPosition()) > 6) return false;
        BlockPos field = field(level, atlas, player.blockPosition(), 34, 64, 11, 9);
        if (field == null) return false;
        clash(level, atlas, p, war, field, strife == 3 ? 6 + level.random.nextInt(4) : 3 + level.random.nextInt(3));
        player.displayClientMessage(Component.literal("Se oye ruido de armas: " + p.name(war.attacker) + " contra " + p.name(war.defender)).withStyle(net.minecraft.ChatFormatting.RED), true);
        return true;
    }

    /** Dos destacamentos frente a frente. */
    static void clash(ServerLevel level, WorldAtlas atlas, Politics p, Politics.War war, BlockPos field, int size) {
        size = Math.min(size, MOST / 2);
        Clash clash = new Clash(war.attacker, war.defender, war.id, field, level.getGameTime());
        double a = level.random.nextDouble() * Math.PI;
        int dx = (int) (Math.cos(a) * 10), dz = (int) (Math.sin(a) * 10);
        // Quien tiene mas fuerza trae mas gente
        double share = p.power(war.attacker) / (p.power(war.attacker) + p.power(war.defender));
        int first = Math.max(2, Math.min(size * 2 - 2, (int) Math.round(size * 2 * (0.3 + 0.4 * share))));
        for (int i = 0; i < size * 2; i++) {
            boolean one = i < first;
            SoldierEntity s = soldier(level, atlas, one ? war.attacker : war.defender, field.offset(one ? dx : -dx, 0, one ? dz : -dz), field, one ? i : i - first);
            if (s != null) (one ? clash.one : clash.two).add(s);
        }
        CLASHES.add(clash);
    }

    /** Cuando un bando cae o huye, la batalla cuenta; despues los que quedan se marchan. */
    private static boolean settle(ServerLevel level, Politics p, Clash c, long now) {
        int a = c.alive(c.one), b = c.alive(c.two);
        long age = now - c.born;
        if (!c.over && c.war >= 0 && (a == 0 || b == 0 || age > 3600)) {
            c.over = true;
            Politics.War war = p.wars.stream().filter(w -> w.id == c.war).findFirst().orElse(null);
            if (war != null && a != b) {
                String won = a > b ? c.a : c.b;
                p.battle(war, won, true);
                Realms.changed();
                for (ServerPlayer player : level.players()) if (player.blockPosition().closerThan(c.at, 160)) player.sendSystemMessage(Component.literal("⚔ " + p.news.get(p.news.size() - 1).text()).withStyle(net.minecraft.ChatFormatting.GOLD));
            }
        }
        // Van a por el enemigo aunque una cuesta lo tape
        if (!c.over && c.war >= 0) {
            charge(c.one, c.two);
            charge(c.two, c.one);
        }
        boolean seen = level.players().stream().anyMatch(q -> q.blockPosition().closerThan(c.at, 110));
        if (!seen || age > 6000) {
            for (List<SoldierEntity> side : List.of(c.one, c.two)) for (SoldierEntity s : side) if (!s.isRemoved()) s.discard();
            return true;
        }
        return a + b == 0;
    }

    private static void charge(List<SoldierEntity> side, List<SoldierEntity> other) {
        for (SoldierEntity s : side) {
            if (!s.isAlive() || s.getTarget() != null && s.getTarget().isAlive()) continue;
            SoldierEntity near = null;
            for (SoldierEntity o : other) if (o.isAlive() && s.canAttack(o) && s.distanceToSqr(o) < 48 * 48 && (near == null || s.distanceToSqr(o) < s.distanceToSqr(near))) near = o;
            if (near != null) s.setTarget(near);
        }
    }

    private static void patrol(ServerLevel level, WorldAtlas atlas, Politics p, Atlas.Place at, BlockPos pos) {
        if (troops(level, pos) > 0) return;
        BlockPos field = field(level, atlas, pos, 40, 76, 4, 7);
        if (field == null) return;
        String mine = p.owner(at.continent(), at.domain());
        if (atlas.atlas.realm(mine).sky) return;
        Clash group = new Clash(mine, mine, -1, field, level.getGameTime());
        for (int i = 0; i < 3; i++) {
            SoldierEntity s = soldier(level, atlas, mine, field, field, i);
            if (s != null) group.one.add(s);
        }
        CLASHES.add(group);
    }

    /** Una patrulla que iba de camino echa pie a tierra contra lo que ha encontrado. */
    static void defend(ServerLevel level, WorldAtlas atlas, String realm, BlockPos at, net.minecraft.world.entity.LivingEntity foe) {
        Clash group = new Clash(realm, realm, -1, at, level.getGameTime());
        for (int i = 0; i < 3; i++) {
            SoldierEntity s = soldier(level, atlas, realm, at, at, i);
            if (s == null) continue;
            s.setTarget(foe);
            group.one.add(s);
        }
        CLASHES.add(group);
    }

    // ---------- Huella de la guerra ----------

    /** Un campamento por dominio en disputa, del ejercito que ataca. */
    private static void camp(ServerLevel level, WorldAtlas atlas, Politics p, Atlas.Place at, BlockPos pos) {
        String key = Politics.key(at.continent(), at.domain());
        if (p.camps.containsKey(key)) return;
        String mine = p.owner(at.continent(), at.domain());
        Politics.War war = p.wars.stream().filter(w -> w.has(mine)).findFirst().orElse(null);
        if (war == null) return;
        BlockPos field = field(level, atlas, pos, 46, 92, 14, 5);
        if (field == null) return;
        pitch(level, atlas, p, field, war.enemy(mine), key, war.id);
    }

    static void pitch(ServerLevel level, WorldAtlas atlas, Politics p, BlockPos field, String realm, String key, int war) {
        Realm r = atlas.atlas.realm(realm);
        int race = r.people(), x0 = field.getX() - 13, z0 = field.getZ() - 13;
        Palette palette = Palette.ALL[race].regional(race, r.style);
        // El suelo se iguala lo justo
        for (int x = x0; x < x0 + 27; x++) for (int z = z0; z < z0 + 27; z++) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            for (int k = y - 1; k >= field.getY(); k--) level.setBlock(new BlockPos(x, k, z), Blocks.AIR.defaultBlockState(), 2);
            for (int k = y; k < field.getY(); k++) level.setBlock(new BlockPos(x, k, z), Blocks.DIRT.defaultBlockState(), 2);
            BlockState top = level.random.nextInt(3) == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState();
            level.setBlock(new BlockPos(x, field.getY() - 1, z), top, 2);
            for (int k = 0; k < 8; k++) if (!level.getBlockState(new BlockPos(x, field.getY() + k, z)).isAir()) level.setBlock(new BlockPos(x, field.getY() + k, z), Blocks.AIR.defaultBlockState(), 2);
        }
        int[] size = Works.size("campamento", 1);
        Town.Building b = new Town.Building(new CityPlan.Lot("campamento", x0, z0, level.random.nextInt(4), level.random.nextInt(1 << 20), size[0], size[1]), field.getY(), null, null, palette, race);
        Live out = new Live(level);
        for (int cx = x0 >> 4; cx <= x0 + 26 >> 4; cx++) for (int cz = z0 >> 4; cz <= z0 + 26 >> 4; cz++) Weave.stamp(b, cx * 16, cz * 16, out);
        for (int i = 0; i < 4; i++) {
            SoldierEntity s = soldier(level, atlas, realm, field, field, i);
            if (s != null) s.removeTag("campania");
        }
        p.camps.put(key, field.getX() + ":" + field.getY() + ":" + field.getZ() + ":" + war);
        Realms.changed();
    }

    /** Escribe en un mundo que ya esta en marcha. */
    private record Live(ServerLevel level) implements Weave.Out {
        @Override
        public void set(int x, int y, int z, String block) {
            BlockPos pos = new BlockPos(x, y, z);
            level.setBlock(pos, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(CityPiece.state(block), level, pos), 2);
        }

        @Override
        public void column(int x, int z, int y, String top, String under, int clear) {}

        @Override
        public void loot(int x, int y, int z, String kind) {
            net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity.setLootTable(level, level.random, new BlockPos(x, y, z), new net.minecraft.resources.ResourceLocation(MiEjercito.ID, "chests/" + kind));
        }

        @Override
        public void spawn(int x, int y, int z, String role, Town town, District district) {}
    }

    /** Alguna casa del pueblo en disputa sale mal parada. */
    private static void ruin(ServerLevel level, WorldAtlas atlas, Politics p, Atlas.Place at, BlockPos pos) {
        Settlement s = atlas.settlementAt(pos.getX(), pos.getZ());
        if (s == null || s.realm < 0) return;
        String mine = p.owner(at.continent(), at.domain());
        Politics.War war = p.wars.stream().filter(w -> w.has(mine)).findFirst().orElse(null);
        if (war == null) return;
        String tag = war.id + ":" + Politics.key(at.continent(), at.domain()) + ":";
        long done = p.ruins.stream().filter(r -> r.startsWith(tag)).count();
        if (done >= 4) return;
        List<Town.Building> houses = atlas.town(s).houses(pos.getX(), pos.getZ(), 76);
        houses.removeIf(b -> Math.hypot(b.lot().x() - pos.getX(), b.lot().z() - pos.getZ()) < 30 || p.ruins.contains(tag + b.lot().x() + "," + b.lot().z()));
        if (houses.isEmpty()) return;
        Town.Building b = houses.get(level.random.nextInt(houses.size()));
        CityPlan.Lot l = b.lot();
        if (!level.hasChunksAt(l.x(), l.z(), l.x() + l.sizeX(), l.z() + l.sizeZ())) return;
        p.ruins.add(tag + l.x() + "," + l.z());
        Realms.changed();
        wreck(level, b);
    }

    static void wreck(ServerLevel level, Town.Building b) {
        CityPlan.Lot l = b.lot();
        RandomSource r = level.random;
        double hx = l.x() + r.nextInt(l.sizeX()), hz = l.z() + r.nextInt(l.sizeZ());
        int top = b.y() + b.spec().floors() * 5 + 9;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int y = top; y > b.y(); y--) for (int x = l.x(); x < l.x() + l.sizeX(); x++) for (int z = l.z(); z < l.z() + l.sizeZ(); z++) {
            BlockState old = level.getBlockState(q.set(x, y, z));
            if (old.isAir() || old.hasBlockEntity()) continue;
            double d = Math.hypot(x - hx, z - hz) - (y - b.y()) * 0.45 + r.nextDouble() * 2.5;
            if (d < 1.5) level.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
            else if (d < 3.2 && old.isCollisionShapeFullBlock(level, q)) level.setBlock(q, (r.nextInt(3) == 0 ? Blocks.BLACKSTONE : r.nextBoolean() ? Blocks.COBBLESTONE : Blocks.COARSE_DIRT).defaultBlockState(), 2);
        }
        for (int n = 0; n < 12; n++) {
            int x = l.x() + r.nextInt(l.sizeX()), z = l.z() + r.nextInt(l.sizeZ()), y = b.y() + 1;
            if (!level.getBlockState(q.set(x, y, z)).isAir()) continue;
            level.setBlock(q, (n == 0 ? Blocks.CAMPFIRE : r.nextInt(3) == 0 ? Blocks.COBBLESTONE_SLAB : r.nextBoolean() ? Blocks.GRAVEL : Blocks.COBBLESTONE).defaultBlockState(), 2);
        }
    }
}
