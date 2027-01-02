package com.miejercito.criatura.voragine;

import com.miejercito.MiEjercito;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Todos los ejemplares de un mundo. El mundo se reparte en regiones enormes y en cada una vive como mucho uno, siempre en el mismo sitio para la misma
 * semilla. Se crean cuando alguien se acerca a su region, nunca a la vista, y a partir de ahi existen siempre: con entidad si hay alguien cerca, y sin ella
 * cuando no.
 */
public final class VoragineWorld extends SavedData {
    private static final String NAME = MiEjercito.ID + "_gran_voragine";
    /** A que distancia en planta de su cuerpo aparece la entidad, y a cual se va. */
    static final double NEAR = 170, LEAVE = 230;
    /** Distancia minima de un jugador al nacer, y a partir de la cual no hace falta ni mirar. */
    private static final double HIDDEN = 260, INTEREST = 900;

    final List<Individual> all = new ArrayList<>();
    /** Regiones con dueno (-1) o momento en que murio. */
    private final Map<Long, Long> owners = new HashMap<>();
    private final Set<Long> barren = new HashSet<>();
    /** Cuantas entidades hay ahora: si no hay ninguna, los ruidos del mundo no se miran siquiera. */
    static int live;

    static VoragineWorld get(ServerLevel level) { return level.getDataStorage().computeIfAbsent(VoragineWorld::load, VoragineWorld::new, NAME); }

    @Nullable
    static VoragineWorld find(ServerLevel level) { return level.dimension() == Level.OVERWORLD ? get(level) : level.getDataStorage().get(VoragineWorld::load, NAME); }

