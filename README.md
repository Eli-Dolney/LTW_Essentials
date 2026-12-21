# LTW Essentials

LTW Essentials is an experimental Minecraft **1.21.1 / NeoForge** mod that packs the modpack staples into one jar. Instead of installing thirty small mods and finding out three of them conflict, you install this one.

Everything here is an original implementation. No code or art is taken from the mods that inspired a feature.

**Client and server must both run the same version.**

## Compatibility

- Minecraft 1.21.1
- NeoForge 21.1.235 or newer 21.1.x
- Java 21
- No required mod dependencies

## Install

1. Minecraft **1.21.1**, **NeoForge 21.1.235+** (21.1 series), Java 21.
2. Put exactly one `ltwessentials-<version>.jar` in `mods/`. Do not replace the JAR while Minecraft is running.

## Features

### Waystones

- Craft a **Waystone** and place it. It is two blocks tall, gets a random name, and is activated for whoever placed it.
- Right-click a waystone you have not used before to activate it. Right-click an activated one to open the travel list and pick a destination.
- The player who placed a waystone (or an operator) can rename it from that screen, while standing at it.
- A **Warp Stone** opens the same list from anywhere, with a cooldown after each trip. The cooldown is saved with you, so logging out or dying does not reset it.
- A waystone you have activated has glowing runes and a turning crystal. One you have not yet found is dark and still, so you can tell them apart at a glance. Each player sees their own.
- Breaking a waystone removes it from everyone's list.
- Villages (plains, desert, savanna, snowy, taiga) can generate with a waystone on a small stone plinth. It belongs to nobody, so anyone can activate it and rename it. A village gets at most one, and not every village gets one.

### Backpacks

- Five tiers: leather (27 slots), iron (45), gold (63), diamond (84), netherite (105).
- Right-click to open, or press **B** to open the first backpack you are carrying without holding it.
- Upgrade by crafting a backpack with the next material. Contents and custom name carry over.
- **Sort** button merges partial stacks and orders by item.
- Backpacks cannot go inside backpacks, shulker boxes or bundles.
- **Wear it:** sneak + right-click in the air, or use the **Wear** button in the backpack window. A worn backpack shows on your back, frees its inventory slot, and is what **B** opens first. **Take off** in its window puts it back in your inventory. If you die it drops with your other items, unless `keepInventory` is on.
- **Set it down:** sneak + right-click a block to place the backpack as a block. Right-click the block to open it (one player at a time). Sneak + right-click it with an empty hand to pick it straight back up. Breaking it drops the backpack with everything still inside.

#### Backpack upgrades

Each backpack has upgrade slots in a tab on the left of its window: leather 1, iron 2, gold 3, diamond 4, netherite 5. Upgrades stay installed when the backpack is upgraded to the next tier. They work while the backpack is worn or anywhere in your inventory, not while it is placed as a block.

| Upgrade | What it does |
| --- | --- |
| Pickup | Items you pick up go into the backpack, if it already holds some of that item. |
| Magnet | Pulls dropped items and experience within 6 blocks to you. Sneak to pause it. |
| Feeding | Eats from the backpack when you are hungry. Skips food with bad effects, chorus fruit and golden apples. |
| Refill | When a stack or tool in your hand runs out, the same item is pulled from the backpack. |
| Everlasting | The backpack never despawns as a dropped item and cannot be burnt or blown up. |
| Compacting | Packs nine of an item into its storage block, such as ingots into iron blocks. Only things that can be unpacked again, and never renamed items. Waits while the backpack is open. |

**Switch an upgrade off** by right-clicking it in its slot with nothing on the cursor, and on again the same way. It stays installed and shows a red mark while it is off.

### Minimap, world map and waypoints

