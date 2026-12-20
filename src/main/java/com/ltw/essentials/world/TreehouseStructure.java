package com.ltw.essentials.world;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** Picks the spot for a giant treehouse: the middle of the chosen chunk, on dry and fairly level land. */
public class TreehouseStructure extends Structure {
    public static final MapCodec<TreehouseStructure> CODEC = simpleCodec(TreehouseStructure::new);

    /** Where the ground height is measured: the centre and a ring where the stair meets the ground. */
    private static final int[][] SAMPLES = {{0, 0}, {7, 0}, {-7, 0}, {0, 7}, {0, -7}, {5, 5}, {5, -5}, {-5, 5}, {-5, -5}};
    private static final int MAX_SLOPE = 10;

    public TreehouseStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        // The tree is rooted at the lowest ground around the trunk, so the foot of the stair is never left
        // hanging in the air. Higher ground on the other sides simply buries a little of the trunk.
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int[] offset : SAMPLES) {
            int height = context.chunkGenerator().getFirstOccupiedHeight(x + offset[0], z + offset[1],
                Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            lowest = Math.min(lowest, height);
            highest = Math.max(highest, height);
        }
        // Not in water, and not on a slope so steep that the first deck would end up underground.
        if (lowest < context.chunkGenerator().getSeaLevel() || highest - lowest > MAX_SLOPE) return Optional.empty();
        // The tree stands on the surface block, so its first layer is one above it.
        BlockPos base = new BlockPos(x, lowest + 1, z);
        long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(base, builder -> builder.addPiece(new TreehousePiece(base, seed))));
    }

    @Override
    public StructureType<?> type() {
        return Treehouses.STRUCTURE.get();
    }
}
