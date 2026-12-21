package com.ltw.essentials.backpack;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.backpack.client.BackpackClient;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Backpack content, and the server side of opening, wearing and sorting one. */
@EventBusSubscriber(modid = Essentials.ID)
public final class Backpacks {
    public static final Map<BackpackTier, DeferredItem<BackpackItem>> BACKPACKS = new EnumMap<>(BackpackTier.class);
    public static final Map<BackpackTier, DeferredBlock<BackpackBlock>> BLOCKS = new EnumMap<>(BackpackTier.class);
    public static final Map<UpgradeType, DeferredItem<UpgradeItem>> UPGRADE_ITEMS = new EnumMap<>(UpgradeType.class);

    public static final DeferredHolder<MenuType<?>, MenuType<BackpackMenu>> MENU =
        Essentials.MENUS.register("backpack", () -> IMenuTypeExtension.create(BackpackMenu::new));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<BackpackUpgradeRecipe>> UPGRADE_SERIALIZER =
        Essentials.RECIPE_SERIALIZERS.register("backpack_upgrade", BackpackUpgradeRecipe.Serializer::new);
    /** The modules installed in a backpack, stored on its item stack. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> UPGRADES =
        Essentials.DATA_COMPONENTS.registerComponentType("backpack_upgrades",
            builder -> builder.persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC));
    /** On an installed module that its owner has switched off. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Unit>> UPGRADE_OFF =
        Essentials.DATA_COMPONENTS.registerComponentType("upgrade_off",
            builder -> builder.persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));
    /** The backpack a player wears on their back, outside the normal inventory. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ItemStack>> WORN =
        Essentials.ATTACHMENTS.register("worn_backpack", () -> AttachmentType.builder(() -> ItemStack.EMPTY)
            .serialize(ItemStack.OPTIONAL_CODEC, stack -> !stack.isEmpty()).copyOnDeath().build());
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BackpackBlockEntity>> BLOCK_ENTITY;

    static {
        for (BackpackTier tier : BackpackTier.values()) {
            BACKPACKS.put(tier, Essentials.ITEMS.register(tier.id() + "_backpack", () -> {
                Item.Properties properties = new Item.Properties().stacksTo(1);
                if (tier == BackpackTier.NETHERITE) properties.fireResistant();
                return new BackpackItem(tier, properties);
            }));
            BLOCKS.put(tier, Essentials.BLOCKS.register(tier.id() + "_backpack", () -> new BackpackBlock(tier,
                BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(0.8f, 6.0f).sound(SoundType.WOOL)
                    .noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK))));
        }
        for (UpgradeType type : UpgradeType.values()) {
            UPGRADE_ITEMS.put(type, Essentials.ITEMS.register(type.id() + "_upgrade",
                () -> new UpgradeItem(type, new Item.Properties().stacksTo(16))));
        }
        BLOCK_ENTITY = Essentials.BLOCK_ENTITIES.register("backpack", () -> BlockEntityType.Builder.of(BackpackBlockEntity::new,
            BLOCKS.values().stream().map(DeferredBlock::get).toArray(BackpackBlock[]::new)).build(null));
    }

    private Backpacks() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}

    public static void registerPayloads(PayloadRegistrar r) {
        r.playToServer(OpenPayload.TYPE, OpenPayload.CODEC, Backpacks::handleOpen);
        r.playToServer(SortPayload.TYPE, SortPayload.CODEC, Backpacks::handleSort);
        r.playToServer(WearPayload.TYPE, WearPayload.CODEC, Backpacks::handleWear);
        r.playToClient(WornPayload.TYPE, WornPayload.CODEC, (p, ctx) -> BackpackClient.setWorn(p.entityId(), p.stack()));
    }

    // --- Opening --------------------------------------------------------------------------------
    /** Opens the backpack in the given player-inventory slot, if there is one. */
    public static void open(ServerPlayer player, int slot) {
        open(player, BackpackSource.inventory(slot, player.getInventory().getItem(slot)));
    }

