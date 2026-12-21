package com.ltw.essentials.grave;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Gravestones: when a player dies, everything they would have dropped goes into a gravestone
 * at that spot instead of lying on the ground, where it could burn, fall or despawn.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class Graves {
    /** How far from the place of death a free spot is looked for. */
    private static final int SEARCH = 6;

    /** Explosions cannot break it, pistons cannot push it, and it has no item: it only ever comes from a death. */
    public static final DeferredBlock<GraveBlock> BLOCK = Essentials.BLOCKS.register("gravestone",
        () -> new GraveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 3600000.0f)
            .sound(SoundType.STONE).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GraveBlockEntity>> BLOCK_ENTITY =
        Essentials.BLOCK_ENTITIES.register("gravestone",
            () -> BlockEntityType.Builder.of(GraveBlockEntity::new, BLOCK.get()).build(null));

    private Graves() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}

    /** Runs last, so drops added by other listeners (a worn backpack, the elytra slot) are buried too. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void drops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !EssentialsConfig.GRAVES.get()) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemEntity drop : event.getDrops()) {
            if (!drop.getItem().isEmpty()) items.add(drop.getItem().copy());
        }
        if (items.isEmpty()) return;
        BlockPos pos = bury(player, items);
        // With nowhere to put a gravestone the drops fall as they always did.
        if (pos == null) return;
        event.setCanceled(true);
        player.sendSystemMessage(Component.translatable("message.ltwessentials.grave_placed", pos.getX(), pos.getY(), pos.getZ()));
    }

    /** Places a gravestone holding {@code items} as near to the player as possible. Null if there is no room. */
    @Nullable
    public static BlockPos bury(ServerPlayer player, List<ItemStack> items) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = findSpot(level, player.blockPosition());
        if (pos == null) return null;
        BlockState state = BLOCK.get().defaultBlockState().setValue(GraveBlock.FACING, player.getDirection().getOpposite());
        level.setBlock(pos, state, 3);
        if (!(level.getBlockEntity(pos) instanceof GraveBlockEntity grave)) return null;
        grave.fill(player.getUUID(), player.getGameProfile().getName(), items, level.getDayTime() / 24000L + 1);
        return pos;
    }

    /**
     * The nearest block that can be replaced, such as air, water, lava or grass. Spots with
     * something to stand on are preferred, so a grave is not left hanging over a cliff.
     */
    @Nullable
    static BlockPos findSpot(ServerLevel level, BlockPos death) {
        int y = Math.max(level.getMinBuildHeight() + 1, Math.min(level.getMaxBuildHeight() - 1, death.getY()));
        BlockPos start = new BlockPos(death.getX(), y, death.getZ());
        BlockPos floating = null;
        for (int radius = 0; radius <= SEARCH; radius++) {
            for (BlockPos pos : BlockPos.betweenClosed(start.offset(-radius, -radius, -radius), start.offset(radius, radius, radius))) {
                int distance = Math.max(Math.abs(pos.getX() - start.getX()),
                    Math.max(Math.abs(pos.getY() - start.getY()), Math.abs(pos.getZ() - start.getZ())));
                if (distance != radius || !free(level, pos)) continue;
                if (!level.getBlockState(pos.below()).canBeReplaced()) return pos.immutable();
                if (floating == null) floating = pos.immutable();
            }
        }
        return floating;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)
            && level.getBlockState(pos).canBeReplaced() && level.getBlockEntity(pos) == null;
    }

    /** Whether {@code player} may open or break this gravestone. */
    static boolean allowed(Player player, GraveBlockEntity grave) {
        return !EssentialsConfig.GRAVE_OWNER_ONLY.get() || grave.isOwner(player) || player.hasPermissions(2);
    }

    @SubscribeEvent
    static void breaking(BlockEvent.BreakEvent event) {
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof GraveBlockEntity grave && !allowed(event.getPlayer(), grave)) {
            event.setCanceled(true);
            event.getPlayer().displayClientMessage(Component.translatable("message.ltwessentials.grave_not_yours", grave.ownerName()), true);
        }
    }
}
