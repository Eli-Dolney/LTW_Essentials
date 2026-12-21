package com.ltw.essentials;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** A block's item with one grey line of description under its name. */
public class TooltipBlockItem extends BlockItem {
    private final Supplier<MutableComponent> line;

    public TooltipBlockItem(Block block, Properties properties, Supplier<MutableComponent> line) {
        super(block, properties);
        this.line = line;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(line.get().withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, lines, flag);
    }
}
