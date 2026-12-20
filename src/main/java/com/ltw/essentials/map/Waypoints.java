package com.ltw.essentials.map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.ltw.essentials.Essentials;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/** The player's own waypoints for the current world, kept in a JSON file beside the map images. */
public final class Waypoints {
    public static final int[] COLORS = {0xFFE04040, 0xFF40A0E0, 0xFF50D050, 0xFFE0C040, 0xFFE08030, 0xFFE070C0, 0xFFFFFFFF};
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Plain fields so Gson can read and write it. {@code dimension} is an id such as minecraft:overworld. */
    public static final class Waypoint {
        public String name;
        public int x;
        public int y;
        public int z;
        public int color;
        public String dimension;

        Waypoint(String name, int x, int y, int z, int color, String dimension) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
            this.dimension = dimension;
        }
    }

    private static final List<Waypoint> ALL = new ArrayList<>();
    @Nullable private static Path file;

    private Waypoints() {}

    static void open(Path worldDirectory) {
        ALL.clear();
        file = worldDirectory.resolve("waypoints.json");
        if (!Files.isRegularFile(file)) return;
        try {
            Waypoint[] loaded = GSON.fromJson(Files.readString(file), Waypoint[].class);
            if (loaded == null) return;
            for (Waypoint w : loaded) {
                if (w != null && w.name != null && w.dimension != null) ALL.add(w);
            }
        } catch (IOException | JsonParseException e) {
            Essentials.LOGGER.warn("Could not read waypoints from {}", file, e);
        }
    }

    static void close() {
        ALL.clear();
        file = null;
    }

    public static List<Waypoint> in(String dimension) {
        List<Waypoint> list = new ArrayList<>();
        for (Waypoint w : ALL) {
            if (w.dimension.equals(dimension)) list.add(w);
        }
        return list;
    }

    static int count() {
        return ALL.size();
    }

    static void add(String name, int x, int y, int z, String dimension) {
        ALL.add(new Waypoint(name, x, y, z, COLORS[ALL.size() % COLORS.length], dimension));
        save();
    }

    static void remove(Waypoint waypoint) {
        if (ALL.remove(waypoint)) save();
    }

    private static void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(ALL));
        } catch (IOException e) {
            Essentials.LOGGER.warn("Could not save waypoints to {}", file, e);
        }
    }
}