    private static VoragineWorld load(CompoundTag tag) {
        VoragineWorld w = new VoragineWorld();
        for (Tag t : tag.getList("ejemplares", Tag.TAG_COMPOUND)) w.all.add(Individual.load((CompoundTag) t));
        for (Tag t : tag.getList("regiones", Tag.TAG_COMPOUND)) w.owners.put(((CompoundTag) t).getLong("region"), ((CompoundTag) t).getLong("muerte"));
        return w;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag(), regions = new ListTag();
        for (Individual one : all) list.add(one.save());
        owners.forEach((region, died) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("region", region);
            t.putLong("muerte", died);
            regions.add(t);
        });
        tag.put("ejemplares", list);
        tag.put("regiones", regions);
        return tag;
    }

    // ---------- Cada tick ----------

    void tick(ServerLevel level) {
        long now = level.getGameTime();
        int bodies = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            Individual one = all.get(i);
            GranVoragine body = one.body;
            if (body != null && body.isRemoved()) body = one.body = null;
            if (body != null) {
                bodies++;
                // Nadie cerca, o su trozo de mundo ha dejado de moverse: sigue, pero sin entidad
                boolean idle = nearest(level, one) > LEAVE || !level.isPositionEntityTicking(body.blockPosition());
                one.alone = idle ? one.alone + 1 : 0;
                if (one.alone > 60) dissolve(one);
            } else if ((now + i) % 20 == 0) {
                double far = nearest(level, one);
                if (far < NEAR && appear(level, one)) bodies++;
                else if (far < 3000) one.far(level, 20);
            }
        }
        if (level.dimension() == Level.OVERWORLD) live = bodies;
        else live = Math.max(live, bodies);
        if (now % 20 == 0 && !all.isEmpty()) setDirty();
        if (now % 100 == 40 && level.dimension() == Level.OVERWORLD && VoragineConfig.get(VoragineConfig.APPEARS)) for (ServerPlayer p : level.players()) if (!p.isSpectator()) settle(level, p.getX(), p.getZ());
    }

    static double nearest(ServerLevel level, Individual one) {
        double best = 1e9;
        for (ServerPlayer p : level.players()) best = Math.min(best, one.near(p.getX(), p.getZ()));
        return best;
    }

    /** Le pone entidad, si el trozo de cuerpo mas cercano cae en un sitio que se mueve. */
    boolean appear(ServerLevel level, Individual one) {
        GranVoragine body = VoragineContent.VORAGINE.get().create(level);
        if (body == null) return false;
        body.embody(one);
        if (!level.isPositionEntityTicking(body.blockPosition()) || !level.addFreshEntity(body)) {
            one.body = null;
            return false;
        }
        one.alone = 0;
        return true;
    }

    private void dissolve(Individual one) {
        GranVoragine body = one.body;
        one.body = null;
        one.alone = 0;
        if (one.mood.fierce() || one.mood == Mood.SURFACING) one.mood = Mood.RETREATING;
        body.remove(Entity.RemovalReason.DISCARDED);
    }

    /** Una entidad sin ejemplar (huevo generador, /summon): le hace uno, bajo tierra y a cierta distancia, que acude a ver que pasa. */
    void adopt(GranVoragine body) {
        ServerLevel level = (ServerLevel) body.level();
        Individual one = Individual.fresh(body.getRandom());
        double a = body.getRandom().nextDouble() * 360;
        Vec3 at = body.position(), from = at.add(Math.sin(Math.toRadians(a)) * 95, 0, -Math.cos(Math.toRadians(a)) * 95);
        one.place(buried(level, from.x, from.z, a, one.length(), 22), a);
        one.home = at;
        one.mood = Mood.EXPLORING;
        one.goal = at;
        one.left = 1200;
        one.show = 300;
        all.add(one);
        body.embody(one);
        body.mind.hear(at, 9, null);
        setDirty();
    }

    void died(Individual one, ServerLevel level) {
        all.remove(one);
        if (one.region != 0) owners.put(one.region, level.getGameTime());
        setDirty();
    }

    void remove(Individual one) {
        all.remove(one);
        if (one.body != null) one.body.remove(Entity.RemovalReason.DISCARDED);
        setDirty();
    }

    // ---------- Aparicion ----------

    private static long key(int x, int z) { return ((long) x << 32 | z & 0xFFFFFFFFL) * 2 + 1; }

    /** Mira las regiones de alrededor y da dueno a las que lo tengan pendiente. */
    private void settle(ServerLevel level, double x, double z) {
        int size = VoragineConfig.get(VoragineConfig.REGION), cx = Math.floorDiv(Mth.floor(x), size), cz = Math.floorDiv(Mth.floor(z), size);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            com.miejercito.WorldAtlas atlas = com.miejercito.WorldAtlas.of(level);
            if (atlas != null && !(atlas.warm((cx + i) * size, (cz + j) * size) & atlas.warm((cx + i + 1) * size, (cz + j + 1) * size))) continue;
            Vec3 home = vacancy(level, cx + i, cz + j);
            if (home == null || home.subtract(x, 0, z).horizontalDistance() > INTEREST) continue;
            boolean seen = false;
            for (ServerPlayer p : level.players()) seen |= home.subtract(p.position()).horizontalDistance() < HIDDEN;
            if (!seen) born(level, key(cx + i, cz + j), home);
        }
    }

    /** El hogar que le tocaria al dueno de esa region, si esta libre y hay desierto de sobra; si no, null. */
    @Nullable
    private Vec3 vacancy(ServerLevel level, int cx, int cz) {
        long key = key(cx, cz);
        Long died = owners.get(key);
        int days = VoragineConfig.get(VoragineConfig.RETURN_DAYS);
        if (died != null && (died < 0 || days == 0 || level.getGameTime() - died < days * 24000L) || barren.contains(key)) return null;
        Vec3 home = home(level, cx, cz);
        if (home == null) barren.add(key);
        return home;
    }

    /** Siempre el mismo sitio para la misma semilla. Los biomas se calculan: no genera ni carga un solo chunk. */
    @Nullable
    static Vec3 home(ServerLevel level, int cx, int cz) {
        int size = VoragineConfig.get(VoragineConfig.REGION);
        Random r = new Random(level.getSeed() * 31 + cx * 341873128712L ^ cz * 132897987541L ^ 0x6A4B0CAL);
        if (r.nextDouble() >= VoragineConfig.get(VoragineConfig.CHANCE)) return null;
        Vec3 best = null;
        int least = Integer.MAX_VALUE, found = 0;
        for (int i = 0; i < 90 && found < 4; i++) {
            double x = (cx + 0.12 + 0.76 * r.nextDouble()) * size, z = (cz + 0.12 + 0.76 * r.nextDouble()) * size;
            if (!Ground.habitat(level, x, 64, z) || Ground.near(level, x, z, 150) || !roomy(level, x, z)) continue;
            found++;
            // De los sitios buenos, el mas llano: es donde mejor se mueve
            int rough = rough(level, x, z);
            if (rough >= least) continue;
            least = rough;
            best = new Vec3(x, 0, z);
        }
        return best;
    }

    /** Desnivel del terreno alrededor. */
    static int rough(ServerLevel level, double x, double z) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int k = 0; k < 17; k++) {
            double a = k * 2.4, d = 110 * Math.sqrt(k / 16.0);
            int y = Ground.guess(level, x + Math.cos(a) * d, z + Math.sin(a) * d);
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        return high - low;
    }

    /** Un cuerpo recto tan hondo que no asome por ningun sitio, ni en mitad de un barranco. */
    static Vec3 buried(ServerLevel level, double x, double z, double yaw, double length, double cover) {
        double a = Math.toRadians(yaw);
        int low = Integer.MAX_VALUE;
        for (double b = -24; b < length; b += 8) low = Math.min(low, Ground.guess(level, x + Math.sin(a) * b, z - Math.cos(a) * b));
        return new Vec3(x, Math.max(level.getMinBuildHeight() + 16, low - cover - Anatomy.GIRTH), z);
    }

    /** Sitio para vivir: desierto alrededor, tierra de sobra debajo y nada de mar. */
    static boolean roomy(ServerLevel level, double x, double z) {
        int good = 0;
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6, d = k % 2 == 0 ? 80 : 160;
            if (Ground.habitat(level, x + Math.cos(a) * d, 64, z + Math.sin(a) * d)) good++;
        }
        if (good < 9) return false;
        int dry = 0;
        for (int k = 0; k < 6; k++) {
            int y = Ground.guess(level, x + Math.cos(k) * 30 * k, z + Math.sin(k) * 30 * k);
            if (y >= level.getSeaLevel() - 1 && y - level.getMinBuildHeight() > 90) dry++;
        }
        return dry >= 5;
    }

    Individual born(ServerLevel level, long region, Vec3 home) {
        Individual one = Individual.fresh(level.random);
        one.region = region;
        one.home = home;
        double yaw = level.random.nextDouble() * 360;
        // Al menos la cabeza y el cuello, lejos de los jugadores; todo, muy hondo
        one.place(buried(level, home.x, home.z, yaw, one.length(), 30), yaw);
        one.mood = level.random.nextBoolean() ? Mood.RESTING : Mood.TRAVELLING;
        one.left = 600 + level.random.nextInt(1800);
        one.goal = home;
        owners.put(region, -1L);
        all.add(one);
        setDirty();
        return one;
    }

    /** El mas cercano a ese punto, mirando tambien las regiones a las que aun no ha llegado nadie. */
    @Nullable
    Individual closest(ServerLevel level, double x, double z, int rings) {
        int size = VoragineConfig.get(VoragineConfig.REGION), cx = Math.floorDiv(Mth.floor(x), size), cz = Math.floorDiv(Mth.floor(z), size);
        Individual best = null;
        double least = 1e18;
        for (Individual one : all) {
            double d = one.tip().subtract(x, 0, z).horizontalDistance();
            if (d < least) {
                least = d;
                best = one;
            }
        }
        for (int ring = 0; ring <= rings && least > (ring - 1) * size; ring++) {
            Vec3 spot = null;
            long key = 0;
            for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++) {
                if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                Vec3 home = vacancy(level, cx + i, cz + j);
                if (home == null) continue;
                double d = home.subtract(x, 0, z).horizontalDistance();
                if (d >= least || d < HIDDEN) continue;
                least = d;
                spot = home;
                key = key(cx + i, cz + j);
            }
            if (spot != null) best = born(level, key, spot);
        }
        return best;
    }

    static boolean quiet() { return live == 0; }

    /** Sitios para las pruebas: si esa region tiene dueno posible. */
    static BlockPos site(ServerLevel level, int cx, int cz) {
        Vec3 h = home(level, cx, cz);
        return h == null ? null : BlockPos.containing(h.x, Ground.guess(level, h.x, h.z), h.z);
    }
}
