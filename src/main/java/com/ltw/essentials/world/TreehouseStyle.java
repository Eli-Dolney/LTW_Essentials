package com.ltw.essentials.world;

import javax.annotation.Nullable;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The blocks a treehouse is built from. */
public enum TreehouseStyle {
    JUNGLE(Blocks.JUNGLE_LOG, Blocks.JUNGLE_WOOD, Blocks.STRIPPED_JUNGLE_LOG, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_STAIRS,
        Blocks.JUNGLE_FENCE, Blocks.JUNGLE_LEAVES, Blocks.MOSSY_STONE_BRICKS, null, null, VillagerType.JUNGLE,
        Blocks.GREEN_BED, Blocks.LIME_BED, Blocks.YELLOW_BED, Blocks.ORANGE_BED, Blocks.CYAN_BED),
    /** Pink from root to crown: cherry wood under cherry blossom, pink glass in the windows and pink rugs on the floors. */
    CHERRY(Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD, Blocks.STRIPPED_CHERRY_LOG, Blocks.CHERRY_PLANKS, Blocks.CHERRY_SLAB, Blocks.CHERRY_STAIRS,
        Blocks.CHERRY_FENCE, Blocks.CHERRY_LEAVES, Blocks.SMOOTH_QUARTZ, Blocks.PINK_STAINED_GLASS_PANE, Blocks.PINK_CARPET, VillagerType.PLAINS,
        Blocks.PINK_BED, Blocks.MAGENTA_BED, Blocks.WHITE_BED, Blocks.PINK_BED, Blocks.PURPLE_BED);

    public final BlockState log;
    /** Bark on every side, for roots, limbs and posts. */
    public final BlockState wood;
    public final BlockState strippedLog;
    public final BlockState planks;
    public final BlockState slab;
    public final BlockState stairs;
    public final BlockState fence;
    /** Leaves that never decay, since the tree's own logs are often too far away to keep them alive. */
    public final BlockState leaves;
    /** What the waystone stands on. */
    public final BlockState plinth;
    /** What fills a hut's windows. Null leaves them open. */
    @Nullable public final BlockState window;
    /** A rug for hut floors. Null leaves them bare. */
    @Nullable public final BlockState carpet;
    public final VillagerType villager;
    public final Block[] beds;

    TreehouseStyle(Block log, Block wood, Block strippedLog, Block planks, Block slab, Block stairs, Block fence, Block leaves, Block plinth,
                   @Nullable Block window, @Nullable Block carpet, VillagerType villager, Block... beds) {
        this.log = log.defaultBlockState();
        this.wood = wood.defaultBlockState();
        this.strippedLog = strippedLog.defaultBlockState();
        this.planks = planks.defaultBlockState();
        this.slab = slab.defaultBlockState();
        this.stairs = stairs.defaultBlockState();
        this.fence = fence.defaultBlockState();
        this.leaves = leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        this.plinth = plinth.defaultBlockState();
        this.window = window == null ? null : window.defaultBlockState();
        this.carpet = carpet == null ? null : carpet.defaultBlockState();
        this.villager = villager;
        this.beds = beds;
    }
}
