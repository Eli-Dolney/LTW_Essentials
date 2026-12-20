package com.ltw.essentials.relief.client;

import com.ltw.essentials.map.MapColors;
import com.ltw.essentials.relief.ReliefMapBlock;
import com.ltw.essentials.relief.ReliefMapBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Draws a relief map: one small column per sample, as tall as the land there, coloured like the
 * block on top. The model is worked out once each time the board's data changes and then replayed
 * every frame. It is built lying flat on the floor and turned to face the way the board does.
 */
public class ReliefMapRenderer implements BlockEntityRenderer<ReliefMapBlockEntity> {
    /** A plain white texture: the columns get their colour from the vertices alone. */
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int CELLS = ReliefMapBlockEntity.CELLS;
    private static final float CELL = 1.0f / CELLS;
    /** Top of the board the terrain stands on, in blocks. */
    private static final float BOARD = 2.0f / 16.0f;
    /** Tallest the terrain may rise above the board. Higher land is cut off flat at this height. */
    private static final float MAX_RELIEF = 12.0f / 16.0f;
    private static final float MIN_RELIEF = 1.0f / 64.0f;
    private static final int UNKNOWN_COLOR = 0xD9C9A0;
    private static final float SIDE_SHADE = 0.82f;
    private static final float[][] NORMALS = {{0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final int UP = 0;
    private static final int NORTH = 1;
    private static final int SOUTH = 2;
    private static final int WEST = 3;
    private static final int EAST = 4;

    /** Four corners per face, three numbers per corner, plus one colour and one normal per face. */
    private static final class Mesh {
        int revision = -1;
        float[] corners = new float[0];
        int[] colors = new int[0];
        int[] normals = new int[0];
        final float[] heights = new float[CELLS * CELLS];
    }

    private final Map<ReliefMapBlockEntity, Mesh> meshes = new WeakHashMap<>();

    public ReliefMapRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ReliefMapBlockEntity board, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = board.getLevel();
        if (level == null) return;
        Mesh mesh = meshes.computeIfAbsent(board, b -> new Mesh());
        if (mesh.revision != board.revision()) build(board, level, mesh);

        pose.pushPose();
        pose.translate(0.5f, 0.5f, 0.5f);
        turn(pose, board.getBlockState().getValue(ReliefMapBlock.FACING));
        pose.translate(-0.5f, -0.5f, -0.5f);
        VertexConsumer out = buffers.getBuffer(RenderType.entitySolid(WHITE));
        PoseStack.Pose last = pose.last();
        for (int face = 0; face < mesh.colors.length; face++) {
            int color = mesh.colors[face];
            float[] normal = NORMALS[mesh.normals[face]];
            for (int corner = 0; corner < 4; corner++) {
                int at = face * 12 + corner * 3;
                out.addVertex(last, mesh.corners[at], mesh.corners[at + 1], mesh.corners[at + 2])
                    .setColor(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, 255)
                    .setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(last, normal[0], normal[1], normal[2]);
            }
        }
        pins(board, level, mesh, out, last, light);
        pose.popPose();
    }

    /**
     * Turns the floor-built model to face {@code facing}. The directions here must agree with
     * {@link ReliefMapBlockEntity#mapEast} and {@link ReliefMapBlockEntity#mapSouth}.
     */
    private static void turn(PoseStack pose, Direction facing) {
        switch (facing) {
            case UP -> { }
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(180.0f));
            case SOUTH -> pose.mulPose(Axis.XP.rotationDegrees(90.0f));
            case EAST -> {
                pose.mulPose(Axis.YP.rotationDegrees(90.0f));
                pose.mulPose(Axis.XP.rotationDegrees(90.0f));
            }
            case NORTH -> {
                pose.mulPose(Axis.YP.rotationDegrees(180.0f));
                pose.mulPose(Axis.XP.rotationDegrees(90.0f));
            }
            case WEST -> {
                pose.mulPose(Axis.YP.rotationDegrees(270.0f));
                pose.mulPose(Axis.XP.rotationDegrees(90.0f));
            }
        }
    }

    // --- Building the model ---------------------------------------------------------------------
    private static void build(ReliefMapBlockEntity board, Level level, Mesh mesh) {
        mesh.revision = board.revision();
        int scale = board.scale();
        int[] tops = new int[CELLS * CELLS];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int row = 0; row < CELLS; row++) {
            for (int column = 0; column < CELLS; column++) {
                int cell = row * CELLS + column;
                if (!board.known(cell)) {
                    mesh.heights[cell] = BOARD + MIN_RELIEF;
                    tops[cell] = UNKNOWN_COLOR;
                    continue;
                }
                // True to scale: one board is one block wide, so one block of height is one sample's width
                // divided by the blocks per sample.
                float relief = (board.height(cell) + 1 - board.baseY()) / (float) board.span();
                mesh.heights[cell] = BOARD + Mth.clamp(relief, MIN_RELIEF, MAX_RELIEF);
                pos.set(board.originX() + column * scale + scale / 2, board.height(cell), board.originZ() + row * scale + scale / 2);
                tops[cell] = MapColors.color(board.state(cell), level, pos);
            }
        }

