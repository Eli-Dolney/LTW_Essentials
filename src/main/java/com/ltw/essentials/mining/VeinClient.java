package com.ltw.essentials.mining;

import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;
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

    /** A small note under the crosshair while the key is held, so it is clear the next break takes the whole vein. */
    @SubscribeEvent
    static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!sent || mc.player == null || mc.screen != null || mc.options.hideGui) return;
        GuiGraphics graphics = event.getGuiGraphics();
        Component text = Component.translatable("gui.ltwessentials.vein_mining");
        graphics.drawString(mc.font, text, (graphics.guiWidth() - mc.font.width(text)) / 2, graphics.guiHeight() / 2 + 12, 0xFFFFE9A0, true);
    }

    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        sent = false;
    }
}
