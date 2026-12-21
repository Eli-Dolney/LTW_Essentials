package com.ltw.essentials.backpack.client;

import com.ltw.essentials.backpack.BackpackMenu;
import com.ltw.essentials.backpack.BackpackSource;
import com.ltw.essentials.backpack.Backpacks;
import com.ltw.essentials.ui.client.Panels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Backpack window. The panel is drawn with fills so one screen fits every tier's grid size. */
public class BackpackScreen extends AbstractContainerScreen<BackpackMenu> {
    /** Left edge of the upgrade tab, relative to the window. */
    private static final int TAB_LEFT = BackpackMenu.UPGRADE_LEFT - 6;

    public BackpackScreen(BackpackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = menu.tier().cols() * BackpackMenu.SLOT_SIZE + 14;
        imageHeight = BackpackMenu.inventoryTop(menu.tier()) + 82;
        inventoryLabelX = BackpackMenu.inventoryLeft(menu.tier());
        inventoryLabelY = BackpackMenu.inventoryTop(menu.tier()) - 11;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.sort"),
                b -> PacketDistributor.sendToServer(Backpacks.SortPayload.INSTANCE))
            .bounds(leftPos + imageWidth - 43, topPos + 3, 36, 13).build());
        if (menu.kind() != BackpackSource.Kind.BLOCK) {
            boolean worn = menu.kind() == BackpackSource.Kind.WORN;
            int right = leftPos + BackpackMenu.inventoryLeft(menu.tier()) + 9 * BackpackMenu.SLOT_SIZE - 2;
            addRenderableWidget(Button.builder(Component.translatable(worn ? "gui.ltwessentials.take_off" : "gui.ltwessentials.wear"),
                    b -> PacketDistributor.sendToServer(Backpacks.WearPayload.INSTANCE))
                .bounds(right - 50, topPos + inventoryLabelY - 3, 50, 13).build());
        }
    }

    private int tabBottom() {
        return BackpackMenu.GRID_TOP + menu.tier().upgradeSlots() * BackpackMenu.SLOT_SIZE + 5;
    }

    /** The upgrade tab hangs outside the window, and a click on it is not a click "outside" that drops the held item. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int button) {
        boolean overTab = mouseX >= guiLeft + TAB_LEFT && mouseX < guiLeft
            && mouseY >= guiTop + BackpackMenu.GRID_TOP - 6 && mouseY < guiTop + tabBottom();
        return !overTab && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, button);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        // The upgrade tab goes first, so that the window covers its right edge.
        int tabTop = topPos + BackpackMenu.GRID_TOP - 6;
        Panels.window(g, leftPos + TAB_LEFT, tabTop, -TAB_LEFT + 6, topPos + tabBottom() - tabTop);
        Panels.window(g, leftPos, topPos, imageWidth, imageHeight);
        Panels.inlay(g, leftPos + 7, topPos + 15, imageWidth - 14, menu.tier().id());
        for (Slot slot : menu.slots) Panels.slot(g, leftPos, topPos, slot);
    }

    /** Dims the backpack being looked into, which cannot be moved, and upgrades that are switched off. */
    @Override
    protected void renderSlot(GuiGraphics g, Slot slot) {
        super.renderSlot(g, slot);
        boolean locked = slot.container instanceof Inventory && slot.getContainerSlot() == menu.lockedSlot();
        boolean off = menu.isUpgradeSlot(slot.index) && Backpacks.switchedOff(slot.getItem());
        if (!locked && !off) return;
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 250.0f);
        g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, off ? 0xB0606060 : 0x60000000);
        if (off) {
            g.fill(slot.x + 10, slot.y + 10, slot.x + 16, slot.y + 16, 0xFF000000);
            g.fill(slot.x + 11, slot.y + 11, slot.x + 15, slot.y + 15, 0xFFE04040);
        }
        g.pose().popPose();
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        if (hoveredSlot != null && menu.isUpgradeSlot(hoveredSlot.index)) {
            boolean off = Backpacks.switchedOff(stack);
            lines.add(Component.translatable(off ? "tooltip.ltwessentials.upgrade_off" : "tooltip.ltwessentials.upgrade_on")
                .withStyle(off ? ChatFormatting.RED : ChatFormatting.GREEN));
        }
        return lines;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
