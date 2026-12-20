package com.ltw.essentials.waystone.client;

import com.ltw.essentials.waystone.Waystones;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Client copy of the waystones this player has activated. Only touched from client packet handlers. */
public final class WaystoneClient {
    private static List<Waystones.Entry> known = List.of();

    private WaystoneClient() {}

    public static List<Waystones.Entry> known() {
        return known;
    }

    public static void sync(Waystones.SyncPayload payload) {
        known = List.copyOf(payload.entries());
        if (Minecraft.getInstance().screen instanceof WaystoneScreen screen) screen.refresh();
    }

    public static void open(Waystones.OpenPayload payload) {
        Minecraft.getInstance().setScreen(new WaystoneScreen(payload.source(), payload.canRename()));
    }

    public static void clear() {
        known = List.of();
    }
}
