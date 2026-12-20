package com.ltw.essentials;

import com.ltw.essentials.backpack.BackpackBlockEntity;
import com.ltw.essentials.backpack.BackpackMenu;
import com.ltw.essentials.backpack.BackpackSource;
import com.ltw.essentials.backpack.BackpackTier;
import com.ltw.essentials.backpack.BackpackUpgrades;
import com.ltw.essentials.backpack.Backpacks;
import com.ltw.essentials.backpack.UpgradeType;
import com.ltw.essentials.relief.ReliefMapBlock;
import com.ltw.essentials.relief.ReliefMapBlockEntity;
import com.ltw.essentials.relief.ReliefMaps;
import com.ltw.essentials.waystone.VillageWaystones;
import com.ltw.essentials.waystone.WaystoneBlockEntity;
import com.ltw.essentials.waystone.WaystoneManager;
import com.ltw.essentials.waystone.Waystones;
import com.ltw.essentials.world.TreehouseStructure;
import com.ltw.essentials.world.TreehouseStyle;
import com.ltw.essentials.world.TreehouseTier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Headless checks of the server-side rules. Run with {@code gradlew runGameTestServer}. */
@GameTestHolder(Essentials.ID)
@PrefixGameTestTemplate(false)
public final class EssentialsGameTests {
    private EssentialsGameTests() {}

