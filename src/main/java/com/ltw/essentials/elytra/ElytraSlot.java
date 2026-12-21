package com.ltw.essentials.elytra;

import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.nbt.CompoundTag;
import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * A slot of its own for an elytra, so one can be worn together with a chestplate. The game only
 * looks at the chest slot when it decides whether a player can glide; three small mixins
 * (see the mixin package) make it look here as well.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class ElytraSlot {
    /** The elytra in the slot. Synced to every client that can see the player, so they can draw the wings. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ItemStack>> SLOT =
        Essentials.ATTACHMENTS.register("elytra_slot", () -> AttachmentType.builder(() -> ItemStack.EMPTY)
            .serialize(ItemStack.OPTIONAL_CODEC, stack -> !stack.isEmpty()).copyOnDeath()
            .sync(ItemStack.OPTIONAL_STREAM_CODEC).build());

    private ElytraSlot() {}

    /** Loads this class so the registration above runs. */
    public static void init() {}

    public static void registerPayloads(PayloadRegistrar r) {
        r.playToServer(ClickPayload.TYPE, ClickPayload.CODEC, ElytraSlot::handleClick);
        r.playToServer(CreativePayload.TYPE, CreativePayload.CODEC, ElytraSlot::handleCreative);
    }

    public static boolean isElytra(ItemStack stack) {
        return stack.getItem() instanceof ElytraItem;
    }

    /** What is in the player's elytra slot. Empty for anyone who has never used it. */
    public static ItemStack get(Player player) {
        return player.hasData(SLOT) ? player.getData(SLOT) : ItemStack.EMPTY;
    }

    private static void set(ServerPlayer player, ItemStack stack) {
        player.setData(SLOT, stack);
    }

    /**
     * Called by the flight mixins with whatever is in the chest slot. Returns the stack the game
     * should treat as the wings: the chest item if it can glide, otherwise the slot's elytra.
     */
    public static ItemStack flightStack(LivingEntity entity, ItemStack chest) {
        if (!(entity instanceof Player player) || chest.canElytraFly(entity)) return chest;
        ItemStack wings = get(player);
        return !wings.isEmpty() && EssentialsConfig.ELYTRA_SLOT.get() && wings.canElytraFly(entity) ? wings : chest;
    }

    /** Puts {@code stack} in the slot if it is an elytra and the slot is free. */
    public static boolean tryEquip(Player player, ItemStack stack) {
        if (!(player instanceof ServerPlayer serverPlayer) || !isElytra(stack) || !get(player).isEmpty()) return false;
        if (!EssentialsConfig.ELYTRA_SLOT.get()) return false;
        set(serverPlayer, stack);
        return true;
    }

    /** A click on the slot in the inventory window: swaps the slot with the item on the cursor. */
    private static void handleClick(ClickPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || player.isSpectator() || player.containerMenu != player.inventoryMenu) return;
        // A dead player still has a cursor until they respawn; anything put in the slot then would skip the death drop.
        if (!player.isAlive()) return;
        ItemStack carried = player.inventoryMenu.getCarried();
        ItemStack worn = get(player);
        if (carried.isEmpty()) {
            if (worn.isEmpty()) return;
        } else if (!isElytra(carried) || carried.getCount() != 1 || !EssentialsConfig.ELYTRA_SLOT.get()) {
            return;
        } else {
            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_ELYTRA.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        set(player, carried);
        player.inventoryMenu.setCarried(worn);
        player.inventoryMenu.broadcastChanges();
    }

    /** What may be put in the slot from the cursor: nothing (taking the elytra out) or a single elytra. */
    public static boolean fits(ItemStack carried) {
        return carried.isEmpty() || (isElytra(carried) && carried.getCount() == 1 && EssentialsConfig.ELYTRA_SLOT.get());
    }

    /**
     * The creative inventory keeps the cursor item on the client, so there the client says what
     * the slot should now hold. Only creative players may, since they can make any item anyway.
     */
    private static void handleCreative(CreativePayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || !player.isCreative() || !player.isAlive() || !fits(payload.stack())) return;
        set(player, payload.stack().copy());
    }

    /** Using an elytra while a chestplate is on puts it in the slot, instead of swapping the chestplate out. */
    @SubscribeEvent
    static void used(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (!isElytra(stack) || !EssentialsConfig.ELYTRA_SLOT.get() || !get(player).isEmpty()) return;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty() || isElytra(chest)) return;
        if (player instanceof ServerPlayer serverPlayer) {
            player.setItemInHand(event.getHand(), ItemStack.EMPTY);
            set(serverPlayer, stack);
            player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_ELYTRA.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        event.setCanceled(true);
    }

    /** The slot's elytra drops with the rest of the inventory, unless the world keeps inventories. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void died(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        if (player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;
        ItemStack stack = get(player);
        if (stack.isEmpty()) return;
        set(player, ItemStack.EMPTY);
        ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), stack);
        drop.setPickUpDelay(40);
        event.getDrops().add(drop);
    }

    /**
     * Mending. The game only mends what is in the hands and armour slots, so the slot's elytra
     * takes its turn here: the same odds as one more worn item, and the same repair for the
     * experience. What the repair uses is taken off the orb before the game shares out the rest.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void mend(PlayerXpEvent.PickupXp event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack wings = get(player);
        if (wings.isEmpty() || !wings.isDamaged() || !EnchantmentHelper.has(wings, EnchantmentEffectComponents.REPAIR_WITH_XP)) return;
        int others = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack worn = player.getItemBySlot(slot);
            if (worn.isDamaged() && EnchantmentHelper.has(worn, EnchantmentEffectComponents.REPAIR_WITH_XP)) others++;
        }
        if (others > 0 && player.getRandom().nextInt(others + 1) != 0) return;
        ExperienceOrb orb = event.getOrb();
        // An orb standing for several merged ones gives its value once each; changing it would short the rest.
        CompoundTag data = new CompoundTag();
        orb.addAdditionalSaveData(data);
        if (data.getInt("Count") > 1 || orb.value <= 0) return;
        int possible = EnchantmentHelper.modifyDurabilityToRepairFromXp(player.serverLevel(), wings, (int) (orb.value * wings.getXpRepairRatio()));
        int repaired = Math.min(possible, wings.getDamageValue());
        if (repaired <= 0) return;
        wings.setDamageValue(wings.getDamageValue() - repaired);
        orb.value -= repaired * orb.value / possible;
        player.syncData(SLOT);
    }

    /** Gliding wears the elytra down in place; this keeps the owner's tooltip and other players' view current. */
    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isFallFlying() && player.tickCount % 20 == 0
            && !get(player).isEmpty()) {
            player.syncData(SLOT);
        }
    }

    /** Sent from the creative inventory: the stack the slot should hold after a click on it. */
    public record CreativePayload(ItemStack stack) implements CustomPacketPayload {
        public static final Type<CreativePayload> TYPE = new Type<>(Essentials.id("elytra_slot_creative"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CreativePayload> CODEC =
            ItemStack.OPTIONAL_STREAM_CODEC.map(CreativePayload::new, CreativePayload::stack);
        @Override public Type<CreativePayload> type() { return TYPE; }
    }

    /** Sent when the player clicks the elytra slot in their inventory window. */
    public record ClickPayload() implements CustomPacketPayload {
        public static final ClickPayload INSTANCE = new ClickPayload();
        public static final Type<ClickPayload> TYPE = new Type<>(Essentials.id("elytra_slot_click"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ClickPayload> CODEC = StreamCodec.unit(INSTANCE);
        @Override public Type<ClickPayload> type() { return TYPE; }
    }
}
