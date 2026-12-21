package com.ltw.essentials;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings for every feature. The server spec is per world and synced to clients; only read it
 * from server-side code. The client spec holds per-player display options.
 */
public final class EssentialsConfig {
    public enum Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }
    public enum Shape { ROUND, SQUARE }

    public static final ModConfigSpec SERVER_SPEC;
    public static final ModConfigSpec.IntValue WAYSTONE_XP_COST;
    public static final ModConfigSpec.IntValue WARP_STONE_COOLDOWN;
    public static final ModConfigSpec.BooleanValue WAYSTONE_CROSS_DIMENSION;
    public static final ModConfigSpec.IntValue VILLAGE_WAYSTONE_WEIGHT;
    public static final ModConfigSpec.BooleanValue PLAYER_LEASHING;
    public static final ModConfigSpec.BooleanValue LEASH_ESCAPE;
    public static final ModConfigSpec.BooleanValue XP_MERGING;
    public static final ModConfigSpec.BooleanValue XP_INSTANT_PICKUP;
    public static final ModConfigSpec.BooleanValue GRAVES;
    public static final ModConfigSpec.BooleanValue GRAVE_OWNER_ONLY;
    public static final ModConfigSpec.BooleanValue GRAVE_XP;
    public static final ModConfigSpec.BooleanValue GRAVE_ALL_XP;
    public static final ModConfigSpec.BooleanValue UPGRADE_IN_PLACE;
    public static final ModConfigSpec.BooleanValue VEIN_MINING;
    public static final ModConfigSpec.IntValue VEIN_LIMIT;
    public static final ModConfigSpec.BooleanValue RIGHT_CLICK_HARVEST;
    public static final ModConfigSpec.BooleanValue INVENTORY_SORTING;
    public static final ModConfigSpec.BooleanValue INVENTORY_REFILL;
    public static final ModConfigSpec.BooleanValue ELYTRA_SLOT;

    public static final ModConfigSpec CLIENT_SPEC;
    public static final ModConfigSpec.BooleanValue MINIMAP;
    public static final ModConfigSpec.IntValue MINIMAP_SIZE;
    public static final ModConfigSpec.EnumValue<Corner> MINIMAP_CORNER;
    public static final ModConfigSpec.EnumValue<Shape> MINIMAP_SHAPE;
    public static final ModConfigSpec.BooleanValue MINIMAP_ROTATE;
    public static final ModConfigSpec.IntValue MINIMAP_ZOOM;
    public static final ModConfigSpec.BooleanValue MINIMAP_ENTITIES;
    public static final ModConfigSpec.BooleanValue MINIMAP_CAVES;
    public static final ModConfigSpec.BooleanValue MINIMAP_COORDS;
    public static final ModConfigSpec.BooleanValue MINIMAP_BIOME;
    public static final ModConfigSpec.BooleanValue MINIMAP_TIME;
    public static final ModConfigSpec.BooleanValue MINIMAP_COMPASS;
    public static final ModConfigSpec.BooleanValue WAYPOINT_LABELS;
    public static final ModConfigSpec.BooleanValue DEATH_WAYPOINTS;
    public static final ModConfigSpec.BooleanValue MOUSE_TWEAKS;
    public static final ModConfigSpec.BooleanValue SORT_BUTTON;
    public static final ModConfigSpec.BooleanValue FOOD_INFO;

    static {
        ModConfigSpec.Builder s = new ModConfigSpec.Builder();
        s.push("waystones");
        WAYSTONE_XP_COST = s.comment("Experience levels charged per waystone trip. 0 makes travel free.")
            .defineInRange("xpCost", 0, 0, 100);
        WARP_STONE_COOLDOWN = s.comment("Seconds before a Warp Stone can be used again.")
            .defineInRange("warpStoneCooldown", 30, 0, 3600);
        WAYSTONE_CROSS_DIMENSION = s.comment("Allow travel to waystones in other dimensions.")
            .define("crossDimension", true);
        VILLAGE_WAYSTONE_WEIGHT = s.comment("How often a waystone plinth is picked when a village chooses a building.",
                "Vanilla house lists total about 80, so 5 gives most villages one. 0 turns village waystones off.",
                "Read when a world starts.")
            .defineInRange("villageWeight", 5, 0, 100);
        s.pop().push("leashing");
        PLAYER_LEASHING = s.comment("Let players put leads on other players.").define("enabled", true);
        LEASH_ESCAPE = s.comment("A leashed player can slip the lead by sneaking for three seconds.")
            .define("sneakToEscape", true);
        s.pop().push("experience");
        XP_MERGING = s.comment("Merge experience orbs that spawn close together into one orb.").define("mergeOrbs", true);
        XP_INSTANT_PICKUP = s.comment("Absorb experience orbs without the vanilla delay between orbs.")
            .define("instantPickup", true);
        s.pop().push("graves");
        GRAVES = s.comment("Put everything a player drops on death into a gravestone where they died.")
            .define("enabled", true);
        GRAVE_OWNER_ONLY = s.comment("Only the player who died, or an operator, can open or break their gravestone.")
            .define("ownerOnly", false);
        GRAVE_XP = s.comment("Keep the experience a player drops on death in their gravestone instead of scattering it as orbs.")
            .define("storeExperience", true);
        GRAVE_ALL_XP = s.comment("Keep ALL of a player's experience in the gravestone. Off: only what the game would have dropped (7 points per level, at most 100).")
            .define("keepAllExperience", false);
        s.pop().push("blocks");
        UPGRADE_IN_PLACE = s.comment("Sneak and right-click a placed chest or furnace with a better metal one to swap it where it stands, keeping what is inside.")
            .define("upgradeInPlace", true);
        s.pop().push("mining");
        VEIN_MINING = s.comment("Hold the vein-mining key while breaking a block to break every connected block of the same kind.")
            .define("veinMining", true);
        VEIN_LIMIT = s.comment("The most blocks one vein-mining break can take, counting the first.")
            .defineInRange("veinLimit", 64, 2, 512);
        s.pop().push("farming");
        RIGHT_CLICK_HARVEST = s.comment("Right-click a fully grown crop to harvest it and replant it in one go.")
            .define("rightClickHarvest", true);
        s.pop().push("inventory");
        INVENTORY_SORTING = s.comment("Let players sort the inventory or container under the mouse with the sort key or button.")
            .define("sorting", true);
        INVENTORY_REFILL = s.comment("Refill the hand from the inventory when a stack runs out or a tool breaks.")
            .define("refill", true);
        s.pop().push("elytra");
        ELYTRA_SLOT = s.comment("Give players a separate elytra slot, so an elytra can be worn together with a chestplate.")
            .define("slot", true);
        s.pop();
        SERVER_SPEC = s.build();

        ModConfigSpec.Builder c = new ModConfigSpec.Builder();
        c.push("minimap");
        MINIMAP = c.comment("Show the minimap.").define("enabled", true);
        MINIMAP_SIZE = c.comment("Minimap width and height in GUI pixels.").defineInRange("size", 100, 60, 200);
        MINIMAP_CORNER = c.comment("Screen corner the minimap sits in.").defineEnum("corner", Corner.TOP_LEFT);
        MINIMAP_SHAPE = c.comment("Shape of the minimap.").defineEnum("shape", Shape.ROUND);
        MINIMAP_ROTATE = c.comment("Rotate the map so the way you face is up. Off keeps north up.").define("rotate", false);
        MINIMAP_ZOOM = c.comment("Zoom step: 0 is furthest out, 3 is closest.").defineInRange("zoom", 1, 0, 3);
        MINIMAP_ENTITIES = c.comment("Show nearby players and mobs as dots.").define("entities", true);
        MINIMAP_CAVES = c.comment("Switch the minimap to a cave map while you are underground.").define("caves", true);
        MINIMAP_COORDS = c.comment("Show your coordinates under the minimap.").define("showCoordinates", true);
        MINIMAP_BIOME = c.comment("Show the biome you are in under the minimap.").define("showBiome", true);
        MINIMAP_TIME = c.comment("Show the day and time of day under the minimap.").define("showTime", true);
        MINIMAP_COMPASS = c.comment("Show E, S and W on the minimap rim as well as N.").define("compass", true);
        WAYPOINT_LABELS = c.comment("Show waypoint and waystone names in the world.").define("worldLabels", true);
        DEATH_WAYPOINTS = c.comment("Drop a waypoint where you die.").define("deathWaypoints", true);
        c.pop().push("inventory");
        MOUSE_TWEAKS = c.comment("Shift-drag to move stacks and scroll to move single items in inventories.")
            .define("mouseTweaks", true);
        SORT_BUTTON = c.comment("Show a small sort button on chests and other containers.").define("sortButton", true);
        c.pop().push("hud");
        FOOD_INFO = c.comment("Show saturation, held-food preview and food values in tooltips.").define("foodInfo", true);
        c.pop();
        CLIENT_SPEC = c.build();
    }

    private EssentialsConfig() {}
}
