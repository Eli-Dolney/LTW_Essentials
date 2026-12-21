package com.ltw.essentials.tweaks;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Sorting for any open window. The client names a slot; the server sorts the group that slot
 * belongs to: a chest's storage, or the player's three main rows. The hotbar, armour, crafting
 * grids and anything with fewer than nine slots are left alone.
 */
public final class Sorting {
    /** Smaller groups are machine slots (a furnace, a brewing stand), where order has meaning. */
    public static final int SMALLEST_GROUP = 9;

    private Sorting() {}

    public static void registerPayloads(PayloadRegistrar r) {
        r.playToServer(SortPayload.TYPE, SortPayload.CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) sort(player, payload.slot());
        });
    }

    /** Sorts the group containing menu slot {@code slotIndex} in the player's open window. False if nothing was sorted. */
    public static boolean sort(ServerPlayer player, int slotIndex) {
        AbstractContainerMenu menu = player.containerMenu;
        if (!EssentialsConfig.INVENTORY_SORTING.get() || player.isSpectator()) return false;
        if (slotIndex < 0 || slotIndex >= menu.slots.size()) return false;
        List<Slot> group = group(menu, menu.slots.get(slotIndex), player);
        if (group.size() < SMALLEST_GROUP || !sortSlots(group)) return false;
        menu.broadcastChanges();
        return true;
    }

    /** True for storage that can be sorted, as opposed to a crafting grid or its result. */
    public static boolean sortable(Container container) {
        return !(container instanceof CraftingContainer) && !(container instanceof ResultContainer);
    }

    /**
     * Every slot that shares {@code anchor}'s storage and can be rearranged. A slot holding
     * something that may not be taken or put back, such as an open backpack's own slot, is left out
     * so it stays where it is.
     */
    public static List<Slot> group(AbstractContainerMenu menu, Slot anchor, Player player) {
        List<Slot> group = new ArrayList<>();
        Container container = anchor.container;
        if (!sortable(container)) return group;
        boolean inventory = container instanceof Inventory;
        List<Slot> candidates = new ArrayList<>();
        List<ItemStack> stacks = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container != container || !slot.isActive()) continue;
            if (inventory && (slot.getContainerSlot() < 9 || slot.getContainerSlot() >= 36)) continue;
            if (slot.hasItem() && (!slot.mayPickup(player) || !slot.mayPlace(slot.getItem()))) continue;
            candidates.add(slot);
            if (slot.hasItem()) stacks.add(slot.getItem());
        }
        // Sorting can put any of these stacks in any of these slots, so a slot that is choosy about
        // what it holds is left out, with whatever is in it: a donkey's saddle slot shares its
        // storage with the chest on its back, and must not end up holding cobblestone.
        for (Slot slot : candidates) {
            boolean takesAll = true;
            for (ItemStack stack : stacks) {
                if (!slot.mayPlace(stack)) {
                    takesAll = false;
                    break;
                }
            }
            if (takesAll) group.add(slot);
        }
        return group;
    }

    /** Merges partial stacks, orders them the way the creative inventory lists items, and writes them back. */
    private static boolean sortSlots(List<Slot> group) {
        int slotLimit = Integer.MAX_VALUE;
        for (Slot slot : group) slotLimit = Math.min(slotLimit, slot.getMaxStackSize());
        List<ItemStack> merged = new ArrayList<>();
        for (Slot slot : group) {
            if (!slot.hasItem()) continue;
            ItemStack rest = slot.getItem().copy();
            for (ItemStack into : merged) {
                if (rest.isEmpty()) break;
                if (!ItemStack.isSameItemSameComponents(into, rest)) continue;
                int moved = Math.min(rest.getCount(), Math.min(into.getMaxStackSize(), slotLimit) - into.getCount());
                if (moved <= 0) continue;
                into.grow(moved);
                rest.shrink(moved);
            }
            if (!rest.isEmpty()) merged.add(rest);
        }
        if (merged.size() > group.size()) return false;
        merged.sort(Comparator.comparingInt((ItemStack s) -> BuiltInRegistries.ITEM.getId(s.getItem()))
            .thenComparing(s -> s.getHoverName().getString())
            .thenComparingInt(ItemStack::getDamageValue)
            .thenComparingInt(s -> -s.getCount()));
        for (int i = 0; i < group.size(); i++) {
            group.get(i).set(i < merged.size() ? merged.get(i) : ItemStack.EMPTY);
        }
        return true;
    }

    /** Asks the server to sort the group that menu slot {@code slot} belongs to. */
    public record SortPayload(int slot) implements CustomPacketPayload {
        public static final Type<SortPayload> TYPE = new Type<>(Essentials.id("sort"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SortPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SortPayload::slot, SortPayload::new);
        @Override public Type<SortPayload> type() { return TYPE; }
    }
}
