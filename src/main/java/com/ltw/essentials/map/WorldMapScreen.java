package com.ltw.essentials.map;

import com.ltw.essentials.map.Waypoints.Waypoint;
import com.ltw.essentials.waystone.Waystones;
import com.ltw.essentials.waystone.client.WaystoneClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Full-screen view of everything explored in this dimension. */
public class WorldMapScreen extends Screen {
    private static final float MIN_SCALE = 0.125f;
    private static final float MAX_SCALE = 16.0f;
    private static final int PICK_RADIUS = 5;
    private static final int GRID_COLOR = 0x38FFFFFF;
    private static final int LIST_LEFT = 6;
    private static final int LIST_TOP = 32;
    private static final int LIST_WIDTH = 150;
    private static final int LIST_ROWS_TOP = LIST_TOP + 22;
    private static final int LIST_ROW = 12;

    /** Something on the map that can be clicked: a waystone, or one of the player's own waypoints. */
    private record Marker(String name, int x, int y, int z, int color, @Nullable Waypoint waypoint) {}

    private double centerX;
    private double centerZ;
    private float scale = 1.0f;
    private boolean centered;
    /** The map layer on show: the surface or one cave slice. */
    private int layer;
    private boolean grid;
    @Nullable private Marker selected;
    /** The list of places down the left side: open or not, how far it is scrolled, and its search box. */
    private boolean listOpen;
    private int listScroll;
    private EditBox search;
    private Button layerButton;
    private Button gridButton;
    private Button teleportButton;
    private Button deleteButton;
    /** Where the left button went down, to tell a click on a marker from a drag of the map. */
    private double pressX;
    private double pressY;
    private boolean pressed;
    private boolean dragged;

    public WorldMapScreen() {
        super(Component.translatable("gui.ltwessentials.world_map"));
    }

