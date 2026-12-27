package com.miejercito;

import com.miejercito.reino.Kingdom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Las mercancias del reino estan de verdad en cofres y barriles. El reino recuerda cuales
 * son y cuenta lo que hay dentro; lo que venia de partidas antiguas sigue en el apunte.
 */
public final class Storage {
    private Storage() {}

    @Nullable
    private static Container container(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity ? (Container) entity : null;
    }

    /** Cofres de un puesto: los de su edificio o, si la mesa va suelta, los que tenga cerca. */
    static List<BlockPos> chestsFor(ServerLevel level, Kingdom k, BlockPos station) {
        BlockPos from = station.offset(-6, -2, -6), to = station.offset(6, 3, 6);
        for (Kingdom.Site site : k.sites) {
            Blueprints.Layout layout = Blueprints.get(Building.valueOf(site.type()),
                    Rotation.values()[site.rotation()]);
            BlockPos low = site.pos(), high = low.offset(layout.width() - 1, layout.height() - 1, layout.depth() - 1);
            if (station.getX() >= low.getX() && station.getX() <= high.getX()
                    && station.getZ() >= low.getZ() && station.getZ() <= high.getZ()
                    && station.getY() >= low.getY() - 1 && station.getY() <= high.getY()) {
                from = low;
                to = high;
                break;
            }
        }
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (level.getBlockState(pos).hasBlockEntity() && container(level, pos) != null) found.add(pos.immutable());
        }
        found.sort(Comparator.comparingDouble(p -> p.distSqr(station)));
        for (BlockPos pos : found) k.storage.add(pos);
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

    /** Cofres conocidos que estan cargados; olvida los que ya no existen. */
    private static List<Container> loaded(ServerLevel level, Kingdom k) {
        List<Container> list = new ArrayList<>();
        for (Iterator<BlockPos> it = k.storage.iterator(); it.hasNext(); ) {
            BlockPos pos = it.next();
            if (!level.isLoaded(pos)) continue;
            Container chest = container(level, pos);
            if (chest == null) it.remove();
            else list.add(chest);
        }
        return list;
    }

    /** Hay cofres del reino en zonas que ahora no estan cargadas. */
    public static boolean partial(ServerLevel level, Kingdom k) {
        return k.storage.stream().anyMatch(p -> !level.isLoaded(p));
    }

    public static int count(ServerLevel level, Kingdom k, Kingdom.Good good) {
        int total = k.stock(good);
        for (Container chest : loaded(level, k)) {
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack stack = chest.getItem(i);
                if (ModContent.goodOf(stack) == good) total += stack.getCount();
            }
        }
        return total;
    }

    /** Gasta hasta esa cantidad y devuelve cuanto se ha gastado. */
    public static int take(ServerLevel level, Kingdom k, Kingdom.Good good, int amount) {
        int left = amount;
        int old = Math.min(left, k.stock(good));
        k.add(good, -old);
        left -= old;
        for (Container chest : loaded(level, k)) {
            for (int i = 0; i < chest.getContainerSize() && left > 0; i++) {
                ItemStack stack = chest.getItem(i);
                if (ModContent.goodOf(stack) != good) continue;
                int used = Math.min(left, stack.getCount());
                stack.shrink(used);
                left -= used;
                chest.setChanged();
            }
        }
        return amount - left;
    }
}
