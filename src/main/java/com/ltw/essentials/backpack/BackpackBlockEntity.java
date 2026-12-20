package com.ltw.essentials.backpack;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A backpack standing in the world. It keeps the whole item, so contents, upgrades and name survive pick-up. */
public class BackpackBlockEntity extends BlockEntity {
    private ItemStack stack = ItemStack.EMPTY;
    /** Whoever has the window open. One at a time, because each window edits its own copy of the contents. */
    @Nullable private Player user;

    public BackpackBlockEntity(BlockPos pos, BlockState state) {
        super(Backpacks.BLOCK_ENTITY.get(), pos, state);
    }

    public ItemStack stack() {
        return stack;
    }

    public void setStack(ItemStack stack) {
        this.stack = stack;
        setChanged();
    }

    /** Claims the backpack for {@code player}. False if someone else still has it open. */
    public boolean claim(Player player) {
        boolean inUse = user != null && user != player && user.isAlive()
            && user.containerMenu instanceof BackpackMenu menu && menu.isEditing(stack);
        if (inUse) return false;
        user = player;
        return true;
    }

    public void release(Player player) {
        if (user == player) user = null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!stack.isEmpty()) tag.put("backpack", stack.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stack = tag.contains("backpack") ? ItemStack.parseOptional(registries, tag.getCompound("backpack")) : ItemStack.EMPTY;
    }
}