    @GameTest(template = "empty9")
    public static void waystoneRegistersAndUnregisters(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        BlockState state = Waystones.WAYSTONE.get().defaultBlockState();
        level.setBlock(pos, state, 3);
        state.getBlock().setPlacedBy(level, pos, state, player, ItemStack.EMPTY);

        h.assertTrue(level.getBlockState(pos.above()).is(Waystones.WAYSTONE.get()), "upper half was placed");
        WaystoneBlockEntity be = (WaystoneBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(be != null && be.id() != null, "waystone has an id");
        UUID id = be.id();
        WaystoneManager mgr = WaystoneManager.get(level.getServer());
        h.assertTrue(mgr.get(id) != null, "waystone is registered");
        h.assertTrue(mgr.isActivated(player.getUUID(), id), "placer starts with it activated");
        h.assertTrue(mgr.activatedBy(player.getUUID()).size() == 1, "placer knows exactly one waystone");

        level.destroyBlock(pos.above(), false);
        h.assertTrue(level.getBlockState(pos).isAir(), "lower half goes when the upper half is broken");
        h.assertTrue(mgr.get(id) == null, "waystone is unregistered");
        h.assertTrue(mgr.activatedBy(player.getUUID()).isEmpty(), "activation is forgotten");
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void backpackKeepsItemsThroughUpgrade(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pack = new ItemStack(Backpacks.BACKPACKS.get(BackpackTier.LEATHER).get());
        player.getInventory().setItem(0, pack);
        BackpackMenu menu = new BackpackMenu(1, player.getInventory(), BackpackTier.LEATHER, BackpackSource.inventory(0, pack));
        menu.getSlot(5).set(new ItemStack(Items.DIAMOND, 7));

        ItemContainerContents saved = pack.get(DataComponents.CONTAINER);
        h.assertTrue(saved != null && saved.getStackInSlot(5).is(Items.DIAMOND) && saved.getStackInSlot(5).getCount() == 7,
            "items put in the menu are saved on the backpack stack");
        h.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Backpacks.BACKPACKS.get(BackpackTier.IRON).get())),
            "a backpack cannot go inside a backpack");
        h.assertTrue(menu.stillValid(player), "menu is valid while the backpack stays in its slot");
        player.getInventory().setItem(0, ItemStack.EMPTY);
        h.assertTrue(!menu.stillValid(player), "menu closes once the backpack leaves its slot");

        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) grid.add(i == 4 ? pack : new ItemStack(Items.IRON_INGOT));
        CraftingInput input = CraftingInput.of(3, 3, grid);
        Optional<RecipeHolder<CraftingRecipe>> recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(recipe.isPresent(), "iron backpack recipe matches");
        ItemStack upgraded = recipe.get().value().assemble(input, level.registryAccess());
        h.assertTrue(upgraded.is(Backpacks.BACKPACKS.get(BackpackTier.IRON).get()), "result is an iron backpack");
        ItemContainerContents carried = upgraded.get(DataComponents.CONTAINER);
        h.assertTrue(carried != null && carried.getStackInSlot(5).getCount() == 7, "upgrade keeps the contents");
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void backpackSortMergesStacks(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pack = new ItemStack(Backpacks.BACKPACKS.get(BackpackTier.LEATHER).get());
        player.getInventory().setItem(0, pack);
        BackpackMenu menu = new BackpackMenu(1, player.getInventory(), BackpackTier.LEATHER, BackpackSource.inventory(0, pack));
        menu.getSlot(20).set(new ItemStack(Items.STONE, 40));
        menu.getSlot(3).set(new ItemStack(Items.STONE, 40));
        menu.getSlot(11).set(new ItemStack(Items.APPLE, 2));
        menu.sort();

        h.assertTrue(menu.getSlot(0).getItem().is(Items.APPLE) && menu.getSlot(0).getItem().getCount() == 2, "apples sort first");
        h.assertTrue(menu.getSlot(1).getItem().is(Items.STONE) && menu.getSlot(1).getItem().getCount() == 64, "stone merges to a full stack");
        h.assertTrue(menu.getSlot(2).getItem().is(Items.STONE) && menu.getSlot(2).getItem().getCount() == 16, "remainder follows");
        h.assertTrue(menu.getSlot(3).getItem().isEmpty(), "the rest is empty");
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void backpackPlacesAndPicksUpWithContents(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
        ItemStack pack = new ItemStack(Backpacks.BACKPACKS.get(BackpackTier.IRON).get());
        pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.EMERALD, 9))));

        level.setBlock(pos, Backpacks.BLOCKS.get(BackpackTier.IRON).get().defaultBlockState(), 3);
        BackpackBlockEntity be = (BackpackBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(be != null, "placed backpack has a block entity");
        be.setStack(pack);

        Player first = h.makeMockPlayer(GameType.SURVIVAL);
        Player second = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(be.claim(first), "the first player can open it");
        BackpackMenu menu = new BackpackMenu(1, first.getInventory(), BackpackTier.IRON, BackpackSource.block(be));
        first.containerMenu = menu;
        h.assertTrue(menu.getSlot(0).getItem().is(Items.EMERALD), "the block shows what the item held");
        h.assertTrue(!be.claim(second), "a second player is refused while it is open");
        menu.getSlot(1).set(new ItemStack(Items.GOLD_INGOT, 3));
        first.containerMenu = first.inventoryMenu;
        menu.removed(first);
        h.assertTrue(be.claim(second), "it frees up once the window closes");

        level.destroyBlock(pos, false);
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
        h.assertTrue(drops.size() == 1, "breaking it drops one item, found " + drops.size());
        ItemContainerContents kept = drops.get(0).getItem().get(DataComponents.CONTAINER);
        h.assertTrue(kept != null && kept.getStackInSlot(0).getCount() == 9 && kept.getStackInSlot(1).is(Items.GOLD_INGOT),
            "the dropped backpack still holds everything");
        drops.forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void backpackUpgradesWork(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pack = new ItemStack(Backpacks.BACKPACKS.get(BackpackTier.GOLD).get());
        player.getInventory().setItem(0, pack);
        BackpackMenu menu = new BackpackMenu(1, player.getInventory(), BackpackTier.GOLD, BackpackSource.inventory(0, pack));
        int upgradeSlot = BackpackTier.GOLD.slots();
        ItemStack pickup = new ItemStack(Backpacks.UPGRADE_ITEMS.get(UpgradeType.PICKUP).get());
        h.assertTrue(menu.getSlot(upgradeSlot).mayPlace(pickup), "an upgrade fits an upgrade slot");
        h.assertTrue(!menu.getSlot(upgradeSlot).mayPlace(new ItemStack(Items.STONE)), "ordinary items do not");
        menu.getSlot(upgradeSlot).set(pickup);
        h.assertTrue(!menu.getSlot(upgradeSlot + 1).mayPlace(pickup.copy()), "the same upgrade cannot be installed twice");
        h.assertTrue(Backpacks.hasUpgrade(pack, UpgradeType.PICKUP), "the upgrade is saved on the backpack");
        h.assertTrue(!Backpacks.hasUpgrade(pack, UpgradeType.MAGNET), "other upgrades are not reported");

        // Pickup only takes items the backpack already holds.
        ItemStack cobble = new ItemStack(Items.COBBLESTONE, 20);
        Backpacks.edit(player, pack, items -> BackpackUpgrades.insertMatching(items, cobble));
        h.assertTrue(cobble.getCount() == 20, "an unknown item is left alone");
        pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.COBBLESTONE, 60))));
        Backpacks.edit(player, pack, items -> BackpackUpgrades.insertMatching(items, cobble));
        ItemContainerContents after = pack.get(DataComponents.CONTAINER);
        h.assertTrue(cobble.isEmpty(), "a known item is taken in full");
        h.assertTrue(after.getStackInSlot(0).getCount() == 64 && after.getStackInSlot(1).getCount() == 16, "it tops up the stack, then starts a new one");

        // The iron-to-gold style recipe keeps installed upgrades, because they ride on the item like the contents.
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) grid.add(i == 4 ? pack : new ItemStack(Items.DIAMOND));
        CraftingInput input = CraftingInput.of(3, 3, grid);
        ItemStack upgraded = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel())
            .orElseThrow().value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(upgraded.is(Backpacks.BACKPACKS.get(BackpackTier.DIAMOND).get()) && Backpacks.hasUpgrade(upgraded, UpgradeType.PICKUP),
            "a tier upgrade keeps the installed upgrades");
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void villageWaystoneRegistersItself(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureTemplate template = level.getStructureManager().get(VillageWaystones.TEMPLATE).orElse(null);
        h.assertTrue(template != null, "the village waystone structure file loads");
        WaystoneManager mgr = WaystoneManager.get(level.getServer());

        BlockPos first = h.absolutePos(new BlockPos(1, 2, 1));
        template.placeInWorld(level, first, first, new StructurePlaceSettings(), level.random, 2);
        BlockPos firstStone = first.offset(1, 1, 1);
        h.assertTrue(level.getBlockEntity(firstStone) instanceof WaystoneBlockEntity be && be.generated() && be.id() == null,
            "the template places an unregistered, generated waystone");
        h.assertTrue(level.getBlockState(firstStone.above()).is(Waystones.WAYSTONE.get()), "with its upper half");
        Waystones.adopt(level, firstStone);
        WaystoneBlockEntity adopted = (WaystoneBlockEntity) level.getBlockEntity(firstStone);
        h.assertTrue(adopted.id() != null && mgr.get(adopted.id()) != null && mgr.get(adopted.id()).owner() == null,
            "it registers itself with no owner");

        // A second plinth in the same village gives up its waystone.
        BlockPos second = h.absolutePos(new BlockPos(5, 2, 5));
        template.placeInWorld(level, second, second, new StructurePlaceSettings(), level.random, 2);
        BlockPos secondStone = second.offset(1, 1, 1);
        Waystones.adopt(level, secondStone);
        h.assertTrue(level.getBlockState(secondStone).is(Blocks.LANTERN), "the second one becomes a lantern");
        h.assertTrue(level.getBlockState(secondStone.above()).isAir(), "and loses its upper half");

        level.destroyBlock(firstStone, false);
        h.assertTrue(mgr.get(adopted.id()) == null, "breaking the first one unregisters it");
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void treehouseTiersAreRegistered(GameTestHelper h) {
        var structures = h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        String[] names = {"small_jungle_treehouse", "large_jungle_treehouse", "jungle_treehouse", "queen_evies_treehouse"};
        TreehouseTier[] tiers = {TreehouseTier.SMALL, TreehouseTier.LARGE, TreehouseTier.GIANT, TreehouseTier.QUEEN};
        for (int i = 0; i < names.length; i++) {
            h.assertTrue(structures.get(Essentials.id(names[i])) instanceof TreehouseStructure treehouse && treehouse.tier() == tiers[i],
                names[i] + " is the " + tiers[i].getSerializedName() + " treehouse");
        }
        // Each tier is bigger than the one before, and every deck sits under the leaves with room for its huts.
        for (int i = 0; i < tiers.length; i++) {
            TreehouseTier tier = tiers[i];
            h.assertTrue(tier.deckHeights.length == i + 1 && tier.deckRadii.length == i + 1, tier + " has " + (i + 1) + " decks");
            h.assertTrue(tier.topDeck() + 5 < tier.trunkHeight + 3 - tier.canopyDown, tier + " keeps its top huts below the canopy");
            h.assertTrue(i == 0 || tier.trunkHeight > tiers[i - 1].trunkHeight && tier.canopyRadius > tiers[i - 1].canopyRadius,
                tier + " is bigger than the tier below it");
        }
        h.assertTrue(TreehouseTier.QUEEN.style == TreehouseStyle.CHERRY && TreehouseTier.QUEEN.throne
            && "Queen Evie's Treehouse".equals(TreehouseTier.QUEEN.waystoneName), "the top tier is Queen Evie's cherry tree");

        // A waystone built with a name keeps it when it registers.
        ServerLevel level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
        level.setBlock(pos, Waystones.WAYSTONE.get().defaultBlockState(), 3);
        WaystoneBlockEntity waystone = (WaystoneBlockEntity) level.getBlockEntity(pos);
        waystone.setPresetName("Queen Evie's Treehouse");
        Waystones.adopt(level, pos);
        h.assertTrue(waystone.id() != null && "Queen Evie's Treehouse".equals(WaystoneManager.get(level.getServer()).get(waystone.id()).name()),
            "a named waystone registers under its name");
        level.removeBlock(pos, false);
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void reliefMapsJoinAndZoom(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockState floorBoard = ReliefMaps.BLOCK.get().defaultBlockState();
        BlockPos first = h.absolutePos(new BlockPos(4, 2, 4));
        ReliefMapBlockEntity a = placeRelief(level, first, floorBoard);
        h.assertTrue(a.span() == 64, "a new board shows 64 blocks a side");
        h.assertTrue(a.originX() == first.getX() - 32 && a.originZ() == first.getZ() - 32, "and is centred on itself");
        h.assertTrue(a.known(16 * ReliefMapBlockEntity.CELLS + 16), "it has read the land in the middle");
        h.assertTrue(a.height(16 * ReliefMapBlockEntity.CELLS + 16) >= a.baseY(), "the lowest land is not below the board");

        // Boards beside it carry the map on in that direction.
        ReliefMapBlockEntity east = placeRelief(level, first.east(), floorBoard);
        ReliefMapBlockEntity north = placeRelief(level, first.north(), floorBoard);
        h.assertTrue(east.originX() == a.originX() + 64 && east.originZ() == a.originZ(), "a board to the east shows the land to the east");
        h.assertTrue(north.originZ() == a.originZ() - 64 && north.originX() == a.originX(), "a board to the north shows the land to the north");
        h.assertTrue(east.baseY() == a.baseY() && north.baseY() == a.baseY(), "joined boards stand on the same height");

        // Zooming one board zooms them all and keeps them lined up around the one that was clicked.
        int centerX = a.originX() + a.span() / 2;
        h.assertTrue(a.cycleScale(1) == 128, "one step out shows 128 blocks a side");
        h.assertTrue(a.originX() + 64 == centerX, "the clicked board keeps its centre");
        h.assertTrue(east.span() == 128 && east.originX() == a.originX() + 128, "the board to the east follows");
        h.assertTrue(north.originZ() == a.originZ() - 128, "the board to the north follows");
        h.assertTrue(east.baseY() == a.baseY() && north.baseY() == a.baseY(), "they still share a height");
        h.assertTrue(a.cycleScale(-1) == 64, "stepping back returns to 64");

        // On a wall, up is north and the viewer's right is east.
        BlockState wallBoard = floorBoard.setValue(ReliefMapBlock.FACING, Direction.SOUTH);
        BlockPos wall = h.absolutePos(new BlockPos(2, 3, 7));
        ReliefMapBlockEntity low = placeRelief(level, wall, wallBoard);
        ReliefMapBlockEntity high = placeRelief(level, wall.above(), wallBoard);
        ReliefMapBlockEntity right = placeRelief(level, wall.east(), wallBoard);
        h.assertTrue(high.originZ() == low.originZ() - 64 && high.originX() == low.originX(), "the board above shows the land to the north");
        h.assertTrue(right.originX() == low.originX() + 64 && right.originZ() == low.originZ(), "the board to its right shows the land to the east");
        h.assertTrue(placeRelief(level, wall.above(2).east(3), wallBoard).originX() == wall.getX() + 3 - 32, "a board that touches no other starts its own map");
        h.succeed();
    }

    private static ReliefMapBlockEntity placeRelief(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
        ReliefMapBlockEntity board = (ReliefMapBlockEntity) level.getBlockEntity(pos);
        board.placed();
        return board;
    }

    @GameTest(template = "empty9")
    public static void xpOrbsMerge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2.0, 4.5));
        level.addFreshEntity(new ExperienceOrb(level, at.x, at.y, at.z, 5));
        level.addFreshEntity(new ExperienceOrb(level, at.x + 0.5, at.y, at.z, 11));
        List<ExperienceOrb> orbs = level.getEntitiesOfClass(ExperienceOrb.class, new AABB(BlockPos.containing(at)).inflate(4));
        h.assertTrue(orbs.size() == 1, "two nearby orbs become one, found " + orbs.size());
        h.assertTrue(orbs.get(0).getValue() == 16, "merged orb holds both values, got " + orbs.get(0).getValue());
        orbs.forEach(Entity::discard);
        h.succeed();
    }
}