    public static void open(ServerPlayer player, BackpackSource source) {
        ItemStack stack = source.stack();
        if (!(stack.getItem() instanceof BackpackItem item)) return;
        BackpackTier tier = item.tier();
        player.openMenu(
            new SimpleMenuProvider((id, inventory, p) -> new BackpackMenu(id, inventory, tier, source), stack.getHoverName()),
            buf -> {
                buf.writeVarInt(tier.ordinal());
                buf.writeVarInt(source.kind().ordinal());
                buf.writeVarInt(source.lockedSlot() + 1);
            });
    }

    /** The key press: the worn backpack first, then the held one, the offhand, and the rest of the inventory. */
    private static void handleOpen(OpenPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ItemStack worn = player.getData(WORN);
        if (!worn.isEmpty()) {
            open(player, BackpackSource.worn(worn));
            return;
        }
        int slot = firstBackpackSlot(player.getInventory());
        if (slot >= 0) open(player, slot);
        else player.displayClientMessage(Component.translatable("message.ltwessentials.no_backpack"), true);
    }

    private static int firstBackpackSlot(Inventory inventory) {
        if (inventory.getItem(inventory.selected).getItem() instanceof BackpackItem) return inventory.selected;
        if (inventory.getItem(Inventory.SLOT_OFFHAND).getItem() instanceof BackpackItem) return Inventory.SLOT_OFFHAND;
        for (int i = 0; i < 36; i++) {
            if (inventory.getItem(i).getItem() instanceof BackpackItem) return i;
        }
        return -1;
    }

    private static void handleSort(SortPayload payload, IPayloadContext ctx) {
        if (ctx.player().containerMenu instanceof BackpackMenu menu) menu.sort();
    }

    // --- Wearing --------------------------------------------------------------------------------
    /** Puts the backpack in this inventory slot on the player's back, swapping with one already worn. */
    public static void wear(ServerPlayer player, int slot) {
        Inventory inventory = player.getInventory();
        ItemStack stack = inventory.getItem(slot);
        if (!(stack.getItem() instanceof BackpackItem)) return;
        if (player.containerMenu instanceof BackpackMenu) player.closeContainer();
        inventory.setItem(slot, player.getData(WORN));
        setWorn(player, stack);
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    /** Moves the worn backpack back into the inventory, or drops it if there is no room. */
    public static void takeOff(ServerPlayer player) {
        ItemStack stack = player.getData(WORN);
        if (stack.isEmpty()) return;
        if (player.containerMenu instanceof BackpackMenu) player.closeContainer();
        setWorn(player, ItemStack.EMPTY);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static void setWorn(ServerPlayer player, ItemStack stack) {
        player.setData(WORN, stack);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, wornPayload(player));
    }

    /** Other clients only need to know which backpack to draw, not what is inside it. */
    private static WornPayload wornPayload(ServerPlayer player) {
        ItemStack worn = player.getData(WORN);
        return new WornPayload(player.getId(), worn.isEmpty() ? ItemStack.EMPTY : new ItemStack(worn.getItem()));
    }

    /** The wear button in the backpack window: wears an inventory backpack, takes off a worn one. */
    private static void handleWear(WearPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || !(player.containerMenu instanceof BackpackMenu menu)) return;
        if (menu.kind() == BackpackSource.Kind.WORN) takeOff(player);
        else if (menu.kind() == BackpackSource.Kind.INVENTORY) wear(player, menu.lockedSlot());
    }

