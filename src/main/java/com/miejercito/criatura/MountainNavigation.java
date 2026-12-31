package com.miejercito.criatura;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * Navegacion de montania sobre el buscador de caminos del juego. Aniade tres cosas: cuenta con salvar repechos de dos bloques de
 * un salto, encarece el borde de los precipicios (los pisa solo si no hay otra), y sabe cruzar grietas de hasta tres bloques
 * saltando de repisa a repisa. Nunca atraviesa ni escala paredes: todo son saltos y pasos que el cuerpo hace de verdad.
 */
public class MountainNavigation extends GroundPathNavigation {
    private final MountainBeast beast;
    private int leapPause;

    public MountainNavigation(MountainBeast beast, Level level) {
        super(beast, level);
        this.beast = beast;
    }

    @Override
    protected PathFinder createPathFinder(int maxVisited) {
        nodeEvaluator = new Evaluator();
        nodeEvaluator.setCanPassDoors(false);
        return new PathFinder(nodeEvaluator, maxVisited);
    }

    @Nullable
    @Override
    protected Path createPath(Set<BlockPos> targets, int regionOffset, boolean above, int accuracy, float range) {
        beast.planning = true;
        try {
            return super.createPath(targets, regionOffset, above, accuracy, range);
        } finally {
            beast.planning = false;
        }
    }

    @Override
    public void tick() {
        if (leapPause > 0) leapPause--;
        if (path != null && !path.isDone() && beast.onGround() && leapPause == 0) {
            int i = path.getNextNodeIndex();
            Vec3 to = path.getEntityPosAtNode(beast, i), from = i > 0 ? path.getEntityPosAtNode(beast, i - 1) : beast.position();
            double dx = to.x - from.x, dz = to.z - from.z, far = Math.abs(dx) + Math.abs(dz);
            // Nodos separados en linea recta: ahi hay una grieta
            if (i > 0 && far > 1.9 && (dx == 0 || dz == 0) && beast.position().distanceToSqr(from.x, beast.getY(), from.z) < 1.1) {
                beast.leapTo(to);
                leapPause = 14;
            }
        }
        super.tick();
    }

    /** Evaluador de casillas: el normal del juego, mas bordes y saltos. */
    private static final class Evaluator extends WalkNodeEvaluator {
        private final Long2FloatOpenHashMap edges = new Long2FloatOpenHashMap();

        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            edges.clear();
        }

        @Override
        public int getNeighbors(Node[] out, Node from) {
            int n = super.getNeighbors(out, from);
            for (int i = 0; i < n; i++) {
                Node node = out[i];
                if (node.costMalus >= 0) node.costMalus = Math.max(node.costMalus, edge(node.x, node.y, node.z));
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (n >= out.length) break;
                Node landing = landing(from, d);
                if (landing != null && !landing.closed) out[n++] = landing;
            }
            return n;
        }

        /** Cuanto molesta tener una caida cerca. */
        private float edge(int x, int y, int z) {
            long key = BlockPos.asLong(x, y, z);
            float known = edges.getOrDefault(key, -1);
            if (known >= 0) return known;
            float cost = 0;
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int px = x + (d.getStepX() > 0 ? 3 : d.getStepX() * 2), pz = z + (d.getStepZ() > 0 ? 3 : d.getStepZ() * 2), drop = 0;
                while (drop < 7 && !solid(at.set(px, y - 1 - drop, pz))) drop++;
                if (drop >= 6) cost += 2.5F;
            }
            edges.put(key, cost);
            return cost;
        }

        private boolean solid(BlockPos pos) { return level.getBlockState(pos).blocksMotion(); }

        /** Repisa al otro lado de una grieta de uno a tres bloques, a una altura parecida. El cuerpo ocupa dos casillas. */
        @Nullable
        private Node landing(Node from, Direction d) {
            int dx = d.getStepX(), dz = d.getStepZ(), sx = d.getAxis() == Direction.Axis.X ? 0 : 1, sz = 1 - sx;
            int bx = from.x + (dx > 0 ? 1 : 0), bz = from.z + (dz > 0 ? 1 : 0);
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            // Justo delante tiene que faltar el suelo
            for (int down = 1; down <= 3; down++) {
                if (solid(at.set(bx + dx, from.y - down, bz + dz)) || solid(at.set(bx + dx + sx, from.y - down, bz + dz + sz))) return null;
            }
            for (int far = 2; far <= 4; far++) {
                for (int up = 1; up >= -1; up--) {
                    int y = from.y + up;
                    if (!solid(at.set(bx + dx * far, y - 1, bz + dz * far)) || !solid(at.set(bx + dx * far + sx, y - 1, bz + dz * far + sz))
                            || !solid(at.set(bx + dx * (far + 1), y - 1, bz + dz * (far + 1)))) continue;
                    // Aire libre por donde vuela, y sitio donde caer
                    for (int i = 1; i <= far + 1; i++) {
                        for (int h = 0; h < 3; h++) {
                            int air = Math.max(from.y, y) + h;
                            if (solid(at.set(bx + dx * i, air, bz + dz * i)) || solid(at.set(bx + dx * i + sx, air, bz + dz * i + sz))) return null;
                        }
                    }
                    if (!level.getFluidState(at.set(bx + dx * far, y, bz + dz * far)).isEmpty()) return null;
                    int nx = bx + dx * far - (dx < 0 ? 1 : 0), nz = bz + dz * far - (dz < 0 ? 1 : 0);
                    Node node = getNode(nx, y, nz);
                    node.type = BlockPathTypes.WALKABLE;
                    node.costMalus = Math.max(node.costMalus, 3);
                    return node;
                }
            }
            return null;
        }
    }

    /** Gira con peso (no se da la vuelta en seco) y salta con la fuerza que pide cada repecho. */
    static final class Control extends MoveControl {
        private final MountainBeast beast;

        Control(MountainBeast beast) {
            super(beast);
            this.beast = beast;
        }

        @Override
        public void tick() {
            if (operation != Operation.MOVE_TO) {
                super.tick();
                return;
            }
            operation = Operation.WAIT;
            double dx = wantedX - beast.getX(), dy = wantedY - beast.getY(), dz = wantedZ - beast.getZ(), flat = dx * dx + dz * dz;
            if (flat + dy * dy < 2.5E-7) {
                beast.setZza(0);
                return;
            }
            float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90, off = Math.abs(Mth.wrapDegrees(want - beast.getYRot()));
            beast.setYRot(rotlerp(beast.getYRot(), want, beast.getTarget() != null ? 16 : 9));
            float speed = (float) (speedModifier * beast.getAttributeValue(Attributes.MOVEMENT_SPEED));
            beast.setSpeed(speed * (off > 75 ? 0.35F : 1 - off / 170));
            BlockPos pos = beast.blockPosition();
            BlockState state = beast.level().getBlockState(pos);
            var shape = state.getCollisionShape(beast.level(), pos);
            boolean ledge = dy > beast.maxUpStep() && flat < 2.6;
            if (ledge || !shape.isEmpty() && beast.getY() < shape.max(Direction.Axis.Y) + pos.getY() - beast.maxUpStep()) {
                beast.jumpHeight = (float) Math.max(1, dy);
                beast.getJumpControl().jump();
                operation = Operation.JUMPING;
            }
        }
    }
}
