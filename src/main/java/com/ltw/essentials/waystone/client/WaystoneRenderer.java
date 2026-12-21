package com.ltw.essentials.waystone.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.waystone.WaystoneBlockEntity;
import com.ltw.essentials.waystone.Waystones;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Quaternionf;

/**
 * The living part of a waystone. For a player who has activated it the runes glow and a crystal turns
 * above the pillar; for anyone else the runes are dark and the crystal lies grey and still.
 */
public class WaystoneRenderer implements BlockEntityRenderer<WaystoneBlockEntity> {
    private static final ModelResourceLocation CRYSTAL = ModelResourceLocation.standalone(Essentials.id("block/waystone_crystal"));
    private static final ModelResourceLocation RUNES = ModelResourceLocation.standalone(Essentials.id("block/waystone_runes"));
    /** Turns a cube so that it stands on one corner. */
    private static final Quaternionf ON_CORNER = new Quaternionf().setAngleAxis(Mth.PI / 3.0f, 0.70710677f, 0.0f, 0.70710677f);

    public WaystoneRenderer(BlockEntityRendererProvider.Context context) {}

    /** The model is two blocks tall, but only the lower one has a block entity. */
    @Override
    public AABB getRenderBoundingBox(WaystoneBlockEntity waystone) {
        return new AABB(waystone.getBlockPos()).expandTowards(0.0, 1.25, 0.0);
    }

    @Override
    public void render(WaystoneBlockEntity waystone, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = waystone.getLevel();
        if (level == null) return;
        boolean active = WaystoneClient.knows(level.dimension().location(), waystone.getBlockPos());
        // Neighbouring waystones are kept out of step, so a row of them does not move as one.
        float time = Math.floorMod(level.getGameTime() + waystone.getBlockPos().hashCode(), 72000L) + partialTick;
        if (active) {
            float pulse = 0.75f + 0.25f * Mth.sin(time * 0.06f);
            // This layer adds light to what is under it and takes no shading, which is what makes the runes glow.
            draw(RUNES, pose, buffers, RenderType.eyes(TextureAtlas.LOCATION_BLOCKS), 0.30f * pulse, 0.88f * pulse, 0.84f * pulse, LightTexture.FULL_BRIGHT);
        }
        float height = active ? 29.0f + Mth.sin(time * 0.08f) : 27.6f;
        crystal(pose, buffers, active, 0.0f, height / 16.0f, active ? time * 2.0f : 20.0f, 1.0f, light);
        if (active) {
            for (int shard = 0; shard < 2; shard++) {
                float around = time * 3.0f + shard * 180.0f;
                pose.pushPose();
                pose.translate(0.5f, 0.0f, 0.5f);
                pose.mulPose(Axis.YP.rotationDegrees(-around));
                pose.translate(-0.5f, 0.0f, -0.5f);
                crystal(pose, buffers, true, 0.36f, (29.0f + 1.5f * Mth.sin(time * 0.1f + shard * 2.0f)) / 16.0f, time * 5.0f, 0.28f, light);
                pose.popPose();
            }
        }
    }

    private static void crystal(PoseStack pose, MultiBufferSource buffers, boolean active, float out, float height, float turn, float size, int light) {
        pose.pushPose();
        pose.translate(0.5f + out, height, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.mulPose(ON_CORNER);
        pose.scale(size, size, size);
        pose.translate(-0.5f, -0.5f, -0.5f);
        if (active) draw(CRYSTAL, pose, buffers, Sheets.solidBlockSheet(), 0.42f, 1.0f, 0.95f, LightTexture.FULL_BRIGHT);
        else draw(CRYSTAL, pose, buffers, Sheets.solidBlockSheet(), 0.42f, 0.48f, 0.54f, light);
        pose.popPose();
    }

    private static void draw(ModelResourceLocation id, PoseStack pose, MultiBufferSource buffers, RenderType type,
                             float red, float green, float blue, int light) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(id);
        mc.getBlockRenderer().getModelRenderer()
            .renderModel(pose.last(), buffers.getBuffer(type), null, model, red, green, blue, light, OverlayTexture.NO_OVERLAY);
    }

    /** Client wiring for waystones. */
    @EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void models(ModelEvent.RegisterAdditional event) {
            event.register(CRYSTAL);
            event.register(RUNES);
        }

        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Waystones.WAYSTONE_BE.get(), WaystoneRenderer::new);
        }
    }
}
