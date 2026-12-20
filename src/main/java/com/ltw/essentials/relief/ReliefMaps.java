package com.ltw.essentials.relief;

import com.ltw.essentials.Essentials;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The relief map: a thin board, hung like a framed map, that shows the land around it as a small
 * 3D model. Boards placed side by side continue each other's terrain.
 */
public final class ReliefMaps {
    public static final DeferredBlock<ReliefMapBlock> BLOCK = Essentials.BLOCKS.register("relief_map",
        () -> new ReliefMapBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5f).sound(SoundType.WOOD)
            .noOcclusion().pushReaction(PushReaction.DESTROY)));
    public static final DeferredItem<BlockItem> ITEM = Essentials.ITEMS.registerSimpleBlockItem("relief_map", BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReliefMapBlockEntity>> BLOCK_ENTITY =
        Essentials.BLOCK_ENTITIES.register("relief_map",
            () -> BlockEntityType.Builder.of(ReliefMapBlockEntity::new, BLOCK.get()).build(null));

    private ReliefMaps() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}
}
