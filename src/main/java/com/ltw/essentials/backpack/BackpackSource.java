package com.ltw.essentials.backpack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Where an open backpack lives: an inventory slot, the player's back, or a placed block. */
public interface BackpackSource {
    enum Kind { INVENTORY, WORN, BLOCK }

    Kind kind();

    /** The live stack the menu edits. */
    ItemStack stack();

    /**
     * False once the backpack has moved, so the menu closes instead of saving to a stale stack.
     * The stack must also still hold something: dropping an item leaves the very same stack
     * object in its slot with a count of zero, while a copy with the full contents falls to the ground.
     */
    boolean valid(Player player);

    /** Player-inventory slot that must not be touched while the menu is open, or -1. */
    default int lockedSlot() {
        return -1;
    }

    /** Called after the stack's contents were rewritten. */
    default void changed() {}

    default void closed(Player player) {}

    static BackpackSource inventory(int slot, ItemStack stack) {
        return new BackpackSource() {
            @Override public Kind kind() { return Kind.INVENTORY; }
            @Override public ItemStack stack() { return stack; }
            @Override public boolean valid(Player player) { return !stack.isEmpty() && player.getInventory().getItem(slot) == stack; }
            @Override public int lockedSlot() { return slot; }
        };
    }

    static BackpackSource worn(ItemStack stack) {
        return new BackpackSource() {
            @Override public Kind kind() { return Kind.WORN; }
            @Override public ItemStack stack() { return stack; }
            @Override public boolean valid(Player player) { return !stack.isEmpty() && player.getData(Backpacks.WORN) == stack; }
        };
    }

    static BackpackSource block(BackpackBlockEntity be) {
        ItemStack stack = be.stack();
        return new BackpackSource() {
            @Override public Kind kind() { return Kind.BLOCK; }
            @Override public ItemStack stack() { return stack; }

            @Override
            public boolean valid(Player player) {
                return !stack.isEmpty() && !be.isRemoved() && be.stack() == stack && player.distanceToSqr(be.getBlockPos().getCenter()) < 64.0;
            }

            @Override public void changed() { be.setChanged(); }
            @Override public void closed(Player player) { be.release(player); }
        };
    }
}
