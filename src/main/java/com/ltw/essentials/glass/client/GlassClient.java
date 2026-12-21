package com.ltw.essentials.glass.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.glass.ConnectedGlass;
import com.ltw.essentials.glass.ConnectedGlassBlock;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** Swaps the connecting model in for every glass block, and colours the stained ones. */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class GlassClient {
    private GlassClient() {}

    /** One model serves all clear glass and another all stained glass, which is white and tinted per block. */
    @SubscribeEvent
    static void models(ModelEvent.ModifyBakingResult event) {
        ConnectedGlassModel clear = new ConnectedGlassModel(tiles(event.getTextureGetter(), "clear"), RenderType.cutout());
        ConnectedGlassModel stained = new ConnectedGlassModel(tiles(event.getTextureGetter(), "stained"), RenderType.translucent());
        for (DeferredBlock<ConnectedGlassBlock> block : ConnectedGlass.ALL) {
            ConnectedGlassModel model = block.get().color() == null ? clear : stained;
            for (BlockState state : block.get().getStateDefinition().getPossibleStates()) {
                event.getModels().put(BlockModelShaper.stateToModelLocation(state), model);
            }
        }
    }

    private static TextureAtlasSprite[] tiles(Function<Material, TextureAtlasSprite> sprites, String kind) {
        TextureAtlasSprite[] tiles = new TextureAtlasSprite[ConnectedGlassModel.TILES.length];
        for (int i = 0; i < tiles.length; i++) {
            tiles[i] = sprites.apply(new Material(InventoryMenu.BLOCK_ATLAS, Essentials.id("block/glass/" + kind + "_" + ConnectedGlassModel.TILES[i])));
        }
        return tiles;
    }

    private static int tint(ConnectedGlassBlock block) {
        return block.color() == null ? 0xFFFFFFFF : block.color().getTextureDiffuseColor() | 0xFF000000;
    }

    @SubscribeEvent
    static void blockColors(RegisterColorHandlersEvent.Block event) {
        for (DeferredBlock<ConnectedGlassBlock> block : ConnectedGlass.ALL) {
            int tint = tint(block.get());
            event.register((state, level, pos, index) -> tint, block.get());
        }
    }

    @SubscribeEvent
    static void itemColors(RegisterColorHandlersEvent.Item event) {
        for (DeferredItem<BlockItem> item : ConnectedGlass.ITEMS) {
            int tint = item.get().getBlock() instanceof ConnectedGlassBlock glass ? tint(glass) : 0xFFFFFFFF;
            event.register((stack, index) -> tint, item.get());
        }
    }
}
