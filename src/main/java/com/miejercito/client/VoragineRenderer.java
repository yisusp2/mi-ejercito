package com.miejercito.client;

import com.miejercito.MiEjercito;
import com.miejercito.criatura.voragine.Anatomy;
import com.miejercito.criatura.voragine.Ground;
import com.miejercito.criatura.voragine.GranVoragine;
import com.miejercito.criatura.voragine.Track;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * La cabeza es un modelo de GeckoLib; el cuerpo, seis modelos de anillo repetidos a lo largo del camino. Solo se dibuja lo que asoma: lo que esta
 * rodeado de tierra, fuera de la vista o demasiado lejos no cuesta nada.
 */
public class VoragineRenderer extends GeoEntityRenderer<GranVoragine> {
    /** El modelo esta hecho a mitad de tamanio. */
    private static final float SCALE = 2;
    private static final ResourceLocation MODEL = geo("cabeza"), SKIN = skin("cabeza"), ANIMATION = new ResourceLocation(MiEjercito.ID, "animations/entity/gran_voragine_cabeza.animation.json");
    private static final ResourceLocation[] MODELS = new ResourceLocation[Anatomy.Kind.values().length], SKINS = new ResourceLocation[MODELS.length];
    private static final int WAVES = 12;

    static {
        for (Anatomy.Kind k : Anatomy.Kind.values()) {
            MODELS[k.ordinal()] = geo(k.file);
            SKINS[k.ordinal()] = skin(k.file);
        }
    }

    private static ResourceLocation geo(String name) { return new ResourceLocation(MiEjercito.ID, "geo/entity/gran_voragine_" + name + ".geo.json"); }

    private static ResourceLocation skin(String name) { return new ResourceLocation(MiEjercito.ID, "textures/entity/gran_voragine/" + name + ".png"); }

    /** Lo que se averigua de vez en cuando y vale para muchos fotogramas: que se ve y con que luz. */
    private static final class Sight {
        final boolean[] seen = new boolean[Anatomy.MOST + 1], shown = new boolean[Anatomy.MOST + 1];
        final int[] light = new int[Anatomy.MOST + 1];
        int clock = -1;
    }

    private final Map<GranVoragine, Sight> sights = new WeakHashMap<>();
    private Frustum frustum;
    private final float[][] waves = new float[WAVES][4];
    private float flare;
    private boolean headSeen;
    private GeoDraw.Pass pass = GeoDraw.Pass.ALL;
    /** Anillos dibujados en el ultimo fotograma, para las pruebas. */
    static int drawn;

    public VoragineRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(GranVoragine v) { return MODEL; }

            @Override
            public ResourceLocation getTextureResource(GranVoragine v) { return SKIN; }

