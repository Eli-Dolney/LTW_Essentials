package com.ltw.essentials.farming;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Right-clicking a fully grown crop harvests it and leaves a freshly planted one behind. The
 * new plant is paid for with one seed out of the harvest. Sneaking skips this.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class Harvesting {
    private Harvesting() {}

    /** The same crop just planted, or null if {@code state} is not a crop that has finished growing. */
    @Nullable
    public static BlockState replanted(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock crop) return crop.isMaxAge(state) ? crop.getStateForAge(0) : null;
        if (block instanceof NetherWartBlock) return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE ? state.setValue(NetherWartBlock.AGE, 0) : null;
        if (block instanceof CocoaBlock) return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE ? state.setValue(CocoaBlock.AGE, 0) : null;
        return null;
    }

    @SubscribeEvent
    static void rightClicked(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        // mayBuild is false in adventure mode, where players cannot change blocks.
        if (event.getHand() != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.isSpectator() || !player.mayBuild()) return;
        if (!EssentialsConfig.RIGHT_CLICK_HARVEST.get()) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (replanted(level.getBlockState(pos)) == null || !player.mayInteract(level, pos)) return;
        if (level instanceof ServerLevel serverLevel) harvest(serverLevel, pos, player);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    /** Harvests the grown crop at {@code pos}. False if there is none. */
    public static boolean harvest(ServerLevel level, BlockPos pos, Player player) {
        BlockState state = level.getBlockState(pos);
        BlockState young = replanted(state);
        if (young == null) return false;
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, player.getMainHandItem());
        ItemStack seed = state.getBlock().getCloneItemStack(level, pos, state);
        for (ItemStack drop : drops) {
            if (!seed.isEmpty() && drop.is(seed.getItem())) {
                drop.shrink(1);
                break;
            }
        }
        level.setBlock(pos, young, 3);
        // 2001 is the block-break effect: the crop's particles and sound.
        level.levelEvent(2001, pos, Block.getId(state));
        for (ItemStack drop : drops) {
            if (!drop.isEmpty()) Block.popResource(level, pos, drop);
        }
        return true;
    }
}
