package com.ltw.essentials.chest.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.chest.Chests;
import com.ltw.essentials.chest.TieredChestMenu;
import com.ltw.essentials.tweaks.Sorting;
import com.ltw.essentials.ui.client.Panels;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Metal chest window. The panel is drawn with fills so one screen fits every grade's grid size. */
public class ChestScreen extends AbstractContainerScreen<TieredChestMenu> {
    public ChestScreen(TieredChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = menu.tier().cols() * TieredChestMenu.SLOT_SIZE + 14;
        imageHeight = TieredChestMenu.inventoryTop(menu.tier()) + 82;
        inventoryLabelX = TieredChestMenu.inventoryLeft(menu.tier());
        inventoryLabelY = TieredChestMenu.inventoryTop(menu.tier()) - 11;
    }

    @Override
    protected void init() {
        super.init();
        // Slot 0 is the chest's first slot, so this sorts the chest and leaves the inventory alone.
        addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.sort"),
                b -> PacketDistributor.sendToServer(new Sorting.SortPayload(0)))
            .bounds(leftPos + imageWidth - 43, topPos + 3, 36, 13).build());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        Panels.window(g, leftPos, topPos, imageWidth, imageHeight);
        Panels.inlay(g, leftPos + 7, topPos + 15, imageWidth - 14, menu.tier().id());
        for (Slot slot : menu.slots) Panels.slot(g, leftPos, topPos, slot);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    /** Client wiring for metal chests. */
    @EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void screens(RegisterMenuScreensEvent event) {
            event.register(Chests.MENU.get(), ChestScreen::new);
        }
    }
}
