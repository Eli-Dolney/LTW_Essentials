package com.ltw.essentials.chest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.state.BlockState;

/** A metal chest's storage. Its size comes from the block's grade. */
public class TieredChestBlockEntity extends BaseContainerBlockEntity {
    private final ChestTier tier;
    private NonNullList<ItemStack> items;
    /** How many players have the chest open, for the open and close sounds. Not saved. */
    private int viewers;
    /** Client side: how far the lid is open. */
    private final ChestLidController lid = new ChestLidController();
    private static final int EVENT_VIEWERS = 1;

    public TieredChestBlockEntity(BlockPos pos, BlockState state) {
        super(Chests.BLOCK_ENTITY.get(), pos, state);
        this.tier = state.getBlock() instanceof TieredChestBlock block ? block.tier() : ChestTier.IRON;
        this.items = NonNullList.withSize(tier.slots(), ItemStack.EMPTY);
    }

    public ChestTier tier() {
        return tier;
    }

    @Override
    public int getContainerSize() {
        return tier.slots();
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new TieredChestMenu(id, inventory, tier, this);
    }

    @Override
    public void startOpen(Player player) {
        if (player.isSpectator()) return;
        if (viewers++ == 0) sound(SoundEvents.CHEST_OPEN);
        tellViewers();
    }

    @Override
    public void stopOpen(Player player) {
        if (player.isSpectator()) return;
        viewers = Math.max(0, viewers - 1);
        if (viewers == 0) sound(SoundEvents.CHEST_CLOSE);
        tellViewers();
    }

    /** Tells nearby clients whether the lid should be up. */
    private void tellViewers() {
        if (level != null && !level.isClientSide) level.blockEvent(worldPosition, getBlockState().getBlock(), EVENT_VIEWERS, viewers);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id != EVENT_VIEWERS) return super.triggerEvent(id, param);
        lid.shouldBeOpen(param > 0);
        return true;
    }

    void tickLid() {
        lid.tickLid();
    }

    /** 0 for shut, 1 for wide open. */
    public float openness(float partialTick) {
        return lid.getOpenness(partialTick);
    }

    private void sound(SoundEvent event) {
        if (level == null || level.isClientSide) return;
        level.playSound(null, worldPosition, event, SoundSource.BLOCKS, 0.5f, level.random.nextFloat() * 0.1f + 0.75f);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(tier.slots(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
    }
}
