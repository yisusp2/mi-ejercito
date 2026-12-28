package com.miejercito;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Los cofres y barriles donde cada vecino guarda lo que produce. */
public final class Storage {
    private Storage() {}

    @Nullable
    private static Container container(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity ? (Container) entity : null;
    }

    /** Los que hay alrededor de su puesto de trabajo, del mas cercano al mas lejano. */
    static List<BlockPos> chestsFor(ServerLevel level, BlockPos station) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(station.offset(-6, -2, -6), station.offset(6, 3, 6))) {
            if (level.getBlockState(pos).hasBlockEntity() && container(level, pos) != null) found.add(pos.immutable());
        }
        found.sort(Comparator.comparingDouble(p -> p.distSqr(station)));
        return found;
    }

    /** Mete lo que quepa en esos cofres y devuelve lo que sobra. */
    static ItemStack insert(ServerLevel level, List<BlockPos> chests, ItemStack stack) {
        ItemStack left = stack.copy();
        for (BlockPos pos : chests) {
            Container chest = container(level, pos);
            if (chest == null) continue;
            // Primero completa montones y despues usa huecos vacios
            for (int pass = 0; pass < 2 && !left.isEmpty(); pass++) {
                for (int i = 0; i < chest.getContainerSize() && !left.isEmpty(); i++) {
                    ItemStack there = chest.getItem(i);
                    if (pass == 0 && !there.isEmpty() && ItemStack.isSameItemSameTags(there, left)) {
                        int move = Math.min(left.getCount(), there.getMaxStackSize() - there.getCount());
                        if (move <= 0) continue;
                        there.grow(move);
                        left.shrink(move);
                        chest.setChanged();
                    } else if (pass == 1 && there.isEmpty()) {
                        chest.setItem(i, left.split(left.getMaxStackSize()));
                        chest.setChanged();
                    }
                }
            }
            if (left.isEmpty()) break;
        }
        return left;
    }
}
