package com.ltw.essentials.backpack;

/** Backpack sizes. The grid is {@code cols} wide and {@code rows} tall, plus a column of upgrade slots. */
public enum BackpackTier {
    LEATHER("leather", 9, 3, 1),
    IRON("iron", 9, 5, 2),
    GOLD("gold", 9, 7, 3),
    DIAMOND("diamond", 12, 7, 4),
    NETHERITE("netherite", 15, 7, 5);

    private final String id;
    private final int cols;
    private final int rows;
    private final int upgradeSlots;

    BackpackTier(String id, int cols, int rows, int upgradeSlots) {
        this.id = id;
        this.cols = cols;
        this.rows = rows;
        this.upgradeSlots = upgradeSlots;
    }

    public String id() {
        return id;
    }

    public int cols() {
        return cols;
    }

    public int rows() {
        return rows;
    }

    public int upgradeSlots() {
        return upgradeSlots;
    }

    public int slots() {
        return cols * rows;
    }
}
