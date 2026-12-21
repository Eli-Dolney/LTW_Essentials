package com.ltw.essentials.workbench.client;

import net.minecraft.world.phys.AABB;
import com.ltw.essentials.Essentials;
import com.ltw.essentials.workbench.WorkbenchBlockEntity;
import com.ltw.essentials.workbench.Workbenches;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Draws a workbench's grid lying on the table, and what it would make turning slowly above it. */
public class WorkbenchRenderer implements BlockEntityRenderer<WorkbenchBlockEntity> {
    /** Distance between grid items: a quarter of a block, the size of the tiles drawn on the table's top. */
    private static final float SPACING = 4.0f / 16.0f;
    /** How big a flat item lies on the table, and how big a block sits on it. Blocks draw at half size to begin with. */
    private static final float FLAT = 0.2f;
    private static final float BLOCK = 0.36f;

    /** The result floats above the block, so the table is drawn whenever that space is in view, not only its own cube. */
    @Override
    public AABB getRenderBoundingBox(WorkbenchBlockEntity bench) {
        return new AABB(bench.getBlockPos()).expandTowards(0.0, 1.0, 0.0);
    }

    /** The result for each table in view, with the revision it was worked out for. */
    private record Preview(int revision, ItemStack result) {}

    private final Map<WorkbenchBlockEntity, Preview> previews = new WeakHashMap<>();
    private final ItemRenderer items;

    public WorkbenchRenderer(BlockEntityRendererProvider.Context context) {
        this.items = context.getItemRenderer();
    }

    @Override
    public void render(WorkbenchBlockEntity bench, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = bench.getLevel();
        if (level == null) return;
        // The table itself is a full block, so the light comes from the space above it.
        int above = LevelRenderer.getLightColor(level, bench.getBlockPos().above());
        boolean any = false;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = bench.items().get(slot);
            if (stack.isEmpty()) continue;
            any = true;
            pose.pushPose();
            float x = 0.5f + (slot % 3 - 1) * SPACING;
            float z = 0.5f + (slot / 3 - 1) * SPACING;
            if (items.getModel(stack, level, null, slot).isGui3d()) {
                // A block stands on the table, lifted by half its own height.
                pose.translate(x, 1.0f + BLOCK / 4.0f, z);
                pose.scale(BLOCK, BLOCK, BLOCK);
            } else {
                // A flat item lies face up.
                pose.translate(x, 1.0f + 0.012f, z);
                pose.mulPose(Axis.XP.rotationDegrees(90.0f));
                pose.scale(FLAT, FLAT, FLAT);
            }
            items.renderStatic(stack, ItemDisplayContext.FIXED, above, OverlayTexture.NO_OVERLAY, pose, buffers, level, slot);
            pose.popPose();
        }
        if (!any) return;
        ItemStack result = result(bench, level);
        if (result.isEmpty()) return;
        float turn = (level.getGameTime() + partialTick) * 2.0f;
        pose.pushPose();
        pose.translate(0.5f, 1.4f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        float size = items.getModel(result, level, null, 9).isGui3d() ? 0.6f : 0.4f;
        pose.scale(size, size, size);
        items.renderStatic(result, ItemDisplayContext.FIXED, above, OverlayTexture.NO_OVERLAY, pose, buffers, level, 9);
        pose.popPose();
    }

    /** Looks the recipe up only when the grid has changed since last time. */
    private ItemStack result(WorkbenchBlockEntity bench, Level level) {
        Preview preview = previews.get(bench);
        if (preview != null && preview.revision() == bench.revision()) return preview.result();
        CraftingInput input = CraftingInput.of(3, 3, bench.items());
        ItemStack result = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
            .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
        previews.put(bench, new Preview(bench.revision(), result));
        return result;
    }

    /** Client wiring for the workbench. */
    @EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Workbenches.BLOCK_ENTITY.get(), WorkbenchRenderer::new);
        }

        @SubscribeEvent
        static void screens(RegisterMenuScreensEvent event) {
            event.register(Workbenches.MENU.get(), WorkbenchScreen::new);
        }
    }
}
