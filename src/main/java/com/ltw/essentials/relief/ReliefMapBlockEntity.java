package com.ltw.essentials.relief;

import java.util.Map;
import java.util.HashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.ListTag;
import com.ltw.essentials.map.MapSurface;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What one relief map board shows: a square of the world, sampled on a {@value #CELLS}x{@value #CELLS}
 * grid. The server reads the top block of each sample from chunks that happen to be loaded and
 * sends the result to clients, which build the 3D model from it.
 */
public class ReliefMapBlockEntity extends BlockEntity {
    /** Samples along each side of a board. */
    public static final int CELLS = 32;
    /** World blocks per sample at each zoom step. A board therefore covers 32, 64, 128 or 256 blocks. */
    private static final int[] SCALES = {1, 2, 4, 8};
    private static final int DEFAULT_SCALE = 2;
    /** Most boards one joined map may have. */
    private static final int MAX_GROUP = 64;
    private static final int RESCAN_TICKS = 100;
    /** Rescans stop when nobody is close enough to see the board. */
    private static final double WATCH_RANGE = 48.0;
    private static final int HEIGHT_BITS = 12;
    private static final int HEIGHT_OFFSET = 1 << HEIGHT_BITS - 1;

    /** North-west corner of the square of world this board shows. */
    private int originX;
    private int originZ;
    private int scale = DEFAULT_SCALE;
    /** World height that sits on the board. Shared by every board of a joined map so they line up. */
    private int baseY;
    /** One entry per sample, row by row from the north-west. 0 means not seen yet. */
    private final int[] cells = new int[CELLS * CELLS];
    /** Goes up whenever new data arrives, so the client knows to rebuild its model. */
    private int revision;

    public ReliefMapBlockEntity(BlockPos pos, BlockState state) {
        super(ReliefMaps.BLOCK_ENTITY.get(), pos, state);
    }

    // --- What the renderer reads ----------------------------------------------------------------
    public int originX() {
        return originX;
    }

    public int originZ() {
        return originZ;
    }

    public int scale() {
        return scale;
    }

    public int baseY() {
        return baseY;
    }

    public int revision() {
        return revision;
    }

    /** World blocks along one side of the square shown. */
    public int span() {
        return CELLS * scale;
    }

    public boolean known(int cell) {
        return cells[cell] != 0;
    }

    /** The top block of a sample. Only meaningful when {@link #known}. */
    public BlockState state(int cell) {
        return Block.stateById((cells[cell] >>> HEIGHT_BITS) - 1);
    }

    /** World height of a sample's top block. Only meaningful when {@link #known}. */
    public int height(int cell) {
        return (cells[cell] & (1 << HEIGHT_BITS) - 1) - HEIGHT_OFFSET;
    }

    // --- Board orientation ----------------------------------------------------------------------
    /** World direction that east on the map points along, for a board facing {@code facing}. */
    public static Direction mapEast(Direction facing) {
        return facing.getAxis().isVertical() ? Direction.EAST : facing.getCounterClockWise();
    }

    /** World direction that south on the map points along: north is at the top of a wall board. */
    public static Direction mapSouth(Direction facing) {
        return switch (facing) {
            case UP -> Direction.SOUTH;
            case DOWN -> Direction.NORTH;
            default -> Direction.DOWN;
        };
    }

    private Direction facing() {
        return getBlockState().getValue(ReliefMapBlock.FACING);
    }

    private static int dot(Vec3i a, Vec3i b) {
        return a.getX() * b.getX() + a.getY() * b.getY() + a.getZ() * b.getZ();
    }

    // --- Layout ---------------------------------------------------------------------------------
    /**
     * A new board either continues a board beside it or, standing alone, shows the land centred
     * on itself.
     */
    public void placed() {
        if (!(level instanceof ServerLevel)) return;
        Direction facing = facing();
        ReliefMapBlockEntity neighbour = null;
        Direction towards = null;
        for (Direction side : Direction.values()) {
            if (side.getAxis() == facing.getAxis()) continue;
            ReliefMapBlockEntity found = boardAt(worldPosition.relative(side), facing);
            if (found != null) {
                neighbour = found;
                towards = side;
                break;
            }
        }
        if (neighbour == null) {
            scale = DEFAULT_SCALE;
            originX = worldPosition.getX() - span() / 2;
            originZ = worldPosition.getZ() - span() / 2;
            scan();
            baseY = lowestHeight() - scale;
        } else {
            scale = neighbour.scale;
            baseY = neighbour.baseY;
            // This board sits one step away from the neighbour, opposite to where the neighbour was found.
            originX = neighbour.originX - dot(towards.getNormal(), mapEast(facing).getNormal()) * span();
            originZ = neighbour.originZ - dot(towards.getNormal(), mapSouth(facing).getNormal()) * span();
            scan();
        }
        sync();
    }

    /**
     * Steps the zoom of this board and every board joined to it, keeping this board's centre
     * where it was. Returns the new number of world blocks along one board.
     */
    public int cycleScale(int step) {
        int index = 0;
        for (int i = 0; i < SCALES.length; i++) {
            if (SCALES[i] == scale) index = i;
        }
        int newScale = SCALES[Math.floorMod(index + step, SCALES.length)];
        int centerX = originX + span() / 2;
        int centerZ = originZ + span() / 2;
        int newSpan = CELLS * newScale;
        Direction facing = facing();
        List<ReliefMapBlockEntity> group = group();
        for (ReliefMapBlockEntity board : group) {
            BlockPos offset = board.worldPosition.subtract(worldPosition);
            board.scale = newScale;
            board.originX = centerX - newSpan / 2 + dot(offset, mapEast(facing).getNormal()) * newSpan;
            board.originZ = centerZ - newSpan / 2 + dot(offset, mapSouth(facing).getNormal()) * newSpan;
            Arrays.fill(board.cells, 0);
            board.scan();
        }
        int base = lowestHeight() - newScale;
        for (ReliefMapBlockEntity board : group) {
            board.baseY = base;
            board.sync();
        }
        return newSpan;
    }

    /** This board and every board reachable from it across the same flat surface. */
    private List<ReliefMapBlockEntity> group() {
        Direction facing = facing();
        List<ReliefMapBlockEntity> boards = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<ReliefMapBlockEntity> queue = new ArrayDeque<>();
        queue.add(this);
        seen.add(worldPosition);
        while (!queue.isEmpty() && boards.size() < MAX_GROUP) {
            ReliefMapBlockEntity board = queue.poll();
            boards.add(board);
            for (Direction side : Direction.values()) {
                if (side.getAxis() == facing.getAxis()) continue;
                BlockPos next = board.worldPosition.relative(side);
                if (!seen.add(next)) continue;
                ReliefMapBlockEntity found = boardAt(next, facing);
                if (found != null) queue.add(found);
            }
        }
        return boards;
    }

    @Nullable
    private ReliefMapBlockEntity boardAt(BlockPos pos, Direction facing) {
        if (level == null || !level.isLoaded(pos)) return null;
        BlockState state = level.getBlockState(pos);
        if (!state.is(ReliefMaps.BLOCK.get()) || state.getValue(ReliefMapBlock.FACING) != facing) return null;
        return level.getBlockEntity(pos) instanceof ReliefMapBlockEntity board ? board : null;
    }

    private int lowestHeight() {
        int lowest = Integer.MAX_VALUE;
        for (int i = 0; i < cells.length; i++) {
            if (known(i)) lowest = Math.min(lowest, height(i));
        }
        return lowest == Integer.MAX_VALUE ? worldPosition.getY() : lowest;
    }

    // --- Reading the world ----------------------------------------------------------------------
    void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        // Boards take turns: the position decides which tick of the cycle each one uses.
        if (Math.floorMod(serverLevel.getGameTime() + worldPosition.asLong(), RESCAN_TICKS) != 0) return;
        if (!serverLevel.hasNearbyAlivePlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, WATCH_RANGE)) return;
        if (scan()) sync();
    }

    /**
     * Reads the top block of every sample whose chunk is loaded. Nothing is loaded for this, so
     * land that has never been near a player stays blank until someone goes there. Returns
     * whether anything changed.
     */
    boolean scan() {
        if (!(level instanceof ServerLevel serverLevel)) return false;
        boolean changed = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LevelChunk chunk = null;
        int minY = serverLevel.getMinBuildHeight();
        for (int row = 0; row < CELLS; row++) {
            for (int column = 0; column < CELLS; column++) {
                int x = originX + column * scale + scale / 2;
                int z = originZ + row * scale + scale / 2;
                if (chunk == null || chunk.getPos().x != x >> 4 || chunk.getPos().z != z >> 4) {
                    chunk = serverLevel.getChunkSource().getChunkNow(x >> 4, z >> 4);
                }
                if (chunk == null) continue;
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                BlockState state = chunk.getBlockState(pos.set(x, y, z));
                while (y > minY && MapSurface.seeThrough(state, serverLevel, pos)) {
                    y--;
                    state = chunk.getBlockState(pos.setY(y));
                }
                int packed = Block.getId(state) + 1 << HEIGHT_BITS | Mth.clamp(y, -HEIGHT_OFFSET, HEIGHT_OFFSET - 1) + HEIGHT_OFFSET;
                int index = row * CELLS + column;
                if (cells[index] != packed) {
                    cells[index] = packed;
                    changed = true;
                }
            }
        }
        return changed;
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // --- Saving and sending ---------------------------------------------------------------------
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("OriginX", originX);
        tag.putInt("OriginZ", originZ);
        tag.putInt("Scale", scale);
        tag.putInt("BaseY", baseY);
        // The numbers in the cells are this session's block-state ids, which change when mods are added
        // or removed. They are stored as positions in a list of block states written out by name.
        ListTag palette = new ListTag();
        Map<Integer, Integer> places = new HashMap<>();
        int[] stored = new int[cells.length];
        int heightMask = (1 << HEIGHT_BITS) - 1;
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == 0) continue;
            int id = (cells[i] >>> HEIGHT_BITS) - 1;
            Integer place = places.get(id);
            if (place == null) {
                place = palette.size();
                places.put(id, place);
                palette.add(NbtUtils.writeBlockState(Block.stateById(id)));
            }
            stored[i] = place + 1 << HEIGHT_BITS | cells[i] & heightMask;
        }
        tag.put("Palette", palette);
        tag.putIntArray("Cells", stored);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        originX = tag.getInt("OriginX");
        originZ = tag.getInt("OriginZ");
        int saved = tag.getInt("Scale");
        scale = DEFAULT_SCALE;
        for (int allowed : SCALES) {
            if (allowed == saved) scale = saved;
        }
        baseY = tag.getInt("BaseY");
        int[] loaded = tag.getIntArray("Cells");
        if (loaded.length != cells.length) {
            Arrays.fill(cells, 0);
        } else if (tag.contains("Palette", Tag.TAG_LIST)) {
            ListTag palette = tag.getList("Palette", Tag.TAG_COMPOUND);
            int[] ids = new int[palette.size()];
            for (int i = 0; i < ids.length; i++) {
                // A block that no longer exists reads back as air, which draws as a gap until the board rescans.
                ids[i] = Block.getId(NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), palette.getCompound(i)));
            }
            int heightMask = (1 << HEIGHT_BITS) - 1;
            for (int i = 0; i < cells.length; i++) {
                int place = (loaded[i] >>> HEIGHT_BITS) - 1;
                cells[i] = place < 0 || place >= ids.length ? 0 : ids[place] + 1 << HEIGHT_BITS | loaded[i] & heightMask;
            }
        } else {
            // Boards saved before the list existed hold raw ids. They are shown as they are and corrected by the next rescan.
            System.arraycopy(loaded, 0, cells, 0, cells.length);
        }
        revision++;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
