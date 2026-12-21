package com.ltw.essentials.workbench;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * The workbench window. Slot 0 is the result, 1 to 9 the grid, then the player's inventory, the
 * same order as a crafting table. On the server the grid is the block's own list, so closing the
 * window leaves the items on the table, and two players can work at one table together.
 */
public class WorkbenchMenu extends AbstractContainerMenu {
    private static final int RESULT = 0;
    private static final int GRID_START = 1;
    private static final int INVENTORY_START = 10;
    private static final int HOTBAR_START = 37;
    private static final int END = 46;

    private final Player player;
    /** Null on the client, which only mirrors the server. */
    @Nullable private final WorkbenchBlockEntity bench;
    private final CraftingContainer grid;
    private final ResultContainer result = new ResultContainer();
    /** The bench revision the result was last worked out for. */
    private int seenRevision = -1;

    /** Client side. The block position in the packet is not needed here: every slot is synced by the server. */
    public WorkbenchMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, (WorkbenchBlockEntity) null);
        buf.readBlockPos();
    }

    public WorkbenchMenu(int id, Inventory inventory, @Nullable WorkbenchBlockEntity bench) {
        super(Workbenches.MENU.get(), id);
        this.player = inventory.player;
        this.bench = bench;
        NonNullList<ItemStack> items = bench != null ? bench.items() : NonNullList.withSize(9, ItemStack.EMPTY);
        // The grid's own setChanged does nothing, and merging into a stack or taking part of one
        // changes the count in place and reports it only that way. Without this the table would
        // not be saved, nor the result refreshed, after such a change.
        this.grid = new TransientCraftingContainer(this, 3, 3, items) {
            @Override
            public void setChanged() {
                slotsChanged(this);
            }
        };
        addSlot(new ResultSlot(player, grid, result, 0, 124, 35));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) addSlot(new Slot(grid, col + row * 3, 30 + col * 18, 17 + row * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, 142));
    }

    /** The grid calls this whenever one of its slots changes. */
    @Override
    public void slotsChanged(Container container) {
        if (bench == null) return;
        bench.contentsChanged();
        updateResult();
    }

    /** Someone else at the same table changed the grid: work the result out again for this window too. */
    @Override
    public void broadcastChanges() {
        if (bench != null && bench.revision() != seenRevision) updateResult();
        super.broadcastChanges();
    }

    /**
     * Two players can share a table, and both clicks can arrive in the same tick. The result is
     * checked against the grid again before every click, so nobody takes a result whose
     * ingredients the other player has just used.
     */
    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        if (bench != null && bench.revision() != seenRevision) updateResult();
        super.clicked(slotId, button, type, player);
    }

    /** The same steps a vanilla crafting table takes to fill its result slot. */
    private void updateResult() {
        if (bench == null || !(player instanceof ServerPlayer serverPlayer)) return;
        seenRevision = bench.revision();
        Level level = player.level();
        CraftingInput input = grid.asCraftInput();
        ItemStack crafted = ItemStack.EMPTY;
        Optional<RecipeHolder<CraftingRecipe>> match = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (match.isPresent() && result.setRecipeUsed(level, serverPlayer, match.get())) {
            ItemStack assembled = match.get().value().assemble(input, level.registryAccess());
            if (assembled.isItemEnabled(level.enabledFeatures())) crafted = assembled;
        }
        result.setItem(0, crafted);
        setRemoteSlot(RESULT, crafted);
        serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), RESULT, crafted));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == RESULT) {
            stack.getItem().onCraftedBy(stack, player.level(), player);
            if (!moveItemStackTo(stack, INVENTORY_START, END, true)) return ItemStack.EMPTY;
            slot.onQuickCraft(stack, original);
        } else if (index >= INVENTORY_START) {
            // From the inventory: into the grid first, otherwise between the main rows and the hotbar.
            if (!moveItemStackTo(stack, GRID_START, INVENTORY_START, false)) {
                boolean moved = index < HOTBAR_START ? moveItemStackTo(stack, HOTBAR_START, END, false)
                    : moveItemStackTo(stack, INVENTORY_START, HOTBAR_START, false);
                if (!moved) return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, INVENTORY_START, END, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        if (index == RESULT) player.drop(stack, false);
        return original;
    }

    /** Double-click gathering must not pull the result out as if it were a loose item. */
    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != result && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public boolean stillValid(Player player) {
        return bench == null || (!bench.isRemoved() && Container.stillValidBlockEntity(bench, player));
    }
}
