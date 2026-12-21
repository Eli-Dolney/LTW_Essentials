package com.ltw.essentials.upgrade;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.ltw.essentials.chest.TieredChestBlock;
import com.ltw.essentials.furnace.TieredFurnaceBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Swapping a chest or furnace for a better one where it stands: sneak and right-click it with
 * the better block. What is inside stays inside, and the old block goes to the player.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class InPlaceUpgrades {
    private InPlaceUpgrades() {}

    /** 0 for a single vanilla chest, 1 and up for the metal ones, -1 for anything else. */
    private static int chestRank(BlockState state) {
        if (state.getBlock() instanceof TieredChestBlock chest) return chest.tier().ordinal() + 1;
        // Half of a double chest is left alone: its other half would be orphaned.
        return state.is(Blocks.CHEST) && state.getValue(ChestBlock.TYPE) == ChestType.SINGLE ? 0 : -1;
    }

    private static int furnaceRank(BlockState state) {
        if (state.getBlock() instanceof TieredFurnaceBlock furnace) return furnace.tier().ordinal() + 1;
        return state.is(Blocks.FURNACE) ? 0 : -1;
    }

    /** The block state that {@code held} would put in place of {@code old}, or null if it is not a step up. */
    @Nullable
    public static BlockState upgraded(BlockState old, ItemStack held) {
        if (!(held.getItem() instanceof BlockItem item)) return null;
        BlockState fresh = item.getBlock().defaultBlockState();
        int from = chestRank(old);
        int to = chestRank(fresh);
        if (to > 0 && from >= 0 && from < to) {
            return fresh.setValue(BlockStateProperties.HORIZONTAL_FACING, old.getValue(BlockStateProperties.HORIZONTAL_FACING));
        }
        from = furnaceRank(old);
        to = furnaceRank(fresh);
        if (to > 0 && from >= 0 && from < to) {
            return fresh.setValue(BlockStateProperties.HORIZONTAL_FACING, old.getValue(BlockStateProperties.HORIZONTAL_FACING))
                .setValue(BlockStateProperties.LIT, old.getValue(BlockStateProperties.LIT));
        }
        return null;
    }

    @SubscribeEvent
    static void rightClicked(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || player.isSpectator() || !player.mayBuild() || !EssentialsConfig.UPGRADE_IN_PLACE.get()) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (upgraded(level.getBlockState(pos), event.getItemStack()) == null || !player.mayInteract(level, pos)) return;
        if (level instanceof ServerLevel serverLevel && !upgrade(serverLevel, pos, player, event.getHand())) return;
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    /** Swaps the block at {@code pos} for the better one in the player's hand. False if it is not an upgrade. */
    public static boolean upgrade(ServerLevel level, BlockPos pos, Player player, InteractionHand hand) {
        BlockState old = level.getBlockState(pos);
        ItemStack held = player.getItemInHand(hand);
        BlockState fresh = upgraded(old, held);
        BlockEntity before = level.getBlockEntity(pos);
        if (fresh == null || before == null) return false;
        // A chest that has never been opened still has its loot to roll.
        if (before instanceof RandomizableContainerBlockEntity loot) loot.unpackLootTable(player);
        // Contents, name, and a furnace's heat and stored experience are all in here.
        CompoundTag data = before.saveWithoutMetadata(level.registryAccess());
        // Emptied and detached first, so the old block has nothing to spill or pay out as it goes,
        // and a window someone has open on it shows nothing they could take twice.
        Clearable.tryClear(before);
        level.removeBlockEntity(pos);
        level.setBlock(pos, fresh, 3);
        BlockEntity after = level.getBlockEntity(pos);
        if (after != null) {
            after.loadWithComponents(data, level.registryAccess());
            after.setChanged();
        }
        SoundType sound = fresh.getSoundType(level, pos, player);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0f) / 2.0f, sound.getPitch() * 0.8f);
        ItemStack returned = new ItemStack(old.getBlock());
        held.consume(1, player);
        if (!player.hasInfiniteMaterials() && !player.getInventory().add(returned)) player.drop(returned, false);
        return true;
    }
}
