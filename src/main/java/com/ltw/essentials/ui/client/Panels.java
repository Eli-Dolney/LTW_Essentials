package com.ltw.essentials.ui.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;

/** Window backgrounds drawn from fills, for windows whose size depends on a chest's or backpack's grade. */
public final class Panels {
    private static final int OUTLINE = 0xFF000000;
    private static final int FACE = 0xFFC6C6C6;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int DARK = 0xFF555555;
    private static final int SLOT = 0xFF8B8B8B;
    private static final int SLOT_SHADOW = 0xFF373737;

    private Panels() {}

    /** A raised panel with the clipped corners of a vanilla window. */
    public static void window(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 2, y, x + w - 2, y + h, OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, OUTLINE);
        g.fill(x, y + 2, x + w, y + h - 2, OUTLINE);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, DARK);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, DARK);
        g.fill(x + 2, y + 1, x + w - 3, y + h - 3, LIGHT);
        g.fill(x + 1, y + 2, x + w - 3, y + h - 3, LIGHT);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, FACE);
    }

    /** A thin inlaid strip in the grade's metal, under the title. */
    public static void inlay(GuiGraphics g, int x, int y, int w, String grade) {
        int color = switch (grade) {
            case "leather" -> 0xFF955D38;
            case "gold" -> 0xFFE0A62C;
            case "diamond" -> 0xFF36BDB8;
            case "netherite" -> 0xFF4C4448;
            default -> 0xFF8A8D96;
        };
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + 1, x + w, y + 2, 0x80FFFFFF);
    }

    public static void slot(GuiGraphics g, int left, int top, Slot slot) {
        int x = left + slot.x - 1;
        int y = top + slot.y - 1;
        g.fill(x, y, x + 18, y + 18, LIGHT);
        g.fill(x, y, x + 17, y + 17, SLOT_SHADOW);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT);
    }
}
