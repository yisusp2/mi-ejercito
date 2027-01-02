package com.miejercito.client;

import com.miejercito.VehicleEntity;
import com.miejercito.mundo.Canvas;
import com.miejercito.mundo.via.Link;
import com.miejercito.mundo.via.Rig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraftforge.client.model.data.ModelData;

import java.util.*;

/** Dibuja un vehiculo con los bloques de su caja, las ruedas que giran y los animales que tiran de el. */
public class VehicleRenderer extends EntityRenderer<VehicleEntity> {
    public VehicleRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
    }

    private record Piece(float x, float y, float z, List<BakedQuad> quads) {}

    /** Las caras que se ven de cada caja; las de dentro no se dibujan. */
    private static final Map<String, List<Piece>> SHELLS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Piece>> e) { return size() > 48; }
    };

    /** El tiro de cada vehiculo: animales de mentira, que solo estan para verse. */
    private static final class Team {
        final List<LivingEntity> beasts = new ArrayList<>();
        int tick = -1;
        float roll;
    }

    private static final Map<VehicleEntity, Team> TEAMS = new WeakHashMap<>();

    private static final BooleanProperty[] SIDES = {BlockStateProperties.NORTH, BlockStateProperties.SOUTH, BlockStateProperties.WEST, BlockStateProperties.EAST};
    private static final int[][] AROUND = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};

    private static List<Piece> shell(VehicleEntity v) {
        return SHELLS.computeIfAbsent(v.look(), key -> {
            Canvas c = v.rig().body;
            List<Piece> out = new ArrayList<>();
            if (c == null) return out;
            Map<Canvas.Pos, BlockState> states = new HashMap<>();
            c.blocks.forEach((p, name) -> states.put(p, VehicleEntity.block(name)));
            RandomSource random = RandomSource.create();
            for (Map.Entry<Canvas.Pos, BlockState> e : states.entrySet()) {
                Canvas.Pos p = e.getKey();
                BlockState s = e.getValue();
                if (s.isAir() || s.getRenderShape() != RenderShape.MODEL) continue;
                // Vallas y cristales se unen a lo que tienen al lado
                for (int k = 0; k < 4; k++) {
                    BlockState o = states.get(new Canvas.Pos(p.x() + AROUND[k][0], p.y(), p.z() + AROUND[k][1]));
                    if (s.hasProperty(SIDES[k])) s = s.setValue(SIDES[k], o != null && !o.isAir());
                }
                BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
                List<BakedQuad> quads = new ArrayList<>();
                for (Direction d : Direction.values()) {
                    BlockState o = states.get(new Canvas.Pos(p.x() + d.getStepX(), p.y() + d.getStepY(), p.z() + d.getStepZ()));
                    if (o != null && o.canOcclude() && o.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue;
                    random.setSeed(42);
                    quads.addAll(model.getQuads(s, d, random, ModelData.EMPTY, null));
                }
                random.setSeed(42);
                quads.addAll(model.getQuads(s, null, random, ModelData.EMPTY, null));
                if (!quads.isEmpty()) out.add(new Piece(p.x(), p.y(), p.z(), quads));
            }
            return out;
        });
    }

    private static Team team(VehicleEntity v) {
        Team t = TEAMS.computeIfAbsent(v, k -> new Team());
        Rig r = v.rig();
        if (t.beasts.size() != r.drafts.size()) {
            t.beasts.clear();
            EntityType<? extends LivingEntity> type = switch (r.beast) {
                case MULE -> EntityType.MULE;
                case DONKEY -> EntityType.DONKEY;
                case CAMEL -> EntityType.CAMEL;
                case BONE -> EntityType.SKELETON_HORSE;
                default -> EntityType.HORSE;
            };
            for (int i = 0; i < r.drafts.size(); i++) {
                LivingEntity e = type.create(v.level());
                if (e == null) break;
                if (e instanceof Horse h) h.setVariant(r.beast == Rig.Beast.WHITE ? Variant.WHITE : i % 2 == 0 ? Variant.BROWN : Variant.CHESTNUT);
                e.tickCount = i * 7;
                t.beasts.add(e);
            }
        }
        if (t.tick != v.tickCount) {
            int n = t.tick < 0 ? 1 : Math.min(4, v.tickCount - t.tick);
            t.tick = v.tickCount;
            for (int k = 0; k < n; k++) for (LivingEntity e : t.beasts) {
                e.tickCount++;
                e.walkAnimation.update(Math.min(1, v.speed() * 2.2F), 0.4F);
            }
            t.roll += v.speed() * n;
        }
        return t;
    }

    @Override
    public void render(VehicleEntity v, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Rig r = v.rig();
        Team t = team(v);
        pose.pushPose();
        float time = v.tickCount + partial;
        if (r.kind.mode != Link.Mode.ROAD) {
            pose.translate(0, Mth.sin(time * 0.05F) * 0.06F, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.037F) * 0.5F));
        }
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, v.yRotO, v.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial, v.xRotO, v.getXRot())));
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        if (r.body != null) {
            pose.pushPose();
            pose.translate(0, r.lift, 0);
            pose.scale((float) r.scale, (float) r.scale, (float) r.scale);
            pose.translate(-r.body.width / 2F, 0, -r.body.depth / 2F);
            for (Piece p : shell(v)) {
                pose.pushPose();
                pose.translate(p.x, p.y, p.z);
                for (BakedQuad q : p.quads) out.putBulkData(pose.last(), q, 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            pose.popPose();
        }
        if (!r.wheels.isEmpty()) {
            TextureAtlasSprite wood = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(VehicleEntity.block(r.wood));
            float roll = t.roll + v.speed() * partial;
            for (Rig.Wheel w : r.wheels) wheel(pose, out, wood, w, roll, light);
        }
        // Lanza del tiro
        if (!r.wheels.isEmpty() && !r.drafts.isEmpty()) {
            TextureAtlasSprite wood = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(VehicleEntity.block("stripped_spruce_log[axis=y]"));
            double far = r.drafts.stream().mapToDouble(Rig.Draft::z).max().orElse(0);
            box(pose, out, wood, -0.06F, 0.72F, (float) (r.length / 2 - 0.4), 0.06F, 0.84F, (float) far + 0.5F, light);
        }
        for (int i = 0; i < t.beasts.size(); i++) {
            Rig.Draft d = r.drafts.get(i);
            LivingEntity e = t.beasts.get(i);
            e.setYRot(0);
            e.yRotO = e.yBodyRot = e.yBodyRotO = e.yHeadRot = e.yHeadRotO = 0;
            e.xRotO = 0;
            pose.pushPose();
            pose.translate(d.x(), 0, d.z());
            entityRenderDispatcher.getRenderer(e).render(e, 0, partial, pose, buffers, light);
            pose.popPose();
        }
        pose.popPose();
        super.render(v, yaw, partial, pose, buffers, light);
    }

    private static void wheel(PoseStack pose, VertexConsumer out, TextureAtlasSprite wood, Rig.Wheel w, float roll, int light) {
        float r = (float) w.radius();
        pose.pushPose();
        pose.translate(w.x(), r, w.z());
        pose.mulPose(Axis.XP.rotation(roll / r));
        int n = 10;
        float half = (float) (r * Math.tan(Math.PI / n)) + 0.012F;
        for (int k = 0; k < n; k++) {
            pose.pushPose();
            pose.mulPose(Axis.XP.rotation((float) (Math.PI * 2 * k / n)));
            box(pose, out, wood, -0.07F, r - 0.11F, -half, 0.07F, r, half, light);
            if (k % 2 == 0) box(pose, out, wood, -0.035F, 0, -0.035F, 0.035F, r - 0.1F, 0.035F, light);
            pose.popPose();
        }
        box(pose, out, wood, -0.12F, -0.11F, -0.11F, 0.12F, 0.11F, 0.11F, light);
        pose.popPose();
    }

    private static void box(PoseStack pose, VertexConsumer out, TextureAtlasSprite s, float x1, float y1, float z1, float x2, float y2, float z2, int light) {
        float[][][] faces = {
                {{x1, y1, z2}, {x2, y1, z2}, {x2, y2, z2}, {x1, y2, z2}, {0, 0, 1}}, {{x2, y1, z1}, {x1, y1, z1}, {x1, y2, z1}, {x2, y2, z1}, {0, 0, -1}},
                {{x2, y1, z2}, {x2, y1, z1}, {x2, y2, z1}, {x2, y2, z2}, {1, 0, 0}}, {{x1, y1, z1}, {x1, y1, z2}, {x1, y2, z2}, {x1, y2, z1}, {-1, 0, 0}},
                {{x1, y2, z2}, {x2, y2, z2}, {x2, y2, z1}, {x1, y2, z1}, {0, 1, 0}}, {{x1, y1, z1}, {x2, y1, z1}, {x2, y1, z2}, {x1, y1, z2}, {0, -1, 0}}};
        for (float[][] f : faces) {
            float w = Math.min(16, 16 * (Math.abs(f[1][0] - f[0][0]) + Math.abs(f[1][1] - f[0][1]) + Math.abs(f[1][2] - f[0][2])));
            float h = Math.min(16, 16 * (Math.abs(f[2][0] - f[1][0]) + Math.abs(f[2][1] - f[1][1]) + Math.abs(f[2][2] - f[1][2])));
            float[] u = {s.getU(0), s.getU(w), s.getU(w), s.getU(0)}, v = {s.getV(h), s.getV(h), s.getV(0), s.getV(0)};
            for (int k = 0; k < 4; k++) {
                out.vertex(pose.last().pose(), f[k][0], f[k][1], f[k][2]).color(255, 255, 255, 255).uv(u[k], v[k]).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light).normal(pose.last().normal(), f[4][0], f[4][1], f[4][2]).endVertex();
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(VehicleEntity v) { return TextureAtlas.LOCATION_BLOCKS; }
}
