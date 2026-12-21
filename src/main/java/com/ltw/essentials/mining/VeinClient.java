package com.ltw.essentials.mining;

import com.ltw.essentials.Essentials;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Tells the server while the vein-mining key is held. */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class VeinClient {
    public static final KeyMapping VEIN_KEY = new KeyMapping("key.ltwessentials.vein_mine", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_GRAVE_ACCENT, "key.categories.ltwessentials");
    /** What the server was last told. */
    private static boolean sent;

    private VeinClient() {}

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(VEIN_KEY);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean held = mc.player != null && VEIN_KEY.isDown();
        if (held == sent || mc.getConnection() == null || !mc.getConnection().hasChannel(VeinMiner.KeyPayload.TYPE)) return;
        sent = held;
        PacketDistributor.sendToServer(new VeinMiner.KeyPayload(held));
    }

    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        sent = false;
    }
}
