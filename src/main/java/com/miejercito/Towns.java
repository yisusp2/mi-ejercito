package com.miejercito;

import com.miejercito.mundo.urbe.District;
import com.miejercito.mundo.urbe.Town;
import com.miejercito.mundo.urbe.Weave;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Las poblaciones del atlas, chunk a chunk. Van antes que la vegetacion: asi los arboles crecen en los jardines y en los
 * lindes, y no dentro de las casas.
 */
public class Towns extends Feature<NoneFeatureConfiguration> {
    /** Chunks con calles y tiempo gastado, para vigilar el rendimiento. */
    static final AtomicLong CHUNKS = new AtomicLong(), NANOS = new AtomicLong(), SLOWEST = new AtomicLong(), PEOPLE = new AtomicLong();

    public Towns(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        WorldAtlas atlas = WorldAtlas.of(ctx.chunkGenerator());
        if (atlas == null) return false;
        atlas.meet(level.getLevel());
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        List<Town> towns = atlas.townsNear(x0 + 8, z0 + 8, 80);
        wayside(level, ctx.random(), atlas, x0, z0);
        if (towns.isEmpty()) return false;
        long start = System.nanoTime();
        for (Town town : towns) Weave.build(town, x0, z0, new Mason(level, ctx.random(), atlas, x0, z0, town.ground, false));
        long spent = System.nanoTime() - start;
        CHUNKS.incrementAndGet();
        NANOS.addAndGet(spent);
        SLOWEST.accumulateAndGet(spent, Math::max);
        return true;
    }

    /** Las ventas, torres y paradas que hay junto a las carreteras, con su explanada y su gente. */
    private static void wayside(WorldGenLevel level, RandomSource random, WorldAtlas atlas, int x0, int z0) {
        List<com.miejercito.mundo.via.Wayside.Post> posts = atlas.ways().posts(x0, z0, x0 + 15, z0 + 15);
        if (posts.isEmpty()) return;
        Town.Ground ground = new Town.Ground() {
            @Override
            public int height(int x, int z) { return atlas.geography.column(x, z).ground(); }

            @Override
            public int water(int x, int z) { return -999; }

            @Override
            public boolean busy(int x, int z) { return false; }
        };
        Mason mason = new Mason(level, random, atlas, x0, z0, ground, false);
        for (com.miejercito.mundo.via.Wayside.Post p : posts) {
            var b = p.house();
            var l = b.lot();
            for (int x = l.x() - 2; x < l.x() + l.sizeX() + 2; x++) for (int z = l.z() - 2; z < l.z() + l.sizeZ() + 2; z++) {
                boolean rim = x < l.x() || z < l.z() || x >= l.x() + l.sizeX() || z >= l.z() + l.sizeZ();
                int h = Math.floorMod(x * 31 + z * 17 + x * z, 11);
                mason.column(x, z, b.y(), rim ? h < 5 ? "gravel" : h < 8 ? "cobblestone" : "coarse_dirt" : "cobblestone", "dirt", rim ? 6 : 14);
            }
            Weave.stamp(b, x0, z0, mason);
            Weave.people(b, x0, z0, (x, y, z, role) -> Population.spawn(level, new BlockPos(x, y, z), role, atlas.origin(p.home())));
        }
    }

    /** Deja pasar una decoracion solo si cae fuera de las poblaciones. No gasta azar: las demas quedan donde estaban. */
    public static final class Outside extends net.minecraft.world.level.levelgen.placement.PlacementFilter {
        public static final Codec<Outside> CODEC = Codec.unit(Outside::new);

        @Override
        protected boolean shouldPlace(net.minecraft.world.level.levelgen.placement.PlacementContext context, net.minecraft.util.RandomSource random, net.minecraft.core.BlockPos pos) {
            if (context.getLevel().getLevel().dimension() != Level.OVERWORLD) return true;
            WorldAtlas atlas = WorldAtlas.of(context.getLevel().getLevel());
            return atlas == null || !atlas.urban(pos.getX(), pos.getZ(), 24) && atlas.ways().posts(pos.getX() - 8, pos.getZ() - 8, pos.getX() + 8, pos.getZ() + 8).isEmpty();
        }

