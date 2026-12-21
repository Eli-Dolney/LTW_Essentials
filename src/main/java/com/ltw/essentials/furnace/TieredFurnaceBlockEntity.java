package com.ltw.essentials.furnace;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Runs the vanilla furnace step more than once a tick. That speeds up smelting and fuel burn
 * together, so a piece of coal still smelts eight items, just sooner.
 */
public class TieredFurnaceBlockEntity extends AbstractFurnaceBlockEntity {
    /** Furnace steps owed. A speed of 1.5 adds 1.5 each tick, giving one step and two steps in turn. */
    private float owed;

    public TieredFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(Furnaces.BLOCK_ENTITY.get(), pos, state, RecipeType.SMELTING);
    }

    static void tick(Level level, BlockPos pos, BlockState state, TieredFurnaceBlockEntity furnace) {
        float speed = state.getBlock() instanceof TieredFurnaceBlock block ? block.tier().speed() : 1.0f;
        furnace.owed += speed;
        while (furnace.owed >= 1.0f) {
            furnace.owed -= 1.0f;
            // A step can light or put out the furnace, which swaps the block state.
            BlockState current = level.getBlockState(pos);
            if (!(current.getBlock() instanceof TieredFurnaceBlock)) return;
            AbstractFurnaceBlockEntity.serverTick(level, pos, current, furnace);
        }
    }

    @Override
    protected Component getDefaultName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new FurnaceMenu(id, inventory, this, dataAccess);
    }
}
