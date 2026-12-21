package com.ltw.essentials.chest;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The open-chest window: the chest's grid first, then the player's inventory. */
public class TieredChestMenu extends AbstractContainerMenu {
    public static final int GRID_TOP = 18;
    public static final int SLOT_SIZE = 18;

    private final ChestTier tier;
    private final Container container;

    /** Client side: the grade arrives in the open-menu packet. */
    public TieredChestMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, ChestTier.values()[buf.readVarInt()], null);
    }

    public TieredChestMenu(int id, Inventory inventory, ChestTier tier, Container chest) {
        super(Chests.MENU.get(), id);
        this.tier = tier;
        this.container = chest != null ? chest : new SimpleContainer(tier.slots());
        container.startOpen(inventory.player);
        for (int row = 0; row < tier.rows(); row++) {
            for (int col = 0; col < tier.cols(); col++) {
                addSlot(new Slot(container, row * tier.cols() + col, 8 + col * SLOT_SIZE, GRID_TOP + row * SLOT_SIZE));
            }
        }
        int left = inventoryLeft(tier);
        int top = inventoryTop(tier);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, 9 + row * 9 + col, left + col * SLOT_SIZE, top + row * SLOT_SIZE));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, left + col * SLOT_SIZE, top + 58));
    }

    /** The player's inventory is centred under a grid that may be wider than it. */
    public static int inventoryLeft(ChestTier tier) {
        return 8 + (tier.cols() - 9) * SLOT_SIZE / 2;
    }

    public static int inventoryTop(ChestTier tier) {
        return GRID_TOP + tier.rows() * SLOT_SIZE + 13;
    }

    public ChestTier tier() {
        return tier;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int chestEnd = tier.slots();
        if (index < chestEnd) {
            if (!moveItemStackTo(stack, chestEnd, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, chestEnd, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }
}
