package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.Set;

/**
 * Abre las puertas de su camino y las cierra solo cuando ya no queda nadie en ellas. Asi dos
 * vecinos no se pelean por la misma puerta abriendola y cerrandola sin pasar.
 */
class DoorGoal extends Goal {
    private final PathfinderMob npc;
    private final Set<BlockPos> opened = new HashSet<>();

    DoorGoal(PathfinderMob npc) { this.npc = npc; }

    @Override
    public boolean canUse() { return true; }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        Path path = npc.getNavigation().getPath();
        if (path != null && !path.isDone()) {
            int next = path.getNextNodeIndex();
            for (int i = Math.max(0, next - 1); i < Math.min(path.getNodeCount(), next + 2); i++) {
                BlockPos pos = path.getNodePos(i);
                if (npc.distanceToSqr(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D) < 4.0D) open(pos);
            }
        }
        if (npc.tickCount % 10 != 0) return;
        opened.removeIf(pos -> {
            BlockState state = npc.level().getBlockState(pos);
            if (!(state.getBlock() instanceof DoorBlock door) || !state.getValue(DoorBlock.OPEN)) return true;
            if (!npc.level().getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(1.2D)).isEmpty()) return false;
            door.setOpen(npc, npc.level(), state, pos, false);
            return true;
        });
    }

    private void open(BlockPos pos) {
        BlockState state = npc.level().getBlockState(pos);
        if (!DoorBlock.isWoodenDoor(state)) return;
        if (!state.getValue(DoorBlock.OPEN)) ((DoorBlock) state.getBlock()).setOpen(npc, npc.level(), state, pos, true);
        opened.add(pos.immutable());
    }
}