    @SubscribeEvent
    static void startTracking(PlayerEvent.StartTracking event) {
        // Sent even when nothing is worn: the watcher may remember a backpack taken off while out of sight.
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, wornPayload(target));
        }
    }

    @SubscribeEvent
    static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, wornPayload(player));
    }

    @SubscribeEvent
    static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, wornPayload(player));
    }

    @SubscribeEvent
    static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, wornPayload(player));
    }

    /**
     * A worn backpack drops with the rest of the inventory, unless the world keeps inventories.
     * It joins the death drops rather than being thrown separately, so a gravestone collects it too.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void died(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemStack stack = player.getData(WORN);
        if (stack.isEmpty()) return;
        setWorn(player, ItemStack.EMPTY);
        ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), stack);
        drop.setPickUpDelay(40);
        event.getDrops().add(drop);
    }

    // --- Contents -------------------------------------------------------------------------------
    /** Every backpack the player has on them: the worn one first, then the inventory. */
    public static List<ItemStack> carried(Player player) {
        List<ItemStack> packs = new ArrayList<>(2);
        ItemStack worn = player.getData(WORN);
        if (!worn.isEmpty()) packs.add(worn);
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() instanceof BackpackItem) packs.add(stack);
        }
        return packs;
    }

    public static boolean switchedOff(ItemStack module) {
        return module.has(UPGRADE_OFF.get());
    }

    /** True if the backpack has this upgrade installed and switched on. */
    public static boolean hasUpgrade(ItemStack pack, UpgradeType type) {
        for (ItemStack stack : pack.getOrDefault(UPGRADES.get(), ItemContainerContents.EMPTY).nonEmptyItems()) {
            if (stack.getItem() instanceof UpgradeItem upgrade && upgrade.type() == type) return !switchedOff(stack);
        }
        return false;
    }

    /**
     * Lets {@code edit} change a carried backpack's storage and saves the result if it returns true.
     * If the player has that backpack open, the open window's list is edited instead, so the
     * window does not later overwrite the change.
     */
    public static boolean edit(Player player, ItemStack pack, Predicate<NonNullList<ItemStack>> edit) {
        if (player.containerMenu instanceof BackpackMenu menu && menu.isEditing(pack)) {
            boolean changed = edit.test(menu.items());
            if (changed) menu.contentsChanged();
            return changed;
        }
        if (!(pack.getItem() instanceof BackpackItem item)) return false;
        NonNullList<ItemStack> items = NonNullList.withSize(item.tier().slots(), ItemStack.EMPTY);
        pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        boolean changed = edit.test(items);
        if (changed) pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        return changed;
    }

    // --- Payloads -------------------------------------------------------------------------------
    public record OpenPayload() implements CustomPacketPayload {
        public static final OpenPayload INSTANCE = new OpenPayload();
        public static final Type<OpenPayload> TYPE = new Type<>(Essentials.id("backpack_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenPayload> CODEC = StreamCodec.unit(INSTANCE);
        @Override public Type<OpenPayload> type() { return TYPE; }
    }

    public record SortPayload() implements CustomPacketPayload {
        public static final SortPayload INSTANCE = new SortPayload();
        public static final Type<SortPayload> TYPE = new Type<>(Essentials.id("backpack_sort"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SortPayload> CODEC = StreamCodec.unit(INSTANCE);
        @Override public Type<SortPayload> type() { return TYPE; }
    }

    public record WearPayload() implements CustomPacketPayload {
        public static final WearPayload INSTANCE = new WearPayload();
        public static final Type<WearPayload> TYPE = new Type<>(Essentials.id("backpack_wear"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WearPayload> CODEC = StreamCodec.unit(INSTANCE);
        @Override public Type<WearPayload> type() { return TYPE; }
    }

    /** Tells clients which backpack, if any, an entity has on its back. */
    public record WornPayload(int entityId, ItemStack stack) implements CustomPacketPayload {
        public static final Type<WornPayload> TYPE = new Type<>(Essentials.id("backpack_worn"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WornPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WornPayload::entityId, ItemStack.OPTIONAL_STREAM_CODEC, WornPayload::stack, WornPayload::new);
        @Override public Type<WornPayload> type() { return TYPE; }
    }
}
