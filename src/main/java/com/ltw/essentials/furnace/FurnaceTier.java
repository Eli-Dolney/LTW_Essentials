package com.ltw.essentials.furnace;

/** Furnace grades. {@code speed} is how many times faster than a stone furnace it smelts and burns fuel. */
public enum FurnaceTier {
    IRON("iron", 1.5f),
    GOLD("gold", 2.0f),
    DIAMOND("diamond", 3.0f),
    NETHERITE("netherite", 4.0f);

    private final String id;
    private final float speed;

    FurnaceTier(String id, float speed) {
        this.id = id;
        this.speed = speed;
    }

    public String id() {
        return id;
    }

    public float speed() {
        return speed;
    }
}
