package com.ltw.essentials.map;

import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.core.Direction;
import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The explored map of the current dimension: one 512x512 image per region of 32x32 chunks,
 * painted from loaded chunks and kept on disk as PNGs. Client thread only.
 *
 * <p>The map has layers. {@link #SURFACE} is the view from the sky. Every other layer is a
 * 16-block-tall slice of the underground, numbered by {@code y >> 4}, that shows the floor of
 * whatever open space lies in that slice. Dimensions with a ceiling have only cave layers.
 */
public final class MapData {
    public static final int REGION_SIZE = 512;
    /** Layer id of the surface map. */
    public static final int SURFACE = Integer.MAX_VALUE;
    private static final int CHUNKS_PER_TICK = 8;
    private static final int MAX_LOADED_REGIONS = 64;
    /** Regions are dropped once nothing has drawn or painted them for this long, when there are more than the number above. */
    private static final int UNUSED_TICKS = 60;
    /** The most regions ever held at once, however much of the world the map screen is showing. */
    private static final int HARD_REGION_LIMIT = 144;
    private static final int SAVE_INTERVAL_TICKS = 1200;
    private static final int DISK_LOADS_PER_TICK = 2;
    /** Chunks around the player that are repainted each second on a cave layer. */
    private static final int CAVE_RADIUS = 4;
    /** How far below a slice a floor may be and still be drawn. */
    private static final int CAVE_DROP = 24;
    /** Ticks the player must stay above or below ground before the minimap changes layer. */
    private static final int LAYER_SWITCH_TICKS = 10;
    private static final int NO_HEIGHT = Integer.MIN_VALUE;
    /** Column results for a cave layer that has no floor to draw. */
    private static final int SOLID = Integer.MIN_VALUE + 1;
    private static final int PIT = Integer.MIN_VALUE + 2;
    /** Any column result at or below this is one of the markers above, not a height. */
    private static final int SOLID_LIMIT = Integer.MIN_VALUE + 2;
    private static final int SOLID_COLOR = 0xFF221E1C;
    private static final int PIT_COLOR = 0xFF080606;

    private record Key(int layer, int rx, int rz) {}

    private record Job(int layer, int chunkX, int chunkZ) {}

    public static final class Region {
        final Key key;
        final NativeImage image;
        final DynamicTexture texture;
        public final ResourceLocation textureId;
        boolean needsUpload;
        boolean needsSave;
        long lastUsed;

        Region(Key key, NativeImage image) {
            this.key = key;
            this.image = image;
            this.texture = new DynamicTexture(image);
            this.textureId = Essentials.id("map/region_" + textureCounter++);
            Minecraft.getInstance().getTextureManager().register(textureId, texture);
        }

        /** Frees the GPU texture and the image behind it. */
        void release() {
            Minecraft.getInstance().getTextureManager().release(textureId);
            texture.close();
        }
    }

    private static final Map<Key, Region> REGIONS = new HashMap<>();
    /** Regions known to have no file, so the disk is not checked for them every frame. */
    private static final Set<Key> NOT_ON_DISK = new HashSet<>();
    /** For each region file, the number of the newest picture written to it. Guards the writes themselves. */
    private static final Map<Path, Long> NEWEST_WRITE = new HashMap<>();
    /** Counts pictures taken for saving. Client thread only. */
    private static long writeOrder;
    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static final Set<Job> QUEUED = new HashSet<>();
    @Nullable private static Path directory;
    private static boolean ceiling;
    private static int currentLayer = SURFACE;
    private static int pendingLayer = SURFACE;
    private static int pendingTicks;
    private static int textureCounter;
    private static int diskLoadsLeft;
    private static long ticks;

    private MapData() {}

    /** Starts mapping a dimension, saving and dropping whatever was open before. */
    static void open(Path dimensionDirectory, boolean hasCeiling) {
        close();
        directory = dimensionDirectory;
        ceiling = hasCeiling;
        // A dimension with a ceiling has no surface layer; tick() picks the real slice straight away.
        currentLayer = hasCeiling ? 0 : SURFACE;
        pendingLayer = currentLayer;
        pendingTicks = LAYER_SWITCH_TICKS;
    }

    static void close() {
        for (Region region : REGIONS.values()) {
            if (region.needsSave) write(region.image, file(region.key), ++writeOrder);
            region.release();
        }
        REGIONS.clear();
        NOT_ON_DISK.clear();
        QUEUE.clear();
        QUEUED.clear();
        directory = null;
    }

    /** The layer the player is in right now, which is the one the minimap shows. */
    public static int currentLayer() {
        return currentLayer;
    }

    /** Lowest block height of a cave layer. */
    public static int layerBottom(int layer) {
        return layer << 4;
    }

    /** Every layer that has something to show: the surface, the current one, and any saved to disk. */
    public static List<Integer> layers() {
        TreeSet<Integer> found = new TreeSet<>();
        if (!ceiling) found.add(SURFACE);
        found.add(currentLayer);
        for (Key key : REGIONS.keySet()) found.add(key.layer);
        if (directory != null && Files.isDirectory(directory)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "cave_*")) {
                for (Path path : stream) {
                    try {
                        found.add(Integer.parseInt(path.getFileName().toString().substring(5)));
                    } catch (NumberFormatException ignored) {
                        // Not one of ours.
                    }
                }
            } catch (IOException e) {
                Essentials.LOGGER.warn("Could not list map layers in {}", directory, e);
            }
        }
        // Surface first, then caves from the top down.
        return new ArrayList<>(found.descendingSet());
    }

    /** A newly loaded chunk: only the surface is painted for it, cave slices are painted near the player. */
    static void enqueue(int chunkX, int chunkZ) {
        if (!ceiling) enqueue(SURFACE, chunkX, chunkZ);
    }

    private static void enqueue(int layer, int chunkX, int chunkZ) {
        if (directory == null) return;
        Job job = new Job(layer, chunkX, chunkZ);
        if (QUEUED.add(job)) QUEUE.add(job);
    }

    private static void enqueueAround(int layer, int blockX, int blockZ, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) enqueue(layer, (blockX >> 4) + dx, (blockZ >> 4) + dz);
        }
    }

    static void tick(ClientLevel level, int playerX, int playerY, int playerZ) {
        if (directory == null) return;
        ticks++;
        diskLoadsLeft = DISK_LOADS_PER_TICK;

        int layer = layerAt(level, playerX, playerY, playerZ);
        if (layer != pendingLayer) {
            pendingLayer = layer;
            pendingTicks = 0;
        } else if (pendingTicks < LAYER_SWITCH_TICKS) {
            pendingTicks++;
        }
        if (pendingLayer != currentLayer && pendingTicks >= LAYER_SWITCH_TICKS) {
            currentLayer = pendingLayer;
            if (currentLayer != SURFACE) enqueueAround(currentLayer, playerX, playerZ, CAVE_RADIUS);
        }
        // Repaint around the player to pick up block changes and, underground, newly reached caves.
        if (ticks % 20 == 0) {
            if (!ceiling) enqueueAround(SURFACE, playerX, playerZ, 1);
            if (currentLayer != SURFACE) enqueueAround(currentLayer, playerX, playerZ, CAVE_RADIUS);
        }
        for (int i = 0; i < CHUNKS_PER_TICK && !QUEUE.isEmpty(); i++) {
            Job job = QUEUE.poll();
            QUEUED.remove(job);
            LevelChunk chunk = level.getChunkSource().getChunk(job.chunkX, job.chunkZ, ChunkStatus.FULL, false);
            if (chunk != null) paint(level, chunk, job.layer);
        }
        for (Region region : REGIONS.values()) {
            if (region.needsUpload) {
                region.texture.upload();
                region.needsUpload = false;
            }
        }
        if (ticks % SAVE_INTERVAL_TICKS == 0) saveInBackground();
        if (ticks % 100 == 0) evictOldRegions();
    }

    /** Cave slice when the player is properly underground, otherwise the surface. */
    private static int layerAt(ClientLevel level, int x, int y, int z) {
        if (ceiling) return y >> 4;
        if (!EssentialsConfig.MINIMAP_CAVES.get()) return SURFACE;
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        if (chunk == null) return currentLayer;
        // Under a roof or a tree there is still ground close above and daylight nearby; in a cave neither.
        int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
        boolean underground = y + 2 < top - 3 && level.getBrightness(LightLayer.SKY, new BlockPos(x, y + 1, z)) <= 3
            && buriedSides(level, x, y, z) >= 6;
        return underground ? y >> 4 : SURFACE;
    }

    /** Where the land around the player is measured to tell a cave from a shady spot above ground. */
    private static final int[][] SURROUNDINGS = {{24, 0}, {17, 17}, {0, 24}, {-17, 17}, {-24, 0}, {-17, -17}, {0, -24}, {17, -17}};

    /**
     * How many of eight directions have land standing above the player a short way off. In a cave it
     * is nearly all of them. On a treehouse deck, under a wide canopy or beneath an overhang it is few,
     * however dark it is there, because the player is above the ground rather than under it.
     */
    private static int buriedSides(ClientLevel level, int x, int y, int z) {
        int buried = 0;
        for (int[] offset : SURROUNDINGS) {
            if (landTop(level, x + offset[0], z + offset[1]) > y + 3) buried++;
        }
        return buried;
    }

    /**
     * The top of the land in a column, not counting leaves. Servers keep a height map for exactly
     * this but do not send it to clients, where asking for it makes the game build one on the spot
     * and report an error in a development run. It is worked out here from the one that is sent.
     */
    private static int landTop(ClientLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        int floor = level.getMinBuildHeight();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top - 1, z);
        while (pos.getY() > floor) {
            BlockState state = level.getBlockState(pos);
            boolean land = (state.blocksMotion() || !state.getFluidState().isEmpty()) && !(state.getBlock() instanceof LeavesBlock);
            if (land) break;
            pos.move(Direction.DOWN);
        }
        return pos.getY() + 1;
    }

    /**
     * The region at these region coordinates. With {@code load} it is read from disk if it is
     * not in memory; that can return null for a frame or two while the per-tick read budget is used up.
     */
    @Nullable
    public static Region region(int layer, int rx, int rz, boolean load) {
        Key key = new Key(layer, rx, rz);
        Region region = REGIONS.get(key);
        // Past the hard limit nothing more is read in: a zoomed-out world map of a huge explored
        // area leaves its far edges blank rather than holding a megabyte or two for every region.
        if (region == null && load && directory != null && !NOT_ON_DISK.contains(key) && diskLoadsLeft > 0
            && REGIONS.size() < HARD_REGION_LIMIT) {
            Path file = file(key);
            if (!Files.isRegularFile(file)) {
                NOT_ON_DISK.add(key);
                return null;
            }
            diskLoadsLeft--;
            region = read(key, file);
            if (region == null) NOT_ON_DISK.add(key);
            else REGIONS.put(key, region);
        }
        if (region != null) region.lastUsed = ticks;
        return region;
    }

    private static Region regionForPainting(Key key) {
        Region region = REGIONS.get(key);
        if (region == null) {
            Path file = file(key);
            if (!NOT_ON_DISK.contains(key) && Files.isRegularFile(file)) region = read(key, file);
            if (region == null) region = new Region(key, new NativeImage(REGION_SIZE, REGION_SIZE, true));
            NOT_ON_DISK.remove(key);
            REGIONS.put(key, region);
        }
        region.lastUsed = ticks;
        return region;
    }

    @Nullable
    private static Region read(Key key, Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            NativeImage image = NativeImage.read(in);
            if (image.getWidth() != REGION_SIZE || image.getHeight() != REGION_SIZE) {
                image.close();
                return null;
            }
            return new Region(key, image);
        } catch (IOException e) {
            Essentials.LOGGER.warn("Could not read map region {}", file, e);
            return null;
        }
    }

    /** Surface regions sit directly in the dimension folder; each cave layer has a subfolder. */
    private static Path file(Key key) {
        Path folder = key.layer == SURFACE ? directory : directory.resolve("cave_" + key.layer);
        return folder.resolve("r." + key.rx + "." + key.rz + ".png");
    }

    // --- Painting -------------------------------------------------------------------------------
    private static void paint(ClientLevel level, LevelChunk chunk, int layer) {
        ChunkPos chunkPos = chunk.getPos();
        Region region = regionForPainting(new Key(layer, chunkPos.x >> 5, chunkPos.z >> 5));

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // Heights of the columns just north and west of this chunk, so slopes shade across chunk edges.
        int[] northHeights = new int[16];
        int[] westHeights = new int[16];
        LevelChunk north = level.getChunkSource().getChunk(chunkPos.x, chunkPos.z - 1, ChunkStatus.FULL, false);
        LevelChunk west = level.getChunkSource().getChunk(chunkPos.x - 1, chunkPos.z, ChunkStatus.FULL, false);
        for (int i = 0; i < 16; i++) {
            northHeights[i] = north == null ? NO_HEIGHT : groundY(level, north, i, 15, layer, pos);
            westHeights[i] = west == null ? NO_HEIGHT : groundY(level, west, 15, i, layer, pos);
        }

        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int minY = level.getMinBuildHeight();
        boolean changed = false;
        for (int z = 0; z < 16; z++) {
            int westY = westHeights[z];
            for (int x = 0; x < 16; x++) {
                int y = groundY(level, chunk, x, z, layer, pos);
                int northY = northHeights[x];
                int pixel;
                if (y == SOLID) {
                    pixel = SOLID_COLOR;
                } else if (y == PIT) {
                    pixel = PIT_COLOR;
                } else {
                    BlockState state = chunk.getBlockState(pos.set(minX + x, y, minZ + z));
                    if (MapSurface.seeThrough(state, level, pos)) {
                        pixel = 0;
                    } else {
                        int rgb = MapColors.color(state, level, pos);
                        float brightness;
                        if (state.getFluidState().is(FluidTags.WATER)) {
                            // Deeper water is darker, which draws the shape of the sea bed.
                            int depth = 1;
                            while (depth < 12 && y - depth > minY && chunk.getBlockState(pos.setY(y - depth)).getFluidState().is(FluidTags.WATER)) depth++;
                            brightness = 1.08f - 0.04f * depth;
                        } else {
                            // Lit from the north-west: ground rising towards the light is brighter, ground
                            // falling away is darker, and steeper slopes more so.
                            int slope = 0;
                            if (northY > SOLID_LIMIT) slope += Math.clamp(y - northY, -3, 3);
                            if (westY > SOLID_LIMIT) slope += Math.clamp(y - westY, -3, 3);
                            brightness = 1.0f + 0.055f * slope;
                            // A little lighter with height, so hills read even where they are flat on top.
                            if (layer == SURFACE) brightness += Math.clamp((y - 70) / 600.0f, -0.05f, 0.14f);
                        }
                        pixel = abgr(rgb, brightness);
                    }
                }
                northHeights[x] = y;
                westY = y;
                int px = (minX + x) & (REGION_SIZE - 1);
                int pz = (minZ + z) & (REGION_SIZE - 1);
                if (region.image.getPixelRGBA(px, pz) != pixel) {
                    region.image.setPixelRGBA(px, pz, pixel);
                    changed = true;
                }
            }
        }
        // Chunks near the player are repainted every second; most of the time nothing is different,
        // and then there is nothing to send to the graphics card or write to disk.
        if (changed) {
            region.needsUpload = true;
            region.needsSave = true;
        }
    }

    /**
     * Y of the block to draw for a column. On the surface that is the top block. On a cave layer
     * it is the floor under the highest open space in the slice, or {@link #SOLID} when the slice
     * is filled in, or {@link #PIT} when the open space drops away out of reach.
     */
    private static int columnY(LevelChunk chunk, int x, int z, int layer, BlockPos.MutableBlockPos pos) {
        if (layer == SURFACE) return chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        int minY = chunk.getMinBuildHeight();
        int bottom = Math.max(minY, layerBottom(layer));
        int y = Math.min(layerBottom(layer) + 15, chunk.getMaxBuildHeight() - 1);
        pos.set(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z);
        while (y >= bottom && !isOpen(chunk.getBlockState(pos.setY(y)))) y--;
        if (y < bottom) return SOLID;
        int limit = Math.max(minY, bottom - CAVE_DROP);
        while (y > limit && isOpen(chunk.getBlockState(pos.setY(y)))) y--;
        return isOpen(chunk.getBlockState(pos.setY(y))) ? PIT : y;
    }

    /** {@link #columnY}, then down through anything the map looks through, such as flowers and glass. */
    private static int groundY(ClientLevel level, LevelChunk chunk, int x, int z, int layer, BlockPos.MutableBlockPos pos) {
        int y = columnY(chunk, x, z, layer, pos);
        if (y <= SOLID_LIMIT) return y;
        int minY = chunk.getMinBuildHeight();
        pos.set(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z);
        while (y > minY && MapSurface.seeThrough(chunk.getBlockState(pos.setY(y)), level, pos)) y--;
        return y;
    }

    /** Space a player could be in. Water and lava count as floor, so underground lakes are drawn. */
    private static boolean isOpen(BlockState state) {
        return state.isAir() || !state.blocksMotion() && state.getFluidState().isEmpty();
    }

    /** NativeImage stores pixels as ABGR; map colours are RGB. */
    private static int abgr(int rgb, float brightness) {
        int r = Math.clamp(Math.round((rgb >> 16 & 0xFF) * brightness), 0, 255);
        int g = Math.clamp(Math.round((rgb >> 8 & 0xFF) * brightness), 0, 255);
        int b = Math.clamp(Math.round((rgb & 0xFF) * brightness), 0, 255);
        return 0xFF000000 | b << 16 | g << 8 | r;
    }

    // --- Saving ---------------------------------------------------------------------------------
    private static void saveInBackground() {
        for (Region region : REGIONS.values()) {
            if (!region.needsSave) continue;
            region.needsSave = false;
            // The live image keeps changing, so hand the writer thread its own copy.
            NativeImage copy = new NativeImage(REGION_SIZE, REGION_SIZE, false);
            copy.copyFrom(region.image);
            Path file = file(region.key);
            long order = ++writeOrder;
            Util.ioPool().execute(() -> {
                write(copy, file, order);
                copy.close();
            });
        }
    }

    /**
     * Writes one region picture. Pictures are numbered as they are taken, and one that is older
     * than what the file already holds is thrown away: a background save that was waiting its
     * turn must not land on top of a newer picture written when the region was unloaded.
     */
    private static void write(NativeImage image, Path file, long order) {
        synchronized (NEWEST_WRITE) {
            Long newest = NEWEST_WRITE.get(file);
            if (newest != null && newest > order) return;
            NEWEST_WRITE.put(file, order);
            try {
                Files.createDirectories(file.getParent());
                image.writeToFile(file);
            } catch (IOException e) {
                Essentials.LOGGER.warn("Could not save map region {}", file, e);
            }
        }
    }

    private static void evictOldRegions() {
        if (REGIONS.size() <= MAX_LOADED_REGIONS) return;
        List<Region> old = new ArrayList<>();
        for (Region region : REGIONS.values()) {
            if (ticks - region.lastUsed > UNUSED_TICKS) old.add(region);
        }
        old.sort((a, b) -> Long.compare(a.lastUsed, b.lastUsed));
        for (Region region : old) {
            if (REGIONS.size() <= MAX_LOADED_REGIONS) break;
            if (region.needsSave) write(region.image, file(region.key), ++writeOrder);
            REGIONS.remove(region.key);
            region.release();
        }
    }
}
