package com.miejercito;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import com.miejercito.compat.CuriosCompat;
import com.miejercito.compat.SpellCompat;
import com.miejercito.mundo.Architecture;
import com.miejercito.mundo.CityPlan;
import com.miejercito.mundo.Palette;
import com.miejercito.mundo.Walls;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

/** Comprobaciones que se ejecutan con comandos de operador en un servidor real. */
final class SelfTest {
    private SelfTest() {}

    private static final Logger LOG = LogUtils.getLogger();

    static int roads(CommandSourceStack source) {
        String text = Roads.check(source.getServer().overworld(),
                new net.minecraft.world.level.ChunkPos(BlockPos.containing(source.getPosition())));
        source.sendSuccess(() -> Component.literal(text), true);
        return 1;
    }

    /** Lo que adorna una columna: agua que cae, salientes, enredaderas, flores, matas y nenufares. */
    private static void scenery(net.minecraft.world.level.chunk.ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                com.miejercito.mundo.terreno.Geography.Column c, java.util.Map<String, Integer> found) {
        boolean open = false;
        for (int y = 40; y < Math.max(c.top(), c.fall()) + (c.mountain() > 90 ? 150 : 95); y++) {
            var state = chunk.getBlockState(pos.setY(y));
            if (state.isAir()) {
                open = true;
                continue;
            }
            String name = ForgeRegistries.BLOCKS.getKey(state.getBlock()).getPath();
            if (name.contains("vine")) found.merge("enredadera", 1, Integer::sum);
            else if (name.equals("lily_pad")) found.merge("nenufar", 1, Integer::sum);
            else if (name.startsWith("hueso_")) found.merge(name, 1, Integer::sum);
            else if (name.equals("bone_block")) found.merge("hueso", 1, Integer::sum);
            else if (name.endsWith("_wood")) found.merge("tronco gigante", 1, Integer::sum);
            else if (name.equals("lava")) found.merge("lava", 1, Integer::sum);
            else if (name.equals("oxidized_copper") || name.equals("yellow_terracotta")) found.merge("franjas", 1, Integer::sum);
            else if (state.is(net.minecraft.tags.BlockTags.FLOWERS)) found.merge("flor", 1, Integer::sum);
            else if (state.is(net.minecraft.tags.BlockTags.LEAVES)) found.merge("hojas", 1, Integer::sum);
            else if (!state.getFluidState().isEmpty() && y > c.top()) found.merge("agua cayendo", 1, Integer::sum);
            else if (open && (state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || name.contains("sandstone") || name.equals("calcite"))) found.merge("techo de roca", 1, Integer::sum);
            open = false;
        }
    }