        FloatArrayList corners = new FloatArrayList();
        IntArrayList colors = new IntArrayList();
        IntArrayList normals = new IntArrayList();
        for (int row = 0; row < CELLS; row++) {
            for (int column = 0; column < CELLS; column++) {
                int cell = row * CELLS + column;
                float h = mesh.heights[cell];
                float x0 = column * CELL;
                float x1 = x0 + CELL;
                float z0 = row * CELL;
                float z1 = z0 + CELL;
                int top = tops[cell];
                int side = shade(top, SIDE_SHADE);
                face(corners, colors, normals, UP, top, x0, h, z0, x0, h, z1, x1, h, z1, x1, h, z0);
                // A side is only needed where this column stands above the one beside it. At the edge of
                // the board it goes all the way down.
                float north = row == 0 ? BOARD : mesh.heights[cell - CELLS];
                float south = row == CELLS - 1 ? BOARD : mesh.heights[cell + CELLS];
                float west = column == 0 ? BOARD : mesh.heights[cell - 1];
                float east = column == CELLS - 1 ? BOARD : mesh.heights[cell + 1];
                if (h > north) face(corners, colors, normals, NORTH, side, x1, h, z0, x1, north, z0, x0, north, z0, x0, h, z0);
                if (h > south) face(corners, colors, normals, SOUTH, side, x0, h, z1, x0, south, z1, x1, south, z1, x1, h, z1);
                if (h > west) face(corners, colors, normals, WEST, side, x0, h, z0, x0, west, z0, x0, west, z1, x0, h, z1);
                if (h > east) face(corners, colors, normals, EAST, side, x1, h, z1, x1, east, z1, x1, east, z0, x1, h, z0);
            }
        }
        mesh.corners = corners.toFloatArray();
        mesh.colors = colors.toIntArray();
        mesh.normals = normals.toIntArray();
    }

    private static void face(FloatArrayList corners, IntArrayList colors, IntArrayList normals, int normal, int color, float... xyz) {
        for (float value : xyz) corners.add(value);
        colors.add(color);
        normals.add(normal);
    }

    private static int shade(int rgb, float amount) {
        return (int) ((rgb >> 16 & 0xFF) * amount) << 16 | (int) ((rgb >> 8 & 0xFF) * amount) << 8 | (int) ((rgb & 0xFF) * amount);
    }

    // --- Player pins ----------------------------------------------------------------------------
    /** A small pin for every player standing in the mapped area: red for you, white for others. */
    private static void pins(ReliefMapBlockEntity board, Level level, Mesh mesh, VertexConsumer out, PoseStack.Pose pose, int light) {
        Player self = Minecraft.getInstance().player;
        for (Player player : level.players()) {
            if (player.isSpectator() || player.isInvisible()) continue;
            float x = (float) ((player.getX() - board.originX()) / board.span());
            float z = (float) ((player.getZ() - board.originZ()) / board.span());
            if (x < 0 || x >= 1 || z < 0 || z >= 1) continue;
            float ground = mesh.heights[Math.min((int) (z * CELLS), CELLS - 1) * CELLS + Math.min((int) (x * CELLS), CELLS - 1)];
            int color = player == self ? 0xE03030 : 0xF4F4F4;
            // A thin stem with a wider head, so it reads as a pin from any side.
            box(out, pose, light, 0x202020, x - 0.006f, ground, z - 0.006f, x + 0.006f, ground + 0.05f, z + 0.006f);
            box(out, pose, light, color, x - 0.018f, ground + 0.05f, z - 0.018f, x + 0.018f, ground + 0.086f, z + 0.018f);
        }
    }

    private static void box(VertexConsumer out, PoseStack.Pose pose, int light, int color, float x0, float y0, float z0, float x1, float y1, float z1) {
        quad(out, pose, light, color, UP, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(out, pose, light, color, NORTH, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
        quad(out, pose, light, color, SOUTH, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
        quad(out, pose, light, color, WEST, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
        quad(out, pose, light, color, EAST, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, int light, int color, int normal, float... xyz) {
        float[] n = NORMALS[normal];
        for (int corner = 0; corner < 4; corner++) {
            out.addVertex(pose, xyz[corner * 3], xyz[corner * 3 + 1], xyz[corner * 3 + 2])
                .setColor(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, 255)
                .setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, n[0], n[1], n[2]);
        }
    }

    /** The terrain rises out of the board's own block, so it must be drawn even when that block is off screen. */
    @Override
    public AABB getRenderBoundingBox(ReliefMapBlockEntity board) {
        return new AABB(board.getBlockPos()).inflate(1.0);
    }
}
