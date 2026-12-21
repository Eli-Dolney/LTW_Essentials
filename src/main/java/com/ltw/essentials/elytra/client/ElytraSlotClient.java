package com.ltw.essentials.elytra.client;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.ltw.essentials.elytra.ElytraSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Draws the elytra slot in the inventory window, handles clicks on it, and draws the wings on players. */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class ElytraSlotClient {
    /** The slot's place in the inventory window: directly above the offhand slot. */
    private static final int SLOT_X = 77;
    private static final int SLOT_Y = 44;
    private static final ItemStack GHOST = new ItemStack(Items.ELYTRA);

    private ElytraSlotClient() {}

    private static ItemStack worn() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? ItemStack.EMPTY : ElytraSlot.get(mc.player);
    }

    /** The slot shows while the feature is on, and stays visible when off for as long as something is in it. */
    private static boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.getConnection() != null && mc.getConnection().hasChannel(ElytraSlot.ClickPayload.TYPE)
            && (EssentialsConfig.ELYTRA_SLOT.get() || !worn().isEmpty());
    }

    private static boolean hovered(InventoryScreen screen, double mouseX, double mouseY) {
        double x = mouseX - screen.getGuiLeft();
        double y = mouseY - screen.getGuiTop();
        return x >= SLOT_X - 1 && x < SLOT_X + 17 && y >= SLOT_Y - 1 && y < SLOT_Y + 17;
    }

    /** Fired with the drawing origin already moved to the window's top-left corner. */
    @SubscribeEvent
    static void drawSlot(ContainerScreenEvent.Render.Foreground event) {
        if (!(event.getContainerScreen() instanceof InventoryScreen screen) || !visible()) return;
        GuiGraphics g = event.getGuiGraphics();
        int x = SLOT_X;
        int y = SLOT_Y;
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFFFFFFFF);
        g.fill(x - 1, y - 1, x + 16, y + 16, 0xFF373737);
        g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        ItemStack stack = worn();
        g.renderItem(stack.isEmpty() ? GHOST : stack, x, y);
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 200.0f);
        if (stack.isEmpty()) {
            // A faded elytra marks what the empty slot is for.
            g.fill(x, y, x + 16, y + 16, 0xC08B8B8B);
        } else {
            g.renderItemDecorations(Minecraft.getInstance().font, stack, x, y);
        }
        if (hovered(screen, event.getMouseX(), event.getMouseY())) g.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
        g.pose().popPose();
    }

    @SubscribeEvent
    static void drawTooltip(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen) || !visible()) return;
        if (!hovered(screen, event.getMouseX(), event.getMouseY()) || !screen.getMenu().getCarried().isEmpty()) return;
        ItemStack stack = worn();
        Minecraft mc = Minecraft.getInstance();
        if (stack.isEmpty()) {
            event.getGuiGraphics().renderTooltip(mc.font, Component.translatable("gui.ltwessentials.elytra_slot"), event.getMouseX(), event.getMouseY());
        } else {
            event.getGuiGraphics().renderTooltip(mc.font, stack, event.getMouseX(), event.getMouseY());
        }
    }

    @SubscribeEvent
    static void clicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen screen) || !visible()) return;
        if (event.getButton() > 1 || !hovered(screen, event.getMouseX(), event.getMouseY())) return;
        PacketDistributor.sendToServer(ElytraSlot.ClickPayload.INSTANCE);
        event.setCanceled(true);
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new SlotLayer(renderer, event.getEntityModels()));
            }
        }
    }

    /** The vanilla elytra layer, switched on by the slot instead of the chest slot. */
    private static final class SlotLayer extends ElytraLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        SlotLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet models) {
            super(parent, models);
        }

        /** {@code chest} is the chest-slot item. When that is an elytra, the vanilla layer already draws it. */
        @Override
        public boolean shouldRender(ItemStack chest, AbstractClientPlayer player) {
            return !chest.is(Items.ELYTRA) && !player.isInvisible() && ElytraSlot.isElytra(ElytraSlot.get(player));
        }
    }
}
