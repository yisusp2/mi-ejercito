package com.miejercito.client;

import com.miejercito.criatura.voragine.Anatomy;
import com.miejercito.criatura.voragine.Ground;
import com.miejercito.criatura.voragine.GranVoragine;
import com.miejercito.criatura.voragine.Track;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * La tierra que se levanta al paso del animal. Ningun bloque cambia: encima de cada columna afectada se dibuja la misma tierra, subida lo que toque,
 * y cuando el cuerpo se aleja se va asentando sola. Solo existe en el cliente y solo cerca de la camara.
 */
final class SandWave {
    private SandWave() {}

    private static final int MOST = 5200;
    private static final double REACH = 104;

    private static final class Column {
        final int x, z;
        int y, light, tint = 0xFFFFFF;
        float h, old, want, drift;
        TextureAtlasSprite top, side;
        int seen;

        Column(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    private static final Map<Long, Column> COLUMNS = new HashMap<>();
    private static Level where;
    private static int clock;

    static int size() { return COLUMNS.size(); }

    static float highest() {
        float m = 0;
        for (Column c : COLUMNS.values()) m = Math.max(m, c.h);
        return m;
    }

    private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

    /** Cuanto sube aqui el monticulo; 0 si no hay. */
    static float lift(double x, double z) {
        Column c = COLUMNS.get(key(Mth.floor(x), Mth.floor(z)));
        return c == null ? 0 : c.h;
    }

    private static Column column(Level level, int x, int z) {
        Column c = new Column(x, z);
        c.y = Ground.top(level, x, z);
        if (c.y == Integer.MIN_VALUE) return null;
        BlockPos at = new BlockPos(x, c.y - 1, z);
        BlockState s = level.getBlockState(at);
        if (s.isAir() || !s.getFluidState().isEmpty() || !s.isCollisionShapeFullBlock(level, at)) return null;
        var mc = Minecraft.getInstance();
        var model = mc.getBlockRenderer().getBlockModel(s);
        c.top = c.side = model.getParticleIcon(net.minecraftforge.client.model.data.ModelData.EMPTY);
        var random = net.minecraft.util.RandomSource.create(s.getSeed(at));
        for (Direction d : new Direction[] {Direction.UP, Direction.NORTH}) {
            var quads = model.getQuads(s, d, random, net.minecraftforge.client.model.data.ModelData.EMPTY, null);
            if (quads.isEmpty()) continue;
            if (d == Direction.UP) {
                c.top = quads.get(0).getSprite();
                if (quads.get(0).isTinted()) c.tint = mc.getBlockColors().getColor(s, level, at, quads.get(0).getTintIndex());
            } else c.side = quads.get(0).getSprite();
        }
        c.light = LevelRenderer.getLightColor(level, at.above());
        return c;
    }

    /** Cada tick: la tierra sube deprisa, se asienta despacio y se olvida cuando ha vuelto a su sitio. */
    static void tick(Level level, Iterable<GranVoragine> all, Vec3 eye) {
        if (level != where) {
            COLUMNS.clear();
            where = level;
        }
        clock++;
        if (clock % 2 == 0) {
            for (Column c : COLUMNS.values()) c.want = 0;
            for (GranVoragine v : all) press(level, v, eye);
        }
        for (Iterator<Column> i = COLUMNS.values().iterator(); i.hasNext(); ) {
            Column c = i.next();
            c.old = c.h;
            float gap = c.want - c.h;
            c.h += gap > 0 ? Math.min(gap, 0.06F + gap * 0.22F) : Math.max(gap, -0.014F + gap * 0.045F);
            if ((clock + c.x + c.z) % 40 == 0) c.light = LevelRenderer.getLightColor(level, new BlockPos(c.x, c.y, c.z));
            if (c.want == 0 && c.h < 0.02F || Math.abs(c.x - eye.x) > REACH + 30 || Math.abs(c.z - eye.z) > REACH + 30) i.remove();
        }
    }

    private static void press(Level level, GranVoragine v, Vec3 eye) {
        Track t = v.track();
        int rings = v.rings();
        double pace = v.animation.pace(), end = Anatomy.body(rings);
        for (double b = -Anatomy.SKULL + 2; b < end; b += 3.5) {
            Vec3 p = v.ahead(t.head - b);
            if (Math.abs(p.x - eye.x) > REACH || Math.abs(p.z - eye.z) > REACH) continue;
            double r = Anatomy.girth(b, rings);
            int ground = Ground.top(level, p.x, p.z);
            if (ground == Integer.MIN_VALUE || p.y + r < ground - 9 || p.y - r > ground + 1) continue;
            double wide = r + 8;
            for (int x = Mth.floor(p.x - wide); x <= p.x + wide; x++) for (int z = Mth.floor(p.z - wide); z <= p.z + wide; z++) {
                double dx = x + 0.5 - p.x, dz = z + 0.5 - p.z, flat = dx * dx + dz * dz;
                if (flat > wide * wide) continue;
                long key = key(x, z);
                Column c = COLUMNS.get(key);
                double y = c == null ? ground : c.y, dy = y - p.y, gap = Math.sqrt(flat + dy * dy) - r;
                if (gap > 8) continue;
                // Donde la propia carne asoma no hay tierra que levantar; alrededor se amontona
                double lift = gap < -1.2 ? 0 : Math.pow(1 - Math.max(0, gap) / 8, 1.7) * (dy > 0 ? 2.5 : 2.1);
                lift *= 0.55 + 0.45 * Math.min(1, pace * 3);
                if (lift < 0.05) continue;
                if (c == null) {
                    if (COLUMNS.size() >= MOST) continue;
                    c = column(level, x, z);
                    if (c == null || Math.abs(c.y - ground) > 12) continue;
                    // Cada columna llega a su altura: si no, pareceria una sabana
                    c.drift = 0.78F + 0.34F * (float) noise(x, z);
                    COLUMNS.put(key, c);
                }
                c.want = Math.max(c.want, (float) lift * c.drift);
            }
        }
        // A los pies de quien mira apenas sube, para que no le tape la vista
        Vec3 feet = Minecraft.getInstance().player == null ? eye : Minecraft.getInstance().player.position();
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            Column c = COLUMNS.get(key(Mth.floor(feet.x) + x, Mth.floor(feet.z) + z));
            if (c == null || Math.abs(feet.y - c.y) > 2.5) continue;
            c.want = Math.min(c.want, (float) Math.max(0.10, (Math.hypot(c.x + 0.5 - feet.x, c.z + 0.5 - feet.z) - 1.2) * 0.45));
        }
    }

