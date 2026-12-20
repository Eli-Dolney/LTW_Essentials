package com.ltw.essentials.world;

import com.ltw.essentials.waystone.WaystoneBlock;
import com.ltw.essentials.waystone.Waystones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Builds the giant treehouse block by block. The world calls {@link #postProcess} once for every
 * chunk the tree touches, so the whole shape is worked out again each time from the saved seed
 * and only the blocks inside that chunk are placed. Nothing here may depend on anything but the
 * seed and the base position, or the chunks would not line up.
 */
public class TreehousePiece extends StructurePiece {
    /** Height of the trunk above its base. A large vanilla jungle tree is about a fifth of this in every direction. */
    private static final int TRUNK_HEIGHT = 56;
    private static final float TRUNK_RADIUS = 4.5f;
    private static final int CANOPY_RADIUS = 21;
    /** Half the width of the area the piece may touch. */
    private static final int REACH = CANOPY_RADIUS + 2;
    /** Floor heights of the three decks, and how far each reaches from the trunk's centre. */
    private static final int[] DECK_HEIGHTS = {16, 31, 46};
    private static final int[] DECK_RADII = {14, 13, 13};
    /** Distance from the trunk's centre to the middle of each hut. */
    private static final int HUT_DISTANCE = 10;
    /** Blocks the spiral stair climbs in one turn around the trunk. */
    private static final float STAIR_PITCH = 20.0f;
    private static final int RIM_LANTERNS = 16;
    /** How far below the base the stair may continue down a slope. */
    private static final int STAIR_FOOT = 8;
    private static final Direction[] SIDES = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};

    private static final BlockState LOG = Blocks.JUNGLE_LOG.defaultBlockState();
    private static final BlockState WOOD = Blocks.JUNGLE_WOOD.defaultBlockState();
    private static final BlockState PLANKS = Blocks.JUNGLE_PLANKS.defaultBlockState();
    private static final BlockState FENCE = Blocks.JUNGLE_FENCE.defaultBlockState();
    private static final BlockState LEAVES = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Block[] WORKSTATIONS = {Blocks.COMPOSTER, Blocks.FLETCHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.LOOM,
        Blocks.SMITHING_TABLE, Blocks.BARREL, Blocks.SMOKER, Blocks.LECTERN, Blocks.STONECUTTER};
    private static final Block[] BEDS = {Blocks.GREEN_BED, Blocks.LIME_BED, Blocks.YELLOW_BED, Blocks.ORANGE_BED, Blocks.CYAN_BED};

    private final BlockPos base;
    private final long seed;

    public TreehousePiece(BlockPos base, long seed) {
        super(Treehouses.PIECE.get(), 0, new BoundingBox(base.getX() - REACH, base.getY() - 8, base.getZ() - REACH,
            base.getX() + REACH, base.getY() + TRUNK_HEIGHT + 14, base.getZ() + REACH));
        this.base = base;
        this.seed = seed;
    }

    public TreehousePiece(CompoundTag tag) {
        super(Treehouses.PIECE.get(), tag);
        this.base = new BlockPos(tag.getInt("BaseX"), tag.getInt("BaseY"), tag.getInt("BaseZ"));
        this.seed = tag.getLong("Seed");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("BaseX", base.getX());
        tag.putInt("BaseY", base.getY());
        tag.putInt("BaseZ", base.getZ());
        tag.putLong("Seed", seed);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        Build b = new Build(level, chunkBox);
        RandomSource rnd = RandomSource.create(seed);
        float stairStart = rnd.nextFloat() * Mth.TWO_PI;

        trunk(b);
        roots(b, rnd);
        sideBranches(b, rnd);
        canopy(b, rnd);
        for (int i = 0; i < DECK_HEIGHTS.length; i++) deck(b, DECK_HEIGHTS[i], DECK_RADII[i]);
        for (int i = 0; i < DECK_HEIGHTS.length; i++) {
            boolean top = i == DECK_HEIGHTS.length - 1;
            boolean waystonePlaced = false;
            for (Direction side : SIDES) {
                if (stairBlocks(side, DECK_HEIGHTS[i], stairStart)) continue;
                // The top deck trades one hut for a waystone, so the sanctuary can be travelled to.
                if (top && !waystonePlaced) {
                    waystone(b, side, DECK_HEIGHTS[i]);
                    waystonePlaced = true;
                } else {
                    hut(b, rnd, side, DECK_HEIGHTS[i]);
                }
            }
        }
        stairs(b, stairStart);
    }

    // --- Tree -----------------------------------------------------------------------------------
    private void trunk(Build b) {
        for (int y = -8; y <= TRUNK_HEIGHT; y++) {
            float radius = TRUNK_RADIUS - Math.max(0, y - (TRUNK_HEIGHT - 10)) * 0.1f;
            int reach = Mth.ceil(radius);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (dx * dx + dz * dz <= radius * radius) b.set(dx, y, dz, LOG);
                }
            }
        }
    }

    /** Buttress roots that slope from the trunk down into the ground. */
    private void roots(Build b, RandomSource rnd) {
        int count = 7;
        float offset = rnd.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float angle = offset + i * Mth.TWO_PI / count;
            int length = 6 + rnd.nextInt(4);
            for (int step = 0; step <= length; step++) {
                int dx = Math.round(Mth.cos(angle) * (4 + step));
                int dz = Math.round(Mth.sin(angle) * (4 + step));
                for (int y = -6; y <= length - step; y++) b.set(dx, y, dz, WOOD);
            }
        }
    }

    /** A few short limbs with their own leaves on the way up, so the trunk is not a bare pole. */
    private void sideBranches(Build b, RandomSource rnd) {
        for (int i = 0; i < 6; i++) {
            float angle = rnd.nextFloat() * Mth.TWO_PI;
            int height = 9 + rnd.nextInt(34);
            int length = 9 + rnd.nextInt(4);
            int endX = 0;
            int endY = height;
            int endZ = 0;
            for (int step = 4; step <= length; step++) {
                endX = Math.round(Mth.cos(angle) * step);
                endZ = Math.round(Mth.sin(angle) * step);
                endY = height + (step - 4) / 2;
                b.set(endX, endY, endZ, branch(angle));
            }
            blob(b, endX, endY + 1, endZ, 3.5f);
        }
    }

    private void canopy(Build b, RandomSource rnd) {
        int count = 9;
        float offset = rnd.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float angle = offset + i * Mth.TWO_PI / count;
            int length = 14 + rnd.nextInt(4);
            for (int step = 3; step <= length; step++) {
                int dx = Math.round(Mth.cos(angle) * step);
                int dz = Math.round(Mth.sin(angle) * step);
                int y = TRUNK_HEIGHT - 5 + Math.round(step * 0.55f);
                b.set(dx, y, dz, branch(angle));
                b.set(dx, y + 1, dz, branch(angle));
            }
        }
        // One wide dome: flat underneath, rounded on top, ragged at the edge.
        int centerY = TRUNK_HEIGHT + 3;
        for (int dx = -CANOPY_RADIUS; dx <= CANOPY_RADIUS; dx++) {
            for (int dz = -CANOPY_RADIUS; dz <= CANOPY_RADIUS; dz++) {
                float flat = (dx * dx + dz * dz) / (float) (CANOPY_RADIUS * CANOPY_RADIUS);
                if (flat > 1.0f) continue;
                for (int dy = -4; dy <= 9; dy++) {
                    float vertical = dy / (dy < 0 ? 4.5f : 9.5f);
                    float distance = flat + vertical * vertical;
                    if (distance > 1.0f || distance > 0.78f && noise(dx, centerY + dy, dz) < 0.45f) continue;
                    b.setIfAir(dx, centerY + dy, dz, LEAVES);
                }
            }
        }
    }

    private void blob(Build b, int cx, int cy, int cz, float radius) {
        int reach = Mth.ceil(radius);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dy = -reach; dy <= reach; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    float distance = dx * dx + dy * dy * 1.6f + dz * dz;
                    if (distance > radius * radius || distance > radius * radius * 0.6f && noise(cx + dx, cy + dy, cz + dz) < 0.4f) continue;
                    b.setIfAir(cx + dx, cy + dy, cz + dz, LEAVES);
                }
            }
        }
    }

    /** Bark on every side, lying along whichever axis the limb mostly follows. */
    private static BlockState branch(float angle) {
        boolean alongX = Math.abs(Mth.cos(angle)) > Math.abs(Mth.sin(angle));
        return WOOD.setValue(RotatedPillarBlock.AXIS, alongX ? Direction.Axis.X : Direction.Axis.Z);
    }

    /** A repeatable 0..1 value for a block position, used to roughen leaf edges. */
    private float noise(int dx, int y, int dz) {
        long hash = Mth.getSeed(base.getX() + dx, y, base.getZ() + dz) ^ seed;
        return (hash >>> 24 & 0xFF) / 255.0f;
    }

    // --- Decks ----------------------------------------------------------------------------------
    private void deck(Build b, int height, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int distance = dx * dx + dz * dz;
                if (distance > radius * radius || distance <= TRUNK_RADIUS * TRUNK_RADIUS) continue;
                b.set(dx, height, dz, PLANKS);
                for (int y = 1; y <= 4; y++) b.set(dx, height + y, dz, AIR);
                if (distance > (radius - 1) * (radius - 1)) b.setFence(dx, height + 1, dz);
            }
        }
        // A lantern on the railing every few blocks keeps the whole deck lit, so nothing hostile spawns on it.
        for (int i = 0; i < RIM_LANTERNS; i++) {
            float angle = (i + 0.5f) * Mth.TWO_PI / RIM_LANTERNS;
            for (float reach = radius; reach > radius - 2; reach -= 0.25f) {
                int dx = Math.round(Mth.cos(angle) * reach);
                int dz = Math.round(Mth.sin(angle) * reach);
                int distance = dx * dx + dz * dz;
                if (distance > radius * radius || distance <= (radius - 1) * (radius - 1)) continue;
                b.set(dx, height + 2, dz, Blocks.LANTERN.defaultBlockState());
                break;
            }
        }
        // Struts from under the rim back to the trunk.
        for (int i = 0; i < 8; i++) {
            float angle = i * Mth.TWO_PI / 8;
            for (int step = 0; step < radius - 5; step++) {
                float reach = radius - 1.5f - step;
                b.set(Math.round(Mth.cos(angle) * reach), height - 1 - step, Math.round(Mth.sin(angle) * reach), branch(angle));
            }
        }
    }

    /**
     * A 5x5 hut with a doorway facing the trunk, a bed, a workstation and one villager.
     * {@code side} is the direction from the trunk to the hut.
     */
    private void hut(Build b, RandomSource rnd, Direction side, int floor) {
        int cx = side.getStepX() * HUT_DISTANCE;
        int cz = side.getStepZ() * HUT_DISTANCE;
        Direction inward = side.getOpposite();
        Direction along = side.getClockWise();
        Block bed = BEDS[rnd.nextInt(BEDS.length)];
        Block workstation = WORKSTATIONS[rnd.nextInt(WORKSTATIONS.length)];

        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean inside = Math.abs(dx) <= 2 && Math.abs(dz) <= 2;
                boolean wall = inside && (Math.abs(dx) == 2 || Math.abs(dz) == 2);
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                if (inside) b.set(cx + dx, floor, cz + dz, PLANKS);
                for (int y = 1; y <= 3; y++) {
                    if (!inside) continue;
                    BlockState state = corner ? Blocks.STRIPPED_JUNGLE_LOG.defaultBlockState() : wall ? PLANKS : AIR;
                    b.set(cx + dx, floor + y, cz + dz, state);
                }
                // Roof: planks over the room with a slab eave around it, and leaves heaped on top.
                b.set(cx + dx, floor + 4, cz + dz, inside ? PLANKS : Blocks.JUNGLE_SLAB.defaultBlockState());
                if (inside) b.set(cx + dx, floor + 5, cz + dz, LEAVES);
            }
        }
        // Doorway towards the trunk, and a window in each side wall.
        for (int y = 1; y <= 2; y++) b.set(cx + inward.getStepX() * 2, floor + y, cz + inward.getStepZ() * 2, AIR);
        b.set(cx + along.getStepX() * 2, floor + 2, cz + along.getStepZ() * 2, AIR);
        b.set(cx - along.getStepX() * 2, floor + 2, cz - along.getStepZ() * 2, AIR);

        // Along the back wall: bed foot, bed head, workstation.
        int backX = cx + side.getStepX();
        int backZ = cz + side.getStepZ();
        BlockState bedState = bed.defaultBlockState().setValue(BedBlock.FACING, along);
        b.set(backX - along.getStepX(), floor + 1, backZ - along.getStepZ(), bedState.setValue(BedBlock.PART, BedPart.FOOT));
        b.set(backX, floor + 1, backZ, bedState.setValue(BedBlock.PART, BedPart.HEAD));
        b.set(backX + along.getStepX(), floor + 1, backZ + along.getStepZ(), workstation.defaultBlockState());
        b.set(cx, floor + 3, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        b.spawnVillager(cx + inward.getStepX(), floor + 1, cz + inward.getStepZ());
    }

    private void waystone(Build b, Direction side, int floor) {
        int x = side.getStepX() * HUT_DISTANCE;
        int z = side.getStepZ() * HUT_DISTANCE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) b.set(x + dx, floor, z + dz, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
        }
        BlockState waystone = Waystones.WAYSTONE.get().defaultBlockState();
        b.set(x, floor + 1, z, waystone);
        b.set(x, floor + 2, z, waystone.setValue(WaystoneBlock.HALF, DoubleBlockHalf.UPPER));
    }

    // --- Stairs ---------------------------------------------------------------------------------
    /** Angle of the stair around the trunk at a height above the base. */
    private static float stairAngle(float height, float start) {
        return start + height / STAIR_PITCH * Mth.TWO_PI;
    }

    /**
     * True if the stair comes up through a deck on this side. The stair needs the stretch just
     * before the deck for its opening and the stretch after it for headroom, so no hut goes there.
     */
    private static boolean stairBlocks(Direction side, int deckHeight, float start) {
        float sideAngle = (float) Math.atan2(side.getStepZ(), side.getStepX());
        float degrees = Mth.wrapDegrees((float) Math.toDegrees(sideAngle - stairAngle(deckHeight, start)));
        return degrees > -60.0f && degrees < 62.0f;
    }

    /** A slab spiral hugging the trunk from the ground to the top deck, with the space above it cleared. */
    private void stairs(Build b, float start) {
        int top = DECK_HEIGHTS[DECK_HEIGHTS.length - 1];
        // Small angle steps so neighbouring slabs always touch; most blocks are simply set more than once.
        float stepAngle = 0.035f;
        // The spiral starts below the base so that it still reaches the ground where the land falls away.
        // It ends one block above the top deck's planks, which is the surface people walk on.
        for (float climbed = -STAIR_FOOT; climbed < top + 1; climbed += stepAngle / Mth.TWO_PI * STAIR_PITCH) {
            float angle = stairAngle(climbed, start);
            int y = Mth.floor(climbed);
            boolean upperHalf = climbed - y >= 0.5f;
            boolean deckLevel = false;
            for (int deck : DECK_HEIGHTS) deckLevel |= deck == y;
            // Half a block at a time all the way: the last half-step up onto a deck is a full plank.
            BlockState step = deckLevel && upperHalf ? PLANKS
                : Blocks.JUNGLE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, upperHalf ? SlabType.TOP : SlabType.BOTTOM);
            for (float reach = TRUNK_RADIUS + 1.0f; reach <= TRUNK_RADIUS + 2.5f; reach += 0.5f) {
                int dx = Math.round(Mth.cos(angle) * reach);
                int dz = Math.round(Mth.sin(angle) * reach);
                if (dx * dx + dz * dz <= TRUNK_RADIUS * TRUNK_RADIUS) continue;
                if (climbed < 0) {
                    // Below the base the stair only fills open space and cuts through the tree's own roots;
                    // it never digs into the ground.
                    b.setStairFoot(dx, y, dz, step);
                    continue;
                }
                b.set(dx, y, dz, step);
                for (int clear = 1; clear <= 3; clear++) b.set(dx, y + clear, dz, AIR);
                // Near the ground, stand the steps on posts so they meet uneven terrain.
                if (y <= 5) b.fillDown(dx, y - 1, dz, WOOD, 8);
            }
        }
    }

    // --- Placement ------------------------------------------------------------------------------
    /** Places blocks given as offsets from the base, skipping anything outside the chunk being generated. */
    private final class Build {
        private final WorldGenLevel level;
        private final BoundingBox box;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        Build(WorldGenLevel level, BoundingBox box) {
            this.level = level;
            this.box = box;
        }

        private boolean at(int dx, int y, int dz) {
            pos.set(base.getX() + dx, base.getY() + y, base.getZ() + dz);
            return box.isInside(pos) && !level.isOutsideBuildHeight(pos);
        }

        void set(int dx, int y, int dz, BlockState state) {
            if (at(dx, y, dz)) level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }

        void setIfAir(int dx, int y, int dz, BlockState state) {
            if (at(dx, y, dz) && level.isEmptyBlock(pos)) level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }

        void setStairFoot(int dx, int y, int dz, BlockState state) {
            if (!at(dx, y, dz)) return;
            BlockState there = level.getBlockState(pos);
            if (!there.is(Blocks.JUNGLE_WOOD) && !(there.canBeReplaced() && there.getFluidState().isEmpty())) return;
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            for (int up = 1; up <= 3; up++) {
                if (at(dx, y + up, dz) && level.getBlockState(pos).is(Blocks.JUNGLE_WOOD)) level.setBlock(pos, AIR, Block.UPDATE_CLIENTS);
            }
        }

        /** Fences work out which neighbours to join once the chunk is finished. */
        void setFence(int dx, int y, int dz) {
            if (!at(dx, y, dz)) return;
            level.setBlock(pos, FENCE, Block.UPDATE_CLIENTS);
            level.getChunk(pos).markPosForPostprocessing(pos);
        }

        void fillDown(int dx, int y, int dz, BlockState state, int limit) {
            for (int i = 0; i < limit; i++) {
                if (!at(dx, y - i, dz)) return;
                if (!level.getBlockState(pos).canBeReplaced()) return;
                level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            }
        }

        void spawnVillager(int dx, int y, int dz) {
            if (!at(dx, y, dz)) return;
            Villager villager = EntityType.VILLAGER.create(level.getLevel());
            if (villager == null) return;
            villager.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0f, 0.0f);
            villager.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null);
            villager.setVillagerData(villager.getVillagerData().setType(VillagerType.JUNGLE));
            villager.setPersistenceRequired();
            level.addFreshEntityWithPassengers(villager);
        }
    }
}
