package com.ltw.essentials.map;

import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Asks for a name, then adds a waypoint at the given position in the current dimension. */
public class WaypointScreen extends Screen {
    @Nullable private final Screen parent;
    private final int x;
    private final int y;
    private final int z;
    private EditBox nameBox;

    public WaypointScreen(@Nullable Screen parent, int x, int y, int z) {
        super(Component.translatable("gui.ltwessentials.new_waypoint"));
        this.parent = parent;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    protected void init() {
        String typed = nameBox == null
            ? Component.translatable("gui.ltwessentials.waypoint_name", Waypoints.count() + 1).getString()
            : nameBox.getValue();
        nameBox = new EditBox(font, width / 2 - 100, height / 2 - 20, 200, 20, title);
        nameBox.setMaxLength(32);
        nameBox.setValue(typed);
        addRenderableWidget(nameBox);
        setInitialFocus(nameBox);
        addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.create"), b -> create())
            .bounds(width / 2 - 100, height / 2 + 8, 98, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
            .bounds(width / 2 + 2, height / 2 + 8, 98, 20).build());
    }

    private void create() {
        String name = nameBox.getValue().strip();
        if (name.isEmpty()) return;
        Waypoints.add(name, x, y, z, MapClient.dimensionId());
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            create();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 48, 0xFFFFFF);
        g.drawCenteredString(font, x + ", " + y + ", " + z, width / 2, height / 2 - 34, 0xA0A0A0);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
