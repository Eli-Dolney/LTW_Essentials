package com.ltw.essentials.chest;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.TooltipBlockItem;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Metal chests: single blocks that hold as much as a double chest or more, and never join into pairs. */
@EventBusSubscriber(modid = Essentials.ID)
public final class Chests {
    public static final Map<ChestTier, DeferredBlock<TieredChestBlock>> BLOCKS = new EnumMap<>(ChestTier.class);
    public static final Map<ChestTier, DeferredItem<BlockItem>> ITEMS = new EnumMap<>(ChestTier.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TieredChestBlockEntity>> BLOCK_ENTITY;
    public static final DeferredHolder<MenuType<?>, MenuType<TieredChestMenu>> MENU =
        Essentials.MENUS.register("chest", () -> IMenuTypeExtension.create(TieredChestMenu::new));

    static {
        for (ChestTier tier : ChestTier.values()) {
            DeferredBlock<TieredChestBlock> block = Essentials.BLOCKS.register(tier.id() + "_chest",
                () -> new TieredChestBlock(tier, BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0f, tier == ChestTier.NETHERITE ? 1200.0f : 6.0f).sound(SoundType.METAL).noOcclusion()));
            BLOCKS.put(tier, block);
            ITEMS.put(tier, Essentials.ITEMS.register(tier.id() + "_chest", () -> {
                Item.Properties properties = new Item.Properties();
                if (tier == ChestTier.NETHERITE) properties.fireResistant();
                return new TooltipBlockItem(block.get(), properties, () -> Component.translatable("tooltip.ltwessentials.chest_slots", tier.slots()));
            }));
        }
        BLOCK_ENTITY = Essentials.BLOCK_ENTITIES.register("chest", () -> BlockEntityType.Builder.of(TieredChestBlockEntity::new,
            BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    }

    private Chests() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}

    /** Lets hoppers, pipes and other mods' machines use these chests. */
    @SubscribeEvent
    static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BLOCK_ENTITY.get(), (chest, side) -> new InvWrapper(chest));
    }
}