- Round minimap in a screen corner (`shape = "SQUARE"` in the client config brings back the square one). Terrain is drawn in the real colours of the blocks, taken from their textures and tinted by biome, with hillsides shaded and water darker where it is deep.
- Other players show on the minimap as their faces, hostile mobs as red dots and other mobs as yellow dots. N, E, S and W sit on the rim.
- Under the minimap: your coordinates, the biome you are in, and the day and time. Each line can be turned off.
- **M** opens the world map of everything you have explored. Drag to pan, scroll to zoom from 1/8x to 16x. The buttons at the top recentre on you (also **Space**), step through the layers, and turn a chunk grid on and off.
- Click a waypoint or waystone on the world map to select it. Its name, position and distance appear at the bottom with a **Delete** button (waypoints only) and, if you are allowed to use commands, a **Teleport** button.
- **Places** opens a list of every waypoint and waystone in this dimension, nearest first, with a search box. Click one to go to it on the map, or press **Enter** for the first match.
- **N** adds a waypoint where you stand. On the world map, right-click empty ground to add one or right-click a waypoint to remove it.
- A waypoint is dropped where you die.
- Activated waystones show on the minimap and world map automatically.
- Waypoint and waystone names float over their position in the world with the distance.
- **Cave layers:** when you go underground the minimap switches to a map of the caves at your height, in 16-block slices, and switches back at the surface. On the world map the **Layer** button at the top steps through the surface and every cave slice you have explored. The Nether and other roofed dimensions are always mapped this way. Shady places above ground, such as a treehouse deck under its canopy, stay on the surface map.
- Map images and waypoints are saved per world under `ltwessentials/map/` in the game folder. Map images drawn by earlier builds are left alone but no longer shown, because the colours changed: the map fills in again as you walk.

### Relief map (3D map)

- A craftable board that shows the land around it as a small 3D model built from the real terrain: hills, trees, rivers and buildings, coloured like the blocks on top.
- It goes on any face, like a map in an item frame: flat on a floor or table, on a wall (north is at the top), or under a ceiling.
- Boards placed side by side continue each other, so a wall or table of them makes one large map. A board that touches no other board starts its own map, centred on where it stands.
- Right-click to zoom out, sneak and right-click to zoom in. Each board shows 32, 64 (the default), 128 or 256 blocks a side, and every board joined to it changes with it.
- Heights are true to scale up to three quarters of a block; taller land is cut off flat at that height.
- Players inside the mapped area show as pins: red for you, white for others.
- The map keeps itself up to date while someone is within 48 blocks. It only reads chunks that are already loaded, so land nobody has been near stays blank until someone goes there.

### Player leashing

- Right-click a player with a lead to leash them. Right-click them again to let go.
- Right-click a fence while leading players to tie them to it.
- A leashed player is pulled along once the lead is taut, and can slip it by sneaking for three seconds.
- Leashes end when either player logs out, dies, changes dimension or gets too far away.

### Inventory tweaks

- Hold **Shift** and drag with the left button to move every stack the cursor passes over.
- Scroll over a stack to move items one at a time: down pushes one to the other inventory, up pulls one back.
- **Sorting:** press **R** with the cursor over a chest, barrel, shulker box, metal chest, backpack or your own inventory to sort the part you are pointing at. Partial stacks are merged and items are put in a fixed order. Storage windows also get a small sort button in the top right corner. Your hotbar, armour and crafting grids are never touched, and neither is a slot that only takes one kind of item, such as a donkey's saddle slot.
- **Refill:** when the stack in your hand runs out, or your tool breaks, the same item is moved into your hand from the rest of your inventory.

### Food information

- Gold outline on the hunger bar shows saturation.
- Holding food shows a blinking preview of the hunger it would restore.
- Food tooltips list hunger and saturation.

### Experience orbs

- Orbs that spawn close together merge into one.
- Orbs are absorbed without the vanilla delay between pickups.

### Gravestones

