package com.ltw.essentials.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * Picks the spot for a treehouse: the middle of the chosen chunk, on dry and fairly level land.
 * The {@code tier} field of the structure's JSON file says which size is built.
 */
public class TreehouseStructure extends Structure {
    public static final MapCodec<TreehouseStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        settingsCodec(instance),
        TreehouseTier.CODEC.optionalFieldOf("tier", TreehouseTier.GIANT).forGetter(structure -> structure.tier)
    ).apply(instance, TreehouseStructure::new));

    private final TreehouseTier tier;

    public TreehouseStructure(StructureSettings settings, TreehouseTier tier) {
        super(settings);
        this.tier = tier;
    }

    public TreehouseTier tier() {
        return tier;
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
        // The ground height is measured at the centre and on a ring where the stair meets the ground.
        int ring = Math.round(tier.trunkRadius + 2.5f);
        int diagonal = Math.round(ring * 0.7f);
        int[][] samples = {{0, 0}, {ring, 0}, {-ring, 0}, {0, ring}, {0, -ring}, {diagonal, diagonal}, {diagonal, -diagonal},
            {-diagonal, diagonal}, {-diagonal, -diagonal}};
        for (int[] offset : samples) {
            int height = context.chunkGenerator().getFirstOccupiedHeight(x + offset[0], z + offset[1],
                Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            lowest = Math.min(lowest, height);
            highest = Math.max(highest, height);
        }
        // Not in water, and not on a slope so steep that the first deck would end up underground.
        if (lowest < context.chunkGenerator().getSeaLevel() || highest - lowest > tier.maxSlope) return Optional.empty();
        // The tree stands on the surface block, so its first layer is one above it.
        BlockPos base = new BlockPos(x, lowest + 1, z);
        long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(base, builder -> builder.addPiece(new TreehousePiece(tier, base, seed))));
    }

    @Override
    public StructureType<?> type() {
        return Treehouses.STRUCTURE.get();
    }
}
