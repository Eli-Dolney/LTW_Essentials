package com.ltw.essentials;

import com.ltw.essentials.backpack.BackpackBlockEntity;
import com.ltw.essentials.backpack.BackpackMenu;
import com.ltw.essentials.backpack.BackpackSource;
import com.ltw.essentials.backpack.BackpackTier;
import com.ltw.essentials.backpack.BackpackUpgrades;
import com.ltw.essentials.backpack.Backpacks;
import com.ltw.essentials.backpack.UpgradeType;
import com.ltw.essentials.chest.ChestTier;
import com.ltw.essentials.chest.Chests;
import com.ltw.essentials.chest.TieredChestBlockEntity;
import com.ltw.essentials.chest.TieredChestMenu;
import com.ltw.essentials.elytra.ElytraSlot;
import com.ltw.essentials.farming.Harvesting;
import com.ltw.essentials.furnace.FurnaceTier;
import com.ltw.essentials.furnace.Furnaces;
import com.ltw.essentials.glass.ConnectedGlass;
import com.ltw.essentials.grave.GraveBlockEntity;
import com.ltw.essentials.grave.Graves;
import com.ltw.essentials.mining.VeinMiner;
import com.ltw.essentials.relief.ReliefMapBlock;
import com.ltw.essentials.relief.ReliefMapBlockEntity;
import com.ltw.essentials.relief.ReliefMaps;
import com.ltw.essentials.tweaks.Refill;
import com.ltw.essentials.tweaks.Sorting;
import com.ltw.essentials.waystone.VillageWaystones;
import com.ltw.essentials.waystone.WaystoneBlockEntity;
import com.ltw.essentials.waystone.WaystoneManager;
import com.ltw.essentials.waystone.Waystones;
import com.ltw.essentials.world.TreehouseStructure;
import com.ltw.essentials.world.TreehouseStyle;
import com.ltw.essentials.world.TreehouseTier;
import com.ltw.essentials.workbench.WorkbenchBlockEntity;
import com.ltw.essentials.workbench.Workbenches;
import com.mojang.authlib.GameProfile;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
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
    // --- Helpers for the tests below ----------------------------------------------------------------
    /**
     * A stand-in player at the given spot inside the test area. It is NeoForge's fake player, whose
     * connection throws packets away. (The game-test helper's own mock player joins the server for
     * real, and then every packet this mod sends to "the client" fails for want of one.)
     */
    private static ServerPlayer serverPlayer(GameTestHelper h, BlockPos relative) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "test-player"));
        BlockPos pos = h.absolutePos(relative);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.getInventory().clearContent();
        return player;
    }

    private static int count(Player player, Item item) {
        return player.getInventory().countItem(item);
    }

    @GameTest(template = "empty9")
    public static void gravestoneHoldsDeathDrops(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = serverPlayer(h, new BlockPos(4, 2, 4));
        BlockPos pos = player.blockPosition();
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        h.assertTrue(ElytraSlot.tryEquip(player, new ItemStack(Items.ELYTRA)), "an elytra goes in the elytra slot beside a chestplate");
        // A fake player cannot die, so hand the death drops to the event the game would fire.
        List<ItemEntity> drops = new ArrayList<>();
        for (ItemStack stack : List.of(new ItemStack(Items.DIAMOND, 5), new ItemStack(Items.IRON_HELMET), player.getItemBySlot(EquipmentSlot.CHEST))) {
            drops.add(new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stack));
        }
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        LivingDropsEvent event = NeoForge.EVENT_BUS.post(new LivingDropsEvent(player, level.damageSources().generic(), drops, false));
        h.assertTrue(event.isCanceled(), "the drops are kept from falling on the ground");

        h.assertTrue(level.getBlockState(pos).is(Graves.BLOCK.get()), "a gravestone stands where the player died");
        GraveBlockEntity grave = (GraveBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(grave.itemCount() == 4, "it holds the diamonds, both armour pieces and the elytra, found " + grave.itemCount());
        h.assertTrue(grave.ownerName().equals(player.getGameProfile().getName()), "it is carved with the player's name");
        h.assertTrue(ElytraSlot.get(player).isEmpty(), "the elytra slot was emptied");

        ServerPlayer finder = serverPlayer(h, new BlockPos(4, 2, 5));
        level.getBlockState(pos).useWithoutItem(level, finder, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        h.assertTrue(level.getBlockState(pos).isAir(), "taking the items removes the gravestone");
        h.assertTrue(count(finder, Items.DIAMOND) == 5, "the diamonds come back");
        h.assertTrue(finder.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "armour goes straight back on");
        h.assertTrue(finder.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "the chestplate too");
        h.assertTrue(ElytraSlot.get(finder).is(Items.ELYTRA), "and the elytra returns to its slot");
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void elytraSlotLetsAPlayerGlideInArmour(GameTestHelper h) {
        ServerPlayer player = serverPlayer(h, new BlockPos(4, 6, 4));
        player.setOnGround(false);
        ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
        player.setItemSlot(EquipmentSlot.CHEST, chestplate);
        h.assertFalse(player.tryToStartFallFlying(), "a chestplate alone cannot glide");
        h.assertFalse(ElytraSlot.tryEquip(player, new ItemStack(Items.DIAMOND)), "only an elytra fits the slot");
        // Right-clicking with an elytra in hand puts it in the slot and leaves the chestplate on.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ELYTRA));
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        h.assertTrue(ElytraSlot.get(player).is(Items.ELYTRA) && player.getMainHandItem().isEmpty(), "using an elytra moves it from the hand to the slot");
        h.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST) == chestplate, "and the chestplate stays on");
        h.assertFalse(ElytraSlot.tryEquip(player, new ItemStack(Items.ELYTRA)), "the slot holds one elytra");
        h.assertTrue(ElytraSlot.flightStack(player, chestplate).is(Items.ELYTRA), "the slot's elytra is offered as the wings");
        h.assertTrue(player.tryToStartFallFlying() && player.isFallFlying(), "the player can now start gliding with the chestplate on");
        h.succeed();
    }

    @GameTest(template = "empty9", timeoutTicks = 140)
    public static void metalFurnaceSmeltsFaster(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos stone = h.absolutePos(new BlockPos(2, 2, 4));
        BlockPos diamond = h.absolutePos(new BlockPos(6, 2, 4));
        level.setBlock(stone, Blocks.FURNACE.defaultBlockState(), 3);
        level.setBlock(diamond, Furnaces.BLOCKS.get(FurnaceTier.DIAMOND).get().defaultBlockState(), 3);
        for (BlockPos pos : List.of(stone, diamond)) {
            AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(pos);
            furnace.setItem(0, new ItemStack(Items.RAW_IRON, 4));
            furnace.setItem(1, new ItemStack(Items.COAL, 1));
        }
        // A stone furnace needs 200 ticks an item, so after 110 it has made none and a 3x furnace has made one.
        h.runAfterDelay(110, () -> {
            AbstractFurnaceBlockEntity slow = (AbstractFurnaceBlockEntity) level.getBlockEntity(stone);
            AbstractFurnaceBlockEntity fast = (AbstractFurnaceBlockEntity) level.getBlockEntity(diamond);
            h.assertTrue(slow.getItem(2).isEmpty(), "the stone furnace is still on its first item");
            h.assertTrue(fast.getItem(2).is(Items.IRON_INGOT) && fast.getItem(2).getCount() == 1,
                "the diamond furnace has finished exactly one, found " + fast.getItem(2));
            h.assertTrue(level.getBlockState(diamond).getValue(BlockStateProperties.LIT), "and is shown lit");
            h.succeed();
        });
    }

    @GameTest(template = "empty9")
    public static void metalChestStoresAndSorts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
        level.setBlock(pos, Chests.BLOCKS.get(ChestTier.NETHERITE).get().defaultBlockState(), 3);
        TieredChestBlockEntity chest = (TieredChestBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(chest.getContainerSize() == 126, "a netherite chest has 126 slots");
        chest.setItem(125, new ItemStack(Items.COBBLESTONE, 40));
        chest.setItem(60, new ItemStack(Items.COBBLESTONE, 40));
        chest.setItem(7, new ItemStack(Items.STONE, 3));

        ServerPlayer player = serverPlayer(h, new BlockPos(4, 2, 5));
        player.getInventory().setItem(20, new ItemStack(Items.DIRT, 9));
        // A fake player cannot open a window by clicking a block, so the window is made directly.
        player.containerMenu = chest.createMenu(1, player.getInventory(), player);
        h.assertTrue(player.containerMenu instanceof TieredChestMenu, "the chest opens its own window");
        h.assertTrue(Sorting.sort(player, 0), "the chest can be sorted");
        h.assertTrue(chest.getItem(0).is(Items.STONE) && chest.getItem(0).getCount() == 3, "stone sorts first");
        h.assertTrue(chest.getItem(1).is(Items.COBBLESTONE) && chest.getItem(1).getCount() == 64, "partial stacks merge into a full one");
        h.assertTrue(chest.getItem(2).is(Items.COBBLESTONE) && chest.getItem(2).getCount() == 16, "with the remainder after it");
        h.assertTrue(chest.getItem(3).isEmpty() && chest.getItem(125).isEmpty(), "and the rest of the chest is empty");
        h.assertTrue(player.getInventory().getItem(20).is(Items.DIRT), "sorting the chest leaves the player's inventory alone");
        h.assertTrue(Sorting.sort(player, 126 + 5), "the player's main rows can be sorted too");
        h.assertTrue(player.getInventory().getItem(9).is(Items.DIRT), "which moves the dirt to the first main slot");
        player.containerMenu.removed(player);

        level.destroyBlock(pos, false);
        int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).stream().mapToInt(e -> e.getItem().getCount()).sum();
        h.assertTrue(dropped == 83, "breaking the chest spills its contents, found " + dropped);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void usedUpStackIsRefilled(GameTestHelper h) {
        ServerPlayer player = serverPlayer(h, new BlockPos(4, 2, 4));
        player.getInventory().setItem(22, new ItemStack(Items.COBBLESTONE, 40));
        player.getInventory().setItem(30, new ItemStack(Items.DIRT, 5));
        h.assertTrue(Refill.refill(player, InteractionHand.MAIN_HAND, Items.COBBLESTONE), "an empty hand is refilled from the inventory");
        h.assertTrue(player.getMainHandItem().is(Items.COBBLESTONE) && player.getMainHandItem().getCount() == 40, "with the whole spare stack");
        h.assertTrue(player.getInventory().getItem(22).isEmpty(), "which leaves its old slot");
        h.assertFalse(Refill.refill(player, InteractionHand.OFF_HAND, Items.COBBLESTONE), "nothing happens when there is no more of the item");
        h.assertFalse(Refill.refill(player, InteractionHand.MAIN_HAND, Items.DIRT), "or when the hand is not empty");
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void veinMiningTakesTheConnectedBlocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(3, 2, 4));
        BlockState ore = Blocks.IRON_ORE.defaultBlockState();
        // Three in a bent line (the last one touches only at a corner), and one more that touches nothing.
        List<BlockPos> vein = List.of(origin, origin.east(), origin.east().above().south());
        BlockPos apart = origin.east(4);
        for (BlockPos pos : vein) level.setBlock(pos, ore, 3);
        level.setBlock(apart, ore, 3);

        ServerPlayer player = serverPlayer(h, new BlockPos(3, 2, 2));
        h.assertTrue(VeinMiner.mine(player, origin, ore) == 0, "a bare hand mines no vein");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(VeinMiner.mine(player, origin, ore) == 2, "the two blocks connected to the first are broken");
        h.assertTrue(level.getBlockState(origin).is(Blocks.IRON_ORE), "the first block is left for the player's own break");
        h.assertTrue(level.getBlockState(vein.get(1)).isAir() && level.getBlockState(vein.get(2)).isAir(), "the connected ore is gone");
        h.assertTrue(level.getBlockState(apart).is(Blocks.IRON_ORE), "ore that touches nothing stays");
        h.assertTrue(player.getMainHandItem().getDamageValue() == 2, "each block wore the pickaxe once");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(0.4));
        int raw = drops.stream().filter(e -> e.getItem().is(Items.RAW_IRON)).mapToInt(e -> e.getItem().getCount()).sum();
        h.assertTrue(raw == 2, "both drops were brought to the first block, found " + raw);
        level.getEntitiesOfClass(Entity.class, new AABB(origin).inflate(4), e -> !(e instanceof Player)).forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void rightClickHarvestReplants(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos soil = h.absolutePos(new BlockPos(4, 2, 4));
        BlockPos pos = soil.above();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        level.setBlock(soil, Blocks.FARMLAND.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3), 3);
        h.assertFalse(Harvesting.harvest(level, pos, player), "a half-grown crop is left alone");
        level.setBlock(pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE), 3);
        h.assertTrue(Harvesting.harvest(level, pos, player), "a grown crop is harvested");
        BlockState after = level.getBlockState(pos);
        h.assertTrue(after.is(Blocks.WHEAT) && after.getValue(CropBlock.AGE) == 0, "and replanted");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
        h.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(Items.WHEAT)), "the wheat drops");
        drops.forEach(Entity::discard);
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void workbenchKeepsItsGrid(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
        level.setBlock(pos, Workbenches.BLOCK.get().defaultBlockState(), 3);
        WorkbenchBlockEntity bench = (WorkbenchBlockEntity) level.getBlockEntity(pos);
        ServerPlayer player = serverPlayer(h, new BlockPos(4, 2, 5));
        player.containerMenu = bench.createMenu(1, player.getInventory(), player);
        // Menu slots 1 to 9 are the grid; a square of four planks is a crafting table.
        for (int slot : new int[] {1, 2, 4, 5}) player.containerMenu.getSlot(slot).set(new ItemStack(Items.OAK_PLANKS, 2));
        h.assertTrue(player.containerMenu.getSlot(0).getItem().is(Items.CRAFTING_TABLE), "the result slot shows what the grid makes");

        player.containerMenu.removed(player);
        h.assertTrue(bench.items().get(0).is(Items.OAK_PLANKS) && bench.items().get(4).is(Items.OAK_PLANKS), "the grid stays on the table when the window closes");
        h.assertTrue(count(player, Items.OAK_PLANKS) == 0, "and is not handed back to the player");

        player.containerMenu = bench.createMenu(2, player.getInventory(), player);
        player.containerMenu.broadcastChanges();
        h.assertTrue(player.containerMenu.getSlot(0).getItem().is(Items.CRAFTING_TABLE), "reopening shows the same result");
        player.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        h.assertTrue(count(player, Items.CRAFTING_TABLE) == 2, "shift-clicking the result crafts until the grid runs out");
        h.assertTrue(bench.items().stream().allMatch(ItemStack::isEmpty), "which uses the grid up");
        player.containerMenu.removed(player);
        h.succeed();
    }

    @GameTest(template = "empty9")
    public static void newRecipesAreLoaded(GameTestHelper h) {
        var recipes = h.getLevel().getServer().getRecipeManager();
        for (String name : List.of("iron_furnace", "netherite_furnace", "iron_chest", "diamond_chest", "workbench",
            "crafting_table_from_workbench", "connected_glass", "pink_connected_glass", "pink_connected_glass_from_dye")) {
            h.assertTrue(recipes.byKey(Essentials.id(name)).isPresent(), "recipe " + name + " is loaded");
        }
        ItemStack glass = recipes.byKey(Essentials.id("connected_glass")).get().value().getResultItem(h.getLevel().registryAccess());
        h.assertTrue(glass.is(ConnectedGlass.CLEAR.get().asItem()) && glass.getCount() == 4, "four glass make four connected glass");
        h.assertTrue(ConnectedGlass.ALL.size() == 17, "there is clear glass and one for each of the 16 dyes");
        h.succeed();
    }
}
