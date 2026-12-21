package com.ltw.essentials.backpack;

import com.ltw.essentials.Essentials;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** What each installed upgrade does. Upgrades work in any backpack the player wears or carries. */
@EventBusSubscriber(modid = Essentials.ID)
public final class BackpackUpgrades {
    private static final double MAGNET_RANGE = 6.0;

    private BackpackUpgrades() {}

    // --- Pickup ---------------------------------------------------------------------------------
    @SubscribeEvent
    static void pickup(ItemEntityPickupEvent.Pre event) {
        Player player = event.getPlayer();
        ItemEntity entity = event.getItemEntity();
        if (player.level().isClientSide || entity.hasPickUpDelay()) return;
        if (entity.getTarget() != null && !entity.getTarget().equals(player.getUUID())) return;
        ItemStack stack = entity.getItem();
        if (stack.isEmpty() || !stack.canFitInsideContainerItems()) return;

        int before = stack.getCount();
        for (ItemStack pack : Backpacks.carried(player)) {
            if (stack.isEmpty()) break;
            if (Backpacks.hasUpgrade(pack, UpgradeType.PICKUP)) Backpacks.edit(player, pack, items -> insertMatching(items, stack));
        }
        int taken = before - stack.getCount();
        if (taken == 0) return;
        player.take(entity, taken);
        if (stack.isEmpty()) {
            entity.discard();
            event.setCanPickup(TriState.FALSE);
        } else {
            entity.setItem(stack);
        }
    }

    /** Moves as much of {@code stack} as fits into {@code items}, but only if they already hold that item. */
    public static boolean insertMatching(NonNullList<ItemStack> items, ItemStack stack) {
        boolean known = false;
        for (ItemStack held : items) {
            if (ItemStack.isSameItemSameComponents(held, stack)) {
                known = true;
                break;
            }
        }
        if (!known) return false;
        boolean changed = false;
        for (ItemStack held : items) {
            if (stack.isEmpty()) break;
            if (!ItemStack.isSameItemSameComponents(held, stack)) continue;
            int moved = Math.min(stack.getCount(), held.getMaxStackSize() - held.getCount());
            if (moved <= 0) continue;
            held.grow(moved);
            stack.shrink(moved);
            changed = true;
        }
        for (int i = 0; i < items.size() && !stack.isEmpty(); i++) {
            if (!items.get(i).isEmpty()) continue;
            items.set(i, stack.copyAndClear());
            changed = true;
        }
        return changed;
    }

