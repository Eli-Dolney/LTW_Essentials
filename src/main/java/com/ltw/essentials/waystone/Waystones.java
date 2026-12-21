package com.ltw.essentials.waystone;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.ltw.essentials.waystone.WaystoneManager.Waystone;
import com.ltw.essentials.waystone.client.WaystoneClient;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Waystone content and the server-side travel rules. */
@EventBusSubscriber(modid = Essentials.ID)
public final class Waystones {
    /** How close a player must stay to the waystone they opened the list from. */
    private static final double USE_RANGE = 8.0;
    private static final int MAX_NAME_LENGTH = 32;
    /** Village buildings are picked at random, so a village can roll two plinths. Only one within this range keeps its waystone. */
    private static final int GENERATED_SPACING = 128;

    public static final DeferredBlock<WaystoneBlock> WAYSTONE = Essentials.BLOCKS.register("waystone",
        () -> new WaystoneBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(5.0f, 1200.0f)
            .requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion().lightLevel(state -> 7)
            .pushReaction(PushReaction.BLOCK)));
    public static final DeferredItem<BlockItem> WAYSTONE_ITEM = Essentials.ITEMS.registerSimpleBlockItem("waystone", WAYSTONE);
    /** The game time at which a player's Warp Stone is ready again. Saved with the player and kept through death. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> WARP_READY =
        Essentials.ATTACHMENTS.register("warp_ready_at", () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).copyOnDeath().build());
    public static final DeferredItem<WarpStoneItem> WARP_STONE = Essentials.ITEMS.register("warp_stone",
        () -> new WarpStoneItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WaystoneBlockEntity>> WAYSTONE_BE =
        Essentials.BLOCK_ENTITIES.register("waystone",
            () -> BlockEntityType.Builder.of(WaystoneBlockEntity::new, WAYSTONE.get()).build(null));

    private Waystones() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}

    public static void registerPayloads(PayloadRegistrar r) {
        r.playToClient(SyncPayload.TYPE, SyncPayload.CODEC, (p, ctx) -> WaystoneClient.sync(p));
        r.playToClient(OpenPayload.TYPE, OpenPayload.CODEC, (p, ctx) -> WaystoneClient.open(p));
        r.playToServer(TeleportPayload.TYPE, TeleportPayload.CODEC, Waystones::handleTeleport);
        r.playToServer(RenamePayload.TYPE, RenamePayload.CODEC, Waystones::handleRename);
    }

    // --- Block callbacks ------------------------------------------------------------------------
    static void onPlaced(ServerLevel level, BlockPos pos, @Nullable LivingEntity placer) {
        if (!(level.getBlockEntity(pos) instanceof WaystoneBlockEntity be)) return;
        WaystoneManager mgr = WaystoneManager.get(level.getServer());
        Waystone waystone = resolve(mgr, level, pos, be, placer instanceof Player ? placer.getUUID() : null);
        if (placer instanceof Player player) {
            mgr.activate(player.getUUID(), waystone.id());
            if (player instanceof ServerPlayer serverPlayer) sync(serverPlayer);
        }
    }

    /**
     * Registers a waystone that nobody placed. A generated one that has another ownerless waystone
     * nearby becomes a lantern instead, so each village ends up with a single waystone.
     */
    public static void adopt(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof WaystoneBlockEntity be) || be.id() != null) return;
        WaystoneManager mgr = WaystoneManager.get(level.getServer());
        if (be.generated() && mgr.hasUnownedNear(level.dimension(), pos, GENERATED_SPACING)) {
            level.setBlock(pos, Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
            return;
        }
        resolve(mgr, level, pos, be, null);
    }

    /**
     * A waystone block at {@code pos} is gone. Its entry is dropped only if it is the block the
     * entry points at: a copy made with /clone or a structure block carries the same id, and
     * breaking the copy must not take the original off everyone's list.
     */
    static void onRemoved(ServerLevel level, BlockPos pos, UUID id) {
        WaystoneManager mgr = WaystoneManager.get(level.getServer());
        Waystone known = mgr.get(id);
        if (known == null || !known.pos().equals(pos) || !known.dimension().equals(level.dimension())) return;
        mgr.remove(id);
        syncAll(level.getServer());
    }

    static void interact(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof WaystoneBlockEntity be)) return;
        WaystoneManager mgr = WaystoneManager.get(level.getServer());
        Waystone waystone = resolve(mgr, level, pos, be, null);
        if (mgr.activate(player.getUUID(), waystone.id())) {
            player.displayClientMessage(Component.translatable("message.ltwessentials.waystone_activated", waystone.name()), true);
            level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0f, 1.0f);
            sync(player);
            return;
        }
        sync(player);
        PacketDistributor.sendToPlayer(player, new OpenPayload(waystone.id(), canRename(player, waystone)));
    }

    static void openFromWarpStone(ServerPlayer player) {
        sync(player);
        PacketDistributor.sendToPlayer(player, new OpenPayload(Util.NIL_UUID, false));
    }

    /**
     * The manager entry for this block. Makes a new one when the block has none, or when its id
     * belongs to a waystone somewhere else (a copy made with /clone or a structure block).
     */
    private static Waystone resolve(WaystoneManager mgr, ServerLevel level, BlockPos pos, WaystoneBlockEntity be, @Nullable UUID owner) {
        Waystone waystone = be.id() == null ? null : mgr.get(be.id());
        if (waystone == null || !waystone.pos().equals(pos) || !waystone.dimension().equals(level.dimension())) {
            waystone = mgr.create(level.dimension(), pos, owner, level.random);
            be.setId(waystone.id());
            if (be.presetName() != null) {
                mgr.rename(waystone.id(), be.presetName());
                waystone = mgr.get(waystone.id());
            }
        }
        return waystone;
    }

    private static boolean canRename(ServerPlayer player, Waystone waystone) {
        return waystone.owner() == null || waystone.owner().equals(player.getUUID()) || player.hasPermissions(2);
    }

    // --- Sync -----------------------------------------------------------------------------------
    static void sync(ServerPlayer player) {
        List<Entry> entries = WaystoneManager.get(player.server).activatedBy(player.getUUID()).stream()
            .map(w -> new Entry(w.id(), w.name(), w.dimension().location(), w.pos())).toList();
        PacketDistributor.sendToPlayer(player, new SyncPayload(entries));
    }

    private static void syncAll(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) sync(player);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
            resumeWarpCooldown(player);
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) resumeWarpCooldown(player);
    }

    /** Ticks until this player's Warp Stone can be used again, never more than the configured cooldown. */
    public static long warpTicksLeft(ServerPlayer player) {
        long left = player.getData(WARP_READY) - player.server.overworld().getGameTime();
        return Math.clamp(left, 0L, EssentialsConfig.WARP_STONE_COOLDOWN.get() * 20L);
    }

    /**
     * The game forgets item cooldowns when a player logs out or dies. The Warp Stone's is kept in
     * saved player data as well, and put back on the item here.
     */
    private static void resumeWarpCooldown(ServerPlayer player) {
        long left = warpTicksLeft(player);
        if (left > 0) player.getCooldowns().addCooldown(WARP_STONE.get(), (int) left);
    }

    // --- Requests from the client ---------------------------------------------------------------
    private static void handleTeleport(TeleportPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        MinecraftServer server = player.server;
        WaystoneManager mgr = WaystoneManager.get(server);
        Waystone target = mgr.get(payload.target());
        if (target == null || !mgr.isActivated(player.getUUID(), target.id())) return;

        boolean warpStone = payload.source().equals(Util.NIL_UUID);
        if (warpStone) {
            if (!player.isHolding(WARP_STONE.get()) || player.getCooldowns().isOnCooldown(WARP_STONE.get())) return;
            if (warpTicksLeft(player) > 0) return;
        } else {
            Waystone source = mgr.get(payload.source());
            if (source == null || !source.dimension().equals(player.level().dimension())
                || !mgr.isActivated(player.getUUID(), source.id())
                || source.pos().distToCenterSqr(player.position()) > USE_RANGE * USE_RANGE) return;
        }
        if (!target.dimension().equals(player.level().dimension()) && !EssentialsConfig.WAYSTONE_CROSS_DIMENSION.get()) {
            player.displayClientMessage(Component.translatable("message.ltwessentials.waystone_other_dimension"), true);
            return;
        }
        ServerLevel destination = server.getLevel(target.dimension());
        if (destination == null || !(destination.getBlockState(target.pos()).getBlock() instanceof WaystoneBlock)) {
            mgr.remove(target.id());
            syncAll(server);
            player.displayClientMessage(Component.translatable("message.ltwessentials.waystone_missing"), true);
            return;
        }
        int cost = EssentialsConfig.WAYSTONE_XP_COST.get();
        if (cost > 0 && !player.isCreative()) {
            if (player.experienceLevel < cost) {
                player.displayClientMessage(Component.translatable("message.ltwessentials.waystone_xp", cost), true);
                return;
            }
            player.giveExperienceLevels(-cost);
        }

        Vec3 spot = arrivalSpot(destination, target.pos());
        Vec3 toStone = Vec3.atCenterOf(target.pos()).subtract(spot);
        float yaw = (float) (Mth.atan2(toStone.z, toStone.x) * Mth.RAD_TO_DEG) - 90.0f;
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.0f);
        player.stopRiding();
        player.teleportTo(destination, spot.x, spot.y, spot.z, yaw, 0.0f);
        destination.playSound(null, BlockPos.containing(spot), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.0f);
        if (warpStone && !player.isCreative()) {
            int ticks = EssentialsConfig.WARP_STONE_COOLDOWN.get() * 20;
            player.setData(WARP_READY, player.server.overworld().getGameTime() + ticks);
            player.getCooldowns().addCooldown(WARP_STONE.get(), ticks);
        }
    }

    /** A free two-block-high space beside the waystone with something to stand on, else its top. */
    private static Vec3 arrivalSpot(ServerLevel level, BlockPos pos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos feet = pos.relative(dir);
            if (isClear(level, feet) && isClear(level, feet.above()) && !isClear(level, feet.below())) {
                return Vec3.atBottomCenterOf(feet);
            }
        }
        return Vec3.atBottomCenterOf(pos.above(2));
    }

    private static boolean isClear(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static void handleRename(RenamePayload payload, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player) rename(player, payload.id(), payload.name());
    }

    /** Renames a waystone for a player who is allowed to and is standing at it. False if the name was not changed. */
    public static boolean rename(ServerPlayer player, UUID id, String requested) {
        WaystoneManager mgr = WaystoneManager.get(player.server);
        Waystone waystone = mgr.get(id);
        String name = requested.strip();
        if (waystone == null || name.isEmpty() || name.length() > MAX_NAME_LENGTH || !canRename(player, waystone)) return false;
        // Renaming is done from the window of the waystone the player is standing at, so that is where they must be.
        if (!waystone.dimension().equals(player.level().dimension()) || !mgr.isActivated(player.getUUID(), waystone.id())
            || waystone.pos().distToCenterSqr(player.position()) > USE_RANGE * USE_RANGE) return false;
        if (name.equals(waystone.name())) return false;
        mgr.rename(waystone.id(), name);
        syncAll(player.server);
        return true;
    }

    // --- Payloads -------------------------------------------------------------------------------
    public record Entry(UUID id, String name, ResourceLocation dimension, BlockPos pos) {
        private static void write(FriendlyByteBuf buf, Entry e) {
            buf.writeUUID(e.id);
            buf.writeUtf(e.name, MAX_NAME_LENGTH);
            buf.writeResourceLocation(e.dimension);
            buf.writeBlockPos(e.pos);
        }

        private static Entry read(FriendlyByteBuf buf) {
            return new Entry(buf.readUUID(), buf.readUtf(MAX_NAME_LENGTH), buf.readResourceLocation(), buf.readBlockPos());
        }
    }

    /** Every waystone the receiving player has activated. Replaces the client's previous list. */
    public record SyncPayload(List<Entry> entries) implements CustomPacketPayload {
        public static final Type<SyncPayload> TYPE = new Type<>(Essentials.id("waystone_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeCollection(p.entries, Entry::write), buf -> new SyncPayload(buf.readList(Entry::read)));
        @Override public Type<SyncPayload> type() { return TYPE; }
    }

    /** Opens the travel screen. {@code source} is the nil UUID when a Warp Stone opened it. */
    public record OpenPayload(UUID source, boolean canRename) implements CustomPacketPayload {
        public static final Type<OpenPayload> TYPE = new Type<>(Essentials.id("waystone_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenPayload> CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeUUID(p.source); buf.writeBoolean(p.canRename); },
            buf -> new OpenPayload(buf.readUUID(), buf.readBoolean()));
        @Override public Type<OpenPayload> type() { return TYPE; }
    }

    public record TeleportPayload(UUID target, UUID source) implements CustomPacketPayload {
        public static final Type<TeleportPayload> TYPE = new Type<>(Essentials.id("waystone_teleport"));
        public static final StreamCodec<RegistryFriendlyByteBuf, TeleportPayload> CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeUUID(p.target); buf.writeUUID(p.source); },
            buf -> new TeleportPayload(buf.readUUID(), buf.readUUID()));
        @Override public Type<TeleportPayload> type() { return TYPE; }
    }

    public record RenamePayload(UUID id, String name) implements CustomPacketPayload {
        public static final Type<RenamePayload> TYPE = new Type<>(Essentials.id("waystone_rename"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RenamePayload> CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeUUID(p.id); buf.writeUtf(p.name, MAX_NAME_LENGTH); },
            buf -> new RenamePayload(buf.readUUID(), buf.readUtf(MAX_NAME_LENGTH)));
        @Override public Type<RenamePayload> type() { return TYPE; }
    }
}
