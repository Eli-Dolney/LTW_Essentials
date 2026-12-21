package com.ltw.essentials.glass;

import javax.annotation.Nullable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BeaconBeamBlock;
import net.minecraft.world.level.block.TransparentBlock;

/** Glass whose look depends on its neighbours. The block itself is ordinary glass; the model does the joining. */
public class ConnectedGlassBlock extends TransparentBlock {
    @Nullable private final DyeColor color;

    public ConnectedGlassBlock(@Nullable DyeColor color, Properties properties) {
        super(properties);
        this.color = color;
    }

    /** The dye colour, or null for clear glass. */
    @Nullable
    public DyeColor color() {
        return color;
    }

    /** A coloured block, which also tints a beacon beam the way stained glass does. */
    public static class Stained extends ConnectedGlassBlock implements BeaconBeamBlock {
        private final DyeColor color;

        public Stained(DyeColor color, Properties properties) {
            super(color, properties);
            this.color = color;
        }

        @Override
        public DyeColor getColor() {
            return color;
        }
    }
}
