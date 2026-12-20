package com.ltw.essentials.relief.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.relief.ReliefMaps;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client wiring for relief maps. */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class ReliefMapClient {
    private ReliefMapClient() {}

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ReliefMaps.BLOCK_ENTITY.get(), ReliefMapRenderer::new);
    }
}
