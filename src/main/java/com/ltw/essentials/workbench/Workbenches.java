package com.ltw.essentials.workbench;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.TooltipBlockItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The workbench: a crafting table that keeps what is laid out on it when the window closes, and
 * shows those items lying on its top with the finished item floating above.
 */
public final class Workbenches {
    public static final DeferredBlock<WorkbenchBlock> BLOCK = Essentials.BLOCKS.register("workbench",
        () -> new WorkbenchBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS)
            .strength(2.5f).sound(SoundType.WOOD).ignitedByLava()));
    public static final DeferredItem<BlockItem> ITEM = Essentials.ITEMS.register("workbench", () -> new TooltipBlockItem(BLOCK.get(),
        new Item.Properties(), () -> Component.translatable("tooltip.ltwessentials.workbench")));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WorkbenchBlockEntity>> BLOCK_ENTITY =
        Essentials.BLOCK_ENTITIES.register("workbench",
            () -> BlockEntityType.Builder.of(WorkbenchBlockEntity::new, BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<WorkbenchMenu>> MENU =
        Essentials.MENUS.register("workbench", () -> IMenuTypeExtension.create(WorkbenchMenu::new));

    private Workbenches() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}
}
