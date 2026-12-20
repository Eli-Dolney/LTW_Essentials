package com.ltw.essentials.world;

import com.mojang.serialization.Codec;
import javax.annotation.Nullable;
import net.minecraft.util.StringRepresentable;

/**
 * The sizes of treehouse: three jungle ones, and the royal cherry tree above them all. Every measurement the builder needs is listed here, so a
 * tier can be reshaped by changing its numbers alone.
 */
public enum TreehouseTier implements StringRepresentable {
    /** A lookout around one tall tree: a single deck with a couple of huts. */
    SMALL("small", TreehouseStyle.JUNGLE, 26, 2.5f, 13, 5, 3, new int[] {12}, new int[] {11}, 13.0f, false, 12, 5, 5, 2, 18, 3, 6, null, false),
    /** Two decks, with a waystone on the upper one. */
    LARGE("large", TreehouseStyle.JUNGLE, 42, 3.5f, 17, 7, 4, new int[] {15, 29}, new int[] {13, 12}, 16.0f, true, 14, 6, 7, 4, 8, 26, 8, null, false),
    /** The full sanctuary: three decks under a canopy 43 blocks across. */
    GIANT("giant", TreehouseStyle.JUNGLE, 56, 4.5f, 21, 9, 4, new int[] {16, 31, 46}, new int[] {14, 13, 13}, 20.0f, true, 16, 7, 9, 6, 9, 34, 10, null, false),
    /**
     * Queen Evie's Treehouse, the top tier: a cherry blossom tree taller and wider than the giant, with
     * four decks, a named waystone and a throne on the highest one.
     */
    QUEEN("queen", TreehouseStyle.CHERRY, 72, 5.5f, 26, 11, 5, new int[] {16, 31, 46, 61}, new int[] {15, 14, 14, 14}, 23.0f, true, 18, 8,
        11, 7, 9, 50, 10, "Queen Evie's Treehouse", true);

    public static final Codec<TreehouseTier> CODEC = StringRepresentable.fromEnum(TreehouseTier::values);

    private final String name;
    public final TreehouseStyle style;
    /** Height of the trunk above its base. A large vanilla jungle tree is about a fifth of the giant one in every direction. */
    public final int trunkHeight;
    public final float trunkRadius;
    public final int canopyRadius;
    /** How far the leaf dome rises above and hangs below its middle. */
    public final int canopyUp;
    public final int canopyDown;
    /** Floor heights of the decks above the base, lowest first, and how far each reaches from the trunk's centre. */
    public final int[] deckHeights;
    public final int[] deckRadii;
    /** Blocks the spiral stair climbs in one turn around the trunk. A thinner trunk needs a tighter spiral to stay walkable. */
    public final float stairPitch;
    /** Whether the top deck trades one hut for a waystone. */
    public final boolean waystone;
    /** Lanterns around each deck's railing. */
    public final int rimLanterns;
    public final int roots;
    /** Big limbs holding up the canopy. */
    public final int canopyLimbs;
    /** Short leafy limbs on the way up the trunk, the lowest height one may start at, and the range above that. */
    public final int sideBranches;
    public final int branchMinHeight;
    public final int branchHeightRange;
    /** Most the ground may rise around the trunk before the site is refused. */
    public final int maxSlope;
    /** What the waystone is called. Null gives it a random name like any other. */
    @Nullable public final String waystoneName;
    /** Whether the top deck also has a throne. */
    public final boolean throne;

    TreehouseTier(String name, TreehouseStyle style, int trunkHeight, float trunkRadius, int canopyRadius, int canopyUp, int canopyDown, int[] deckHeights,
                  int[] deckRadii, float stairPitch, boolean waystone, int rimLanterns, int roots, int canopyLimbs, int sideBranches,
                  int branchMinHeight, int branchHeightRange, int maxSlope, @Nullable String waystoneName, boolean throne) {
        this.name = name;
        this.style = style;
        this.trunkHeight = trunkHeight;
        this.trunkRadius = trunkRadius;
        this.canopyRadius = canopyRadius;
        this.canopyUp = canopyUp;
        this.canopyDown = canopyDown;
        this.deckHeights = deckHeights;
        this.deckRadii = deckRadii;
        this.stairPitch = stairPitch;
        this.waystone = waystone;
        this.rimLanterns = rimLanterns;
        this.roots = roots;
        this.canopyLimbs = canopyLimbs;
        this.sideBranches = sideBranches;
        this.branchMinHeight = branchMinHeight;
        this.branchHeightRange = branchHeightRange;
        this.maxSlope = maxSlope;
        this.waystoneName = waystoneName;
        this.throne = throne;
    }

    /** Half the width of the area a tree of this tier may touch. */
    public int reach() {
        return canopyRadius + 2;
    }

    /** Distance from the trunk's centre to the middle of each hut: past the stair, with room to walk between. */
    public int hutDistance() {
        return Math.round(trunkRadius + 5.5f);
    }

    /** Where limbs and roots leave the trunk. */
    public int limbStart() {
        return Math.round(trunkRadius - 0.5f);
    }

    public int topDeck() {
        return deckHeights[deckHeights.length - 1];
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public static TreehouseTier byName(String name) {
        for (TreehouseTier tier : values()) {
            if (tier.name.equals(name)) return tier;
        }
        // Trees saved before there were tiers are all giant ones.
        return GIANT;
    }
}
