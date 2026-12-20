package com.ltw.essentials.backpack.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.backpack.BackpackItem;
import com.ltw.essentials.backpack.BackpackTier;
import com.ltw.essentials.backpack.Backpacks;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class BackpackClient {
    public static final KeyMapping OPEN_KEY = new KeyMapping("key.ltwessentials.backpack", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_B, "key.categories.ltwessentials");
    /** Which backpack each visible player wears, by entity id. */
    private static final Int2ObjectMap<BackpackTier> WORN = new Int2ObjectOpenHashMap<>();

    private BackpackClient() {}

    public static void setWorn(int entityId, ItemStack stack) {
        if (stack.getItem() instanceof BackpackItem item) WORN.put(entityId, item.tier());
        else WORN.remove(entityId);
    }

    @Nullable
    public static BackpackTier worn(int entityId) {
        return WORN.get(entityId);
    }

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent event) {
        event.register(Backpacks.MENU.get(), BackpackScreen::new);
    }

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_KEY);
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new WornBackpackLayer(renderer));
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        while (OPEN_KEY.consumeClick()) {
            if (Minecraft.getInstance().player != null) PacketDistributor.sendToServer(Backpacks.OpenPayload.INSTANCE);
        }
    }

    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        WORN.clear();
    }
}
