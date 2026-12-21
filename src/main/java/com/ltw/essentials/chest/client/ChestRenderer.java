package com.ltw.essentials.chest.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.chest.ChestTier;
import com.ltw.essentials.chest.Chests;
import com.ltw.essentials.chest.TieredChestBlock;
import com.ltw.essentials.chest.TieredChestBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Draws a metal chest in two parts, so that its lid can swing open while someone is looking inside. */
public class ChestRenderer implements BlockEntityRenderer<TieredChestBlockEntity> {
    private static final float HINGE_Y = 9.0f / 16.0f;
    private static final float HINGE_Z = 15.0f / 16.0f;
    private static final float WIDEST = 85.0f;

    public ChestRenderer(BlockEntityRendererProvider.Context context) {}

    /** An open lid stands taller than the block. */
    @Override
    public AABB getRenderBoundingBox(TieredChestBlockEntity chest) {
        return new AABB(chest.getBlockPos()).inflate(0.25, 0.0, 0.25).expandTowards(0.0, 0.6, 0.0);
    }

    @Override
    public void render(TieredChestBlockEntity chest, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        VertexConsumer out = buffers.getBuffer(Sheets.solidBlockSheet());
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        // The models face north. After this turn the latch is on the side the block faces.
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - chest.getBlockState().getValue(TieredChestBlock.FACING).toYRot()));
        pose.translate(-0.5f, 0.0f, -0.5f);
        draw(model(chest.tier(), "body"), pose, out, light, overlay);
        // The same easing as a wooden chest: quick to start, slow to settle.
        float shut = 1.0f - chest.openness(partialTick);
        float open = 1.0f - shut * shut * shut;
        pose.translate(0.0f, HINGE_Y, HINGE_Z);
        pose.mulPose(Axis.XP.rotationDegrees(open * WIDEST));
        pose.translate(0.0f, -HINGE_Y, -HINGE_Z);
        draw(model(chest.tier(), "lid"), pose, out, light, overlay);
        pose.popPose();
    }

    private static ModelResourceLocation model(ChestTier tier, String part) {
        return ModelResourceLocation.standalone(Essentials.id("block/" + tier.id() + "_chest_" + part));
    }

    private static void draw(ModelResourceLocation id, PoseStack pose, VertexConsumer out, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(id);
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), out, null, model, 1.0f, 1.0f, 1.0f, light, overlay);
    }

    /** Client wiring for the chests' models. */
    @EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void models(ModelEvent.RegisterAdditional event) {
            for (ChestTier tier : ChestTier.values()) {
                event.register(model(tier, "body"));
                event.register(model(tier, "lid"));
            }
        }

        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Chests.BLOCK_ENTITY.get(), ChestRenderer::new);
        }
    }
}
