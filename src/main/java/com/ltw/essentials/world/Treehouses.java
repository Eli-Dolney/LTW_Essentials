package com.ltw.essentials.world;

import com.ltw.essentials.Essentials;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Jungle treehouses: villager sanctuaries built around one enormous tree, in the three sizes of
 * {@link TreehouseTier}. Where they generate is data: see
 * {@code data/ltwessentials/worldgen/structure} and {@code structure_set}.
 */
public final class Treehouses {
    public static final DeferredHolder<StructureType<?>, StructureType<TreehouseStructure>> STRUCTURE =
        Essentials.STRUCTURE_TYPES.register("treehouse", () -> () -> TreehouseStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE =
        Essentials.STRUCTURE_PIECES.register("treehouse", () -> (StructurePieceType.ContextlessType) TreehousePiece::new);

    private Treehouses() {}

    /** Loads this class so the registrations above run. */
    public static void init() {}
}
