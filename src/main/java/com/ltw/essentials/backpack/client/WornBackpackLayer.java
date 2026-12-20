package com.ltw.essentials.backpack.client;

import com.ltw.essentials.backpack.BackpackTier;
import com.ltw.essentials.backpack.Backpacks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

/** Draws a worn backpack on the player's back, using the same model as the placed block. */
public class WornBackpackLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public WornBackpackLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        BackpackTier tier = BackpackClient.worn(player.getId());
        if (tier == null || player.isInvisible()) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        // Body space has y pointing down and the back at +z. The block model's buckle side
        // (north, low z) ends up facing away from the player, its bottom near the waist.
        pose.translate(0.0f, 11.0f / 16.0f, 14.0f / 16.0f);
        pose.scale(1.0f, -1.0f, -1.0f);
        pose.translate(-0.5f, 0.0f, 0.0f);
        BlockState state = Backpacks.BLOCKS.get(tier).get().defaultBlockState();
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
