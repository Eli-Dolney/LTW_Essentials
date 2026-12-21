package com.ltw.essentials.tweaks;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.ltw.essentials.backpack.BackpackMenu;
import com.ltw.essentials.chest.TieredChestMenu;
import com.mojang.blaze3d.platform.InputConstants;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The sort key and the small sort button on container windows. The sorting itself happens on the server. */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class SortClient {
    public static final KeyMapping SORT_KEY = new KeyMapping("key.ltwessentials.sort", KeyConflictContext.GUI,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.ltwessentials");

    private SortClient() {}

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(SORT_KEY);
    }

    /** True when the server has this mod and has sorting switched on. */
    private static boolean available() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.getConnection() != null && mc.getConnection().hasChannel(Sorting.SortPayload.TYPE)
            && EssentialsConfig.INVENTORY_SORTING.get();
    }

    /** Post, so a key typed into a text box (an anvil name, the recipe search) never reaches this. */
    @SubscribeEvent
    static void keyPressed(ScreenEvent.KeyPressed.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen) || screen instanceof CreativeModeInventoryScreen) return;
        if (!SORT_KEY.matches(event.getKeyCode(), event.getScanCode()) || screen.getFocused() instanceof EditBox || !available()) return;
        Slot hovered = screen.getSlotUnderMouse();
        Slot target = hovered != null ? hovered : defaultTarget(screen.getMenu());
        if (target == null) return;
        PacketDistributor.sendToServer(new Sorting.SortPayload(target.index));
        event.setCanceled(true);
    }

    /** With no slot under the mouse: the container's storage if the window has one, otherwise the player's main rows. */
    @Nullable
    private static Slot defaultTarget(AbstractContainerMenu menu) {
        Slot storage = storageSlot(menu);
        if (storage != null) return storage;
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory && slot.getContainerSlot() >= 9 && slot.getContainerSlot() < 36) return slot;
        }
        return null;
    }

    /** A slot of the window's own storage, if it has at least nine slots of it. */
    @Nullable
    private static Slot storageSlot(AbstractContainerMenu menu) {
        for (Slot first : menu.slots) {
            Container container = first.container;
            if (container instanceof Inventory || !Sorting.sortable(container)) continue;
            int count = 0;
            for (Slot slot : menu.slots) {
                if (slot.container == container) count++;
            }
            if (count >= Sorting.SMALLEST_GROUP) return first;
        }
        return null;
    }

    /** Adds the sort button to chests, barrels, shulker boxes and other storage windows. Our own windows have theirs. */
    @SubscribeEvent
    static void opened(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen) || screen instanceof CreativeModeInventoryScreen) return;
        AbstractContainerMenu menu = screen.getMenu();
        if (menu instanceof BackpackMenu || menu instanceof TieredChestMenu) return;
        if (!EssentialsConfig.SORT_BUTTON.get() || !available()) return;
        Slot storage = storageSlot(menu);
        if (storage == null) return;
        event.addListener(new SortButton(screen.getGuiLeft() + screen.getXSize() - 18, screen.getGuiTop() + 4, storage.index));
    }

    /** An 11-pixel button showing three bars of falling length. */
    private static final class SortButton extends AbstractButton {
        private final int slot;

        SortButton(int x, int y, int slot) {
            super(x, y, 11, 11, Component.translatable("gui.ltwessentials.sort"));
            this.slot = slot;
            setTooltip(Tooltip.create(Component.translatable("gui.ltwessentials.sort_hint", SORT_KEY.getTranslatedKeyMessage())));
        }

        @Override
        public void onPress() {
            PacketDistributor.sendToServer(new Sorting.SortPayload(slot));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFFFFFFFF : 0xFF373737);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, isHoveredOrFocused() ? 0xFF7C8CC8 : 0xFF8B8B8B);
            g.fill(x + 2, y + 3, x + 9, y + 4, 0xFFFFFFFF);
            g.fill(x + 2, y + 5, x + 7, y + 6, 0xFFFFFFFF);
            g.fill(x + 2, y + 7, x + 5, y + 8, 0xFFFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