        @Override
        public net.minecraft.world.level.levelgen.placement.PlacementModifierType<?> type() { return ModWorld.OUTSIDE.get(); }
    }

    /** Jardines, huertos y patios de las poblaciones. */
    public static class Gardens extends Feature<NoneFeatureConfiguration> {
        public Gardens(Codec<NoneFeatureConfiguration> codec) { super(codec); }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
            WorldGenLevel level = ctx.level();
            if (level.getLevel().dimension() != Level.OVERWORLD) return false;
            WorldAtlas atlas = WorldAtlas.of(ctx.chunkGenerator());
            if (atlas == null) return false;
            atlas.meet(level.getLevel());
            int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
            for (Town town : atlas.townsNear(x0 + 8, z0 + 8, 40)) Weave.garden(town, x0, z0, new Mason(level, ctx.random(), atlas, x0, z0, town.ground, false));
            return true;
        }
    }

    /** Escribe en el chunk que se esta generando. */
    static final class Mason implements Weave.Out {
        private static final BlockState AIR = Blocks.AIR.defaultBlockState();
        private final WorldGenLevel level;
        private final RandomSource random;
        private final WorldAtlas atlas;
        private final int x0, z0;
        private final Town.Ground ground;
        private final boolean sky;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private int people;

        Mason(WorldGenLevel level, RandomSource random, WorldAtlas atlas, int x0, int z0, @javax.annotation.Nullable Town.Ground ground, boolean sky) {
            this.level = level;
            this.random = random;
            this.atlas = atlas;
            this.x0 = x0;
            this.z0 = z0;
            this.ground = ground;
            this.sky = sky;
        }

        private boolean inside(int x, int z) { return x >= x0 && z >= z0 && x < x0 + 16 && z < z0 + 16; }

        @Override
        public void set(int x, int y, int z, String block) {
            if (!inside(x, z) || level.isOutsideBuildHeight(y)) return;
            BlockState state = CityPiece.state(block);
            pos.set(x, y, z);
            if (state == AIR && level.getBlockState(pos).isAir()) return;
            CityPiece.place(level, pos, state);
            if (block.equals("water") && level.getBlockState(pos.set(x, y - 1, z)).isAir()) level.scheduleTick(new BlockPos(x, y, z), Fluids.WATER, 5);
        }

        @Override
        public void column(int x, int z, int y, String top, String under, int clear) {
            if (!inside(x, z)) return;
            int h = ground.height(x, z);
            BlockState fill = CityPiece.state(under);
            for (int k = y - 1, n = 0; n < 48; k--) {
                pos.set(x, k, z);
                BlockState old = level.getBlockState(pos);
                boolean solid = !old.canBeReplaced() && old.getFluidState().isEmpty();
                if (k <= h && solid) break;
                level.setBlock(pos, fill, 2);
                n++;
            }
            CityPiece.place(level, pos.set(x, y, z), CityPiece.state(top));
            int high = Math.max(y + clear, h);
            int surface = sky ? h : level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
            // Los arcos y salientes de roca que quedan muy por encima se respetan
            if (surface - h < 36) high = Math.max(high, surface);
            for (int k = y + 1; k <= high; k++) {
                pos.set(x, k, z);
                if (!level.getBlockState(pos).isAir()) level.setBlock(pos, AIR, 2);
            }
        }

        @Override
        public void loot(int x, int y, int z, String kind) {
            if (inside(x, z)) RandomizableContainerBlockEntity.setLootTable(level, random, pos.set(x, y, z), new ResourceLocation(MiEjercito.ID, "chests/" + kind));
        }

        @Override
        public void spawn(int x, int y, int z, String role, Town town, District district) {
            if (!inside(x, z) || town.s.realm < 0) return;
            // La poblacion es una cifra del censo; en las calles solo se ve a una parte
            boolean common = role.equals("citizen") || role.startsWith("work:"), armed = role.equals("guard") || role.startsWith("archer");
            if (common && (people >= 2 || random.nextFloat() > 0.42F) || armed && random.nextFloat() > 0.7F) return;
            people++;
            PEOPLE.incrementAndGet();
            Population.spawn(level, new BlockPos(x, y, z), role, atlas.origin(town.s, district));
        }
    }
}
