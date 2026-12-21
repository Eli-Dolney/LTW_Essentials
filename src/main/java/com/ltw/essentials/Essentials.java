package com.ltw.essentials;

import com.ltw.essentials.backpack.Backpacks;
import com.ltw.essentials.chest.Chests;
import com.ltw.essentials.elytra.ElytraSlot;
import com.ltw.essentials.furnace.Furnaces;
import com.ltw.essentials.glass.ConnectedGlass;
import com.ltw.essentials.grave.Graves;
import com.ltw.essentials.leash.Leashing;
import com.ltw.essentials.mining.VeinMiner;
import com.ltw.essentials.relief.ReliefMaps;
import com.ltw.essentials.tweaks.Sorting;
import com.ltw.essentials.waystone.Waystones;
import com.ltw.essentials.workbench.Workbenches;
import com.ltw.essentials.world.Treehouses;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

/**
 * Mod entry point. It owns the shared registries and the creative tab; each feature
 * (waystones, backpacks, ...) lives in its own package and registers into these from a
 * static {@code init()} that the constructor below calls.
 */
@Mod(Essentials.ID)
public final class Essentials {
    public static final String ID = "ltwessentials";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, ID);
    public static final DeferredRegister.DataComponents DATA_COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);
    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, ID);
    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    /** Lists every item the mod registers, in registration order. */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
        () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + ID))
            .icon(() -> new ItemStack(Waystones.WAYSTONE_ITEM.get()))
            .displayItems((params, out) -> ITEMS.getEntries().forEach(item -> out.accept(item.get())))
            .build());

    public Essentials(IEventBus modBus, ModContainer container) {
        // One call per feature that registers content. Features made only of event
        // listeners (leashing, experience, map, inventory tweaks, vein mining, harvesting, food HUD, village
        // waystones) need no call.
        Waystones.init();
        Backpacks.init();
        Treehouses.init();
        ReliefMaps.init();
        Graves.init();
        Furnaces.init();
        Chests.init();
        Workbenches.init();
        ConnectedGlass.init();
        ElytraSlot.init();

        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        DATA_COMPONENTS.register(modBus);
        ATTACHMENTS.register(modBus);
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PIECES.register(modBus);
        TABS.register(modBus);

        container.registerConfig(ModConfig.Type.SERVER, EssentialsConfig.SERVER_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, EssentialsConfig.CLIENT_SPEC);
        modBus.addListener(RegisterPayloadHandlersEvent.class, Essentials::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        Waystones.registerPayloads(registrar);
        Backpacks.registerPayloads(registrar);
        Leashing.registerPayloads(registrar);
        Sorting.registerPayloads(registrar);
        VeinMiner.registerPayloads(registrar);
        ElytraSlot.registerPayloads(registrar);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