    @Override
    protected void init() {
        if (!centered && minecraft.player != null) {
            centerOnPlayer();
            layer = MapData.currentLayer();
            centered = true;
        }
        int left = (width - 314) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.center"), b -> centerOnPlayer())
            .bounds(left + 48, 6, 76, 20).build());
        layerButton = addRenderableWidget(Button.builder(layerLabel(), b -> nextLayer()).bounds(left + 128, 6, 124, 20).build());
        gridButton = addRenderableWidget(Button.builder(gridLabel(), b -> {
            grid = !grid;
            gridButton.setMessage(gridLabel());
        }).bounds(left + 256, 6, 58, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.places"), b -> {
            listOpen = !listOpen;
            search.setVisible(listOpen);
        }).bounds(left, 6, 44, 20).build());
        String typed = search == null ? "" : search.getValue();
        search = new EditBox(font, LIST_LEFT + 3, LIST_TOP + 3, LIST_WIDTH - 6, 16, Component.translatable("gui.ltwessentials.search"));
        search.setHint(Component.translatable("gui.ltwessentials.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setMaxLength(32);
        search.setValue(typed);
        search.setResponder(text -> listScroll = 0);
        search.setVisible(listOpen);
        addRenderableWidget(search);
        teleportButton = addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.teleport"), b -> teleport())
            .bounds(width / 2 - 82, height - 30, 80, 20).build());
        deleteButton = addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.delete"), b -> deleteSelected())
            .bounds(width / 2 + 2, height - 30, 80, 20).build());
        updateSelectionButtons();
    }

    private void centerOnPlayer() {
        if (minecraft.player == null) return;
        centerX = minecraft.player.getX();
        centerZ = minecraft.player.getZ();
    }

    private Component layerLabel() {
        if (layer == MapData.SURFACE) return Component.translatable("gui.ltwessentials.layer_surface");
        int bottom = MapData.layerBottom(layer);
        return Component.translatable("gui.ltwessentials.layer_cave", bottom, bottom + 15);
    }

    private Component gridLabel() {
        return Component.translatable(grid ? "gui.ltwessentials.grid_on" : "gui.ltwessentials.grid_off");
    }

    /** Steps down through the layers that have been explored, wrapping back to the top. */
    private void nextLayer() {
        List<Integer> layers = MapData.layers();
        layer = layers.get((layers.indexOf(layer) + 1) % layers.size());
        layerButton.setMessage(layerLabel());
    }

    // --- Selection ------------------------------------------------------------------------------
    private List<Marker> markers() {
        String dimension = MapClient.dimensionId();
        List<Marker> list = new ArrayList<>();
        for (Waystones.Entry waystone : WaystoneClient.known()) {
            if (!waystone.dimension().toString().equals(dimension)) continue;
            list.add(new Marker(waystone.name(), waystone.pos().getX(), waystone.pos().getY(), waystone.pos().getZ(),
                MinimapHud.WAYSTONE_COLOR, null));
        }
        for (Waypoint waypoint : Waypoints.in(dimension)) {
            list.add(new Marker(waypoint.name, waypoint.x, waypoint.y, waypoint.z, waypoint.color, waypoint));
        }
        return list;
    }

    // --- List of places -------------------------------------------------------------------------
    /** Places whose name contains what was typed, nearest first. */
    private List<Marker> listed() {
        String wanted = search.getValue().strip().toLowerCase(Locale.ROOT);
        List<Marker> list = markers();
        list.removeIf(marker -> !marker.name.toLowerCase(Locale.ROOT).contains(wanted));
        list.sort(Comparator.comparingInt(this::distance).thenComparing(Marker::name));
        return list;
    }

    private int distance(Marker marker) {
        return minecraft.player == null ? 0 : (int) Math.sqrt(minecraft.player.distanceToSqr(marker.x + 0.5, marker.y, marker.z + 0.5));
    }

    private int listRows() {
        return Math.max(1, (height - 50 - LIST_ROWS_TOP) / LIST_ROW);
    }

    private boolean overList(double mouseX, double mouseY) {
        return listOpen && mouseX >= LIST_LEFT && mouseX < LIST_LEFT + LIST_WIDTH
            && mouseY >= LIST_TOP && mouseY < LIST_ROWS_TOP + listRows() * LIST_ROW + 3;
    }

    @Nullable
    private Marker listedAt(List<Marker> list, double mouseX, double mouseY) {
        if (!overList(mouseX, mouseY) || mouseY < LIST_ROWS_TOP) return null;
        int row = (int) (mouseY - LIST_ROWS_TOP) / LIST_ROW;
        int index = row + listScroll;
        return row < listRows() && index < list.size() ? list.get(index) : null;
    }

    /** Moves the map to a place and selects it, which shows its details and buttons. */
    private void goTo(Marker marker) {
        centerX = marker.x + 0.5;
        centerZ = marker.z + 0.5;
        select(marker);
    }

    private void drawList(GuiGraphics g, int mouseX, int mouseY) {
        List<Marker> list = listed();
        int rows = listRows();
        listScroll = Mth.clamp(listScroll, 0, Math.max(0, list.size() - rows));
        int right = LIST_LEFT + LIST_WIDTH;
        int bottom = LIST_ROWS_TOP + rows * LIST_ROW + 3;
        g.fill(LIST_LEFT, LIST_TOP, right, bottom, 0xE0101418);
        g.renderOutline(LIST_LEFT, LIST_TOP, LIST_WIDTH, bottom - LIST_TOP, 0xFF4A515D);
        if (list.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.ltwessentials.no_places"), LIST_LEFT + LIST_WIDTH / 2, LIST_ROWS_TOP + 4, 0xA0A0A0);
        }
        Marker hovered = listedAt(list, mouseX, mouseY);
        for (int row = 0; row < rows && row + listScroll < list.size(); row++) {
            Marker marker = list.get(row + listScroll);
            int y = LIST_ROWS_TOP + row * LIST_ROW;
            boolean chosen = selected != null && sameMarker(marker, selected);
            if (chosen || marker == hovered) g.fill(LIST_LEFT + 1, y, right - 1, y + LIST_ROW, chosen ? 0x60FFFFFF : 0x30FFFFFF);
            MinimapHud.drawMarker(g, LIST_LEFT + 8, y + 6, marker.color);
            String far = distance(marker) + " m";
            int farX = right - 6 - font.width(far);
            g.drawString(font, font.plainSubstrByWidth(marker.name, farX - LIST_LEFT - 20), LIST_LEFT + 16, y + 2, 0xFFFFFF);
            g.drawString(font, far, farX, y + 2, 0xA0A0A0);
        }
        if (list.size() > rows) {
            int track = rows * LIST_ROW;
            int thumb = Math.max(8, track * rows / list.size());
            int y = LIST_ROWS_TOP + (track - thumb) * listScroll / (list.size() - rows);
            g.fill(right - 3, y, right - 1, y + thumb, 0xFF808890);
        }
    }

    @Nullable
    private Marker markerAt(double mouseX, double mouseY) {
        for (Marker marker : markers()) {
            if (Math.abs(screenX(marker.x + 0.5) - mouseX) <= PICK_RADIUS && Math.abs(screenY(marker.z + 0.5) - mouseY) <= PICK_RADIUS) {
                return marker;
            }
        }
        return null;
    }

    private void select(@Nullable Marker marker) {
        selected = marker;
        updateSelectionButtons();
    }

    /** Teleporting is a command, so it is only offered to players who may use commands. */
    private void updateSelectionButtons() {
        teleportButton.visible = selected != null && minecraft.player != null && minecraft.player.hasPermissions(2);
        deleteButton.visible = selected != null && selected.waypoint != null;
        if (teleportButton.visible && !deleteButton.visible) teleportButton.setX(width / 2 - 40);
        else teleportButton.setX(width / 2 - 82);
    }

    private void teleport() {
        if (selected == null || minecraft.player == null) return;
        // A waystone is two blocks tall, so land on top of it rather than inside it.
        int y = selected.waypoint == null ? selected.y + 2 : selected.y;
        minecraft.player.connection.sendCommand("tp @s " + selected.x + " " + y + " " + selected.z);
        onClose();
    }

    private void deleteSelected() {
        if (selected != null && selected.waypoint != null) Waypoints.remove(selected.waypoint);
        select(null);
    }

    // --- Coordinates ----------------------------------------------------------------------------
    private int screenX(double worldX) {
        return (int) Math.round(width / 2.0 + (worldX - centerX) * scale);
    }

    private int screenY(double worldZ) {
        return (int) Math.round(height / 2.0 + (worldZ - centerZ) * scale);
    }

    private double worldX(double screenX) {
        return centerX + (screenX - width / 2.0) / scale;
    }

    private double worldZ(double screenY) {
        return centerZ + (screenY - height / 2.0) / scale;
    }

    // --- Drawing --------------------------------------------------------------------------------
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xFF101418);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2.0f, height / 2.0f, 0);
        pose.scale(scale, scale, 1);
        int blockX = Mth.floor(centerX);
        int blockZ = Mth.floor(centerZ);
        pose.translate(-(float) (centerX - blockX), -(float) (centerZ - blockZ), 0);
        int regionSize = MapData.REGION_SIZE;
        for (int rx = Mth.floor(worldX(0) / regionSize); rx <= Mth.floor(worldX(width) / regionSize); rx++) {
            for (int rz = Mth.floor(worldZ(0) / regionSize); rz <= Mth.floor(worldZ(height) / regionSize); rz++) {
                MapData.Region region = MapData.region(layer, rx, rz, true);
                if (region == null) continue;
                g.blit(region.textureId, rx * regionSize - blockX, rz * regionSize - blockZ, 0, 0.0f, 0.0f,
                    regionSize, regionSize, regionSize, regionSize);
            }
        }
        pose.popPose();
        if (grid) drawGrid(g);

        for (Marker marker : markers()) {
            int x = screenX(marker.x + 0.5);
            int y = screenY(marker.z + 0.5);
            if (selected != null && sameMarker(marker, selected)) g.fill(x - 5, y - 5, x + 6, y + 6, 0xFFFFFFFF);
            MinimapHud.drawMarker(g, x, y, marker.color);
            g.drawCenteredString(font, marker.name, x, y - 14, 0xFFFFFF);
        }
        LocalPlayer player = minecraft.player;
        if (player != null && minecraft.level != null) {
            for (AbstractClientPlayer other : minecraft.level.players()) {
                if (other == player || other.isInvisible()) continue;
                int x = screenX(other.getX());
                int y = screenY(other.getZ());
                g.fill(x - 5, y - 5, x + 5, y + 5, 0xFF000000);
                PlayerFaceRenderer.draw(g, other.getSkin(), x - 4, y - 4, 8);
                g.drawCenteredString(font, other.getName(), x, y - 15, 0xFFFFFF);
            }
            pose.pushPose();
            pose.translate(screenX(player.getX()), screenY(player.getZ()), 0);
            pose.mulPose(Axis.ZP.rotationDegrees(player.getYRot() + 180.0f));
            MinimapHud.drawArrow(g);
            pose.popPose();
        }

        // Text sits a hair in front of flat fills, so the list and buttons are lifted clear of the names on the map.
        pose.pushPose();
        pose.translate(0.0f, 0.0f, 10.0f);
        if (listOpen) drawList(g, mouseX, mouseY);
        // Widgets go on last so the map never covers them.
        for (var widget : renderables) widget.render(g, mouseX, mouseY, partialTick);
        g.drawString(font, Mth.floor(worldX(mouseX)) + ", " + Mth.floor(worldZ(mouseY)), listOpen ? LIST_LEFT + LIST_WIDTH + 6 : 6, 32, 0xFFFFFF);
        if (selected != null) {
            int distance = player == null ? 0 : (int) Math.sqrt(player.distanceToSqr(selected.x + 0.5, selected.y, selected.z + 0.5));
            Component info = Component.translatable("gui.ltwessentials.marker_info", selected.name, selected.x, selected.y, selected.z, distance);
            int half = font.width(info) / 2 + 4;
            g.fill(width / 2 - half, height - 46, width / 2 + half, height - 33, 0xC0000000);
            g.drawCenteredString(font, info, width / 2, height - 43, 0xFFFFFF);
        } else {
            g.drawCenteredString(font, Component.translatable("gui.ltwessentials.world_map_hint"), width / 2, height - 14, 0xA0A0A0);
        }
        pose.popPose();
    }

    private static boolean sameMarker(Marker a, Marker b) {
        return a.x == b.x && a.y == b.y && a.z == b.z && a.name.equals(b.name);
    }

    /** Chunk borders, or every sixteenth chunk once the map is zoomed too far out to tell chunks apart. */
    private void drawGrid(GuiGraphics g) {
        int step = scale >= 0.5f ? 16 : 256;
        for (int x = Math.floorDiv(Mth.floor(worldX(0)), step) * step; x <= worldX(width); x += step) {
            int sx = screenX(x);
            g.fill(sx, 0, sx + 1, height, GRID_COLOR);
        }
        for (int z = Math.floorDiv(Mth.floor(worldZ(0)), step) * step; z <= worldZ(height); z += step) {
            int sy = screenY(z);
            g.fill(0, sy, width, sy + 1, GRID_COLOR);
        }
    }

    // --- Input ----------------------------------------------------------------------------------
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean wasOpen = listOpen;
        if (super.mouseClicked(mouseX, mouseY, button)) {
            // The click leaves the button focused, so hand the keyboard to the search box once it is done.
            if (listOpen && !wasOpen) setFocused(search);
            return true;
        }
        if (overList(mouseX, mouseY)) {
            Marker listed = listedAt(listed(), mouseX, mouseY);
            if (button == 0 && listed != null) goTo(listed);
            return true;
        }
        setFocused(null);
        if (button == 0) {
            pressX = mouseX;
            pressY = mouseY;
            pressed = true;
            dragged = false;
            return true;
        }
        if (button != 1) return false;
        Marker marker = markerAt(mouseX, mouseY);
        if (marker != null && marker.waypoint != null) {
            Waypoints.remove(marker.waypoint);
            if (selected != null && sameMarker(marker, selected)) select(null);
        } else if (marker == null) {
            int y = minecraft.player == null ? 64 : minecraft.player.getBlockY();
            minecraft.setScreen(new WaypointScreen(this, Mth.floor(worldX(mouseX)), y, Mth.floor(worldZ(mouseY))));
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button != 0 || !pressed) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        if (Math.abs(mouseX - pressX) + Math.abs(mouseY - pressY) > 3) dragged = true;
        centerX -= dragX / scale;
        centerZ -= dragY / scale;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && pressed) {
            pressed = false;
            // A click that did not move the map selects the marker under it, or clears the selection.
            if (!dragged) select(markerAt(mouseX, mouseY));
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        if (overList(mouseX, mouseY)) {
            listScroll -= (int) Math.signum(scrollY) * 3;
            return true;
        }
        // Keep the block under the cursor where it is while the scale changes.
        double anchorX = worldX(mouseX);
        double anchorZ = worldZ(mouseY);
        scale = Mth.clamp(scale * (scrollY > 0 ? 2.0f : 0.5f), MIN_SCALE, MAX_SCALE);
        centerX = anchorX - (mouseX - width / 2.0) / scale;
        centerZ = anchorZ - (mouseY - height / 2.0) / scale;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // While typing a name, letters belong to the search box, including the ones that are shortcuts here.
        if (listOpen && search.isFocused() && keyCode != GLFW.GLFW_KEY_ESCAPE) {
            boolean enter = keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
            List<Marker> found = enter ? listed() : List.of();
            if (!found.isEmpty()) goTo(found.get(0));
            else super.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (MapClient.WORLD_MAP_KEY.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            centerOnPlayer();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
