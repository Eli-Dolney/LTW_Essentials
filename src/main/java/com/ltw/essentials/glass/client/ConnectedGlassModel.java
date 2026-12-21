package com.ltw.essentials.glass.client;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;

/**
 * Draws a glass block so that it joins up with the same glass beside it.
 *
 * <p>Each face is four quarter-size squares, one per corner. A corner looks at three neighbours:
 * the two it touches along the face, and the one diagonally across. From those it picks one of
 * five tiles: a framed corner, a frame along one edge or the other, a lone dot where two joined
 * sheets meet a gap, or nothing at all. Every tile is a full 16 pixel texture; the corner takes
 * its own quarter of it.
 */
public class ConnectedGlassModel implements IDynamicBakedModel {
    /** Which of the 26 surrounding blocks are the same glass, one bit each. See {@link #bit}. */
    public static final ModelProperty<Integer> NEIGHBOURS = new ModelProperty<>();

    public static final int FRAME = 0;
    /** Joined to the neighbour along U, so the only frame left runs along U. */
    public static final int ALONG_U = 1;
    public static final int ALONG_V = 2;
    public static final int DOT = 3;
    public static final int NONE = 4;
    /** Texture names for the five tiles, in the order of the constants above. */
    public static final String[] TILES = {"frame", "along_u", "along_v", "dot", "none"};

    /**
     * For each face, in {@link Direction#get3DDataValue} order, the two directions that run along it.
     * U crossed with V gives the face's outward direction, so corners listed U-first wind anticlockwise.
     */
    private static final Direction[] U = {Direction.EAST, Direction.SOUTH, Direction.UP, Direction.EAST, Direction.SOUTH, Direction.UP};
    private static final Direction[] V = {Direction.SOUTH, Direction.EAST, Direction.EAST, Direction.UP, Direction.UP, Direction.SOUTH};

    /** Every quad the model can ever show: [face][corner][tile]. */
    private final BakedQuad[][][] quads = new BakedQuad[6][4][5];
    private final TextureAtlasSprite particle;
    private final ChunkRenderTypeSet layers;

    public ConnectedGlassModel(TextureAtlasSprite[] tiles, RenderType layer) {
        this.particle = tiles[FRAME];
        this.layers = ChunkRenderTypeSet.of(layer);
        for (Direction face : Direction.values()) {
            for (int corner = 0; corner < 4; corner++) {
                for (int tile = 0; tile < 5; tile++) {
                    quads[face.get3DDataValue()][corner][tile] = quad(face, corner, tiles[tile]);
                }
            }
        }
    }

    /** Bit number for the neighbour at the given offset, each of dx, dy and dz being -1, 0 or 1. */
    private static int bit(int dx, int dy, int dz) {
        return (dx + 1) + 3 * (dy + 1) + 9 * (dz + 1);
    }

    private static boolean joined(int neighbours, Vec3i a, int signA, @Nullable Vec3i b, int signB) {
        int dx = a.getX() * signA + (b == null ? 0 : b.getX() * signB);
        int dy = a.getY() * signA + (b == null ? 0 : b.getY() * signB);
        int dz = a.getZ() * signA + (b == null ? 0 : b.getZ() * signB);
        return (neighbours >> bit(dx, dy, dz) & 1) != 0;
    }

    /** One corner of one face. Bit 0 of {@code corner} picks the high-U half, bit 1 the high-V half. */
    private static BakedQuad quad(Direction face, int corner, TextureAtlasSprite sprite) {
        Vec3i n = face.getNormal();
        Vec3i u = U[face.get3DDataValue()].getNormal();
        Vec3i v = V[face.get3DDataValue()].getNormal();
        float u0 = (corner & 1) * 0.5f;
        float v0 = (corner >> 1) * 0.5f;
        float[][] points = {{u0, v0}, {u0 + 0.5f, v0}, {u0 + 0.5f, v0 + 0.5f}, {u0, v0 + 0.5f}};
        QuadBakingVertexConsumer baker = new QuadBakingVertexConsumer();
        baker.setSprite(sprite);
        baker.setDirection(face);
        baker.setTintIndex(0);
        baker.setShade(true);
        baker.setHasAmbientOcclusion(true);
        for (float[] point : points) {
            float pu = point[0] - 0.5f;
            float pv = point[1] - 0.5f;
            baker.addVertex(
                    0.5f + n.getX() * 0.5f + u.getX() * pu + v.getX() * pv,
                    0.5f + n.getY() * 0.5f + u.getY() * pu + v.getY() * pv,
                    0.5f + n.getZ() * 0.5f + u.getZ() * pu + v.getZ() * pv)
                .setColor(255, 255, 255, 255)
                .setUv(sprite.getU(point[0]), sprite.getV(1.0f - point[1]))
                .setUv2(0, 0)
                .setNormal(n.getX(), n.getY(), n.getZ());
        }
        return baker.bakeQuad();
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        int neighbours = 0;
        BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if ((dx | dy | dz) == 0) continue;
                    near.setWithOffset(pos, dx, dy, dz);
                    if (level.getBlockState(near).is(state.getBlock())) neighbours |= 1 << bit(dx, dy, dz);
                }
            }
        }
        return modelData.derive().with(NEIGHBOURS, neighbours).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
                                    @Nullable RenderType renderType) {
        if (side == null) return List.of();
        Integer known = data.get(NEIGHBOURS);
        int neighbours = known == null ? 0 : known;
        int face = side.get3DDataValue();
        Vec3i u = U[face].getNormal();
        Vec3i v = V[face].getNormal();
        BakedQuad[] corners = new BakedQuad[4];
        for (int corner = 0; corner < 4; corner++) {
            int signU = (corner & 1) == 0 ? -1 : 1;
            int signV = (corner >> 1) == 0 ? -1 : 1;
            boolean alongU = joined(neighbours, u, signU, null, 0);
            boolean alongV = joined(neighbours, v, signV, null, 0);
            int tile;
            if (alongU && alongV) tile = joined(neighbours, u, signU, v, signV) ? NONE : DOT;
            else if (alongU) tile = ALONG_U;
            else if (alongV) tile = ALONG_V;
            else tile = FRAME;
            corners[corner] = quads[face][corner][tile];
        }
        return List.of(corners);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return layers;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return particle;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
