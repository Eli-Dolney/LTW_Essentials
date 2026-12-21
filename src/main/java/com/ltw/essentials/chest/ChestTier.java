package com.ltw.essentials.chest;

/** Chest grades. The grid is {@code cols} wide and {@code rows} tall; a vanilla double chest is 9 by 6. */
public enum ChestTier {
    IRON("iron", 9, 6),
    GOLD("gold", 12, 6),
    DIAMOND("diamond", 15, 7),
    NETHERITE("netherite", 18, 7);

    private final String id;
    private final int cols;
    private final int rows;

    ChestTier(String id, int cols, int rows) {
        this.id = id;
        this.cols = cols;
        this.rows = rows;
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

    public int slots() {
        return cols * rows;
    }
}
