package com.ltw.essentials.grave;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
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
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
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
    /** Experience on its way into a gravestone, by player. Entries live for an instant, inside one death. */
    private static final Map<UUID, Integer> PENDING_XP = new HashMap<>();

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

    /**
     * The game works out a dead player's experience just before their items. It is held here for
     * the moment between the two, so the gravestone can take both.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void experience(LivingExperienceDropEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !EssentialsConfig.GRAVES.get() || !EssentialsConfig.GRAVE_XP.get()) return;
        int points = event.getDroppedExperience();
        // Nothing dropped means the world keeps inventories (or the player is a spectator): they keep their levels too.
        if (points <= 0) return;
        if (EssentialsConfig.GRAVE_ALL_XP.get()) points = Math.max(points, totalPoints(player));
        PENDING_XP.put(player.getUUID(), points);
        event.setCanceled(true);
    }

    /** Every experience point a player holds: what their levels cost plus the part-filled bar. */
    static int totalPoints(Player player) {
        int level = player.experienceLevel;
        long forLevels;
        if (level <= 16) forLevels = (long) level * level + 6L * level;
        else if (level <= 31) forLevels = Math.round(2.5 * level * level - 40.5 * level + 360);
        else forLevels = Math.round(4.5 * level * level - 162.5 * level + 2220);
        long total = forLevels + Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /** Runs last, so drops added by other listeners (a worn backpack, the elytra slot) are buried too. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void drops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Integer held = PENDING_XP.remove(player.getUUID());
        int points = held == null ? 0 : held;
        List<ItemStack> items = new ArrayList<>();
        // Someone else has already taken charge of the items: only the experience is left to place.
        if (!event.isCanceled() && EssentialsConfig.GRAVES.get()) {
            for (ItemEntity drop : event.getDrops()) {
                if (!drop.getItem().isEmpty()) items.add(drop.getItem().copy());
            }
        }
        if (items.isEmpty() && points <= 0) return;
        BlockPos pos = bury(player, items, points);
        if (pos == null) {
            // With nowhere to put a gravestone everything falls as it always did.
            if (points > 0) ExperienceOrb.award(player.serverLevel(), player.position(), points);
            return;
        }
        event.setCanceled(true);
        player.sendSystemMessage(Component.translatable("message.ltwessentials.grave_placed", pos.getX(), pos.getY(), pos.getZ()));
    }

    @SubscribeEvent
    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING_XP.remove(event.getEntity().getUUID());
    }

    /** Places a gravestone holding {@code items} as near to the player as possible. Null if there is no room. */
    @Nullable
    public static BlockPos bury(ServerPlayer player, List<ItemStack> items) {
        return bury(player, items, 0);
    }

    /** As above, with experience points for the gravestone to keep as well. */
    @Nullable
    public static BlockPos bury(ServerPlayer player, List<ItemStack> items, int experience) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = findSpot(level, player, player.blockPosition());
        if (pos == null) return null;
        BlockState state = BLOCK.get().defaultBlockState().setValue(GraveBlock.FACING, player.getDirection().getOpposite());
        level.setBlock(pos, state, 3);
        if (!(level.getBlockEntity(pos) instanceof GraveBlockEntity grave)) return null;
        grave.fill(player.getUUID(), player.getGameProfile().getName(), items, level.getDayTime() / 24000L + 1, experience);
        return pos;
    }

    /**
     * The nearest block that can be replaced, such as air, water, lava or grass. Spots with
     * something to stand on are preferred, so a grave is not left hanging over a cliff.
     */
    @Nullable
    static BlockPos findSpot(ServerLevel level, ServerPlayer player, BlockPos death) {
        int y = Math.max(level.getMinBuildHeight() + 1, Math.min(level.getMaxBuildHeight() - 1, death.getY()));
        BlockPos start = new BlockPos(death.getX(), y, death.getZ());
        BlockPos floating = null;
        for (int radius = 0; radius <= SEARCH; radius++) {
            for (BlockPos pos : BlockPos.betweenClosed(start.offset(-radius, -radius, -radius), start.offset(radius, radius, radius))) {
                int distance = Math.max(Math.abs(pos.getX() - start.getX()),
                    Math.max(Math.abs(pos.getY() - start.getY()), Math.abs(pos.getZ() - start.getZ())));
                if (distance != radius || !free(level, player, pos)) continue;
                if (!level.getBlockState(pos.below()).canBeReplaced()) return pos.immutable();
                if (floating == null) floating = pos.immutable();
            }
        }
        return floating;
    }

    /**
     * mayInteract is false inside a server's spawn protection (and outside the world border),
     * where the game would throw away the owner's clicks on the gravestone. No gravestone goes
     * there; if that leaves nowhere, the items fall on the ground as they would without this mod.
     */
    private static boolean free(ServerLevel level, ServerPlayer player, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.mayInteract(player, pos)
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