    // --- Magnet, feeding and compacting ---------------------------------------------------------------------
    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) return;
        boolean magnetTick = player.tickCount % 2 == 0 && !player.isShiftKeyDown();
        boolean feedTick = player.tickCount % 20 == 0 && player.getFoodData().needsFood();
        boolean packTick = player.tickCount % 20 == 10;
        if (!magnetTick && !feedTick && !packTick) return;
        List<ItemStack> packs = Backpacks.carried(player);
        if (packs.isEmpty()) return;
        if (magnetTick && anyHas(packs, UpgradeType.MAGNET)) pull(player);
        if (packTick) {
            for (ItemStack pack : packs) {
                // Not while its window is open, where items changing under the cursor would be a nuisance.
                boolean open = player.containerMenu instanceof BackpackMenu menu && menu.isEditing(pack);
                if (!open && Backpacks.hasUpgrade(pack, UpgradeType.COMPACTING)) {
                    Backpacks.edit(player, pack, items -> Compacting.compact(items, player.serverLevel()));
                }
            }
        }
        if (feedTick) {
            for (ItemStack pack : packs) {
                if (Backpacks.hasUpgrade(pack, UpgradeType.FEEDING) && feed(player, pack)) break;
            }
        }
    }

    private static boolean anyHas(List<ItemStack> packs, UpgradeType type) {
        for (ItemStack pack : packs) {
            if (Backpacks.hasUpgrade(pack, type)) return true;
        }
        return false;
    }

    /** Sneaking switches the magnet off, so a player can still drop things on purpose. */
    private static void pull(ServerPlayer player) {
        Vec3 target = player.position().add(0, player.getBbHeight() * 0.5, 0);
        for (Entity entity : player.level().getEntities(player, player.getBoundingBox().inflate(MAGNET_RANGE),
            e -> e.isAlive() && (e instanceof ExperienceOrb || e instanceof ItemEntity item && !item.hasPickUpDelay()))) {
            Vec3 offset = target.subtract(entity.position());
            if (offset.lengthSqr() < 0.6) continue;
            entity.setDeltaMovement(offset.normalize().scale(0.45));
            entity.hasImpulse = true;
        }
    }

    /** Eats one item from the backpack: the biggest meal that would not be wasted, or any meal once starving. */
    public static boolean feed(ServerPlayer player, ItemStack pack) {
        int missing = 20 - player.getFoodData().getFoodLevel();
        return Backpacks.edit(player, pack, items -> {
            int best = -1;
            int bestNutrition = -1;
            for (int i = 0; i < items.size(); i++) {
                FoodProperties food = safeFood(player, items.get(i));
                if (food == null) continue;
                boolean fits = food.nutrition() <= missing || missing >= 14;
                if (fits && food.nutrition() > bestNutrition) {
                    best = i;
                    bestNutrition = food.nutrition();
                }
            }
            if (best < 0) return false;
            ItemStack one = items.get(best).split(1);
            Item eaten = one.getItem();
            ItemStack leftover = one.finishUsingItem(player.level(), player);
            // Hand back what a meal leaves behind, such as a bowl. In creative mode eating uses nothing up,
            // so the food itself comes back; that is dropped here rather than copied into the inventory.
            if (!leftover.isEmpty() && !leftover.is(eaten) && !player.getInventory().add(leftover)) player.drop(leftover, false);
            return true;
        });
    }

    /** Food worth eating automatically: nothing with a bad side effect, and nothing as precious as a golden apple. */
    @Nullable
    private static FoodProperties safeFood(Player player, ItemStack stack) {
        // A suspicious stew's effect is hidden in its data, not listed with the food, so it is never trusted.
        if (stack.isEmpty() || stack.is(Items.CHORUS_FRUIT) || stack.is(Items.SUSPICIOUS_STEW)) return null;
        FoodProperties food = stack.getFoodProperties(player);
        if (food == null || food.canAlwaysEat() || food.nutrition() <= 0) return null;
        for (FoodProperties.PossibleEffect effect : food.effects()) {
            if (!effect.effect().getEffect().value().isBeneficial()) return null;
        }
        return food;
    }

    // --- Refill ---------------------------------------------------------------------------------
    @SubscribeEvent
    static void usedUp(PlayerDestroyItemEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() == null) return;
        Item item = event.getOriginal().getItem();
        if (item == Items.AIR || item instanceof BackpackItem) return;
        InteractionHand hand = event.getHand();
        // The hand is emptied after this event, so fill it on the next pass of the server's task queue.
        player.server.tell(new TickTask(player.server.getTickCount(), () -> refill(player, hand, item)));
    }

    public static void refill(ServerPlayer player, InteractionHand hand, Item item) {
        if (!player.isAlive() || !player.getItemInHand(hand).isEmpty()) return;
        for (ItemStack pack : Backpacks.carried(player)) {
            if (!Backpacks.hasUpgrade(pack, UpgradeType.REFILL)) continue;
            boolean filled = Backpacks.edit(player, pack, items -> {
                for (int i = 0; i < items.size(); i++) {
                    if (!items.get(i).is(item)) continue;
                    player.setItemInHand(hand, items.get(i));
                    items.set(i, ItemStack.EMPTY);
                    return true;
                }
                return false;
            });
            if (filled) return;
        }
    }

    // --- Everlasting ----------------------------------------------------------------------------
    @SubscribeEvent
    static void dropped(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity entity)) return;
        ItemStack stack = entity.getItem();
        if (stack.getItem() instanceof BackpackItem && Backpacks.hasUpgrade(stack, UpgradeType.EVERLASTING)) {
            entity.setUnlimitedLifetime();
            entity.setInvulnerable(true);
        }
    }
}
