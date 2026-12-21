package com.ltw.essentials.backpack;

import com.ltw.essentials.Essentials;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Packs nine of an item into its storage block. Only pairs that craft both ways count, such as iron ingots
 * and iron blocks, so nothing is ever turned into something the player cannot turn back.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class Compacting {
    private static final int PER_BLOCK = 9;
    /** What nine of an item pack into, or empty if they do not. Server thread only; dropped when recipes change. */
    private static final Map<Item, Optional<Item>> PACKED = new HashMap<>();

    private Compacting() {}

    /** Packs everything in {@code items} that can be packed and has room. True if anything changed. */
    public static boolean compact(NonNullList<ItemStack> items, ServerLevel level) {
        boolean changed = false;
        Set<Item> seen = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            // A renamed or otherwise special item would lose what makes it special, so only plain ones are packed.
            if (stack.isEmpty() || !stack.isComponentsPatchEmpty() || !seen.add(stack.getItem())) continue;
            Item item = stack.getItem();
            if (count(items, item) < PER_BLOCK) continue;
            Optional<Item> block = PACKED.computeIfAbsent(item, key -> find(key, level));
            if (block.isPresent()) changed |= pack(items, item, block.get());
        }
        return changed;
    }

    private static boolean plain(ItemStack stack, Item item) {
        return stack.is(item) && stack.isComponentsPatchEmpty();
    }

    private static int count(List<ItemStack> items, Item item) {
        int total = 0;
        for (ItemStack stack : items) {
            if (plain(stack, item)) total += stack.getCount();
        }
        return total;
    }

    /** Works on a copy and keeps it only if every block found a place, so a full backpack never loses anything. */
    private static boolean pack(NonNullList<ItemStack> items, Item item, Item block) {
        int blocks = count(items, item) / PER_BLOCK;
        List<ItemStack> trial = new ArrayList<>(items.size());
        for (ItemStack stack : items) trial.add(stack.copy());
        int take = blocks * PER_BLOCK;
        // Taken from the end, so the stack nearest the top keeps the remainder.
        for (int i = trial.size() - 1; i >= 0 && take > 0; i--) {
            ItemStack stack = trial.get(i);
            if (!plain(stack, item)) continue;
            int part = Math.min(take, stack.getCount());
            stack.shrink(part);
            take -= part;
        }
        int left = blocks;
        for (ItemStack stack : trial) {
            if (left == 0 || !plain(stack, block)) continue;
            int part = Math.min(left, stack.getMaxStackSize() - stack.getCount());
            if (part <= 0) continue;
            stack.grow(part);
            left -= part;
        }
        for (int i = 0; i < trial.size() && left > 0; i++) {
            if (!trial.get(i).isEmpty()) continue;
            ItemStack fresh = new ItemStack(block);
            fresh.setCount(Math.min(left, fresh.getMaxStackSize()));
            left -= fresh.getCount();
            trial.set(i, fresh);
        }
        if (left > 0) return false;
        for (int i = 0; i < trial.size(); i++) items.set(i, trial.get(i).isEmpty() ? ItemStack.EMPTY : trial.get(i));
        return true;
    }

    private static Optional<Item> find(Item item, ServerLevel level) {
        ItemStack block = craft(CraftingInput.of(3, 3, Collections.nCopies(PER_BLOCK, new ItemStack(item))), level);
        if (block.getCount() != 1 || block.is(item) || !block.isComponentsPatchEmpty()) return Optional.empty();
        ItemStack back = craft(CraftingInput.of(1, 1, List.of(block)), level);
        return back.getCount() == PER_BLOCK && plain(back, item) ? Optional.of(block.getItem()) : Optional.empty();
    }

    private static ItemStack craft(CraftingInput input, ServerLevel level) {
        Optional<CraftingRecipe> recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).map(holder -> holder.value());
        // A recipe that hands something back, such as an empty bucket, is not a plain packing recipe.
        if (recipe.isEmpty() || !recipe.get().getRemainingItems(input).stream().allMatch(ItemStack::isEmpty)) return ItemStack.EMPTY;
        return recipe.get().assemble(input, level.registryAccess());
    }

    /** Sent with no player when data packs are reloaded. */
    @SubscribeEvent
    static void reloaded(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) PACKED.clear();
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        PACKED.clear();
    }
}