    private static double noise(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 1023) / 1023.0;
    }

    static void draw(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 eye, float partial) {
        if (COLUMNS.isEmpty()) return;
        VertexConsumer out = buffers.getBuffer(RenderType.cutout());
        Matrix4f m = pose.last().pose();
        for (Column c : COLUMNS.values()) {
            float h = Mth.lerp(partial, c.old, c.h);
            if (h < 0.02F) continue;
            float x = (float) (c.x - eye.x), z = (float) (c.z - eye.z), low = (float) (c.y - eye.y), y = low + h;
            int red = c.tint >> 16 & 255, green = c.tint >> 8 & 255, blue = c.tint & 255;
            TextureAtlasSprite s = c.top;
            quad(out, m, red, green, blue, c.light, 1, s.getU0(), s.getV0(), s.getU1(), s.getV1(), 0, 1, 0, x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z);
            for (int d = 0; d < 4; d++) {
                int ox = d == 0 ? 1 : d == 1 ? -1 : 0, oz = d == 2 ? 1 : d == 3 ? -1 : 0;
                Column n = COLUMNS.get(key(c.x + ox, c.z + oz));
                float from = n == null ? low : Math.max((float) (n.y - eye.y) + Mth.lerp(partial, n.old, n.h), low - 3);
                if (from > y - 0.01F) continue;
                float tall = Math.min(1, y - from), shade = d < 2 ? 0.6F : 0.8F;
                TextureAtlasSprite q = c.side;
                float v1 = q.getV(16 * Math.min(1, tall));
                int r = (int) (red * shade), g = (int) (green * shade), b = (int) (blue * shade);
                float bottom = y - tall;
                if (d == 0) quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v1, 1, 0, 0, x + 1, y, z + 1, x + 1, bottom, z + 1, x + 1, bottom, z, x + 1, y, z);
                else if (d == 1) quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v1, -1, 0, 0, x, y, z, x, bottom, z, x, bottom, z + 1, x, y, z + 1);
                else if (d == 2) quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v1, 0, 0, 1, x, y, z + 1, x, bottom, z + 1, x + 1, bottom, z + 1, x + 1, y, z + 1);
                else quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v1, 0, 0, -1, x + 1, y, z, x + 1, bottom, z, x, bottom, z, x, y, z);
                // Un escalon de mas de un bloque necesita otra cara debajo
                if (y - from > 1.01F) {
                    float b2 = Math.max(from, y - 2);
                    float v2 = q.getV(16 * (bottom - b2));
                    if (d == 0) quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v2, 1, 0, 0, x + 1, bottom, z + 1, x + 1, b2, z + 1, x + 1, b2, z, x + 1, bottom, z);
                    else if (d == 1) quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v2, -1, 0, 0, x, bottom, z, x, b2, z, x, b2, z + 1, x, bottom, z + 1);
                    else if (d == 2) quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v2, 0, 0, 1, x, bottom, z + 1, x, b2, z + 1, x + 1, b2, z + 1, x + 1, bottom, z + 1);
                    else quad(out, m, r, g, b, c.light, 1, q.getU0(), q.getV0(), q.getU1(), v2, 0, 0, -1, x + 1, bottom, z, x + 1, b2, z, x, b2, z, x, bottom, z);
                }
            }
        }
        buffers.endBatch(RenderType.cutout());
    }

    /** Cuatro esquinas: arriba-izquierda, abajo-izquierda, abajo-derecha, arriba-derecha. */
    private static void quad(VertexConsumer out, Matrix4f m, int r, int g, int b, int light, float a, float u0, float v0, float u1, float v1, float nx, float ny, float nz,
                             float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
        out.vertex(m, x0, y0, z0).color(r, g, b, 255).uv(u0, v0).uv2(light).normal(nx, ny, nz).endVertex();
        out.vertex(m, x1, y1, z1).color(r, g, b, 255).uv(u0, v1).uv2(light).normal(nx, ny, nz).endVertex();
        out.vertex(m, x2, y2, z2).color(r, g, b, 255).uv(u1, v1).uv2(light).normal(nx, ny, nz).endVertex();
        out.vertex(m, x3, y3, z3).color(r, g, b, 255).uv(u1, v0).uv2(light).normal(nx, ny, nz).endVertex();
    }
}
