package com.ltw.essentials.world;

import com.ltw.essentials.waystone.WaystoneBlock;
import com.ltw.essentials.waystone.WaystoneBlockEntity;
import com.ltw.essentials.waystone.Waystones;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Builds a treehouse of any tier block by block. The world calls {@link #postProcess} once for every
 * chunk the tree touches, so the whole shape is worked out again each time from the saved seed
 * and only the blocks inside that chunk are placed. Nothing here may depend on anything but the
 * seed and the base position, or the chunks would not line up.
 */
public class TreehousePiece extends StructurePiece {
    /** How far below the base the stair may continue down a slope. */
    private static final int STAIR_FOOT = 8;
    private static final Direction[] SIDES = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Block[] WORKSTATIONS = {Blocks.COMPOSTER, Blocks.FLETCHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.LOOM,
        Blocks.SMITHING_TABLE, Blocks.BARREL, Blocks.SMOKER, Blocks.LECTERN, Blocks.STONECUTTER};

    private final TreehouseTier tier;
    private final TreehouseStyle style;
    private final BlockPos base;
    private final long seed;

    public TreehousePiece(TreehouseTier tier, BlockPos base, long seed) {
        super(Treehouses.PIECE.get(), 0, new BoundingBox(base.getX() - tier.reach(), base.getY() - 8, base.getZ() - tier.reach(),
            base.getX() + tier.reach(), base.getY() + tier.trunkHeight + 14, base.getZ() + tier.reach()));
        this.tier = tier;
        this.style = tier.style;
        this.base = base;
        this.seed = seed;
    }

    public TreehousePiece(CompoundTag tag) {
        super(Treehouses.PIECE.get(), tag);
        this.tier = TreehouseTier.byName(tag.getString("Tier"));
        this.style = tier.style;
        this.base = new BlockPos(tag.getInt("BaseX"), tag.getInt("BaseY"), tag.getInt("BaseZ"));
        this.seed = tag.getLong("Seed");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Tier", tier.getSerializedName());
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
        int[] decks = tier.deckHeights;
        for (int i = 0; i < decks.length; i++) deck(b, decks[i], tier.deckRadii[i]);
        for (int i = 0; i < decks.length; i++) {
            boolean top = i == decks.length - 1;
            boolean waystonePlaced = !tier.waystone;
            boolean thronePlaced = !tier.throne;
            for (Direction side : SIDES) {
                if (stairBlocks(side, decks[i], stairStart, top)) continue;
                // The top deck trades one hut for a waystone, so the sanctuary can be travelled to.
                if (top && !waystonePlaced) {
                    waystone(b, side, decks[i]);
                    waystonePlaced = true;
                } else if (top && !thronePlaced) {
                    throne(b, side, decks[i]);
                    thronePlaced = true;
                } else {
                    hut(b, rnd, side, decks[i]);
                }
            }
        }
        stairs(b, stairStart);
    }

    // --- Tree -----------------------------------------------------------------------------------
    private void trunk(Build b) {
        for (int y = -8; y <= tier.trunkHeight; y++) {
            float radius = tier.trunkRadius - Math.max(0, y - (tier.trunkHeight - 10)) * 0.1f;
            int reach = Mth.ceil(radius);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (dx * dx + dz * dz <= radius * radius) b.set(dx, y, dz, style.log);
                }
            }
        }
    }

    /** Buttress roots that slope from the trunk down into the ground. */
    private void roots(Build b, RandomSource rnd) {
        int count = tier.roots;
        int start = tier.limbStart();
        float offset = rnd.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float angle = offset + i * Mth.TWO_PI / count;
            int length = start + 2 + rnd.nextInt(4);
            for (int step = 0; step <= length; step++) {
                int dx = Math.round(Mth.cos(angle) * (start + step));
                int dz = Math.round(Mth.sin(angle) * (start + step));
                for (int y = -6; y <= length - step; y++) b.set(dx, y, dz, style.wood);
            }
        }
    }

    /** A few short limbs with their own leaves on the way up, so the trunk is not a bare pole. */
    private void sideBranches(Build b, RandomSource rnd) {
        int start = tier.limbStart();
        for (int i = 0; i < tier.sideBranches; i++) {
            float angle = rnd.nextFloat() * Mth.TWO_PI;
            int height = tier.branchMinHeight + rnd.nextInt(tier.branchHeightRange);
            int length = start + 5 + rnd.nextInt(4);
            int endX = 0;
            int endY = height;
            int endZ = 0;
            for (int step = start; step <= length; step++) {
                endX = Math.round(Mth.cos(angle) * step);
                endZ = Math.round(Mth.sin(angle) * step);
                endY = height + (step - start) / 2;
                b.set(endX, endY, endZ, branch(angle));
            }
            blob(b, endX, endY + 1, endZ, 3.5f);
        }
    }

    private void canopy(Build b, RandomSource rnd) {
        int count = tier.canopyLimbs;
        int radius = tier.canopyRadius;
        float offset = rnd.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float angle = offset + i * Mth.TWO_PI / count;
            int length = radius - 7 + rnd.nextInt(4);
            for (int step = 3; step <= length; step++) {
                int dx = Math.round(Mth.cos(angle) * step);
                int dz = Math.round(Mth.sin(angle) * step);
                int y = tier.trunkHeight - 5 + Math.round(step * 0.55f);
                b.set(dx, y, dz, branch(angle));
                b.set(dx, y + 1, dz, branch(angle));
            }
        }
        // One wide dome: flat underneath, rounded on top, ragged at the edge.
        int centerY = tier.trunkHeight + 3;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                float flat = (dx * dx + dz * dz) / (float) (radius * radius);
                if (flat > 1.0f) continue;
                for (int dy = -tier.canopyDown; dy <= tier.canopyUp; dy++) {
                    float vertical = dy / (dy < 0 ? tier.canopyDown + 0.5f : tier.canopyUp + 0.5f);
                    float distance = flat + vertical * vertical;
                    if (distance > 1.0f || distance > 0.78f && noise(dx, centerY + dy, dz) < 0.45f) continue;
                    b.setIfAir(dx, centerY + dy, dz, style.leaves);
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
                    b.setIfAir(cx + dx, cy + dy, cz + dz, style.leaves);
                }
            }
        }
    }

    /** Bark on every side, lying along whichever axis the limb mostly follows. */
    private BlockState branch(float angle) {
        boolean alongX = Math.abs(Mth.cos(angle)) > Math.abs(Mth.sin(angle));
        return style.wood.setValue(RotatedPillarBlock.AXIS, alongX ? Direction.Axis.X : Direction.Axis.Z);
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
                if (distance > radius * radius || distance <= tier.trunkRadius * tier.trunkRadius) continue;
                b.set(dx, height, dz, style.planks);
                for (int y = 1; y <= 4; y++) b.set(dx, height + y, dz, AIR);
                if (distance > (radius - 1) * (radius - 1)) b.setConnecting(dx, height + 1, dz, style.fence);
            }
        }
        // A lantern on the railing every few blocks keeps the whole deck lit, so nothing hostile spawns on it.
        for (int i = 0; i < tier.rimLanterns; i++) {
            float angle = (i + 0.5f) * Mth.TWO_PI / tier.rimLanterns;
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
            for (int step = 0; step < radius - tier.trunkRadius - 0.5f; step++) {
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
        int cx = side.getStepX() * tier.hutDistance();
        int cz = side.getStepZ() * tier.hutDistance();
        Direction inward = side.getOpposite();
        Direction along = side.getClockWise();
        Block bed = style.beds[rnd.nextInt(style.beds.length)];
        Block workstation = WORKSTATIONS[rnd.nextInt(WORKSTATIONS.length)];

        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean inside = Math.abs(dx) <= 2 && Math.abs(dz) <= 2;
                boolean wall = inside && (Math.abs(dx) == 2 || Math.abs(dz) == 2);
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                if (inside) b.set(cx + dx, floor, cz + dz, style.planks);
                for (int y = 1; y <= 3; y++) {
                    if (!inside) continue;
                    BlockState state = corner ? style.strippedLog : wall ? style.planks : AIR;
                    b.set(cx + dx, floor + y, cz + dz, state);
                }
                // Roof: planks over the room with a slab eave around it, and leaves heaped on top.
                b.set(cx + dx, floor + 4, cz + dz, inside ? style.planks : style.slab);
                if (inside) b.set(cx + dx, floor + 5, cz + dz, style.leaves);
            }
        }
        // Doorway towards the trunk, and a window in each side wall.
        for (int y = 1; y <= 2; y++) b.set(cx + inward.getStepX() * 2, floor + y, cz + inward.getStepZ() * 2, AIR);
        if (style.window == null) {
            b.set(cx + along.getStepX() * 2, floor + 2, cz + along.getStepZ() * 2, AIR);
            b.set(cx - along.getStepX() * 2, floor + 2, cz - along.getStepZ() * 2, AIR);
        } else {
            b.setConnecting(cx + along.getStepX() * 2, floor + 2, cz + along.getStepZ() * 2, style.window);
            b.setConnecting(cx - along.getStepX() * 2, floor + 2, cz - along.getStepZ() * 2, style.window);
        }
        if (style.carpet != null) {
            for (int across = -1; across <= 1; across++) {
                b.set(cx + along.getStepX() * across, floor + 1, cz + along.getStepZ() * across, style.carpet);
            }
        }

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
        int x = side.getStepX() * tier.hutDistance();
        int z = side.getStepZ() * tier.hutDistance();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) b.set(x + dx, floor, z + dz, style.plinth);
        }
        BlockState waystone = Waystones.WAYSTONE.get().defaultBlockState();
        b.setWaystone(x, floor + 1, z, waystone, tier.waystoneName);
        b.set(x, floor + 2, z, waystone.setValue(WaystoneBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /**
     * A throne looking in towards the trunk: a seat on a carpeted dais, with a tall back topped with
     * gold and a lantern on a pillar at each shoulder.
     */
    private void throne(Build b, Direction side, int floor) {
        int x = side.getStepX() * tier.hutDistance();
        int z = side.getStepZ() * tier.hutDistance();
        Direction along = side.getClockWise();
        BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        for (int out = -1; out <= 1; out++) {
            for (int across = -1; across <= 1; across++) {
                int px = x + side.getStepX() * out + along.getStepX() * across;
                int pz = z + side.getStepZ() * out + along.getStepZ() * across;
                b.set(px, floor, pz, style.plinth);
                if (out == 1) {
                    // The back row: a high middle with gold on top, and a lower pillar either side.
                    int height = across == 0 ? 3 : 2;
                    for (int y = 1; y <= height; y++) b.set(px, floor + y, pz, pillar);
                    b.set(px, floor + height + 1, pz, across == 0 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.LANTERN.defaultBlockState());
                } else if (out == 0 && across == 0) {
                    b.set(px, floor + 1, pz, style.stairs.setValue(StairBlock.FACING, side));
                } else if (style.carpet != null) {
                    b.set(px, floor + 1, pz, style.carpet);
                }
            }
        }
    }

    // --- Stairs ---------------------------------------------------------------------------------
    /** Angle of the stair around the trunk at a height above the base. */
    private float stairAngle(float height, float start) {
        return start + height / tier.stairPitch * Mth.TWO_PI;
    }

    /**
     * True if the stair comes up through a deck on this side. The stair needs the stretch just
     * before the deck for its opening and, unless it ends there, the stretch after it for
     * headroom, so no hut goes in either. Both are measured in blocks climbed, because a tight
     * spiral turns further for every block it rises.
     */
    private boolean stairBlocks(Direction side, int deckHeight, float start, boolean stairEndsHere) {
        float degreesPerBlock = 360.0f / tier.stairPitch;
        float sideAngle = (float) Math.atan2(side.getStepZ(), side.getStepX());
        float degrees = Mth.wrapDegrees((float) Math.toDegrees(sideAngle - stairAngle(deckHeight, start)));
        return degrees > -3.35f * degreesPerBlock && degrees < (stairEndsHere ? 1.25f : 3.45f) * degreesPerBlock;
    }

    /** A slab spiral hugging the trunk from the ground to the top deck, with the space above it cleared. */
    private void stairs(Build b, float start) {
        int top = tier.topDeck();
        float trunk = tier.trunkRadius;
        // Small angle steps so neighbouring slabs always touch; most blocks are simply set more than once.
        float stepAngle = 0.035f;
        // The spiral starts below the base so that it still reaches the ground where the land falls away.
        // It ends one block above the top deck's planks, which is the surface people walk on.
        for (float climbed = -STAIR_FOOT; climbed < top + 1; climbed += stepAngle / Mth.TWO_PI * tier.stairPitch) {
            float angle = stairAngle(climbed, start);
            int y = Mth.floor(climbed);
            boolean upperHalf = climbed - y >= 0.5f;
            boolean deckLevel = false;
            for (int deck : tier.deckHeights) deckLevel |= deck == y;
            // Half a block at a time all the way: the last half-step up onto a deck is a full plank.
            BlockState step = deckLevel && upperHalf ? style.planks
                : style.slab.setValue(SlabBlock.TYPE, upperHalf ? SlabType.TOP : SlabType.BOTTOM);
            for (float reach = trunk + 1.0f; reach <= trunk + 2.5f; reach += 0.5f) {
                int dx = Math.round(Mth.cos(angle) * reach);
                int dz = Math.round(Mth.sin(angle) * reach);
                if (dx * dx + dz * dz <= trunk * trunk) continue;
                if (climbed < 0) {
                    // Below the base the stair only fills open space and cuts through the tree's own roots;
                    // it never digs into the ground.
                    b.setStairFoot(dx, y, dz, step);
                    continue;
                }
                b.set(dx, y, dz, step);
                for (int clear = 1; clear <= 3; clear++) b.set(dx, y + clear, dz, AIR);
                // Near the ground, stand the steps on posts so they meet uneven terrain.
                if (y <= 5) b.fillDown(dx, y - 1, dz, style.wood, 8);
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
            if (!there.is(style.wood.getBlock()) && !(there.canBeReplaced() && there.getFluidState().isEmpty())) return;
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            for (int up = 1; up <= 3; up++) {
                if (at(dx, y + up, dz) && level.getBlockState(pos).is(style.wood.getBlock())) level.setBlock(pos, AIR, Block.UPDATE_CLIENTS);
            }
        }

        /** For fences and glass panes, which work out which neighbours to join once the chunk is finished. */
        void setConnecting(int dx, int y, int dz, BlockState state) {
            if (!at(dx, y, dz)) return;
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            level.getChunk(pos).markPosForPostprocessing(pos);
        }

        void setWaystone(int dx, int y, int dz, BlockState state, @Nullable String name) {
            if (!at(dx, y, dz)) return;
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            if (name != null && level.getBlockEntity(pos) instanceof WaystoneBlockEntity waystone) waystone.setPresetName(name);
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
            villager.setVillagerData(villager.getVillagerData().setType(style.villager));
            villager.setPersistenceRequired();
            level.addFreshEntityWithPassengers(villager);
        }
    }
}