            @Override
            public ResourceLocation getAnimationResource(GranVoragine v) { return ANIMATION; }
        });
        shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(GranVoragine v, Frustum view, double x, double y, double z) {
        frustum = view;
        return !v.track().empty();
    }

    private static int light(Level level, Vec3 p, double r) {
        int best = 0, sky = 0, y = Ground.top(level, p.x, p.z);
        for (int i = 0; i < 4; i++) {
            BlockPos at = i == 0 ? BlockPos.containing(p.x, p.y + r + 1, p.z) : i == 1 ? BlockPos.containing(p.x + r + 1, p.y, p.z) : i == 2 ? BlockPos.containing(p.x - r - 1, p.y, p.z) : BlockPos.containing(p.x, Math.max(p.y, y + 1), p.z);
            // Lo que esta a medio enterrar tiene la luz de encima; lo que anda por una cueva, la suya
            if (i == 3 && p.y + r < y - 16) continue;
            int l = LevelRenderer.getLightColor(level, at);
            best = Math.max(best, LightTexture.block(l));
            sky = Math.max(sky, LightTexture.sky(l));
        }
        return LightTexture.pack(best, sky);
    }

    /** Si por algun lado no esta rodeado de tierra. */
    private static boolean bare(Level level, Vec3 p, Vec3 along, double r) {
        int y = Ground.top(level, p.x, p.z);
        if (y != Integer.MIN_VALUE && p.y + r + 2 > y) return true;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        Vec3 side = new Vec3(-along.z, 0, along.x).normalize();
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI / 4, q = i == 8 ? 0 : r * 0.92;
            at.set(Mth.floor(p.x + side.x * Math.cos(a) * q), Mth.floor(p.y + Math.sin(a) * q), Mth.floor(p.z + side.z * Math.cos(a) * q));
            if (!level.hasChunk(at.getX() >> 4, at.getZ() >> 4)) continue;
            if (!level.getBlockState(at).isSolidRender(level, at)) return true;
        }
        return false;
    }

    private Sight sight(GranVoragine v) {
        Sight s = sights.computeIfAbsent(v, k -> new Sight());
        if (s.clock == v.tickCount) return s;
        boolean first = s.clock < 0;
        s.clock = v.tickCount;
        Level level = v.level();
        Track t = v.track();
        // Cada tick se repasa una cuarta parte; si asoma, todo, que entonces va deprisa
        for (int i = 0; i <= v.rings(); i++) {
            if (!first && !v.exposed() && (i + v.tickCount) % 4 != 0) continue;
            boolean head = i == v.rings();
            double b = head ? -12 : Anatomy.behind(i), r = head ? Anatomy.HEAD_RADIUS + 1 : Anatomy.girth(b, v.rings());
            Vec3 p = v.ahead(t.head - b), d = t.way(t.head - Math.max(0, b));
            s.seen[i] = bare(level, p, d, r) || head && (bare(level, v.ahead(t.head + 22), d, 6) || bare(level, v.head(), d, 9));
            if (s.seen[i]) s.light[i] = light(level, p, r);
        }
        // Los vecinos de los que asoman tambien: estan a punto de salir, y por el hueco se los ve
        for (int i = 0; i < v.rings(); i++) {
            int by = s.seen[i] ? i : i > 0 && s.seen[i - 1] ? i - 1 : i + 1 < v.rings() && s.seen[i + 1] ? i + 1 : i < 2 && s.seen[v.rings()] ? v.rings() : -1;
            s.shown[i] = by >= 0;
            if (by >= 0) s.light[i] = s.light[by];
        }
        return s;
    }

    /** Ejes de un tramo: el lado sale del rumbo, asi que no da vueltas de campana al pasar por la vertical. */
    private static Quaternionf turn(Vec3 d, float yaw) {
        double a = Math.toRadians(yaw);
        Vec3 right = new Vec3(-Math.cos(a), 0, -Math.sin(a));
        right = right.subtract(d.scale(right.dot(d)));
        right = right.lengthSqr() < 1e-4 ? new Vec3(-1, 0, 0) : right.normalize();
        Vec3 up = right.cross(d);
        return new Quaternionf().setFromNormalized(new Matrix3f((float) right.x, (float) right.y, (float) right.z, (float) up.x, (float) up.y, (float) up.z, (float) -d.x, (float) -d.y, (float) -d.z));
    }

    private Vec3 offset = Vec3.ZERO;
    private Quaternionf facing = new Quaternionf();

    @Override
    public void render(GranVoragine v, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Track t = v.track();
        Sight sight = sight(v);
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 from = new Vec3(Mth.lerp(partial, v.xOld, v.getX()), Mth.lerp(partial, v.yOld, v.getY()), Mth.lerp(partial, v.zOld, v.getZ()));
        double s = Mth.lerp(partial, t.headO, t.head);
        Vec3 head = t.point(s, partial), way = t.way(s, partial);
        offset = head.subtract(from);
        facing = turn(way, t.turn(s));
        Vec3 middle = head.add(way.scale(11));
        headSeen = sight.seen[v.rings()] && frustum != null && frustum.isVisible(new AABB(middle, middle).inflate(22));
        pass = eye.distanceToSqr(middle) > 110 * 110 ? GeoDraw.Pass.NO_DETAIL : GeoDraw.Pass.ALL;
        // Aunque la cabeza no se vea, hay que pasar por aqui: las ondas del cuerpo salen de su animacion
        super.render(v, yaw, partial, pose, buffers, sight.light[v.rings()]);
        body(v, sight, eye, from, s, partial, pose, buffers);
    }

    @Override
    protected void applyRotations(GranVoragine v, PoseStack pose, float age, float yaw, float partial) {
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(facing);
        pose.scale(SCALE, SCALE, SCALE);
    }

    @Override
    public int getPackedOverlay(GranVoragine v, float u, float partial) { return OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(v.hurtTime > 0 && !v.isDeadOrDying())); }

    @Override
    public void renderRecursively(PoseStack pose, GranVoragine v, GeoBone bone, RenderType type, MultiBufferSource buffers, VertexConsumer buffer, boolean again, float partial, int light, int overlay, float red, float green, float blue, float alpha) {
        // Los huesos sin cubos que llevan la ondulacion
        for (GeoBone child : bone.getChildBones()) if (child.getName().equals("cuerpo")) for (GeoBone w : child.getChildBones()) {
            String n = w.getName();
            if (n.startsWith("onda")) {
                float[] out = waves[Integer.parseInt(n.substring(4)) - 1];
                out[0] = -w.getPosX() / 16;
                out[1] = w.getPosY() / 16;
                out[2] = w.getRotZ();
                out[3] = w.getScaleX();
            } else if (n.equals("coraza")) flare = w.getRotX();
        }
        if (!headSeen) return;
        GeoDraw.bone(pose, bone, buffer, pass, light, overlay, red, green, blue, alpha);
        float shine = v.isDeadOrDying() ? Math.max(0, 1 - v.deathTime / 110F) : 1;
        if (shine > 0) lights(pose, bone, buffers, shine);
    }

    private void lights(PoseStack pose, GeoBone bone, MultiBufferSource buffers, float shine) {
        GeoDraw.bone(pose, bone, buffers.getBuffer(RenderType.eyes(SKIN)), GeoDraw.Pass.LIGHTS, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, shine, shine, shine, 1);
    }

    private final float[] wave = new float[4];

    private void wave(float u) {
        float k = Mth.clamp(u, 0, 1) * (WAVES - 1);
        int i = Math.min(WAVES - 2, (int) k);
        for (int a = 0; a < 4; a++) wave[a] = Mth.lerp(k - i, waves[i][a], waves[i + 1][a]);
    }

    private static void flare(GeoBone bone, float a) {
        for (GeoBone child : bone.getChildBones()) {
            String n = child.getName();
            if (n.equals("placa_dorso")) child.setRotX(-a);
            else if (n.equals("placa_der")) child.setRotY(a);
            else if (n.equals("placa_izq")) child.setRotY(-a);
            else if (n.equals("anillo")) flare(child, a);
        }
    }

    private void body(GranVoragine v, Sight sight, Vec3 eye, Vec3 from, double s, float partial, PoseStack pose, MultiBufferSource buffers) {
        Track t = v.track();
        int rings = v.rings(), overlay = getPackedOverlay(v, 0, partial), n = 0;
        // Por tipos, para no cambiar de textura en cada anillo
        for (Anatomy.Kind kind : Anatomy.Kind.values()) {
            BakedGeoModel model = GeckoLibCache.getBakedModels().get(MODELS[kind.ordinal()]);
            if (model == null) continue;
            VertexConsumer out = null;
            for (int i = 0; i < rings; i++) {
                if (!sight.shown[i] || Anatomy.kind(i, rings) != kind) continue;
                double b = s - Anatomy.behind(i);
                Vec3 p = t.point(b, partial);
                float r = (float) Anatomy.girth(Anatomy.behind(i), rings);
                double far = eye.distanceToSqr(p);
                if (frustum != null && !frustum.isVisible(new AABB(p, p).inflate(kind == Anatomy.Kind.TIP ? 24 : r + 7))) continue;
                if (out == null) {
                    out = buffers.getBuffer(RenderType.entityCutoutNoCull(SKINS[kind.ordinal()]));
                    for (GeoBone bone : model.topLevelBones()) flare(bone, Math.max(0, flare));
                }
                wave(i / (rings - 1F));
                float k = r / kind.radius * SCALE * wave[3], free = Mth.clamp(i / 3F, 0, 1);
                pose.pushPose();
                pose.translate(p.x - from.x, p.y - from.y, p.z - from.z);
                pose.mulPose(turn(t.way(b, partial), t.turn(b)));
                pose.translate(wave[0] * SCALE * free, wave[1] * SCALE * free, 0);
                pose.mulPose(Axis.ZP.rotation(wave[2] * free));
                pose.scale(k, k, SCALE);
                GeoDraw.Pass how = far > 75 * 75 ? GeoDraw.Pass.NO_DETAIL : GeoDraw.Pass.ALL;
                for (GeoBone bone : model.topLevelBones()) GeoDraw.bone(pose, bone, out, how, sight.light[i], overlay, 1, 1, 1, 1);
                pose.popPose();
                n++;
            }
            if (out != null) for (GeoBone bone : model.topLevelBones()) flare(bone, 0);
        }
        drawn = n;
    }
}
