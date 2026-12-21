package com.ltw.essentials.grave.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.grave.GraveBlock;
import com.ltw.essentials.grave.GraveBlockEntity;
import com.ltw.essentials.grave.Graves;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Carves the dead player's name and the day they died on both faces of a gravestone. */
public class GraveRenderer implements BlockEntityRenderer<GraveBlockEntity> {
    private static final int INK = 0xFF15171A;
    /** The headstone's face is 10 pixels of a block wide; the text keeps a margin inside it. */
    private static final float FACE_WIDTH = 8.5f / 16.0f;

    private final Font font;

    public GraveRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public void render(GraveBlockEntity grave, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (grave.ownerName().isEmpty()) return;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        // After this turn the carved side faces local +z, whichever way the block is placed.
        pose.mulPose(Axis.YP.rotationDegrees(-grave.getBlockState().getValue(GraveBlock.FACING).toYRot()));
        String day = Component.translatable("gui.ltwessentials.grave_day", grave.day()).getString();
        // Both faces are carved, so the name can be read from whichever side the stone is found.
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(side * 180.0f));
            pose.translate(0.0f, 0.0f, 2.0f / 16.0f + 0.004f);
            line(grave.ownerName(), 12.0f / 16.0f, pose, buffers, light);
            line(day, 8.5f / 16.0f, pose, buffers, light);
            pose.popPose();
        }
        pose.popPose();
    }

    private void line(String text, float y, PoseStack pose, MultiBufferSource buffers, int light) {
        int width = font.width(text);
        if (width == 0) return;
        float scale = Math.min(1.0f / 60.0f, FACE_WIDTH / width);
        pose.pushPose();
        pose.translate(0.0f, y, 0.0f);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -width / 2.0f, 0.0f, INK, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** Client wiring for gravestones. */
    @EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Graves.BLOCK_ENTITY.get(), GraveRenderer::new);
        }
    }
}
