package com.ltw.essentials.tweaks;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;

/** When the stack in a hand runs out or a tool breaks, the next one of the same item moves into that hand. */
@EventBusSubscriber(modid = Essentials.ID)
public final class Refill {
    private Refill() {}

    /** Ahead of the backpack's Refill Upgrade, so the inventory is used up before the backpack. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void usedUp(PlayerDestroyItemEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() == null) return;
        if (!EssentialsConfig.INVENTORY_REFILL.get() || event.getOriginal().isEmpty()) return;
        Item item = event.getOriginal().getItem();
        InteractionHand hand = event.getHand();
        // The hand is emptied after this event, so fill it on the next pass of the server's task queue.
        player.server.tell(new TickTask(player.server.getTickCount(), () -> refill(player, hand, item)));
    }

    /** Moves a stack of {@code item} from the inventory into the empty hand: main rows first, then the hotbar. */
    public static boolean refill(ServerPlayer player, InteractionHand hand, Item item) {
        if (!player.isAlive() || !player.getItemInHand(hand).isEmpty()) return false;
        Inventory inventory = player.getInventory();
        for (int n = 0; n < 36; n++) {
            int slot = (n + 9) % 36;
            ItemStack stack = inventory.getItem(slot);
            // Never the selected slot: it is either the empty hand itself or what the other hand is holding.
            if (slot == inventory.selected || !stack.is(item)) continue;
            inventory.setItem(slot, ItemStack.EMPTY);
            player.setItemInHand(hand, stack);
            return true;
        }
        return false;
    }
}
