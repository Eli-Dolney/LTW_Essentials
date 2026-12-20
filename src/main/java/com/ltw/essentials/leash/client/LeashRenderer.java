package com.ltw.essentials.leash.client;

import com.ltw.essentials.Essentials;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Draws the rope between a leashed player and whoever holds the lead. */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class LeashRenderer {
    private static final int SEGMENTS = 24;
    private static final float HALF_WIDTH = 0.025f;

    /** Leashed player's entity id -> holder's entity id. */
    private static final Int2IntMap LEASHES = new Int2IntOpenHashMap();

    private LeashRenderer() {}

    public static void update(int leashedId, int holderId) {
        if (holderId < 0) LEASHES.remove(leashedId);
        else LEASHES.put(leashedId, holderId);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LEASHES.clear();
    }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || LEASHES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        for (Int2IntMap.Entry entry : LEASHES.int2IntEntrySet()) {
            Entity leashed = level.getEntity(entry.getIntKey());
            Entity holder = level.getEntity(entry.getIntValue());
            if (leashed == null || holder == null) continue;
            Vec3 from = leashed.getPosition(partialTick).add(0, leashed.getBbHeight() * 0.7, 0);
            Vec3 to = holder.getRopeHoldPosition(partialTick);
            pose.pushPose();
            pose.translate(from.x - camera.x, from.y - camera.y, from.z - camera.z);
            drawRope(buffers.getBuffer(RenderType.leash()), pose.last().pose(), to.subtract(from),
                light(level, BlockPos.containing(from)), light(level, BlockPos.containing(to)));
            pose.popPose();
        }
        buffers.endBatch(RenderType.leash());
    }

    private static int[] light(ClientLevel level, BlockPos pos) {
        return new int[] {level.getBrightness(LightLayer.BLOCK, pos), level.getBrightness(LightLayer.SKY, pos)};
    }

    /** A sagging two-sided ribbon from the origin to {@code span}, as a triangle strip. */
    private static void drawRope(VertexConsumer out, Matrix4f matrix, Vec3 span, int[] lightFrom, int[] lightTo) {
        float dx = (float) span.x;
        float dy = (float) span.y;
        float dz = (float) span.z;
        float flat = dx * dx + dz * dz;
        float scale = flat < 1.0e-6f ? 0 : Mth.invSqrt(flat) * HALF_WIDTH / 2.0f;
        float sideX = dz * scale;
        float sideZ = dx * scale;
        for (int i = 0; i <= SEGMENTS; i++) addPair(out, matrix, dx, dy, dz, lightFrom, lightTo, HALF_WIDTH, sideX, sideZ, i, false);
        for (int i = SEGMENTS; i >= 0; i--) addPair(out, matrix, dx, dy, dz, lightFrom, lightTo, 0.0f, sideX, sideZ, i, true);
    }

    private static void addPair(VertexConsumer out, Matrix4f matrix, float dx, float dy, float dz, int[] lightFrom, int[] lightTo,
                                float lift, float sideX, float sideZ, int index, boolean secondPass) {
        float t = (float) index / SEGMENTS;
        int light = LightTexture.pack((int) Mth.lerp(t, lightFrom[0], lightTo[0]), (int) Mth.lerp(t, lightFrom[1], lightTo[1]));
        float band = index % 2 == (secondPass ? 1 : 0) ? 0.7f : 1.0f;
        float x = dx * t;
        float y = dy > 0.0f ? dy * t * t : dy - dy * (1.0f - t) * (1.0f - t);
        float z = dz * t;
        out.addVertex(matrix, x - sideX, y + lift, z + sideZ).setColor(0.5f * band, 0.4f * band, 0.3f * band, 1.0f).setLight(light);
        out.addVertex(matrix, x + sideX, y + HALF_WIDTH - lift, z - sideZ).setColor(0.5f * band, 0.4f * band, 0.3f * band, 1.0f).setLight(light);
    }
}
