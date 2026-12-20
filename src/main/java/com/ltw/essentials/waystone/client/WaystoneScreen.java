package com.ltw.essentials.waystone.client;

import com.ltw.essentials.waystone.Waystones;
import com.ltw.essentials.waystone.Waystones.Entry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** Lists the player's activated waystones; clicking one asks the server for the trip. */
public class WaystoneScreen extends Screen {
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_WIDTH = 240;

    private final UUID source;
    private final boolean canRename;
    private List<Entry> destinations = List.of();
    @Nullable private EditBox nameBox;
    private int page;

    public WaystoneScreen(UUID source, boolean canRename) {
        super(Component.translatable("gui.ltwessentials.warp_stone"));
        this.source = source;
        this.canRename = canRename;
    }

    /** Called when the server sends a fresh waystone list while this screen is open. */
    void refresh() {
        nameBox = null;
        rebuildWidgets();
    }

    @Nullable
    private Entry sourceEntry() {
        for (Entry e : WaystoneClient.known()) {
            if (e.id().equals(source)) return e;
        }
        return null;
    }

    @Override
    protected void init() {
        ResourceLocation here = minecraft.level.dimension().location();
        List<Entry> list = new ArrayList<>();
        for (Entry e : WaystoneClient.known()) {
            if (!e.id().equals(source)) list.add(e);
        }
        // Same-dimension waystones first, nearest first; then the rest by name.
        list.sort(Comparator.comparing((Entry e) -> !e.dimension().equals(here))
            .thenComparingDouble(e -> e.dimension().equals(here) ? e.pos().distToCenterSqr(minecraft.player.position()) : 0)
            .thenComparing(Entry::name));
        destinations = list;

        int top = 36;
        Entry sourceEntry = sourceEntry();
        if (canRename && sourceEntry != null) {
            String typed = nameBox == null ? sourceEntry.name() : nameBox.getValue();
            nameBox = new EditBox(font, width / 2 - ROW_WIDTH / 2, top, ROW_WIDTH - 64, 20, Component.translatable("gui.ltwessentials.rename"));
            nameBox.setMaxLength(32);
            nameBox.setValue(typed);
            addRenderableWidget(nameBox);
            addRenderableWidget(Button.builder(Component.translatable("gui.ltwessentials.rename"), b -> rename())
                .bounds(width / 2 + ROW_WIDTH / 2 - 60, top, 60, 20).build());
            top += 28;
        }

        int rows = Math.max(1, (height - top - 34) / ROW_HEIGHT);
        int pages = Math.max(1, (destinations.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < rows; i++) {
            int index = page * rows + i;
            if (index >= destinations.size()) break;
            Entry entry = destinations.get(index);
            addRenderableWidget(Button.builder(label(entry, here), b -> travel(entry))
                .bounds(width / 2 - ROW_WIDTH / 2, top + i * ROW_HEIGHT, ROW_WIDTH, 20).build());
        }
        if (pages > 1) {
            Button prev = Button.builder(Component.literal("<"), b -> turnPage(-1)).bounds(width / 2 - 50, height - 28, 20, 20).build();
            Button next = Button.builder(Component.literal(">"), b -> turnPage(1)).bounds(width / 2 + 30, height - 28, 20, 20).build();
            prev.active = page > 0;
            next.active = page < pages - 1;
            addRenderableWidget(prev);
            addRenderableWidget(next);
        }
    }

    private Component label(Entry entry, ResourceLocation here) {
        if (!entry.dimension().equals(here)) return Component.literal(entry.name() + "  [" + entry.dimension().getPath() + "]");
        int blocks = (int) Math.sqrt(entry.pos().distToCenterSqr(minecraft.player.position()));
        return Component.literal(entry.name() + "  (" + blocks + " m)");
    }

    private void turnPage(int delta) {
        page += delta;
        rebuildWidgets();
    }

    private void travel(Entry entry) {
        PacketDistributor.sendToServer(new Waystones.TeleportPayload(entry.id(), source));
        onClose();
    }

    private void rename() {
        if (nameBox == null || nameBox.getValue().isBlank()) return;
        PacketDistributor.sendToServer(new Waystones.RenamePayload(source, nameBox.getValue().strip()));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        Entry sourceEntry = sourceEntry();
        Component heading = source.equals(Util.NIL_UUID) || sourceEntry == null ? title : Component.literal(sourceEntry.name());
        g.drawCenteredString(font, heading, width / 2, 16, 0xFFFFFF);
        if (destinations.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("gui.ltwessentials.waystone_empty"), width / 2, height / 2, 0xA0A0A0);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