- When you die, everything you would have dropped goes into a gravestone where you fell, including a worn backpack and the elytra in the elytra slot. Nothing is left lying around to despawn or burn.
- The stone is carved on both faces with your name and the day you died, and the chat tells you its coordinates. With death waypoints on, the map marks it too.
- Right-click the gravestone to take everything back. The armour you were wearing goes straight back on, the rest goes to your inventory, and anything that does not fit drops at your feet.
- It keeps your experience as well: the points the game would have dropped as orbs (7 per level, at most 100) are waiting in the stone. Set `keepAllExperience = true` in the server config to keep every point instead, or `storeExperience = false` to let the orbs drop as usual.
- If the spot is solid, the gravestone goes in the nearest free space within 6 blocks. It replaces water and lava, so dying in a lava lake is safe for your items.
- No gravestone is put inside a server's spawn protection, where you could not open it. If that leaves nowhere within reach, your items drop on the ground as they would without the mod.
- Gravestones cannot be blown up or pushed by pistons. Breaking one spills what it holds.
- By default anyone can open a gravestone. Set `ownerOnly = true` in the server config to keep them for their owner and operators.
- Breaking a gravestone lets its experience out as orbs. With `keepInventory` on there is nothing to bury, so no gravestone appears.

### Metal furnaces

- Iron, gold, diamond and netherite furnaces smelt 1.5, 2, 3 and 4 times as fast as a stone furnace.
- Fuel burns faster by the same amount, so a piece of coal still smelts eight items.
- They use the ordinary furnace window and recipes, and work with hoppers and comparators like a vanilla furnace.
- **Upgrade in place:** sneak and right-click a placed furnace with a better metal furnace. It is swapped where it stands, still holding its items, heat and stored experience, and the old furnace goes to your inventory.

### Metal chests

- Iron, gold, diamond and netherite chests hold 54, 72, 105 and 126 stacks in a single block. A vanilla double chest holds 54.
- Each has a **Sort** button, works with hoppers and comparators, and keeps a name given on an anvil.
- The lid swings open while someone is looking inside.
- They do not join into double chests, so they can stand side by side.
- **Upgrade in place:** sneak and right-click a placed chest with a bigger metal chest. It is swapped where it stands with everything still inside, and the old chest goes to your inventory. This works on a single wooden chest too, but not on half of a double chest.

### Vein mining

- Hold **`** (the key left of 1) while you break a block, and every block of the same kind connected to it breaks with it: an ore vein, a tree trunk, a patch of gravel. Diagonals count.
- It only works with the right tool for the block, and takes at most 64 blocks at a time (`veinLimit` in the server config).
- Every block costs durability and hunger exactly as if you had mined it yourself. It stops before your tool breaks and when you run out of hunger.
- The drops and experience all land where the first block was.
- It does not reach into a server's spawn protection or past the world border.
- "Vein mining" shows under the crosshair while the key is held.

### Right-click harvest

- Right-click a fully grown crop to harvest it and replant it in one go. One seed from the drops is used for the replanting.
- Works on wheat, carrots, potatoes, beetroot, nether wart and cocoa, and on any modded crop built the standard way.
- A Fortune tool in your hand still gives its bonus. Sneak to use the item in your hand normally instead.

### Elytra slot

- Your inventory has an extra slot beside the off-hand slot that holds an elytra, so you can glide with a chestplate on.
- Click the slot with an elytra to put it in, or just right-click with an elytra in hand while wearing a chestplate. The slot is on the creative inventory's survival tab too.
- The wings show on your back and wear out as normal. Unbreaking and Mending both work on it there.
- It drops with your other items when you die, and into your gravestone if those are on.

### Workbench

- A crafting table that keeps what you leave on it. Close the window and the items stay in the grid, laid out on top of the table for everyone to see, with the result floating above.
- Breaking the table drops them. Hoppers cannot reach into it.
- Craft one from a crafting table, and back again, with nothing else in the grid.

### Connected glass

- Clear glass and all 16 stained colours, drawn as one sheet: glass blocks of the same colour that touch share a single border around the whole window instead of a frame on every block.
- Stained connected glass colours a beacon beam like ordinary stained glass.

### Treehouses

Villager sanctuaries built around one enormous tree. Railed, lantern-lit decks circle the trunk, each with small huts holding a bed, a workstation and a villager, and a slab staircase spirals around the trunk from the ground to the top deck. There are four tiers:

| Tier | Tree | Decks | Extras | Structure id |
| --- | --- | --- | --- | --- |
| 1. Small | jungle, trunk 5 wide and 26 tall | 1 | a lookout with two or three huts | `ltwessentials:small_jungle_treehouse` |
| 2. Large | jungle, trunk 7 wide and 42 tall | 2 | waystone on the top deck | `ltwessentials:large_jungle_treehouse` |
| 3. Giant | jungle, trunk 9 wide and 56 tall, canopy 43 across | 3 | waystone on the top deck | `ltwessentials:jungle_treehouse` |
| 4. Queen Evie's Treehouse | cherry blossom, trunk 11 wide and 72 tall, canopy 53 across | 4 | waystone named "Queen Evie's Treehouse" and a throne on the top deck | `ltwessentials:queen_evies_treehouse` |

- The three jungle tiers generate in jungle, sparse jungle and bamboo jungle. Smaller ones are more common, and a smaller one is built where the ground is too rough for a bigger one.
- **Queen Evie's Treehouse** is the top tier and is pink all over: cherry logs and planks under a cherry blossom canopy, pink glass in the hut windows, pink rugs, and pink, magenta, purple and white beds. Its throne is a seat on a quartz dais with a gold-topped back. It generates in cherry groves only.
- All of them need dry and fairly level ground, and only appear in newly generated chunks.
- Find the nearest with `/locate structure` and the id above, or `/locate structure #ltwessentials:jungle_treehouses` for a jungle one of any size. With cheats on, `/place structure` and the same id builds one in the chunk you are standing in, if the ground there is suitable.

