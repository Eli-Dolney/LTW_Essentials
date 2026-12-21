package com.ltw.essentials.mining;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Vein mining: while the key is held, breaking a block with the right tool also breaks every
 * block of the same kind connected to it. Each extra block is broken as if the player had
 * mined it by hand, so it wears the tool, costs hunger and obeys claim protection.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class VeinMiner {
    /** Players holding the key right now. */
    private static final Set<UUID> HOLDING = new HashSet<>();
    /** True while a vein is being broken, so those breaks do not each start a vein of their own. */
    private static boolean mining;

    private VeinMiner() {}

    public static void registerPayloads(PayloadRegistrar r) {
        r.playToServer(KeyPayload.TYPE, KeyPayload.CODEC, (payload, ctx) -> {
            if (payload.held()) HOLDING.add(ctx.player().getUUID());
            else HOLDING.remove(ctx.player().getUUID());
        });
    }

    @SubscribeEvent
    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        HOLDING.remove(event.getEntity().getUUID());
    }

    /** Last in line: if anything cancelled the first break, no vein is mined either. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void broke(BlockEvent.BreakEvent event) {
        if (mining || !(event.getPlayer() instanceof ServerPlayer player) || !HOLDING.contains(player.getUUID())) return;
        if (EssentialsConfig.VEIN_MINING.get()) mine(player, event.getPos(), event.getState());
    }

    /**
     * Breaks the blocks connected to {@code origin} that match {@code state}'s block, but not the
     * origin itself, which the player's own break takes. Returns how many were broken.
     */
    public static int mine(ServerPlayer player, BlockPos origin, BlockState state) {
        ItemStack tool = player.getMainHandItem();
        if (state.isAir() || tool.isEmpty() || !tool.isCorrectToolForDrops(state)) return 0;
        ServerLevel level = player.serverLevel();
        Block block = state.getBlock();
        List<BlockPos> vein = connected(level, origin, block, EssentialsConfig.VEIN_LIMIT.get() - 1);
        if (vein.isEmpty()) return 0;

        int broken = 0;
        mining = true;
        try {
            for (BlockPos pos : vein) {
                ItemStack held = player.getMainHandItem();
                // Stop while the tool still has a use left for the block the player is actually breaking.
                if (held.isEmpty() || (held.isDamageableItem() && held.getMaxDamage() - held.getDamageValue() <= 2)) break;
                if (!player.isCreative() && player.getFoodData().getFoodLevel() <= 0) break;
                // mayInteract is the spawn-protection and world-border check the game makes for a player's own break.
                if (level.getBlockState(pos).is(block) && level.mayInteract(player, pos) && player.gameMode.destroyBlock(pos)) broken++;
            }
        } finally {
            mining = false;
        }
        if (broken > 0) gather(level, origin, vein);
        return broken;
    }

    /** Breadth-first search through all 26 neighbours, nearest blocks first, up to {@code limit} blocks. */
    private static List<BlockPos> connected(ServerLevel level, BlockPos origin, Block block, int limit) {
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(origin);
        queue.add(origin);
        while (!queue.isEmpty() && found.size() < limit) {
            BlockPos from = queue.poll();
            for (BlockPos near : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
                if (found.size() >= limit) break;
                BlockPos pos = near.immutable();
                if (!seen.add(pos) || !level.getBlockState(pos).is(block)) continue;
                found.add(pos);
                queue.add(pos);
            }
        }
        return found;
    }

    /** Brings the fresh drops and experience to where the player was mining, instead of leaving them along the vein. */
    private static void gather(ServerLevel level, BlockPos origin, List<BlockPos> vein) {
        AABB box = new AABB(origin);
        for (BlockPos pos : vein) box = box.minmax(new AABB(pos));
        Vec3 target = Vec3.atCenterOf(origin);
        for (Entity entity : level.getEntities((Entity) null, box.inflate(1.0),
            e -> e.tickCount < 2 && (e instanceof ItemEntity || e instanceof ExperienceOrb))) {
            entity.setPos(target.x, target.y, target.z);
            entity.setDeltaMovement(Vec3.ZERO);
        }
    }

    /** Sent when the vein-mining key is pressed or let go. */
    public record KeyPayload(boolean held) implements CustomPacketPayload {
        public static final Type<KeyPayload> TYPE = new Type<>(Essentials.id("vein_key"));
        public static final StreamCodec<RegistryFriendlyByteBuf, KeyPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, KeyPayload::held, KeyPayload::new);
        @Override public Type<KeyPayload> type() { return TYPE; }
    }
}
