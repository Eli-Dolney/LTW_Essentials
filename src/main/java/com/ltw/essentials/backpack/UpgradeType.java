package com.ltw.essentials.backpack;

/** The modules that can go in a backpack's upgrade slots. {@link BackpackUpgrades} gives each its effect. */
public enum UpgradeType {
    /** Picked-up items the backpack already holds go straight into it. */
    PICKUP("pickup"),
    /** Pulls nearby dropped items and experience towards the carrier. */
    MAGNET("magnet"),
    /** Feeds the carrier from the backpack when they are hungry. */
    FEEDING("feeding"),
    /** Refills the hand from the backpack when a stack or tool is used up. */
    REFILL("refill"),
    /** A dropped backpack never despawns and cannot be destroyed. */
    EVERLASTING("everlasting"),
    /** Packs nine of an item into its storage block, where that can be undone. */
    COMPACTING("compacting");

    private final String id;

    UpgradeType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
