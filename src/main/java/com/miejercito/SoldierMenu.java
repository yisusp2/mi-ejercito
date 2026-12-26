package com.miejercito;

import com.miejercito.compat.CuriosCompat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.items.wrapper.CombinedInvWrapper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 6 huecos de equipo + 9 de mochila + inventario del jugador + ranuras Curios. */
public class SoldierMenu extends AbstractContainerMenu {
    private static final int SOLDIER_SLOTS = 6 + SoldierEntity.BACKPACK_SIZE;
    private static final int PLAYER_END = SOLDIER_SLOTS + 36;

    @Nullable private final SoldierEntity soldier;
    private final Container container;
    /** Nombre de la ranura Curios de cada hueco extra. */
    private final List<String> curioIds;

    public static void writeNetwork(FriendlyByteBuf buf, SoldierEntity soldier) {
        buf.writeInt(soldier.getId());
        buf.writeCollection(curioIds(CuriosCompat.slots(soldier)), FriendlyByteBuf::writeUtf);
    }

    /** Cliente: el contenido llega sincronizado desde el servidor. */
    public static SoldierMenu fromNetwork(int id, Inventory inventory, FriendlyByteBuf buf) {
        SoldierEntity soldier = inventory.player.level().getEntity(buf.readInt()) instanceof SoldierEntity s ? s : null;
        List<String> ids = buf.readList(FriendlyByteBuf::readUtf);
        return new SoldierMenu(id, inventory, soldier, new SimpleContainer(SOLDIER_SLOTS),
                new ItemStackHandler(ids.size()), ids);
    }

    /** Servidor. */
    public SoldierMenu(int id, Inventory inventory, SoldierEntity soldier) {
        this(id, inventory, soldier, CuriosCompat.slots(soldier));
    }

    private SoldierMenu(int id, Inventory inventory, SoldierEntity soldier,
                        Map<String, IItemHandlerModifiable> curios) {
        this(id, inventory, soldier, new SoldierContainer(soldier),
                new CombinedInvWrapper(curios.values().toArray(new IItemHandlerModifiable[0])), curioIds(curios));
    }

    private static List<String> curioIds(Map<String, IItemHandlerModifiable> curios) {
        List<String> ids = new ArrayList<>();
        curios.forEach((name, handler) -> {
            for (int i = 0; i < handler.getSlots(); i++) ids.add(name);
        });
        return ids;
    }

    private SoldierMenu(int id, Inventory inventory, @Nullable SoldierEntity soldier, Container container,
                        IItemHandlerModifiable curios, List<String> curioIds) {
        super(MiEjercito.SOLDIER_MENU.get(), id);
        this.soldier = soldier;
        this.container = container;
        this.curioIds = curioIds;

        for (int i = 0; i < 4; i++) {
            addSlot(new Slot(container, i, 8, 18 + i * 18));    // casco, pecho, piernas, botas
        }
        addSlot(new Slot(container, 4, 77, 54));                // mano principal
        addSlot(new Slot(container, 5, 77, 72));                // mano secundaria
        for (int i = 0; i < SoldierEntity.BACKPACK_SIZE; i++) {
            addSlot(new Slot(container, 6 + i, 98 + (i % 3) * 18, 36 + (i / 3) * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 104 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 162));
        }
        for (int i = 0; i < curioIds.size(); i++) {
            String name = curioIds.get(i);
            addSlot(new SlotItemHandler(curios, i, 184 + (i % 5) * 18, 108 + (i / 5) * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return fitsCurio(stack, name);
                }
            });
        }
    }

    /** Cada ranura admite los objetos con su etiqueta curios (asi vienen los de Artifacts). */
    private static boolean fitsCurio(ItemStack stack, String name) {
        return stack.is(ItemTags.create(new ResourceLocation("curios", name)))
                || stack.is(ItemTags.create(new ResourceLocation("curios", "curio")));
    }

    public int curioCount() { return curioIds.size(); }

    /** Nombre de la ranura Curios de un hueco, o null si es un hueco normal. */
    @Nullable
    public String curioName(Slot slot) {
        int i = slot.index - PLAYER_END;
        return i >= 0 && i < curioIds.size() ? curioIds.get(i) : null;
    }

    /** Botones de la pantalla: 0 = cambiar escuadron, 1 = dar o quitar el mando. */
    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (soldier == null || !stillValid(player)) return false;
        if (button == 0) soldier.cycleSquad();
        else if (button == 1) soldier.toggleLeader();
        else return false;
        return true;
    }

    @Nullable
    public SoldierEntity getSoldier() { return soldier; }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem().copy();
        ItemStack copy = stack.copy();
        boolean moved;
        if (index < SOLDIER_SLOTS || index >= PLAYER_END) {
            moved = moveItemStackTo(stack, SOLDIER_SLOTS, PLAYER_END, true);
        } else {
            // Primero Curios, luego su sitio de equipo y por ultimo la mochila
            int equip = switch (net.minecraft.world.entity.Mob.getEquipmentSlotForItem(stack)) {
                case HEAD -> 0;
                case CHEST -> 1;
                case LEGS -> 2;
                case FEET -> 3;
                case OFFHAND -> 5;
                case MAINHAND -> 4;
            };
            moved = moveItemStackTo(stack, PLAYER_END, slots.size(), false)
                    || moveItemStackTo(stack, equip, equip + 1, false)
                    || moveItemStackTo(stack, 6, SOLDIER_SLOTS, false);
        }
        if (!moved) return ItemStack.EMPTY;
        slot.set(stack.isEmpty() ? ItemStack.EMPTY : stack);
        return copy;
    }
}