    /** Compara el terreno generado alrededor con la geografia calculada, y dice lo que ha costado. */
    static int terrain(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof TerrainGenerator generator)) {
            // Con el terreno clasico solo se mide el tiempo, para comparar
            ChunkPos at = new ChunkPos(BlockPos.containing(source.getPosition()));
            long begin = System.nanoTime();
            for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) level.getChunk(at.x + i, at.z + j);
            String text = "TERRENO clasico: 81 chunks en " + (System.nanoTime() - begin) / 1000000 + " ms";
            LOG.info(text);
            source.sendSuccess(() -> Component.literal(text), true);
            return 1;
        }
        var geography = generator.geography();
        BlockPos centre = BlockPos.containing(source.getPosition());
        int cx = centre.getX() >> 4, cz = centre.getZ() >> 4, columns = 0, same = 0, sites = 0, matched = 0, caves = 0, deep = 0,
                wet = 0, low = 999, high = -999;
        long before = TerrainGenerator.CHUNKS.get(), start = System.nanoTime();
        java.util.Map<String, Integer> biomes = new java.util.TreeMap<>(), surface = new java.util.TreeMap<>(),
                rocks = new java.util.TreeMap<>(), scenic = new java.util.TreeMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = -4; i <= 4; i++) {
            for (int j = -4; j <= 4; j++) {
                var chunk = level.getChunk(cx + i, cz + j);
                var geo = geography.chunkAt(cx + i, cz + j);
                for (int x = 0; x < 16; x += 3) {
                    for (int z = 0; z < 16; z += 3) {
                        var c = geo.at(x, z);
                        pos.set(chunk.getPos().getMinBlockX() + x, c.ground(), chunk.getPos().getMinBlockZ() + z);
                        columns++;
                        scenery(chunk, pos, c, scenic);
                        pos.setY(c.ground());
                        if (c.wet()) wet++;
                        low = Math.min(low, c.ground());
                        high = Math.max(high, c.ground());
                        // Firme en el suelo previsto y libre (o agua) encima de el
                        if (!chunk.getBlockState(pos).isAir()) same++;
                        surface.merge(ForgeRegistries.BLOCKS.getKey(chunk.getBlockState(pos).getBlock()).getPath(), 1, Integer::sum);
                        for (int y = -250; y < 40; y += 5) {
                            boolean open = !chunk.getBlockState(pos.setY(y)).blocksMotion();
                            if (open) caves++;
                            if (y < -110) rocks.merge(ForgeRegistries.BLOCKS.getKey(chunk.getBlockState(pos).getBlock()).getPath(), 1, Integer::sum);
                            if (open && y < -110) deep++;
                        }
                    }
                }
                String biome = level.getBiome(new BlockPos(chunk.getPos().getMiddleBlockX(),
                                geography.column(chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ()).top() + 1,
                                chunk.getPos().getMiddleBlockZ())).unwrapKey().map(k -> k.location().getPath()).orElse("?");
                biomes.merge(biome, 1, Integer::sum);
            }
        }
        for (int i = -6; i < 6; i++) {
            for (int j = -6; j < 6; j++) {
                int[] at = com.miejercito.mundo.terreno.Geography.cityChunk(level.getSeed(), i, j);
                var game = KingdomStructure.CITIES.getPotentialStructureChunk(level.getSeed(), i * 40, j * 40);
                sites++;
                if (game.x == at[0] && game.z == at[1]) matched++;
            }
        }
        long made = TerrainGenerator.CHUNKS.get();
        LOG.info("PAISAJE en {} ({}): {}", centre.toShortString(), geography.wonder(centre.getX(), centre.getZ()), scenic);
        String text = "TERRENO: firme donde se preveia " + same + " de " + columns + "; con agua " + wet + "; alturas " + low + " a "
                + high + "; huecos bajo tierra " + caves + " (hondos " + deep + "); sorteo de ciudades igual al del juego " + matched
                + " de " + sites + "; " + (made - before) + " chunks nuevos en " + (System.nanoTime() - start) / 1000000 + " ms; relleno medio "
                + TerrainGenerator.NANOS.get() / 10000 / Math.max(1, made) / 100.0 + " ms en " + made + " chunks; biomas " + biomes + "; suelo " + surface + "; en lo hondo " + rocks;
        LOG.info(text);
        source.sendSuccess(() -> Component.literal(text), true);
        return 1;
    }

    /** El Abismo Eterno ya en bloques: que no haya burbujas de aire, ni lecho de roca a media altura, ni saltos en las costuras. */
    static int abyss(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof TerrainGenerator generator)) return 0;
        var geography = generator.geography();
        LOG.info("ABISMO mundo de y={} a y={}; existe {}", level.getMinBuildHeight(), level.getMaxBuildHeight(), geography.config.abyss().on());
        int[] land = geography.abyssLand(0, 0);
        if (land == null) {
            LOG.info("ABISMO FIN (no hay)");
            return 0;
        }
        LOG.info("ABISMO region {}", java.util.Arrays.toString(land));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (var d : geography.depths(land[0], land[1], land[2])) {
            java.util.Map<String, Integer> blocks = new java.util.TreeMap<>(), biomes = new java.util.TreeMap<>();
            int air = 0, bed = 0, low = 999, high = -999, flooded = 0;
            double seam = 0, inner = 0;
            int seams = 0, inners = 0, cx = d.x() >> 4, cz = d.z() >> 4;
            long start = System.nanoTime();
            for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) level.getChunk(cx + i, cz + j);
            long spent = (System.nanoTime() - start) / 1000000;
            for (int i = -3; i <= 3; i++) {
                for (int j = -3; j <= 3; j++) {
                    var chunk = level.getChunk(cx + i, cz + j);
                    int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
                    biomes.merge(level.getBiome(pos.set(x0 + 8, 40, z0 + 8)).unwrapKey().map(k -> k.location().getPath()).orElse("?"), 1, Integer::sum);
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            if (geography.abyss(x0 + x, z0 + z) <= 0.05) continue;
                            int floor = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x, z);
                            low = Math.min(low, floor);
                            high = Math.max(high, floor);
                            if (x < 15) {
                                inner += Math.abs(floor - chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x + 1, z));
                                inners++;
                            } else if (i < 3) {
                                seam += Math.abs(floor - level.getChunk(cx + i + 1, cz + j).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, 0, z));
                                seams++;
                            }
                            for (int y = level.getMinBuildHeight(); y <= 62; y++) {
                                BlockState state = chunk.getBlockState(pos.set(x0 + x, y, z0 + z));
                                if (state.isAir()) air++;
                                else if (y > -1019 && state.is(Blocks.BEDROCK)) bed++;
                                else if (y < floor && state.is(Blocks.WATER)) flooded++;
                                if (y == floor || y < floor && y > floor - 40 && (x + z + y) % 7 == 0) blocks.merge(ForgeRegistries.BLOCKS.getKey(state.getBlock()).getPath(), 1, Integer::sum);
                            }
                        }
                    }
                }
            }
            LOG.info("ABISMO {} en {} {} {}: fondo de {} a {}; aire {}; roca madre suelta {}; agua en cuevas {}; desnivel dentro {} y en costura {}; 49 chunks en {} ms; biomas {}; bloques {}",
                    d.kind(), d.x(), d.y(), d.z(), low, high, air, bed, flooded, Math.round(inner / Math.max(1, inners) * 100) / 100.0, Math.round(seam / Math.max(1, seams) * 100) / 100.0,
                    spent, biomes, blocks);
        }
        LOG.info("ABISMO relleno medio {} ms", TerrainGenerator.NANOS.get() / 10000 / Math.max(1, TerrainGenerator.CHUNKS.get()) / 100.0);
        LOG.info("ABISMO FIN");
        return 1;
    }

    /** Comprueba los textos de todos los bloques que usan las ciudades, de mods y sus sustitutos. */
    static int furniture(CommandSourceStack source) {
        java.util.Set<String> texts = new java.util.TreeSet<>();
        String[] types = {"house", "tavern", "temple", "barracks", "manor", "mansion", "palace", "bench", "cart",
                "statue", "flowerbed", "crates", "stall", "well", "fountain", "tower", "tree", "lamp", "shop_0",
                "shop_5", "cathedral", "guild"};
        java.util.List<Palette> palettes = new java.util.ArrayList<>();
        for (Palette palette : Palette.ALL) for (int place = 0; place < 7; place++) palettes.add(palette.local(place));
        for (Palette palette : palettes) {
            for (int seed = 0; seed < 12; seed++) {
                for (String type : types) texts.addAll(Architecture.build(type, seed, palette).blocks.values());
            }
            for (CityPlan.Size size : CityPlan.Size.values()) texts.addAll(Walls.build(size, 1, palette).blocks.values());
        }
        int good = 0, bad = 0;
        for (String text : texts) {
            for (int turns = 0; turns < 4; turns++) {
                for (String option : CityPlan.turn(text, turns).split("\\|")) {
                    int colon = option.indexOf(':');
                    String mod = colon < 0 ? "minecraft" : option.substring(0, colon);
                    if (!ModList.get().isLoaded(mod)) continue;
                    if (CityPiece.parse(option) != null) {
                        if (turns == 0 && colon >= 0) good++;
                    } else {
                        bad++;
                        LOG.info("PRUEBA MUEBLES no existe: {}", option);
                    }
                }
            }
        }
        String result = "PRUEBA MUEBLES: " + good + " bloques de mods validos, " + bad + " textos invalidos";
        LOG.info(result);
        source.sendSuccess(() -> Component.literal(result), true);
        return 1;
    }

    /** Cuenta los bloques de mods que siguen puestos en la ciudad que rodea al punto dado. */
    static int countFurniture(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos centre = BlockPos.containing(source.getPosition());
        java.util.Map<String, Integer> found = new java.util.TreeMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-116, -45, -116), centre.offset(116, 80, 116))) {
            if (!level.isLoaded(pos)) continue;
            var id = ForgeRegistries.BLOCKS.getKey(level.getBlockState(pos).getBlock());
            if (id != null && !id.getNamespace().equals("minecraft")) found.merge(id.toString(), 1, Integer::sum);
        }
        String result = "PRUEBA CIUDAD: " + found.values().stream().mapToInt(Integer::intValue).sum()
                + " bloques de mods puestos, de " + found.size() + " tipos";
        LOG.info(result);
        LOG.info("PRUEBA CIUDAD tipos: {}", found);
        source.sendSuccess(() -> Component.literal(result), true);
        return 1;
    }

    private static SoldierEntity soldier(ServerLevel level, int x, int z) {
        SoldierEntity soldier = MiEjercito.SOLDIER.get().create(level);
        soldier.moveTo(x + 0.5D, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5D, 0, 0);
        level.addFreshEntity(soldier);
        return soldier;
    }

    /** Dos arqueros en alto: uno bajo un techo (tiro rasante obligado) y otro a treinta bloques. */
    static int archers(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        archer(level, 150, -32, 14, true, "diana_techo");
        archer(level, 150, 40, 30, false, "diana_lejos");
        source.sendSuccess(() -> Component.literal("PRUEBA ARCO preparada"), true);
        LOG.info("PRUEBA ARCO preparada");
        return 1;
    }

    private static final java.util.List<SoldierEntity> SQUADRON = new java.util.ArrayList<>();
    private static LivingEntity dummy;
    private static net.minecraftforge.common.util.FakePlayer invader;
    private static net.minecraft.world.phys.Vec3 lastSpot;

    /** Puestos de tiro contra una diana, y una guardia contra un jugador que se esconde. */
    static int siege(CommandSourceStack source, int step) {
        ServerLevel level = source.getLevel();
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        switch (step) {
            case 1 -> {
                floor(level, 70, 100);
                // Una terraza de cuatro de alto con su escalinata
                for (int x = 33; x <= 44; x++) {
                    for (int z = 74; z <= 96; z++) {
                        for (int up = 0; up < Math.min(4, x - 32); up++) level.setBlock(new BlockPos(x, 150 + up, z), stone, 2);
                    }
                }
                var husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
                husk.moveTo(12.5D, 150, 85.5D, 0, 0);
                husk.setNoAi(true);
                // Aguanta los flechazos sin ser invulnerable: a un invulnerable no le apunta nadie
                var life = husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                if (life != null) life.setBaseValue(1024.0D);
                husk.setHealth(1024.0F);
                level.addFreshEntity(husk);
                dummy = husk;
                java.util.UUID nation = java.util.UUID.randomUUID();
                for (int i = 0; i < 6; i++) {
                    SoldierEntity archer = guard(level, nation, new BlockPos(26, 150, 85), true);
                    archer.attack(husk);
                }
                say(source, "PRUEBA ASEDIO puestos preparados");
            }
            case 2 -> {
                double closest = 999.0D;
                StringBuilder where = new StringBuilder();
                for (SoldierEntity a : SQUADRON) {
                    for (SoldierEntity b : SQUADRON) if (a != b) closest = Math.min(closest, a.distanceTo(b));
                    where.append(String.format(java.util.Locale.ROOT, " [altura %.0f distancia %.0f%s%s]",
                            a.getY() - 150.0D, a.distanceTo(dummy), a.getTarget() == dummy ? "" : " SIN OBJETIVO",
                            a.perch == null ? " sin puesto" : ""));
                }
                say(source, String.format(java.util.Locale.ROOT,
                        "PRUEBA ASEDIO puestos: separacion minima %.1f;%s", closest, where));
                clearSquadron();
                dummy.discard();

                floor(level, 120, 165);
                java.util.UUID nation = java.util.UUID.randomUUID();
                invader = net.minecraftforge.common.util.FakePlayerFactory.get(level,
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Invasor"));
                invader.moveTo(12.5D, 150, 135.5D, 0, 0);
                level.addNewPlayer(invader);
                Embassy.get(level.getServer()).of(invader.getUUID()).relation(nation).stance = Embassy.Stance.WAR;
                for (int i = 0; i < 8; i++) guard(level, nation, new BlockPos(28 + i % 2 * 3, 150, 128 + i * 2), i >= 6);
                say(source, "PRUEBA ASEDIO invasor a la vista");
            }
            case 3 -> {
                say(source, "PRUEBA ASEDIO viendolo: " + tally());
                lastSpot = invader.position();
                // Se mete en una caja cerrada, lejos de donde lo vieron
                for (int x = 6; x <= 12; x++) {
                    for (int z = 156; z <= 162; z++) {
                        for (int y = 150; y <= 154; y++) {
                            boolean shell = x == 6 || x == 12 || z == 156 || z == 162 || y == 154;
                            if (shell) level.setBlock(new BlockPos(x, y, z), stone, 2);
                        }
                    }
                }
                invader.moveTo(9.5D, 150, 159.5D, 0, 0);
            }
            case 4 -> {
                net.minecraft.world.phys.Vec3 known = WarPlan.lastSeen(SQUADRON.get(0), invader);
                say(source, "PRUEBA ASEDIO escondido: " + tally() + String.format(java.util.Locale.ROOT,
                        "; lo que saben dista %.1f de donde se le vio y %.1f de donde esta",
                        known == null ? -1.0D : known.distanceTo(lastSpot),
                        known == null ? -1.0D : known.distanceTo(invader.position())));
                level.removePlayerImmediately(invader, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
            default -> {
                say(source, "PRUEBA ASEDIO sin invasor: " + tally());
                clearSquadron();
            }
        }
        return 1;
    }

    private static void say(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), true);
        LOG.info(text);
    }

    private static String tally() {
        long aiming = SQUADRON.stream().filter(s -> s.getTarget() == invader).count();
        long alerted = SQUADRON.stream().filter(s -> s.alert != null).count();
        long alive = SQUADRON.stream().filter(SoldierEntity::isAlive).count();
        return "guardias " + alive + ", le apuntan " + aiming + ", en alerta " + alerted;
    }

    private static void floor(ServerLevel level, int z1, int z2) {
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (int x = 0; x <= 48; x++) {
            for (int z = z1; z <= z2; z++) level.setBlock(new BlockPos(x, 149, z), stone, 2);
        }
    }

    private static SoldierEntity guard(ServerLevel level, java.util.UUID nation, BlockPos at, boolean bow) {
        SoldierEntity guard = MiEjercito.SOLDIER.get().create(level);
        guard.moveTo(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D, 90, 0);
        guard.serve(nation, at);
        if (bow) {
            while (guard.getSquad() != Squad.ARCHERS) guard.cycleSquad();
            guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.BOW));
            guard.getBackpack().setItem(0, new ItemStack(net.minecraft.world.item.Items.ARROW, 64));
        } else {
            guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        }
        level.addFreshEntity(guard);
        SQUADRON.add(guard);
        return guard;
    }

    private static void clearSquadron() {
        SQUADRON.forEach(SoldierEntity::discard);
        SQUADRON.clear();
    }

    private static void archer(ServerLevel level, int y, int z, int distance, boolean roof, String tag) {
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (int x = -4; x <= distance + 4; x++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(new BlockPos(x, y - 1, z + dz), stone, 2);
                if (roof) level.setBlock(new BlockPos(x, y + 3, z + dz), stone, 2);
            }
        }
        var target = net.minecraft.world.entity.EntityType.HUSK.create(level);
        target.moveTo(distance + 0.5D, y, z + 0.5D, 90, 0);
        target.setNoAi(true);
        target.addTag(tag);
        level.addFreshEntity(target);
        SoldierEntity archer = MiEjercito.SOLDIER.get().create(level);
        archer.moveTo(0.5D, y, z + 0.5D, -90, 0);
        archer.cycleSquad();
        while (archer.getSquad() != Squad.ARCHERS) archer.cycleSquad();
        archer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.BOW));
        archer.getBackpack().setItem(0, new ItemStack(net.minecraft.world.item.Items.ARROW, 64));
        level.addFreshEntity(archer);
        archer.attack(target);
    }

    private static void reader(ServerLevel level, int x, int z, SpellCompat.Spell spell, boolean mage) {
        // Sobre una tarima en alto: que el resultado no dependa de los arboles que haya debajo
        for (int i = -6; i <= 6; i++) {
            for (int j = -4; j <= 13; j++) {
                level.setBlock(new BlockPos(x + i, 170, z + j),
                        net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            }
        }
        SoldierEntity reader = soldier(level, x, z);
        var target = net.minecraft.world.entity.EntityType.HUSK.create(level);
        target.moveTo(reader.getX(), reader.getY(), reader.getZ() + 8, 180, 0);
        target.setNoAi(true);
        level.addFreshEntity(target);
        if (mage) {
            while (reader.getSquad() != Squad.MAGES) reader.cycleSquad();
            reader.addTag("pergamino");
            reader.setItemSlot(EquipmentSlot.MAINHAND, SpellCompat.scroll(spell));
        } else {
            reader.addTag("mochila");
            reader.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            reader.getBackpack().setItem(0, SpellCompat.scroll(spell));
            reader.stay();
            reader.attack(target);
        }
    }

    /** Lanza todos los hechizos y equipa todos los objetos de Iron's Spells en soldados. */
    static int magic(CommandSourceStack source) {
        if (!SpellCompat.loaded()) {
            source.sendFailure(Component.literal("Iron's Spells no esta instalado"));
            return 0;
        }
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition());
        SoldierEntity mage = soldier(level, at.getX(), at.getZ());
        while (mage.getSquad() != Squad.MAGES) mage.cycleSquad();

        int ok = 0, refused = 0;
        for (SpellCompat.Spell spell : SpellCompat.all()) {
            if (CastGoal.IGNORED.contains(spell.id())) continue;
            var target = net.minecraft.world.entity.EntityType.HUSK.create(level);
            target.moveTo(mage.getX(), mage.getY(), mage.getZ() + 5, 180, 0);
            level.addFreshEntity(target);
            mage.setTarget(target);
            mage.setYRot(0);
            mage.setYHeadRot(0);
            mage.setXRot(0);
            SpellCompat.Cast cast = SpellCompat.Cast.start(mage, spell);
            if (cast == null) {
                refused++;
                LOG.info("PRUEBA hechizo {}: no se pudo lanzar", spell.id());
            } else {
                int ticks = 0;
                while (!cast.tick() && ++ticks < 600) { /* avanza el lanzamiento */ }
                ok++;
                LOG.info("PRUEBA hechizo {}: lanzado", spell.id());
            }
        }

        // Con su propia IA: un mago con el pergamino en la mano, y un soldado sin escuadron, con espada,
        // el pergamino en la mochila y quieto, al que se le ordena atacar
        SpellCompat.all().stream().filter(s -> s.id().equals("magic_missile") || s.id().equals("firebolt"))
                .findFirst().ifPresent(spell -> {
                    reader(level, at.getX() - 32, at.getZ() - 32, spell, true);
                    reader(level, at.getX() - 32, at.getZ() + 40, spell, false);
                });

        // Invocaciones: que aparezcan criaturas y sean del bando de quien las llama
        int summoner = 0;
        for (SpellCompat.Spell spell : SpellCompat.all()) {
            if (!CastGoal.SUMMONS.contains(spell.id())) continue;
            SoldierEntity caller = soldier(level, at.getX() - 32 + 24 * summoner++, at.getZ() + 72);
            var area = caller.getBoundingBox().inflate(10.0D);
            var before = new java.util.HashSet<>(level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, area));
            SpellCompat.Cast cast = SpellCompat.Cast.start(caller, spell);
            if (cast != null) {
                int ticks = 0;
                while (!cast.tick() && ++ticks < 600) { /* avanza el lanzamiento */ }
            }
            var made = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, area,
                    e -> !before.contains(e));
            LOG.info("PRUEBA invocacion {}: {} criaturas, {} aliadas {}", spell.id(), made.size(),
                    made.stream().filter(caller::isAlliedTo).count(),
                    made.stream().map(e -> e.getType().toShortString()).distinct().toList());
        }

        int items = 0, i = 0;
        for (Item item : ForgeRegistries.ITEMS) {
            var key = ForgeRegistries.ITEMS.getKey(item);
            if (key == null || !key.getNamespace().equals("irons_spellbooks")) continue;
            SoldierEntity carrier = soldier(level, at.getX() + 4 + i % 16 * 2, at.getZ() + 4 + i / 16 * 2);
            i++;
            while (carrier.getSquad() != Squad.MAGES) carrier.cycleSquad();
            ItemStack stack = item.getDefaultInstance();
            EquipmentSlot slot = Mob.getEquipmentSlotForItem(stack);
            carrier.setItemSlot(slot, stack.copy());
            carrier.setItemSlot(EquipmentSlot.OFFHAND, stack.copy());
            carrier.getBackpack().setItem(0, stack.copy());
            for (IItemHandlerModifiable handler : CuriosCompat.slots(carrier).values()) {
                for (int n = 0; n < handler.getSlots(); n++) handler.setStackInSlot(n, stack.copy());
            }
            carrier.knownSpells();
            items++;
        }
        String text = "PRUEBA MAGIA: hechizos lanzados " + ok + ", rechazados " + refused + ", objetos equipados " + items;
        source.sendSuccess(() -> Component.literal(text), true);
        LOG.info(text);
        return 1;
    }
}
