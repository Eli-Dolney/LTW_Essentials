package com.ltw.essentials.leash;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.ltw.essentials.leash.client.LeashRenderer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Leads on players. Vanilla leashing only understands mobs, so this keeps its own table of who
 * is tied to what and pulls the leashed player each tick. Leashes last until someone logs out.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class Leashing {
    /** Rope length before the leashed player starts being pulled. */
    private static final double SLACK = 5.0;
    /** Stretch at which the lead snaps, e.g. when the holder teleports away. */
    private static final double BREAK_DISTANCE = 14.0;
    private static final int ESCAPE_TICKS = 60;

    /** Leashed player -> the player or fence knot holding the lead. Server thread only. */
    private static final Map<UUID, Entity> HOLDERS = new HashMap<>();
    private static final Map<UUID, Integer> SNEAK_TICKS = new HashMap<>();
    /** How far each stretched player was from their holder last tick. */
    private static final Map<UUID, Double> LAST_DISTANCE = new HashMap<>();

    private Leashing() {}

    public static void registerPayloads(PayloadRegistrar r) {
        r.playToClient(LeashPayload.TYPE, LeashPayload.CODEC, (p, ctx) -> LeashRenderer.update(p.leashedId(), p.holderId()));
    }

    @Nullable
    public static Entity holderOf(Player player) {
        return HOLDERS.get(player.getUUID());
    }

    public static void attach(ServerPlayer leashed, Entity holder) {
        HOLDERS.put(leashed.getUUID(), holder);
        SNEAK_TICKS.remove(leashed.getUUID());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(leashed, new LeashPayload(leashed.getId(), holder.getId()));
    }

    public static void release(ServerPlayer leashed, boolean dropLead) {
        if (HOLDERS.remove(leashed.getUUID()) == null) return;
        SNEAK_TICKS.remove(leashed.getUUID());
        LAST_DISTANCE.remove(leashed.getUUID());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(leashed, new LeashPayload(leashed.getId(), -1));
        if (dropLead) leashed.spawnAtLocation(Items.LEAD);
    }

    @SubscribeEvent
    static void onInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getTarget() instanceof ServerPlayer target)) return;
        if (!EssentialsConfig.PLAYER_LEASHING.get()) return;
        Entity holder = HOLDERS.get(target.getUUID());
        if (holder == player) {
            if (event.getHand() != InteractionHand.MAIN_HAND) return;
            release(target, true);
        } else if (holder == null && event.getItemStack().is(Items.LEAD) && HOLDERS.get(player.getUUID()) != target) {
            attach(target, player);
            ItemStack lead = event.getItemStack();
            lead.consume(1, player);
            player.level().playSound(null, target.blockPosition(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 1.0f, 1.0f);
        } else {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** Right-clicking a fence ties every player you are leading to it. */
    @SubscribeEvent
    static void onInteractBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) return;
        if (HOLDERS.isEmpty() || !event.getLevel().getBlockState(event.getPos()).is(BlockTags.FENCES)) return;
        List<ServerPlayer> led = new ArrayList<>();
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            if (HOLDERS.get(other.getUUID()) == player) led.add(other);
        }
        if (led.isEmpty()) return;
        LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(event.getLevel(), event.getPos());
        knot.playPlacementSound();
        for (ServerPlayer other : led) attach(other, knot);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Entity holder = HOLDERS.get(player.getUUID());
        if (holder == null) return;
        if (!holder.isAlive() || holder.level() != player.level() || !player.isAlive() || player.isSpectator()
            || !EssentialsConfig.PLAYER_LEASHING.get()) {
            release(player, true);
            return;
        }
        double distance = player.distanceTo(holder);
        if (distance > BREAK_DISTANCE) {
            release(player, true);
            return;
        }
        if (EssentialsConfig.LEASH_ESCAPE.get() && player.isShiftKeyDown()) {
            if (SNEAK_TICKS.merge(player.getUUID(), 1, Integer::sum) >= ESCAPE_TICKS) {
                release(player, true);
                player.displayClientMessage(Component.translatable("message.ltwessentials.leash_escaped"), true);
                return;
            }
        } else {
            SNEAK_TICKS.remove(player.getUUID());
        }
        if (distance > SLACK) {
            // The server does not simulate a player's movement, so the pull is sent as a velocity.
            Vec3 pull = holder.position().subtract(player.position()).normalize().scale(Math.min(0.6, (distance - SLACK) * 0.15));
            // Being dragged into a ledge gets nowhere, so hop when the pull is not closing the gap.
            Double before = LAST_DISTANCE.put(player.getUUID(), distance);
            if (before != null && before - distance < 0.02 && player.onGround()) pull = new Vec3(pull.x, 0.42, pull.z);
            player.setDeltaMovement(pull);
            player.hurtMarked = true;
            player.resetFallDistance();
        } else {
            LAST_DISTANCE.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        release(player, true);
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            if (HOLDERS.get(other.getUUID()) == player) release(other, true);
        }
    }

    /** Tells a client that just came into range whether the player it now sees is leashed. */
    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer watcher) || !(event.getTarget() instanceof Player target)) return;
        Entity holder = HOLDERS.get(target.getUUID());
        PacketDistributor.sendToPlayer(watcher, new LeashPayload(target.getId(), holder == null ? -1 : holder.getId()));
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        HOLDERS.clear();
        SNEAK_TICKS.clear();
        LAST_DISTANCE.clear();
    }

    /** {@code holderId} is -1 when the player is no longer leashed. */
    public record LeashPayload(int leashedId, int holderId) implements CustomPacketPayload {
        public static final Type<LeashPayload> TYPE = new Type<>(Essentials.id("leash"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LeashPayload> CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeVarInt(p.leashedId); buf.writeVarInt(p.holderId); },
            buf -> new LeashPayload(buf.readVarInt(), buf.readVarInt()));
        @Override public Type<LeashPayload> type() { return TYPE; }
    }
}
