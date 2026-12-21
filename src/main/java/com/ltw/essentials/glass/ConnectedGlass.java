package com.ltw.essentials.glass;

import com.ltw.essentials.Essentials;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Connected glass: panes of it placed side by side lose the lines between them and read as one
 * sheet with a single frame round the edge. There is a clear kind and one for each dye colour.
 */
public final class ConnectedGlass {
    public static final DeferredBlock<ConnectedGlassBlock> CLEAR;
    public static final Map<DyeColor, DeferredBlock<ConnectedGlassBlock>> STAINED = new EnumMap<>(DyeColor.class);
    /** Clear first, then the colours in dye order. */
    public static final List<DeferredBlock<ConnectedGlassBlock>> ALL = new ArrayList<>();
    public static final List<DeferredItem<BlockItem>> ITEMS = new ArrayList<>();

    static {
        CLEAR = register("connected_glass", null);
        for (DyeColor color : DyeColor.values()) STAINED.put(color, register(color.getName() + "_connected_glass", color));
    }

    private static DeferredBlock<ConnectedGlassBlock> register(String name, @Nullable DyeColor color) {
        DeferredBlock<ConnectedGlassBlock> block = Essentials.BLOCKS.register(name, () -> color == null
            ? new ConnectedGlassBlock(null, BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS))
            : new ConnectedGlassBlock.Stained(color, BlockBehaviour.Properties.ofFullCopy(Blocks.WHITE_STAINED_GLASS).mapColor(color)));
        ALL.add(block);
        ITEMS.add(Essentials.ITEMS.registerSimpleBlockItem(name, block));
        return block;
    }

    private ConnectedGlass() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}
}
