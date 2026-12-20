package com.ltw.essentials.map;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** Rules about what counts as the ground, shared by the client's maps and the server's relief maps. */
public final class MapSurface {
    private MapSurface() {}

    /**
     * True for blocks a map looks straight through: anything without a map colour (air, glass,
     * torches) and small plants, which would otherwise speckle every meadow.
     */
    public static boolean seeThrough(BlockState state, BlockGetter level, BlockPos pos) {
        MapColor color = state.getMapColor(level, pos);
        if (color == MapColor.NONE) return true;
        return color == MapColor.PLANT && !state.blocksMotion() && !(state.getBlock() instanceof LeavesBlock)
            && state.getFluidState().isEmpty();
    }
}
