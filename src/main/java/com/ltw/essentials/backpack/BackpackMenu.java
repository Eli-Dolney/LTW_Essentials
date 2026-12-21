package com.ltw.essentials.backpack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.Unit;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * The open-backpack window. Slots come in this order: the storage grid, the upgrade column,
 * then the player's inventory. A backpack opened from the inventory stays there, so its slot is
 * locked: moving the item mid-edit would let its contents be saved to the wrong place.
 */
public class BackpackMenu extends AbstractContainerMenu {
    public static final int GRID_TOP = 18;
    public static final int SLOT_SIZE = 18;
    /** Upgrade slots sit in a tab that hangs off the left edge of the window. */
    public static final int UPGRADE_LEFT = -20;

    private final BackpackTier tier;
    private final BackpackSource.Kind kind;
    private final int lockedSlot;
    /** Null on the client, which only mirrors the server. */
    @Nullable private final BackpackSource source;
    private final SimpleContainer container;
    private final SimpleContainer upgrades;

    /** Client side: tier, kind and locked slot arrive in the open-menu packet. */
    public BackpackMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, BackpackTier.values()[buf.readVarInt()], BackpackSource.Kind.values()[buf.readVarInt()], buf.readVarInt() - 1, null);
    }

    public BackpackMenu(int id, Inventory inventory, BackpackTier tier, BackpackSource source) {
        this(id, inventory, tier, source.kind(), source.lockedSlot(), source);
    }

    private BackpackMenu(int id, Inventory inventory, BackpackTier tier, BackpackSource.Kind kind, int lockedSlot, @Nullable BackpackSource source) {
        super(Backpacks.MENU.get(), id);
        this.tier = tier;
        this.kind = kind;
        this.lockedSlot = lockedSlot;
        this.source = source;
        this.container = new SimpleContainer(tier.slots());
        this.upgrades = new SimpleContainer(tier.upgradeSlots());
        if (source != null) {
            ItemStack stack = source.stack();
            stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(container.getItems());
            stack.getOrDefault(Backpacks.UPGRADES.get(), ItemContainerContents.EMPTY).copyInto(upgrades.getItems());
            container.addListener(changed -> save());
            upgrades.addListener(changed -> save());
        }

        for (int row = 0; row < tier.rows(); row++) {
            for (int col = 0; col < tier.cols(); col++) {
                addSlot(new Slot(container, row * tier.cols() + col, 8 + col * SLOT_SIZE, GRID_TOP + row * SLOT_SIZE) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return stack.canFitInsideContainerItems();
                    }
                });
            }
        }
        for (int i = 0; i < tier.upgradeSlots(); i++) {
            addSlot(new Slot(upgrades, i, UPGRADE_LEFT, GRID_TOP + i * SLOT_SIZE) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof UpgradeItem upgrade && !hasUpgrade(upgrade.type());
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                /** The switch belongs to the slot: a module taken out is an ordinary one again and stacks with others. */
                @Override
                public void onTake(Player player, ItemStack stack) {
                    stack.remove(Backpacks.UPGRADE_OFF.get());
                    super.onTake(player, stack);
                }
            });
        }
        int left = inventoryLeft(tier);
        int top = inventoryTop(tier);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addPlayerSlot(inventory, 9 + row * 9 + col, left + col * SLOT_SIZE, top + row * SLOT_SIZE);
        }
        for (int col = 0; col < 9; col++) addPlayerSlot(inventory, col, left + col * SLOT_SIZE, top + 58);
    }

    public static int inventoryLeft(BackpackTier tier) {
        return 8 + (tier.cols() - 9) * SLOT_SIZE / 2;
    }

    public static int inventoryTop(BackpackTier tier) {
        return GRID_TOP + tier.rows() * SLOT_SIZE + 13;
    }

    private void addPlayerSlot(Inventory inventory, int index, int x, int y) {
        if (index != lockedSlot) {
            addSlot(new Slot(inventory, index, x, y));
            return;
        }
        addSlot(new Slot(inventory, index, x, y) {
            @Override
            public boolean mayPickup(Player player) {
                return false;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
    }

    public BackpackTier tier() {
        return tier;
    }

    public BackpackSource.Kind kind() {
        return kind;
    }

    public int lockedSlot() {
        return lockedSlot;
    }

    /** True when this menu is the one editing {@code stack}. */
    public boolean isEditing(ItemStack stack) {
        return source != null && source.stack() == stack;
    }

    /** The live storage list. Call {@link #contentsChanged()} after changing it. */
    public NonNullList<ItemStack> items() {
        return container.getItems();
    }

    public void contentsChanged() {
        container.setChanged();
    }

    public boolean isUpgradeSlot(int slotId) {
        return slotId >= tier.slots() && slotId < tier.slots() + tier.upgradeSlots();
    }

    private static void toggleUpgrade(Slot slot) {
        ItemStack module = slot.getItem().copy();
        if (Backpacks.switchedOff(module)) module.remove(Backpacks.UPGRADE_OFF.get());
        else module.set(Backpacks.UPGRADE_OFF.get(), Unit.INSTANCE);
        slot.set(module);
    }

    private boolean hasUpgrade(UpgradeType type) {
        for (ItemStack stack : upgrades.getItems()) {
            if (stack.getItem() instanceof UpgradeItem upgrade && upgrade.type() == type) return true;
        }
        return false;
    }

    private void save() {
        if (source == null) return;
        ItemStack stack = source.stack();
        // An emptied stack is one that has left: the real backpack is elsewhere and must not be written over.
        if (stack.isEmpty()) return;
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(container.getItems()));
        stack.set(Backpacks.UPGRADES.get(), ItemContainerContents.fromItems(upgrades.getItems()));
        source.changed();
    }

    /** Merges partial stacks, then orders everything by item id. */
    public void sort() {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack stack : container.getItems()) {
            if (stack.isEmpty()) continue;
            ItemStack rest = stack.copy();
            for (ItemStack into : merged) {
                if (rest.isEmpty()) break;
                if (!ItemStack.isSameItemSameComponents(into, rest)) continue;
                int moved = Math.min(rest.getCount(), into.getMaxStackSize() - into.getCount());
                into.grow(moved);
                rest.shrink(moved);
            }
            if (!rest.isEmpty()) merged.add(rest);
        }
        merged.sort(Comparator.comparing((ItemStack s) -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString())
            .thenComparing(s -> -s.getCount()));
        container.clearContent();
        for (int i = 0; i < merged.size(); i++) container.setItem(i, merged.get(i));
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        // A number-key or offhand swap names its inventory slot in `button`, bypassing the lock.
        if (clickType == ClickType.SWAP && button == lockedSlot) return;
        // Right-clicking an installed upgrade with nothing on the cursor switches it off or on.
        if (clickType == ClickType.PICKUP && button == 1 && isUpgradeSlot(slotId) && getCarried().isEmpty() && slots.get(slotId).hasItem()) {
            toggleUpgrade(slots.get(slotId));
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int storageEnd = tier.slots();
        int upgradeEnd = storageEnd + tier.upgradeSlots();
        if (index < upgradeEnd) {
            boolean off = isUpgradeSlot(index) && stack.remove(Backpacks.UPGRADE_OFF.get()) != null;
            if (!moveItemStackTo(stack, upgradeEnd, slots.size(), true)) {
                if (off) stack.set(Backpacks.UPGRADE_OFF.get(), Unit.INSTANCE);
                return ItemStack.EMPTY;
            }
        } else {
            // Upgrades go to their own column first; anything else, or a duplicate upgrade, goes to storage.
            boolean moved = stack.getItem() instanceof UpgradeItem && moveItemStackTo(stack, storageEnd, upgradeEnd, false);
            if (!moved && !moveItemStackTo(stack, 0, storageEnd, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return source == null || source.valid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (source != null) source.closed(player);
    }
}
