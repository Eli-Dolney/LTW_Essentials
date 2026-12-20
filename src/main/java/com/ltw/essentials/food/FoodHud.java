package com.ltw.essentials.food;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Extra food information: a gold outline on the hunger bar for saturation, a blinking preview
 * of what the held food would restore, and hunger/saturation numbers in food tooltips.
 */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class FoodHud {
    private static final ResourceLocation FOOD_FULL = ResourceLocation.withDefaultNamespace("hud/food_full");
    private static final ResourceLocation FOOD_HALF = ResourceLocation.withDefaultNamespace("hud/food_half");
    private static final int SATURATION_COLOR = 0xE0FFC800;

    private FoodHud() {}

    @SubscribeEvent
    static void layers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.FOOD_LEVEL, Essentials.id("food_info"), FoodHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return;
        if (!EssentialsConfig.FOOD_INFO.get()) return;
        // Riding a living mount replaces the hunger bar with the mount's health.
        if (player.getVehicle() instanceof LivingEntity) return;

        // The vanilla hunger layer has just run and moved its row counter up by one row.
        int top = g.guiHeight() - mc.gui.rightHeight + 10;
        int right = g.guiWidth() / 2 + 91;
        int food = player.getFoodData().getFoodLevel();
        float saturation = player.getFoodData().getSaturationLevel();

        ItemStack held = player.getMainHandItem();
        FoodProperties props = held.getFoodProperties(player);
        if (props == null) {
            held = player.getOffhandItem();
            props = held.getFoodProperties(player);
        }
        if (props != null && player.canEat(props.canAlwaysEat())) {
            int after = Math.min(20, food + props.nutrition());
            float alpha = 0.5f + 0.3f * Mth.sin(Util.getMillis() % 1500L / 1500.0f * Mth.TWO_PI);
            RenderSystem.enableBlend();
            g.setColor(1.0f, 1.0f, 1.0f, alpha);
            for (int i = 0; i < 10; i++) {
                int before = Mth.clamp(food - i * 2, 0, 2);
                int restored = Mth.clamp(after - i * 2, 0, 2);
                if (restored > before) g.blitSprite(restored == 2 ? FOOD_FULL : FOOD_HALF, right - i * 8 - 9, top, 9, 9);
            }
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.disableBlend();
        }

        for (int i = 0; i < 10; i++) {
            float amount = Mth.clamp(saturation - i * 2, 0.0f, 2.0f);
            if (amount <= 0) break;
            // The bar fills from the right, so a half icon's filled side is its right half.
            int x1 = right - i * 8 - 1;
            int x0 = amount >= 1.5f ? x1 - 8 : x1 - 4;
            g.fill(x0, top, x1, top + 1, SATURATION_COLOR);
            g.fill(x0, top + 8, x1, top + 9, SATURATION_COLOR);
            g.fill(x1 - 1, top + 1, x1, top + 8, SATURATION_COLOR);
            if (amount >= 1.5f) g.fill(x0, top + 1, x0 + 1, top + 8, SATURATION_COLOR);
        }
    }

    @SubscribeEvent
    static void tooltip(ItemTooltipEvent event) {
        if (!EssentialsConfig.FOOD_INFO.get()) return;
        FoodProperties props = event.getItemStack().getFoodProperties(event.getEntity());
        if (props == null) return;
        String saturation = String.format(Locale.ROOT, "%.1f", props.saturation());
        event.getToolTip().add(Component.translatable("tooltip.ltwessentials.food", props.nutrition(), saturation)
            .withStyle(ChatFormatting.DARK_GRAY));
    }
}
