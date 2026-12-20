package com.ltw.essentials.backpack;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * A portable inventory. Its contents live on the item stack in the vanilla container component.
 * Right-click opens it; sneak-right-click wears it, or sets it down when aimed at a block.
 */
public class BackpackItem extends Item {
    private final BackpackTier tier;

    public BackpackItem(BackpackTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public BackpackTier tier() {
        return tier;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
            if (player.isSecondaryUseActive()) Backpacks.wear(serverPlayer, slot);
            else Backpacks.open(serverPlayer, slot);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        // Without sneaking this passes, and the game goes on to use(), which opens the backpack.
        if (player == null || !player.isSecondaryUseActive()) return InteractionResult.PASS;
        BlockPlaceContext place = new BlockPlaceContext(context);
        if (!place.canPlace()) return InteractionResult.FAIL;
        Level level = context.getLevel();
        BlockPos pos = place.getClickedPos();
        BlockState state = Backpacks.BLOCKS.get(tier).get().defaultBlockState()
            .setValue(BackpackBlock.FACING, context.getHorizontalDirection().getOpposite());
        if (!level.isUnobstructed(state, pos, CollisionContext.of(player))) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        if (player.containerMenu instanceof BackpackMenu) player.closeContainer();
        level.setBlock(pos, state, 3);
        if (level.getBlockEntity(pos) instanceof BackpackBlockEntity be) {
            be.setStack(context.getItemInHand().copyWithCount(1));
            context.getItemInHand().shrink(1);
        }
        level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1.0f, 1.0f);
        return InteractionResult.CONSUME;
    }

    /** Keeps backpacks out of shulker boxes, bundles and other backpacks. */
    @Override
    public boolean canFitInsideContainerItems(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        long used = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().count();
        tooltip.add(Component.translatable("tooltip.ltwessentials.backpack", used, tier.slots()).withStyle(ChatFormatting.GRAY));
        for (ItemStack upgrade : stack.getOrDefault(Backpacks.UPGRADES.get(), ItemContainerContents.EMPTY).nonEmptyItems()) {
            tooltip.add(Component.literal("+ ").append(upgrade.getHoverName()).withStyle(ChatFormatting.DARK_AQUA));
        }
        tooltip.add(Component.translatable("tooltip.ltwessentials.backpack_hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
