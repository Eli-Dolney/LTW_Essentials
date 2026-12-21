package com.ltw.essentials.elytra.client;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.Screen;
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
    /** The slot's place in the survival inventory window: directly above the offhand slot. */
    private static final int SLOT_X = 77;
    private static final int SLOT_Y = 44;
    /** And on the creative inventory's own tab: right of the armour, mirroring the offhand slot on the left. */
    private static final int CREATIVE_X = 127;
    private static final int CREATIVE_Y = 20;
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

    /** Whether this window has the slot at the moment. In creative it is only on the inventory tab. */
    private static boolean hasSlot(Screen screen) {
        return screen instanceof InventoryScreen || (screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen());
    }

    private static int slotX(Screen screen) {
        return screen instanceof CreativeModeInventoryScreen ? CREATIVE_X : SLOT_X;
    }

    private static int slotY(Screen screen) {
        return screen instanceof CreativeModeInventoryScreen ? CREATIVE_Y : SLOT_Y;
    }

    private static boolean hovered(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
        double x = mouseX - screen.getGuiLeft() - slotX(screen);
        double y = mouseY - screen.getGuiTop() - slotY(screen);
        return x >= -1 && x < 17 && y >= -1 && y < 17;
    }

    /** Fired with the drawing origin already moved to the window's top-left corner. */
    @SubscribeEvent
    static void drawSlot(ContainerScreenEvent.Render.Foreground event) {
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        if (!hasSlot(screen) || !visible()) return;
        GuiGraphics g = event.getGuiGraphics();
        int x = slotX(screen);
        int y = slotY(screen);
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
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen) || !hasSlot(screen) || !visible()) return;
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
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen) || !hasSlot(screen) || !visible()) return;
        if (event.getButton() > 1 || !hovered(screen, event.getMouseX(), event.getMouseY())) return;
        event.setCanceled(true);
        if (!(screen instanceof CreativeModeInventoryScreen)) {
            PacketDistributor.sendToServer(ElytraSlot.ClickPayload.INSTANCE);
            return;
        }
        // In creative the item on the cursor exists only on this side, so the swap is done here and the server is told the result.
        ItemStack carried = screen.getMenu().getCarried();
        if (!ElytraSlot.fits(carried)) return;
        ItemStack before = worn().copy();
        PacketDistributor.sendToServer(new ElytraSlot.CreativePayload(carried.copy()));
        screen.getMenu().setCarried(before);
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
