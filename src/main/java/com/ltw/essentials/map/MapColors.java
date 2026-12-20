package com.ltw.essentials.map;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

/**
 * The colour a block has when seen from above, taken from its real top texture instead of the
 * small fixed palette vanilla maps use. Grass, leaves and water also get their biome tint, so a
 * swamp, a jungle and a snowy plain look different on the map. Client thread only.
 */
public final class MapColors {
    /** Returned for blocks that should be looked through to whatever is underneath. */
    public static final int SEE_THROUGH = -1;
    private static final int NO_TINT = -1;

    /** Average colour of the top texture, and which tint (if any) the game multiplies it by. */
    private record Entry(int rgb, int tintIndex, boolean fluid) {}

    private static final Map<BlockState, Entry> CACHE = new IdentityHashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private MapColors() {}

    /** Forgets every colour. Called when textures may have changed. */
    public static void clear() {
        CACHE.clear();
    }

    /**
     * Colour of {@code state} as 0xRRGGBB. {@code level} and {@code pos} pick the biome tint; without
     * them the game's default tint is used.
     */
    public static int color(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        Entry entry = CACHE.get(state);
        if (entry == null) {
            entry = compute(state);
            CACHE.put(state, entry);
        }
        if (entry.tintIndex == NO_TINT && !entry.fluid) return entry.rgb;
        int tint;
        if (entry.fluid) {
            FluidState fluid = state.getFluidState();
            IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
            tint = level != null && pos != null ? extensions.getTintColor(fluid, level, pos) : extensions.getTintColor();
        } else {
            tint = Minecraft.getInstance().getBlockColors().getColor(state, level, pos, entry.tintIndex);
            if (tint == -1) return entry.rgb;
        }
        int r = (entry.rgb >> 16 & 0xFF) * (tint >> 16 & 0xFF) / 255;
        int g = (entry.rgb >> 8 & 0xFF) * (tint >> 8 & 0xFF) / 255;
        int b = (entry.rgb & 0xFF) * (tint & 0xFF) / 255;
        return r << 16 | g << 8 | b;
    }

    private static Entry compute(BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        if (state.getBlock() instanceof LiquidBlock) {
            // Liquids have no block model; their texture comes from the fluid.
            TextureAtlasSprite sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(IClientFluidTypeExtensions.of(state.getFluidState()).getStillTexture());
            return new Entry(orFallback(average(sprite), state), NO_TINT, true);
        }
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        BakedQuad top = null;
        List<BakedQuad> up = model.getQuads(state, Direction.UP, RANDOM);
        if (!up.isEmpty()) {
            top = up.get(0);
        } else {
            // Blocks that do not fill their space keep their faces in the "no side" list.
            List<BakedQuad> loose = model.getQuads(state, null, RANDOM);
            for (BakedQuad quad : loose) {
                if (quad.getDirection() == Direction.UP) {
                    top = quad;
                    break;
                }
            }
            if (top == null && !loose.isEmpty()) top = loose.get(0);
        }
        TextureAtlasSprite sprite = top != null ? top.getSprite() : model.getParticleIcon();
        int tintIndex = top != null && top.isTinted() ? top.getTintIndex() : NO_TINT;
        return new Entry(orFallback(average(sprite), state), tintIndex, false);
    }

    /** Vanilla's map colour stands in for a texture with nothing opaque in it. */
    private static int orFallback(int rgb, BlockState state) {
        return rgb != SEE_THROUGH ? rgb : state.getBlock().defaultMapColor().col;
    }

    /** Mean colour of the opaque pixels in a texture's first frame. */
    private static int average(TextureAtlasSprite sprite) {
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        long r = 0;
        long g = 0;
        long b = 0;
        long count = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                // Stored as alpha, blue, green, red from the top byte down.
                int pixel = sprite.getPixelRGBA(0, x, y);
                if ((pixel >>> 24) < 40) continue;
                r += pixel & 0xFF;
                g += pixel >> 8 & 0xFF;
                b += pixel >> 16 & 0xFF;
                count++;
            }
        }
        if (count == 0) return SEE_THROUGH;
        return (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
    }
}
