package com.ltw.essentials.waystone;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * Adds a small waystone plinth to the list of buildings each vanilla village picks from.
 * The lists are data-pack registries, so the plinth is added to the loaded copy when a world
 * starts instead of overriding the vanilla files, which keeps other mods' and packs' buildings.
 */
@EventBusSubscriber(modid = Essentials.ID)
public final class VillageWaystones {
    /** Structure template in {@code data/ltwessentials/structure/village/waystone.nbt}. */
    public static final ResourceLocation TEMPLATE = Essentials.id("village/waystone");
    private static final String[] VILLAGES = {"plains", "desert", "savanna", "snowy", "taiga"};

    private VillageWaystones() {}

    @SubscribeEvent
    static void serverAboutToStart(ServerAboutToStartEvent event) {
        int weight = EssentialsConfig.VILLAGE_WAYSTONE_WEIGHT.get();
        if (weight <= 0) return;
        Registry<StructureTemplatePool> pools = event.getServer().registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        try {
            for (String village : VILLAGES) {
                StructureTemplatePool pool = pools.get(ResourceLocation.withDefaultNamespace("village/" + village + "/houses"));
                if (pool != null) add(pool, weight);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Essentials.LOGGER.error("Could not add waystones to villages", e);
        }
    }

    /** A pool keeps its entries twice: once with weights for saving, once repeated by weight for picking. */
    @SuppressWarnings("unchecked")
    private static void add(StructureTemplatePool pool, int weight) throws ReflectiveOperationException {
        StructurePoolElement element = StructurePoolElement.legacy(TEMPLATE.toString()).apply(StructureTemplatePool.Projection.RIGID);
        Field templatesField = StructureTemplatePool.class.getDeclaredField("templates");
        templatesField.setAccessible(true);
        ObjectArrayList<StructurePoolElement> templates = (ObjectArrayList<StructurePoolElement>) templatesField.get(pool);
        for (int i = 0; i < weight; i++) templates.add(element);

        Field rawField = StructureTemplatePool.class.getDeclaredField("rawTemplates");
        rawField.setAccessible(true);
        List<Pair<StructurePoolElement, Integer>> raw = new ArrayList<>((List<Pair<StructurePoolElement, Integer>>) rawField.get(pool));
        raw.add(Pair.of(element, weight));
        rawField.set(pool, raw);
    }
}
