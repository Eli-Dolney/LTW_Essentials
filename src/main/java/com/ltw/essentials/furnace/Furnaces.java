package com.ltw.essentials.furnace;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.TooltipBlockItem;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Metal furnaces. Each is an ordinary furnace that runs faster: same recipes, same fuel, same
 * window, and the same amount smelted per piece of fuel.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class Furnaces {
    public static final Map<FurnaceTier, DeferredBlock<TieredFurnaceBlock>> BLOCKS = new EnumMap<>(FurnaceTier.class);
    public static final Map<FurnaceTier, DeferredItem<BlockItem>> ITEMS = new EnumMap<>(FurnaceTier.class);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TieredFurnaceBlockEntity>> BLOCK_ENTITY;

    static {
        for (FurnaceTier tier : FurnaceTier.values()) {
            DeferredBlock<TieredFurnaceBlock> block = Essentials.BLOCKS.register(tier.id() + "_furnace",
                () -> new TieredFurnaceBlock(tier, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).requiresCorrectToolForDrops()
                    .strength(3.5f, tier == FurnaceTier.NETHERITE ? 1200.0f : 6.0f).sound(SoundType.METAL)
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0)));
            BLOCKS.put(tier, block);
            ITEMS.put(tier, Essentials.ITEMS.register(tier.id() + "_furnace", () -> {
                Item.Properties properties = new Item.Properties();
                if (tier == FurnaceTier.NETHERITE) properties.fireResistant();
                String speed = tier.speed() == (int) tier.speed() ? String.valueOf((int) tier.speed()) : String.valueOf(tier.speed());
                return new TooltipBlockItem(block.get(), properties, () -> Component.translatable("tooltip.ltwessentials.furnace_speed", speed));
            }));
        }
        BLOCK_ENTITY = Essentials.BLOCK_ENTITIES.register("furnace", () -> BlockEntityType.Builder.of(TieredFurnaceBlockEntity::new,
            BLOCKS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    }

    private Furnaces() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}

    /** Lets pipes and other mods' machines feed and empty these furnaces the way they do a vanilla one. */
    @SubscribeEvent
    static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, BLOCK_ENTITY.get(),
            (furnace, side) -> side == null ? new InvWrapper(furnace) : new SidedInvWrapper(furnace, side));
    }
}
