package com.ltw.essentials.map;

import com.ltw.essentials.EssentialsConfig;
import com.ltw.essentials.map.Waypoints.Waypoint;
import com.ltw.essentials.waystone.Waystones;
import com.ltw.essentials.waystone.client.WaystoneClient;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The corner minimap, plus the waypoint names drawn over the world. */
final class MinimapHud {
    static final int WAYSTONE_COLOR = 0xFFB070FF;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 10;
    private static final String[] COMPASS = {"N", "E", "S", "W"};

    private MinimapHud() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) return;
        String dimension = MapClient.dimensionId();
        if (EssentialsConfig.WAYPOINT_LABELS.get()) renderWorldLabels(g, mc, dimension);
        if (!EssentialsConfig.MINIMAP.get() || mc.getDebugOverlay().showDebugScreen()) return;

        int size = EssentialsConfig.MINIMAP_SIZE.get();
        float zoom = MapClient.ZOOM_STEPS[Mth.clamp(EssentialsConfig.MINIMAP_ZOOM.get(), 0, MapClient.ZOOM_STEPS.length - 1)];
        boolean rotate = EssentialsConfig.MINIMAP_ROTATE.get();
        EssentialsConfig.Corner corner = EssentialsConfig.MINIMAP_CORNER.get();
        boolean right = corner == EssentialsConfig.Corner.TOP_RIGHT || corner == EssentialsConfig.Corner.BOTTOM_RIGHT;
        boolean bottom = corner == EssentialsConfig.Corner.BOTTOM_LEFT || corner == EssentialsConfig.Corner.BOTTOM_RIGHT;
        List<Component> info = infoLines(mc, player);
        int x0 = right ? g.guiWidth() - size - MARGIN : MARGIN;
        int y0 = bottom ? g.guiHeight() - size - MARGIN - info.size() * LINE_HEIGHT - 2 : MARGIN;
        int cx = x0 + size / 2;
        int cy = y0 + size / 2;

        float partialTick = delta.getGameTimeDeltaPartialTick(true);
        double px = Mth.lerp(partialTick, player.xo, player.getX());
        double pz = Mth.lerp(partialTick, player.zo, player.getZ());
        float yaw = player.getViewYRot(partialTick);
        // Map rotation that puts the player's facing at the top of the screen.
        float mapAngle = rotate ? 180.0f - yaw : 0.0f;

        boolean round = EssentialsConfig.MINIMAP_SHAPE.get() == EssentialsConfig.Shape.ROUND;
        float radius = size / 2.0f;
        PoseStack pose = g.pose();
        if (round) {
            g.flush();
            disc(g, cx, cy, radius + 2, 0xFF1E1E1E);
            disc(g, cx, cy, radius + 1, 0xFF8A8A8A);
            disc(g, cx, cy, radius, 0xFF101418);
        } else {
            g.fill(x0 - 2, y0 - 2, x0 + size + 2, y0 + size + 2, 0xFF1E1E1E);
            g.fill(x0 - 1, y0 - 1, x0 + size + 1, y0 + size + 1, 0xFF8A8A8A);
            g.fill(x0, y0, x0 + size, y0 + size, 0xFF101418);
        }
        g.enableScissor(x0, y0, x0 + size, y0 + size);

        double reach = size / zoom * (rotate && !round ? 0.75 : 0.5) + 1;
        int regionSize = MapData.REGION_SIZE;
        int layer = MapData.currentLayer();
        if (!round) {
            pose.pushPose();
            pose.translate(cx, cy, 0);
            if (rotate) pose.mulPose(Axis.ZP.rotationDegrees(mapAngle));
            pose.scale(zoom, zoom, 1);
        }
        // Region positions are taken relative to the player's block so the numbers stay small
        // enough for float precision far from the world origin.
        int blockX = Mth.floor(px);
        int blockZ = Mth.floor(pz);
        if (!round) pose.translate(-(float) (px - blockX), -(float) (pz - blockZ), 0);
        for (int rx = Mth.floor((px - reach) / regionSize); rx <= Mth.floor((px + reach) / regionSize); rx++) {
            for (int rz = Mth.floor((pz - reach) / regionSize); rz <= Mth.floor((pz + reach) / regionSize); rz++) {
                MapData.Region region = MapData.region(layer, rx, rz, true);
                if (region == null) continue;
                if (round) {
                    roundRegion(g, region, rx * (double) regionSize - px, rz * (double) regionSize - pz, cx, cy, radius, zoom, mapAngle);
                } else {
                    g.blit(region.textureId, rx * regionSize - blockX, rz * regionSize - blockZ, 0, 0.0f, 0.0f,
                        regionSize, regionSize, regionSize, regionSize);
                }
            }
        }
        if (!round) pose.popPose();

        Projector at = new Projector(cx, cy, px, pz, zoom, mapAngle, x0, y0, size, round);
        if (EssentialsConfig.MINIMAP_ENTITIES.get()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity == player || !(entity instanceof LivingEntity) || entity instanceof ArmorStand) continue;
                if (entity.isInvisible() || entity.isCrouching() || Math.abs(entity.getY() - player.getY()) > 24) continue;
                if (!at.project(entity.getX(), entity.getZ(), false)) continue;
                if (entity instanceof AbstractClientPlayer other) {
                    // Other players show as their own face.
                    g.fill(at.x - 4, at.y - 4, at.x + 4, at.y + 4, 0xFF000000);
                    PlayerFaceRenderer.draw(g, other.getSkin(), at.x - 3, at.y - 3, 6);
                    continue;
                }
                int color = entity instanceof Enemy ? 0xFFE04040 : 0xFFF0E060;
                g.fill(at.x - 1, at.y - 1, at.x + 3, at.y + 3, 0xFF000000);
                g.fill(at.x - 1, at.y - 1, at.x + 2, at.y + 2, color);
            }
        }
        for (Waystones.Entry waystone : WaystoneClient.known()) {
            if (!waystone.dimension().toString().equals(dimension)) continue;
            at.project(waystone.pos().getX() + 0.5, waystone.pos().getZ() + 0.5, true);
            drawMarker(g, at.x, at.y, WAYSTONE_COLOR);
        }
        for (Waypoint waypoint : Waypoints.in(dimension)) {
            at.project(waypoint.x + 0.5, waypoint.z + 0.5, true);
            drawMarker(g, at.x, at.y, waypoint.color);
        }

        // Compass letters on the rim, then the player's arrow.
        int edge = size / 2 - (round ? 7 : 6);
        int letters = EssentialsConfig.MINIMAP_COMPASS.get() ? 4 : 1;
        for (int i = 0; i < letters; i++) {
            float bearing = (float) Math.toRadians(mapAngle + i * 90.0f);
            g.drawCenteredString(mc.font, COMPASS[i], cx + Math.round(Mth.sin(bearing) * edge),
                cy - Math.round(Mth.cos(bearing) * edge) - 4, i == 0 ? 0xFFFFFF : 0xC8C8C8);
        }
        pose.pushPose();
        pose.translate(cx, cy, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(rotate ? 0.0f : yaw + 180.0f));
        drawArrow(g);
        pose.popPose();
        g.disableScissor();

        for (int i = 0; i < info.size(); i++) {
            g.drawCenteredString(mc.font, info.get(i), cx, y0 + size + 4 + i * LINE_HEIGHT, i == 0 ? 0xFFFFFF : 0xD0D0D0);
        }
    }

    /** The text under the minimap: coordinates, biome, and the day with the time of day. */
    private static List<Component> infoLines(Minecraft mc, LocalPlayer player) {
        List<Component> lines = new ArrayList<>(3);
        if (EssentialsConfig.MINIMAP_COORDS.get()) {
            lines.add(Component.literal(player.getBlockX() + ", " + player.getBlockY() + ", " + player.getBlockZ()));
        }
        if (EssentialsConfig.MINIMAP_BIOME.get()) {
            mc.level.getBiome(player.blockPosition()).unwrapKey().ifPresent(key ->
                lines.add(Component.translatable(Util.makeDescriptionId("biome", key.location()))));
        }
        if (EssentialsConfig.MINIMAP_TIME.get() && mc.level.dimensionType().hasSkyLight()) {
            lines.add(Component.translatable("gui.ltwessentials.day_time", mc.level.getDayTime() / 24000L + 1, clock(mc.level.getDayTime())));
        }
        return lines;
    }

    /** Time of day as a 24-hour clock. The Minecraft day starts at 6:00. */
    static String clock(long dayTime) {
        long ticks = Math.floorMod(dayTime, 24000L);
        long hours = (ticks / 1000 + 6) % 24;
        long minutes = ticks % 1000 * 60 / 1000;
        return String.format("%d:%02d", hours, minutes);
    }

    // --- Round map ------------------------------------------------------------------------------
    /** Corners used to approximate the circle. At minimap sizes this is smooth to the pixel. */
    private static final int CIRCLE_CORNERS = 72;

    /** A filled circle. */
    private static void disc(GuiGraphics g, float cx, float cy, float radius, int argb) {
        Matrix4f matrix = g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buffer.addVertex(matrix, cx, cy, 0).setColor(argb);
        for (int i = 0; i <= CIRCLE_CORNERS; i++) {
            float angle = i * Mth.TWO_PI / CIRCLE_CORNERS;
            buffer.addVertex(matrix, cx + Mth.cos(angle) * radius, cy + Mth.sin(angle) * radius, 0).setColor(argb);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
    }

    /**
     * Draws the part of one map region that lies inside the round minimap. The circle is cut down
     * to the region's square in world space, where the region is not rotated, and the piece that
     * is left is drawn with the region's image stretched over it.
     *
     * @param originX the region's west edge, in blocks east of the player
     * @param originZ the region's north edge, in blocks south of the player
     */
    private static void roundRegion(GuiGraphics g, MapData.Region region, double originX, double originZ,
                                    int cx, int cy, float radius, float zoom, float mapAngle) {
        int regionSize = MapData.REGION_SIZE;
        double worldRadius = radius / zoom;
        double[] shape = new double[CIRCLE_CORNERS * 2];
        for (int i = 0; i < CIRCLE_CORNERS; i++) {
            double angle = i * Math.PI * 2 / CIRCLE_CORNERS;
            shape[i * 2] = Math.cos(angle) * worldRadius;
            shape[i * 2 + 1] = Math.sin(angle) * worldRadius;
        }
        shape = cut(shape, 0, originX, true);
        shape = cut(shape, 0, originX + regionSize, false);
        shape = cut(shape, 1, originZ, true);
        shape = cut(shape, 1, originZ + regionSize, false);
        if (shape.length < 6) return;

        float radians = (float) Math.toRadians(mapAngle);
        float sin = Mth.sin(radians);
        float cos = Mth.cos(radians);
        Matrix4f matrix = g.pose().last().pose();
        RenderSystem.setShaderTexture(0, region.textureId);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.disableCull();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < shape.length; i += 2) {
            float dx = (float) (shape[i] * zoom);
            float dz = (float) (shape[i + 1] * zoom);
            buffer.addVertex(matrix, cx + dx * cos - dz * sin, cy + dx * sin + dz * cos, 0)
                .setUv((float) ((shape[i] - originX) / regionSize), (float) ((shape[i + 1] - originZ) / regionSize));
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
    }

    /**
     * Keeps the part of a convex outline on one side of a straight north-south or east-west line.
     * {@code axis} is 0 for x and 1 for z; {@code keepAbove} keeps the side with the larger values.
     */
    private static double[] cut(double[] shape, int axis, double limit, boolean keepAbove) {
        int corners = shape.length / 2;
        double[] out = new double[shape.length * 2 + 4];
        int count = 0;
        for (int i = 0; i < corners; i++) {
            int next = (i + 1) % corners;
            double ax = shape[i * 2];
            double az = shape[i * 2 + 1];
            double bx = shape[next * 2];
            double bz = shape[next * 2 + 1];
            double a = axis == 0 ? ax : az;
            double b = axis == 0 ? bx : bz;
            boolean aIn = keepAbove ? a >= limit : a <= limit;
            boolean bIn = keepAbove ? b >= limit : b <= limit;
            if (aIn) {
                out[count++] = ax;
                out[count++] = az;
            }
            if (aIn != bIn) {
                double t = (limit - a) / (b - a);
                out[count++] = ax + (bx - ax) * t;
                out[count++] = az + (bz - az) * t;
            }
        }
        return Arrays.copyOf(out, count);
    }

    /** A 5x5 square with a black outline. */
    static void drawMarker(GuiGraphics g, int x, int y, int color) {
        g.fill(x - 3, y - 3, x + 4, y + 4, 0xFF000000);
        g.fill(x - 2, y - 2, x + 3, y + 3, color);
    }

    /** An upward-pointing white arrow with a black outline, centred on the origin of the current pose. */
    static void drawArrow(GuiGraphics g) {
        g.pose().translate(-0.5f, 0, 0);
        // Rows widen downwards: 1, 1, 3, 3, 5, 5, 7, 7 pixels. The outline is the same shape grown by one pixel.
        for (int row = 0; row < 8; row++) {
            int half = row / 2;
            g.fill(-half - 1, row - 5, half + 2, row - 2, 0xFF000000);
        }
        for (int row = 0; row < 8; row++) {
            int half = row / 2;
            g.fill(-half, row - 4, half + 1, row - 3, 0xFFFFFFFF);
        }
    }

    /** Turns world x/z into minimap screen pixels. */
    private static final class Projector {
        private final int cx, cy, x0, y0, size;
        private final boolean round;
        private final double px, pz;
        private final float zoom, sin, cos;
        int x;
        int y;

        Projector(int cx, int cy, double px, double pz, float zoom, float angleDegrees, int x0, int y0, int size, boolean round) {
            this.cx = cx;
            this.cy = cy;
            this.px = px;
            this.pz = pz;
            this.zoom = zoom;
            float radians = (float) Math.toRadians(angleDegrees);
            this.sin = Mth.sin(radians);
            this.cos = Mth.cos(radians);
            this.x0 = x0;
            this.y0 = y0;
            this.size = size;
            this.round = round;
        }

        /** Sets x/y. With {@code clamp} off-map points are pinned to the edge; without it they return false. */
        boolean project(double worldX, double worldZ, boolean clamp) {
            double dx = (worldX - px) * zoom;
            double dz = (worldZ - pz) * zoom;
            double offX = dx * cos - dz * sin;
            double offY = dx * sin + dz * cos;
            if (round) {
                // On the round map "the edge" is the rim: far points slide along it towards where they are.
                double limit = size / 2.0 - 4;
                double distance = Math.sqrt(offX * offX + offY * offY);
                if (distance > limit) {
                    if (!clamp) return false;
                    offX *= limit / distance;
                    offY *= limit / distance;
                }
                x = cx + (int) Math.round(offX);
                y = cy + (int) Math.round(offY);
                return true;
            }
            int sx = cx + (int) Math.round(offX);
            int sy = cy + (int) Math.round(offY);
            boolean inside = sx >= x0 + 2 && sx < x0 + size - 2 && sy >= y0 + 2 && sy < y0 + size - 2;
            if (!inside && !clamp) return false;
            x = Mth.clamp(sx, x0 + 3, x0 + size - 4);
            y = Mth.clamp(sy, y0 + 3, y0 + size - 4);
            return true;
        }
    }

    // --- Names floating over waypoints in the world ---------------------------------------------
    private static void renderWorldLabels(GuiGraphics g, Minecraft mc, String dimension) {
        if (!MapClient.cameraValid) return;
        for (Waystones.Entry waystone : WaystoneClient.known()) {
            if (!waystone.dimension().toString().equals(dimension)) continue;
            drawLabel(g, mc, waystone.name(), waystone.pos().getX() + 0.5, waystone.pos().getY() + 2.6, waystone.pos().getZ() + 0.5, WAYSTONE_COLOR);
        }
        for (Waypoint waypoint : Waypoints.in(dimension)) {
            drawLabel(g, mc, waypoint.name, waypoint.x + 0.5, waypoint.y + 1.5, waypoint.z + 0.5, waypoint.color);
        }
    }

    private static void drawLabel(GuiGraphics g, Minecraft mc, String name, double x, double y, double z, int color) {
        double dx = x - MapClient.cameraPos.x;
        double dy = y - MapClient.cameraPos.y;
        double dz = z - MapClient.cameraPos.z;
        Vector4f point = new Vector4f((float) dx, (float) dy, (float) dz, 1.0f);
        point.mul(MapClient.MODEL_VIEW).mul(MapClient.PROJECTION);
        if (point.w <= 0.05f) return;
        float ndcX = point.x / point.w;
        float ndcY = point.y / point.w;
        if (Math.abs(ndcX) > 1.0f || Math.abs(ndcY) > 1.0f) return;
        int sx = Math.round((ndcX * 0.5f + 0.5f) * g.guiWidth());
        int sy = Math.round((0.5f - ndcY * 0.5f) * g.guiHeight());
        String text = name + " " + (int) Math.sqrt(dx * dx + dy * dy + dz * dz) + "m";
        int half = mc.font.width(text) / 2;
        g.fill(sx - half - 2, sy - 2, sx + half + 2, sy + 10, 0x80000000);
        g.fill(sx - half - 2, sy + 10, sx + half + 2, sy + 11, color);
        g.drawString(mc.font, text, sx - half, sy, 0xFFFFFF, false);
    }
}
