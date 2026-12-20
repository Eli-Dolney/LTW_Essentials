package com.ltw.essentials.backpack.client;

import com.ltw.essentials.backpack.BackpackMenu;
import com.ltw.essentials.backpack.BackpackSource;
import com.ltw.essentials.backpack.Backpacks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

/** Backpack window. The panel is drawn with fills so one screen fits every tier's grid size. */
public class BackpackScreen extends AbstractContainerScreen<BackpackMenu> {
    private static final int PANEL = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int DARK = 0xFF555555;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int SLOT_SHADOW = 0xFF373737;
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
        int x = leftPos;
        int y = topPos;
        // The upgrade tab, drawn first so the main panel overlaps its right edge.
        int tabTop = y + BackpackMenu.GRID_TOP - 6;
        int tabBottom = y + tabBottom();
        g.fill(x + TAB_LEFT, tabTop, x + 3, tabBottom, 0xFF000000);
        g.fill(x + TAB_LEFT + 1, tabTop + 1, x + 3, tabBottom - 1, DARK);
        g.fill(x + TAB_LEFT + 1, tabTop + 1, x + 3, tabBottom - 3, LIGHT);
        g.fill(x + TAB_LEFT + 3, tabTop + 3, x + 3, tabBottom - 3, PANEL);
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF000000);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, DARK);
        g.fill(x + 1, y + 1, x + imageWidth - 3, y + imageHeight - 3, LIGHT);
        g.fill(x + 3, y + 3, x + imageWidth - 3, y + imageHeight - 3, PANEL);
        for (Slot slot : menu.slots) {
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            g.fill(sx, sy, sx + 18, sy + 18, LIGHT);
            g.fill(sx, sy, sx + 17, sy + 17, SLOT_SHADOW);
            g.fill(sx + 1, sy + 1, sx + 17, sy + 17, SLOT);
            boolean locked = slot.container instanceof Inventory && slot.getContainerSlot() == menu.lockedSlot();
            if (locked) g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x60000000);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