## Default controls

All keys can be changed under Minecraft's **Controls** menu, in the LTW Essentials category.

| Key | Action |
| --- | --- |
| B | Open backpack (the worn one first) |
| Sneak + right-click with a backpack | Wear it (in the air) or set it down (on a block) |
| M | Open world map |
| N | New waypoint here |
| = | Minimap zoom in |
| - | Minimap zoom out |
| unbound | Toggle minimap |
| R (in an inventory window) | Sort the inventory under the cursor |
| ` (hold while mining) | Vein mine |

## Recipes

| Item | Pattern |
| --- | --- |
| Waystone | ender pearl on top; stone bricks, amethyst shard, stone bricks; three obsidian |
| Warp Stone | eye of ender surrounded by four amethyst shards (plus shape) |
| Leather Backpack | string, leather, string; leather, chest, leather; three leather |
| Iron, Gold, Diamond Backpack | previous backpack surrounded by eight of the material |
| Netherite Backpack | diamond backpack with a netherite ingot above and below |
| Relief Map | paper, compass, paper; paper, empty map, paper; three sticks |
| Backpack upgrades | key item on top; iron ingot, leather, iron ingot; redstone below |
| Iron Furnace, Iron Chest | a furnace or chest surrounded by eight iron ingots |
| Gold Furnace, Gold Chest | the iron one surrounded by eight gold ingots |
| Diamond Furnace | the gold one with a diamond on each side and smooth stone in the corners |
| Diamond Chest | the gold one with a diamond on each side and glass in the corners |
| Netherite Furnace, Netherite Chest | the diamond one with a netherite ingot above and below |
| Workbench | one crafting table (and a workbench alone gives the crafting table back) |
| Connected Glass | four glass in a square makes four; four stained glass makes four of that colour |
| Stained Connected Glass | eight connected glass around a dye makes eight |

A chest or furnace that is already placed does not have to be broken to be improved: craft the better one and sneak + right-click the old one with it.

Every recipe appears in the recipe book once you pick up its main ingredient, the way vanilla recipes do.

Key items: hopper (Pickup), ender pearl (Magnet), golden carrot (Feeding), chest (Refill), crying obsidian (Everlasting), piston (Compacting).

## Configuration

In the game, open **Mods**, pick LTW Essentials and press **Config** to change any setting on a screen. The per-world settings can be edited there while you are in a single-player world. The same settings live in these files:

- `config/ltwessentials-client.toml`: minimap on/off, shape, size, corner, rotation, zoom, cave layers, entity dots, compass letters, the coordinate, biome and time lines, in-world labels, death waypoints, mouse tweaks, the sort button, food information.
- `<world>/serverconfig/ltwessentials-server.toml`: waystone XP cost, Warp Stone cooldown, cross-dimension travel, how often villages get a waystone (`villageWeight`, 0 turns it off), player leashing, sneak-to-escape, orb merging, instant orb pickup, gravestones (`graves.enabled`, `graves.ownerOnly`, `graves.storeExperience`, `graves.keepAllExperience`), swapping chests and furnaces in place (`blocks.upgradeInPlace`), vein mining (`mining.veinMining`, `mining.veinLimit`), right-click harvest, inventory sorting and refill, the elytra slot. Each of the new features can be turned off there on its own.
- How often treehouses generate is data, in `data/ltwessentials/worldgen/structure_set/jungle_treehouses.json` and `queen_evies_treehouses.json`, and the biomes are in `tags/worldgen/biome/has_structure/`. A data pack can override them.

## Better installed separately

Some mods are not worth folding in. They rewrite parts of the game engine, need constant upkeep against other mods, and are already done well by people who do nothing else. Install these next to LTW Essentials if you want them:

| Mod | What it does | Why it is not built in |
| --- | --- | --- |
| [ModernFix](https://www.curseforge.com/minecraft/mc-mods/modernfix) | faster startup, less memory | patches the loading and resource code of the game and of other mods |
| [ImmediatelyFast](https://www.curseforge.com/minecraft/mc-mods/immediatelyfast) | faster HUD, text and entity drawing | replaces the low-level rendering batches |
| [EntityCulling](https://www.curseforge.com/minecraft/mc-mods/entityculling) | skips drawing entities you cannot see | runs its own visibility checks on a separate thread |
| [FastSuite](https://www.curseforge.com/minecraft/mc-mods/fastsuite) | faster recipe lookup in large packs | replaces the recipe manager's matching for every mod's recipes |
| [FastFurnace](https://www.curseforge.com/minecraft/mc-mods/fastfurnace) | furnaces remember their last recipe | vanilla 1.21.1 furnaces already do this, so there is little left to gain |
| [FastWorkbench](https://www.curseforge.com/minecraft/mc-mods/fastworkbench) | crafting tables remember their last recipe | changes every crafting window, including other mods' |
| [C2ME](https://www.curseforge.com/minecraft/mc-mods/c2me) | generates and loads chunks on several threads | deep changes to chunk threading; check that its page lists a NeoForge 1.21.1 build |
| [LambDynamicLights](https://www.curseforge.com/minecraft/mc-mods/lambdynamiclights) | held torches and glowing items light the area | hooks into the renderer's lighting, and has to keep up with Sodium and Embeddium; check for a NeoForge 1.21.1 build, or use a NeoForge dynamic lights mod |

Check each mod's page for a file that matches Minecraft 1.21.1 and NeoForge before installing. None of them is needed by LTW Essentials, and LTW Essentials changes nothing they depend on.

## Not included yet

- Metal furnaces come in the ordinary kind only. There are no metal blast furnaces or smokers.
- Vein mining has no block list. It takes whatever block you break, as long as you hold the right tool.

- Backpack upgrades can be switched on and off but have no filters.
- Village waystones and treehouses only appear in chunks generated after the mod is installed.
- Treehouses are built by code, not from structure files, so they cannot be edited in a structure block. Their sizes are the numbers in `TreehouseTier` and their blocks are in `TreehouseStyle`.
- A relief map shows the surface only, so it is of little use in the Nether, and it is drawn from flat colours rather than block textures.

## Editing the models and textures

Everything visual is a normal resource-pack file under `src/main/resources/assets/ltwessentials/`, so it can be opened in [Blockbench](https://www.blockbench.net/) (File > Open Model, format "Java Block/Item").

| What | Model | Textures |
| --- | --- | --- |
| Waystone | `models/block/waystone_lower.json` holds the whole two-block pillar | `textures/block/waystone.png` (32x32), `waystone_stone`, `waystone_gem` |
| Waystone crystal and glowing runes | `models/block/waystone_crystal.json`, `waystone_runes.json`, white and coloured by `WaystoneRenderer`; `models/item/waystone.json` has its own copy for the hand | the same |
| Backpack, placed, worn and as an item | `models/block/backpack.json`, shared by all five tiers | `textures/block/<tier>_backpack.png` (32x32) |
| Relief map board | `models/block/relief_map.json` (only the board; the terrain on it is drawn by code) | `textures/block/relief_map.png` |
| Gravestone | `models/block/gravestone.json` (the name and day are drawn by code on its north face) | `textures/block/gravestone.png`, `gravestone_face` |
| Metal furnaces | `models/block/metal_furnace.json` and `_on.json`, shared by all four metals | `textures/block/<metal>_furnace_side.png`, `_top`, `_front`, `_front_on`, `<metal>_trim`, `furnace_inside` |
| Metal chests | `models/block/metal_chest_body.json` and `metal_chest_lid.json`, drawn by `ChestRenderer`; `metal_chest.json` is both at once, for the item | `textures/block/<metal>_chest_side.png`, `_front`, `_top`, `<metal>_trim`, `chest_inside` |
| Workbench | `models/block/workbench.json` (the items on it are drawn by code) | `textures/block/workbench_top.png`, `_front`, `_side` |
| Connected glass | none: the faces are assembled by code from five tiles | `textures/block/glass/clear_*.png` and `stained_*.png` (`frame`, `along_u`, `along_v`, `dot`, `none`). The stained set is white and tinted by code. |
| Items | flat sprites, `models/item/*.json` | `textures/item/*.png` (16x16) |

- `waystone_upper.json` is intentionally empty apart from a particle texture. The lower half draws both blocks.
- The backpack's buckle side faces north in the model. The same model is drawn on the player's back.
- Java block models allow boxes from -16 to 32 on each axis, and each box can be rotated around one axis only, in steps of 22.5 degrees. Blockbench warns when a model breaks this.
- What you can click and collide with is set in code, not by the model: `WaystoneBlock`, `BackpackBlock`, `ReliefMapBlock`, `GraveBlock` and `TieredChestBlock` each define their shape. If a remodel changes the outline a lot, those should be changed to match.
- The textures are painted by `tools/art.py`, from a palette of six shades per material. The models are written by `tools/gen_assets.py`.
- `tools/gen_assets.py` never overwrites a texture or model that already exists, so edited art is safe. Delete a file to have its placeholder regenerated, or pass `--force-art` to regenerate all of them.

## Building

```
./gradlew build
```

The jar lands in `build/libs/`. `./gradlew runClient` starts a development client, and `./gradlew runGameTestServer` runs the headless tests in `EssentialsGameTests`.

The mod version is set once, as `mod_version` in `gradle.properties`. The jar name and `neoforge.mods.toml` both read it.

Recipes, loot tables, tags, world generation files and the language file are generated by `python tools/gen_assets.py .` (needs Pillow). For those, edit the script, not the generated files. The same script draws placeholder textures and models, but only where none exist yet. See "Editing the models and textures".

## Project layout

- `com.ltw.essentials.Essentials` is the entry point. It owns the shared registries and the creative tab, which lists every registered item automatically.
- `EssentialsConfig` holds every setting. `EssentialsClient` is the client-only entry point and registers the settings screen.
- Each feature has its own package: `waystone`, `backpack`, `leash`, `map`, `relief` (the 3D map), `tweaks` (mouse tweaks, sorting, refill), `food`, `xp`, `world` (the treehouses), `grave`, `furnace`, `chest`, `upgrade` (swapping chests and furnaces in place), `mining`, `farming`, `elytra`, `workbench`, `glass`. Client-only code sits in a `client` subpackage or a client-only class.
- `com.ltw.essentials.mixin` holds the mod's only mixins, three small ones listed in `ltwessentials.mixins.json`. They let the game's glide checks see the elytra slot. Everything else uses NeoForge events.

## License

MIT
