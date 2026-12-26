package com.miejercito;

import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Vista del equipo y la mochila del soldado como un inventario. */
public class SoldierContainer implements Container {
    private static final EquipmentSlot[] EQUIPMENT = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    private final SoldierEntity soldier;

    public SoldierContainer(SoldierEntity soldier) { this.soldier = soldier; }

    @Override
    public int getContainerSize() { return EQUIPMENT.length + SoldierEntity.BACKPACK_SIZE; }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < getContainerSize(); i++) {
            if (!getItem(i).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot < EQUIPMENT.length
                ? soldier.getItemBySlot(EQUIPMENT[slot])
                : soldier.getBackpack().getItem(slot - EQUIPMENT.length);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot >= EQUIPMENT.length) {
            return soldier.getBackpack().removeItem(slot - EQUIPMENT.length, amount);
        }
        return ContainerHelper.removeItem(List.of(getItem(slot)), 0, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = getItem(slot);
        setItem(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot < EQUIPMENT.length) soldier.setItemSlot(EQUIPMENT[slot], stack);
        else soldier.getBackpack().setItem(slot - EQUIPMENT.length, stack);
    }

    @Override
    public void setChanged() {}

    @Override
    public boolean stillValid(Player player) {
        return soldier.isAlive() && soldier.isOwnedBy(player) && player.distanceToSqr(soldier) < 64.0D;
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < getContainerSize(); i++) setItem(i, ItemStack.EMPTY);
    }
}
