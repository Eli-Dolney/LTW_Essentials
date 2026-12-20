package com.ltw.essentials.tweaks;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Inventory mouse shortcuts: shift-drag moves every stack the cursor passes over, and the wheel
 * moves one item at a time between the two halves of a container screen. Everything is done by
 * sending ordinary slot clicks, so it also works on servers without this mod.
 */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class MouseTweaks {
    private static final int EXCLUDED = -1;

    /** The last slot a shift-drag acted on, so each slot is moved once per pass. */
    @Nullable private static Slot lastDragSlot;

    private MouseTweaks() {}

    @Nullable
    private static AbstractContainerScreen<?> screenFor(Screen screen) {
        if (!EssentialsConfig.MOUSE_TWEAKS.get() || screen instanceof CreativeModeInventoryScreen) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return null;
        return screen instanceof AbstractContainerScreen<?> container ? container : null;
    }

    @SubscribeEvent
    static void onPress(ScreenEvent.MouseButtonPressed.Pre event) {
        // Vanilla handles the slot under the initial click; remember it so the drag skips it.
        lastDragSlot = event.getScreen() instanceof AbstractContainerScreen<?> screen ? screen.getSlotUnderMouse() : null;
    }

    @SubscribeEvent
    static void onRelease(ScreenEvent.MouseButtonReleased.Pre event) {
        lastDragSlot = null;
    }

    @SubscribeEvent
    static void onDrag(ScreenEvent.MouseDragged.Pre event) {
        AbstractContainerScreen<?> screen = screenFor(event.getScreen());
        if (screen == null || event.getMouseButton() != 0 || !Screen.hasShiftDown()) return;
        Minecraft mc = Minecraft.getInstance();
        AbstractContainerMenu menu = screen.getMenu();
        Slot slot = screen.getSlotUnderMouse();
        if (slot == null || slot == lastDragSlot || !menu.getCarried().isEmpty()) return;
        lastDragSlot = slot;
        if (slot.hasItem() && slot.mayPickup(mc.player)) {
            mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.QUICK_MOVE, mc.player);
        }
    }

    @SubscribeEvent
    static void onScroll(ScreenEvent.MouseScrolled.Pre event) {
        AbstractContainerScreen<?> screen = screenFor(event.getScreen());
        if (screen == null || event.getScrollDeltaY() == 0) return;
        Minecraft mc = Minecraft.getInstance();
        AbstractContainerMenu menu = screen.getMenu();
        Slot hovered = screen.getSlotUnderMouse();
        if (hovered == null || !hovered.hasItem() || !menu.getCarried().isEmpty() || section(menu, hovered) == EXCLUDED) return;
        ItemStack stack = hovered.getItem();
        // Both directions pick a stack up and put the rest back, so the slot must allow both.
        if (!hovered.mayPickup(mc.player) || !hovered.mayPlace(stack)) return;

        if (event.getScrollDeltaY() < 0) {
            // Scroll down: push one item out of the hovered slot into the other section.
            Slot target = findTarget(menu, hovered, stack);
            if (target == null) return;
            click(mc, menu, hovered, 0);
            click(mc, menu, target, 1);
            click(mc, menu, hovered, 0);
        } else {
            // Scroll up: pull one matching item from the other section into the hovered slot.
            if (stack.getCount() >= hovered.getMaxStackSize(stack)) return;
            Slot source = findSource(mc, menu, hovered, stack);
            if (source == null) return;
            click(mc, menu, source, 0);
            click(mc, menu, hovered, 1);
            click(mc, menu, source, 0);
        }
        event.setCanceled(true);
    }

    private static void click(Minecraft mc, AbstractContainerMenu menu, Slot slot, int button) {
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, button, ClickType.PICKUP, mc.player);
    }

    /**
     * Which half of the screen a slot belongs to. Items only move between different sections.
     * In the plain inventory screen the halves are the hotbar and the main rows, and the
     * armour, offhand and crafting slots take no part.
     */
    private static int section(AbstractContainerMenu menu, Slot slot) {
        boolean playerSlot = slot.container instanceof Inventory;
        if (menu instanceof InventoryMenu) {
            if (!playerSlot) return EXCLUDED;
            int index = slot.getContainerSlot();
            return index < 9 ? 1 : index < 36 ? 2 : EXCLUDED;
        }
        return playerSlot ? 1 : 0;
    }

    /** A slot in the other section that can take one of {@code stack}: a matching stack first, then an empty slot. */
    @Nullable
    private static Slot findTarget(AbstractContainerMenu menu, Slot from, ItemStack stack) {
        int fromSection = section(menu, from);
        Slot empty = null;
        for (Slot slot : menu.slots) {
            int section = section(menu, slot);
            if (slot == from || section == EXCLUDED || section == fromSection || !slot.mayPlace(stack)) continue;
            if (!slot.hasItem()) {
                if (empty == null) empty = slot;
            } else if (ItemStack.isSameItemSameComponents(slot.getItem(), stack) && slot.getItem().getCount() < slot.getMaxStackSize(stack)) {
                return slot;
            }
        }
        return empty;
    }

    @Nullable
    private static Slot findSource(Minecraft mc, AbstractContainerMenu menu, Slot to, ItemStack stack) {
        int toSection = section(menu, to);
        for (Slot slot : menu.slots) {
            int section = section(menu, slot);
            if (slot == to || section == EXCLUDED || section == toSection || !slot.hasItem()) continue;
            if (ItemStack.isSameItemSameComponents(slot.getItem(), stack) && slot.mayPickup(mc.player) && slot.mayPlace(stack)) return slot;
        }
        return null;
    }
}
