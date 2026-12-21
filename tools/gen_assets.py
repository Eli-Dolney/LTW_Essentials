"""Generates textures, models, blockstates, loot tables, recipes, tags, worldgen and lang for LTW Essentials.

Run from the project root:  python tools/gen_assets.py .

The textures themselves are painted in art.py, next to this file.

Textures and models are art: they are written only when the file is missing, so anything
redrawn by hand or remodelled in Blockbench is left alone. Pass --force-art to overwrite them
with the generated placeholders again. Everything else is rewritten on every run.
"""
import gzip
import json
import os
import struct
import sys

from PIL import Image

import art

ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
FORCE_ART = "--force-art" in sys.argv
ROOT = ARGS[0] if ARGS else "."
NS = "ltwessentials"
A = os.path.join(ROOT, "src/main/resources/assets", NS)
D = os.path.join(ROOT, "src/main/resources/data", NS)
MC = os.path.join(ROOT, "src/main/resources/data/minecraft")
TIERS = ["leather", "iron", "gold", "diamond", "netherite"]
METALS = TIERS[1:]
CLEAR = (0, 0, 0, 0)


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def keep_art(path):
    """True when an art file is already there and should be left as it is."""
    return os.path.exists(path) and not FORCE_ART


def model(path, obj):
    if not keep_art(path):
        write(path, obj)

DYES = {
    "white": "White", "orange": "Orange", "magenta": "Magenta", "light_blue": "Light Blue", "yellow": "Yellow",
    "lime": "Lime", "pink": "Pink", "gray": "Gray", "light_gray": "Light Gray", "cyan": "Cyan", "purple": "Purple",
    "blue": "Blue", "brown": "Brown", "green": "Green", "red": "Red", "black": "Black",
}


# --- Textures ------------------------------------------------------------------------------------
# Faint diagonal glints, the same in every glass tile so that quarters cut from different tiles still line up.
GLINTS = {(2, 5), (3, 4), (4, 3), (5, 2), (10, 13), (11, 12), (12, 11), (13, 10), (12, 13), (13, 12)}


def glass_tile(kind, stained):
    """One of the five tiles a connected glass face is assembled from. See ConnectedGlassModel."""
    def framed(x, y):
        if kind == "frame":
            return x in (0, 15) or y in (0, 15)
        if kind == "along_u":
            return y in (0, 15)
        if kind == "along_v":
            return x in (0, 15)
        if kind == "dot":
            return x in (0, 15) and y in (0, 15)
        return False

    def fn(x, y):
        if stained:  # white, coloured in game by the block's dye
            if framed(x, y):
                return (255, 255, 255, 225)
            return (255, 255, 255, 150 if (x, y) in GLINTS else 105)
        if framed(x, y):
            return (214, 234, 240, 255)
        return (236, 246, 250, 255) if (x, y) in GLINTS else CLEAR

    return fn


def save(name, img):
    path = os.path.join(A, "textures", name + ".png")
    if not keep_art(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        img.save(path)


def save_tile(name, fn):
    img = Image.new("RGBA", (16, 16))
    img.putdata([fn(x, y) for y in range(16) for x in range(16)])
    save(name, img)


for name, canvas in art.textures().items():
    save(name, canvas.img)
for kind in ("frame", "along_u", "along_v", "dot", "none"):
    save_tile(f"block/glass/clear_{kind}", glass_tile(kind, False))
    save_tile(f"block/glass/stained_{kind}", glass_tile(kind, True))


# --- Models and blockstates ----------------------------------------------------------------------
SIDES = "north south east west"
ALL = SIDES + " up down"
FACING = (("north", 0), ("east", 90), ("south", 180), ("west", 270))
GLOW = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}


def faces(texture, names=ALL, uv=None, cull=False):
    """Faces that share a texture. Without ``uv`` the game projects the texture straight through the block."""
    return {n: {**({"uv": uv} if uv else {}), "texture": texture, **({"cullface": n} if cull else {})} for n in names.split()}


def box(start, end, *groups, **extra):
    """One element. Later groups of faces win over earlier ones."""
    merged = {}
    for group in groups:
        merged.update(group)
    return {"from": start, "to": end, **extra, "faces": merged}


def block_model(name, textures, elements=None, parent="minecraft:block/block", **extra):
    model(os.path.join(A, f"models/block/{name}.json"),
          {"parent": parent, **extra, "textures": textures, **({"elements": elements} if elements else {})})


def item_model(name, obj):
    model(os.path.join(A, f"models/item/{name}.json"), obj)


def block_item(name, parent=None):
    item_model(name, {"parent": parent or f"{NS}:block/{name}"})


def tex(name):
    return f"{NS}:block/{name}"


def turned(model_name, turn):
    return {"model": model_name, **({"y": turn} if turn else {})}


def facing_state(name, target=None):
    write(os.path.join(A, f"blockstates/{name}.json"), {"variants": {
        f"facing={facing}": turned(tex(target or name), turn) for facing, turn in FACING}})


def sheet(x, y, w, h):
    """Pixel rectangle on a 32x32 sheet as model UVs, which always run 0 to 16."""
    return [x / 2, y / 2, (x + w) / 2, (y + h) / 2]


# Waystone. The lower half's model is the whole two-block pillar (y 0 to 32), so it opens as one piece in
# Blockbench. The upper half draws nothing; it only supplies break particles. The crystal and the light in
# the runes depend on who is looking, so WaystoneRenderer draws them from the two models after this one.
def runes(glow_only=False, **extra):
    grow = 0.02 if glow_only else 0
    uv = sheet(16, 0, 8, 17) if glow_only else sheet(0, 0, 8, 17)
    group = faces("#pillar", SIDES, uv)
    if glow_only:
        for face in group.values():
            face["tintindex"] = 0
    return box([4 - grow, 5, 4 - grow], [12 + grow, 22, 12 + grow], group, **extra)


WAYSTONE_TEX = {"particle": tex("waystone_stone"), "stone": tex("waystone_stone"), "pillar": tex("waystone")}
WAYSTONE = [
    box([0, 0, 0], [16, 3, 16], faces("#stone")),
    box([2, 3, 2], [14, 5, 14], faces("#stone", SIDES, [2, 13, 14, 15]), faces("#stone", "up", [2, 2, 14, 14])),
    runes(),
    *[box([x, 5, z], [x + 2, 22, z + 2], faces("#pillar", SIDES, sheet(8, 0, 2, 17))) for x in (3, 11) for z in (3, 11)],
    box([2, 22, 2], [14, 24, 14], faces("#pillar", SIDES, sheet(0, 18, 12, 2)), faces("#stone", "up down", [2, 2, 14, 14])),
    *[box([x, 24, z], [x + 2, 28, z + 2], faces("#pillar", SIDES, sheet(10, 0, 2, 4)), faces("#pillar", "up", sheet(10, 0, 2, 1)))
      for x in (2, 12) for z in (2, 12)],
]
block_model("waystone_lower", WAYSTONE_TEX, WAYSTONE)
model(os.path.join(A, "models/block/waystone_upper.json"), {"textures": {"particle": tex("waystone_stone")}})
block_model("waystone_runes", {"pillar": tex("waystone"), "particle": tex("waystone_stone")}, [runes(glow_only=True)])
CRYSTAL = faces("#gem", ALL, [0, 0, 8, 8])
block_model("waystone_crystal", {"gem": tex("waystone_gem"), "particle": tex("waystone_gem")}, [
    box([5.5, 5.5, 5.5], [10.5, 10.5, 10.5], {n: {**f, "tintindex": 0} for n, f in CRYSTAL.items()})])
write(os.path.join(A, "blockstates/waystone.json"), {"variants": {
    "half=lower": {"model": tex("waystone_lower")},
    "half=upper": {"model": tex("waystone_upper")},
}})
# In the hand there is no renderer to add the crystal, so the item's model has its own, already coloured.
TEAL = {**GLOW, "color": "FF5CF0E6"}


def display(gui, hand, ground, fixed, lift=0.0, gui_y=0.0):
    return {
        "gui": {"rotation": [30, 225, 0], "translation": [0, gui_y, 0], "scale": [gui] * 3},
        "ground": {"translation": [0, 3, 0], "scale": [ground] * 3},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, lift, 0], "scale": [fixed] * 3},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5 + lift, 0], "scale": [hand] * 3},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, lift, 0], "scale": [hand] * 3},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, lift, 0], "scale": [hand] * 3},
    }


item_model("waystone", {
    "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
    "textures": {**WAYSTONE_TEX, "gem": tex("waystone_gem")},
    "elements": WAYSTONE + [
        runes(glow_only=True, neoforge_data=TEAL),
        box([5.5, 25.5, 5.5], [10.5, 30.5, 10.5], CRYSTAL, neoforge_data=TEAL,
            rotation={"origin": [8, 28, 8], "axis": "y", "angle": 45})],
    "display": display(0.42, 0.28, 0.2, 0.36, -2.5, -3.0),
})

# Backpack. One shape for every tier; each tier's model only swaps the texture. North is the buckle side.
PACK = {name: sheet(*rect) for name, rect in {
    "front": (0, 0, 10, 9), "back": (10, 0, 10, 9), "side": (20, 0, 6, 9), "bottom": (0, 9, 10, 6),
    "flap_front": (10, 9, 11, 5), "flap_side": (21, 9, 7, 5), "flap_top": (0, 15, 11, 7),
    "pocket": (11, 15, 6, 5), "pocket_edge": (17, 15, 2, 5), "pocket_side": (19, 15, 4, 5), "pocket_top": (11, 20, 6, 2),
    "strap": (23, 14, 2, 10), "strap_edge": (25, 14, 1, 10), "roll": (0, 22, 12, 3), "roll_end": (12, 22, 3, 3),
    "clasp": (26, 0, 2, 3), "cap": (26, 3, 2, 2),
}.items()}


def pack(names, region):
    return faces("#pack", names, PACK[region])


block_model("backpack", {"pack": tex("leather_backpack"), "particle": "#pack"}, [
    box([3, 0, 5], [13, 9, 11], pack("north", "front"), pack("south", "back"), pack("east west", "side"), pack("down", "bottom")),
    box([2.5, 7.8, 4.5], [13.5, 12.5, 11.3], pack("north south", "flap_front"), pack("east west", "flap_side"),
        pack("up", "flap_top"), pack("down", "bottom")),
    box([5, 0.8, 3.4], [11, 5.8, 5], pack("north", "pocket"), pack("east west", "pocket_edge"), pack("up down", "pocket_top")),
    box([1.4, 0.6, 6], [3, 5.6, 10], pack("west", "pocket_side"), pack("north south", "pocket_edge"), pack("up down", "pocket_top")),
    box([13, 0.6, 6], [14.6, 5.6, 10], pack("east", "pocket_side"), pack("north south", "pocket_edge"), pack("up down", "pocket_top")),
    box([7, 6.6, 3.9], [9, 9.6, 4.6], pack(ALL, "clasp")),
    box([2.2, 7.5, 4.2], [4.2, 9.5, 6.2], pack(ALL, "cap")),
    box([11.8, 7.5, 4.2], [13.8, 9.5, 6.2], pack(ALL, "cap")),
    box([2, 12.5, 6.4], [14, 15.5, 9.4], pack("north south up down", "roll"), pack("east west", "roll_end")),
    *[box([x, 1, 11], [x + 2, 11, 12], pack("south", "strap"), pack("east west", "strap_edge"), pack("up down", "clasp"))
      for x in (4, 10)],
])
for tier in TIERS:
    block_model(f"{tier}_backpack", {"pack": tex(f"{tier}_backpack")}, parent=tex("backpack"))
    facing_state(f"{tier}_backpack")
    item_model(f"{tier}_backpack", {"parent": tex(f"{tier}_backpack"), "display": display(0.82, 0.5, 0.4, 0.75)})

# The relief map's board. The terrain on top is drawn by code (ReliefMapRenderer), not by this model.
block_model("relief_map", {"board": tex("relief_map"), "particle": tex("relief_map")}, [
    box([0, 0, 0], [16, 1, 16], faces("#board")),
    box([0, 1, 0], [16, 2, 1], faces("#board", SIDES + " up")),
    box([0, 1, 15], [16, 2, 16], faces("#board", SIDES + " up")),
    box([0, 1, 1], [1, 2, 15], faces("#board", "east west up")),
    box([15, 1, 1], [16, 2, 15], faces("#board", "east west up")),
])
write(os.path.join(A, "blockstates/relief_map.json"), {"variants": {
    f"facing={facing}": {"model": f"{NS}:block/relief_map", **turn}
    for facing, turn in (("up", {}), ("down", {"x": 180}), ("north", {"x": 90}), ("east", {"x": 90, "y": 90}),
                         ("south", {"x": 90, "y": 180}), ("west", {"x": 90, "y": 270}))}})

# Gravestone: two steps, a headstone with a rounded top, a mound of turned earth and a flower. North is the front.
FLOWER = faces("#flower", "north south", [0, 0, 16, 16])
block_model("gravestone", {
    "stone": tex("gravestone"), "face": tex("gravestone_face"), "earth": "minecraft:block/coarse_dirt",
    "flower": "minecraft:block/poppy", "particle": tex("gravestone")}, [
    box([1, 0, 3], [15, 2, 13], faces("#stone")),
    box([2, 2, 5], [14, 3, 11], faces("#stone", SIDES + " up")),
    box([3, 3, 6], [13, 12, 10], faces("#stone", "east west up"), faces("#face", "north south")),
    box([4, 12, 6], [12, 14, 10], faces("#stone", "east west up"), faces("#face", "north south")),
    box([5, 14, 6], [11, 15, 10], faces("#stone", "east west up"), faces("#face", "north south")),
    box([3, 0, 0.5], [13, 1, 3], faces("#earth", "north east west up")),
    box([0.5, 1.5, 4], [6.5, 7.5, 4], FLOWER, shade=False, rotation={"origin": [3.5, 2, 4], "axis": "y", "angle": 45}),
    box([0.5, 1.5, 4], [6.5, 7.5, 4], FLOWER, shade=False, rotation={"origin": [3.5, 2, 4], "axis": "y", "angle": -45}),
], render_type="minecraft:cutout")
facing_state("gravestone")

# Metal furnace: a full block with a firebox cut six pixels into the front, and a lip and grille over it.
RAIL, BAR, CAP, LATCH = [0, 9, 10, 11], [7, 0, 8, 7], [0, 0, 3, 3], [4, 0, 6, 4]


def outer(names):
    return {**faces("#side", names, cull=True), **({"up": {"texture": "#top", "cullface": "up"}} if "up" in names.split() else {}),
            **({"down": {"texture": "#top", "cullface": "down"}} if "down" in names.split() else {})}


FRONT = faces("#front", "north", cull=True)
FURNACE = [
    box([0, 0, 6], [16, 16, 16], outer("south east west up down"), faces("#inside", "north")),
    box([0, 0, 0], [16, 2, 6], FRONT, outer("east west down"), faces("#inside", "up")),
    box([0, 9, 0], [16, 16, 6], FRONT, outer("east west up"), faces("#inside", "down")),
    box([0, 2, 0], [4, 9, 6], FRONT, outer("west"), faces("#inside", "east")),
    box([12, 2, 0], [16, 9, 6], FRONT, outer("east"), faces("#inside", "west")),
    box([3, 9, -0.6], [13, 10, 0.4], faces("#trim", ALL, RAIL)),
    box([3, 1.2, -0.6], [13, 2.2, 0.4], faces("#trim", ALL, RAIL)),
    *[box([x, 2, 0.6], [x + 0.8, 9, 1.4], faces("#trim", SIDES, BAR)) for x in (5.4, 7.6, 9.8)],
]
FIRE = [
    box([4, 2, 1.8], [12, 2.6, 6], faces("#embers", "north up"), neoforge_data=GLOW),
    box([4, 2.4, 3], [12, 9, 3], faces("#fire", "north", [0, 2, 16, 16]), shade=False, neoforge_data=GLOW),
    box([4, 2.4, 4.8], [12, 9, 4.8], faces("#fire", "north", [16, 0, 0, 16]), shade=False, neoforge_data=GLOW),
]
FURNACE_TEX = {"particle": "#side", "inside": tex("furnace_inside")}
block_model("metal_furnace", FURNACE_TEX, FURNACE)
block_model("metal_furnace_on", {**FURNACE_TEX, "fire": "minecraft:block/campfire_fire", "embers": "minecraft:block/magma"},
            FURNACE + FIRE, render_type="minecraft:cutout")

# Metal chest. The body and lid are separate models so that ChestRenderer can swing the lid; the item uses
# both at once. The body is hollow, for when the lid is up.
def caps(y):
    return [box([x, y, z], [x + 3, y + 3, z + 3], faces("#trim", ALL, CAP)) for x in (0.6, 12.4) for z in (0.6, 12.4)]


RIM = [1, 7, 15, 8]
CHEST_BODY = [
    box([1, 0, 1], [15, 1, 15], faces("#top", "down"), faces("#inside", "up")),
    box([1, 0, 1], [15, 9, 2], faces("#front", "north"), faces("#inside", "south"), faces("#side", "up", RIM)),
    box([1, 0, 14], [15, 9, 15], faces("#side", "south"), faces("#inside", "north"), faces("#side", "up", RIM)),
    box([1, 0, 1], [2, 9, 15], faces("#side", "west"), faces("#inside", "east"), faces("#side", "up", RIM)),
    box([14, 0, 1], [15, 9, 15], faces("#side", "east"), faces("#inside", "west"), faces("#side", "up", RIM)),
    *caps(-0.0),
]
CHEST_LID = [
    box([1, 9, 1], [15, 14, 15], faces("#side", SIDES), faces("#front", "north"), faces("#top", "up"), faces("#inside", "down")),
    *caps(11.4),
    box([7, 7, 0], [9, 11, 1], faces("#trim", ALL, LATCH)),
]
CHEST_TEX = {"particle": "#side", "inside": tex("chest_inside")}
block_model("metal_chest", CHEST_TEX, CHEST_BODY + CHEST_LID)
block_model("metal_chest_body", CHEST_TEX, CHEST_BODY)
block_model("metal_chest_lid", CHEST_TEX, CHEST_LID)

for metal in METALS:
    for lit in ("", "_on"):
        block_model(f"{metal}_furnace{lit}", {
            "top": tex(f"{metal}_furnace_top"), "front": tex(f"{metal}_furnace_front{lit}"), "side": tex(f"{metal}_furnace_side"),
            "trim": tex(f"{metal}_trim")}, parent=tex(f"metal_furnace{lit}"))
    write(os.path.join(A, f"blockstates/{metal}_furnace.json"), {"variants": {
        f"facing={facing},lit={lit}": turned(tex(f"{metal}_furnace") + ("_on" if lit == "true" else ""), turn)
        for facing, turn in FACING for lit in ("false", "true")}})
    block_item(f"{metal}_furnace")
    for part in ("", "_body", "_lid"):
        block_model(f"{metal}_chest{part}", {
            "side": tex(f"{metal}_chest_side"), "front": tex(f"{metal}_chest_front"), "top": tex(f"{metal}_chest_top"),
            "trim": tex(f"{metal}_trim")}, parent=tex(f"metal_chest{part}"))
    facing_state(f"{metal}_chest")
    block_item(f"{metal}_chest")

# Workbench: a table top on four legs around a recessed cabinet with drawers in front and tools hung at the sides.
# The rails between the legs reach the edge of the block. It counts as a full block, so the game does not draw the
# ground under it, and any gap down there would show the sky.
KNOB = faces("#knob", ALL, LATCH)
block_model("workbench", {
    "particle": tex("workbench_side"), "top": tex("workbench_top"), "front": tex("workbench_front"), "side": tex("workbench_side"),
    "knob": tex("gold_trim")}, [
    box([0, 12, 0], [16, 16, 16], faces("#side", SIDES + " down", cull=True), faces("#top", "up", cull=True), faces("#side", "down")),
    *[box([x, 0, z], [x + 3, 12, z + 3], faces("#side", SIDES + " down")) for x in (0, 13) for z in (0, 13)],
    box([1, 1, 1], [15, 12, 15], faces("#front", "north south"), faces("#side", "east west")),
    box([3, 0, 0], [13, 2, 16], faces("#side", "north south up down")),
    box([0, 0, 3], [16, 2, 13], faces("#side", "east west up down")),
    *[box([7.4, y, z], [8.6, y + 1, z + 0.8], KNOB) for y in (3.5, 8.5) for z in (0.2, 15)],
])
write(os.path.join(A, "blockstates/workbench.json"), {"variants": {"": {"model": tex("workbench")}}})
block_item("workbench")

# Connected glass. These models are what the item shows; in the world ConnectedGlassModel replaces them.
model(os.path.join(A, "models/block/connected_glass.json"), {
    "parent": "minecraft:block/cube_all", "render_type": "minecraft:cutout",
    "textures": {"all": f"{NS}:block/glass/clear_frame"},
})
model(os.path.join(A, "models/block/stained_connected_glass.json"), {
    "parent": "minecraft:block/block", "render_type": "minecraft:translucent",
    "textures": {"all": f"{NS}:block/glass/stained_frame", "particle": f"{NS}:block/glass/stained_frame"},
    "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {
        side: {"texture": "#all", "cullface": side, "tintindex": 0}
        for side in ("north", "south", "east", "west", "up", "down")}}],
})
GLASS = {"connected_glass": "connected_glass", **{f"{dye}_connected_glass": "stained_connected_glass" for dye in DYES}}
for glass, shape in GLASS.items():
    write(os.path.join(A, f"blockstates/{glass}.json"), {"variants": {"": {"model": f"{NS}:block/{shape}"}}})
    block_item(glass, f"{NS}:block/{shape}")

FLAT_ITEMS = ["relief_map", "warp_stone"] + [f"{u}_upgrade" for u in art.UPGRADES]
for item in FLAT_ITEMS:
    item_model(item, {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{item}"}})

# --- Loot, tags, recipes -------------------------------------------------------------------------
write(os.path.join(D, "loot_table/blocks/waystone.json"), {
    "type": "minecraft:block",
    "pools": [{
        "rolls": 1,
        "entries": [{
            "type": "minecraft:item",
            "name": f"{NS}:waystone",
            "conditions": [{"condition": "minecraft:block_state_property", "block": f"{NS}:waystone",
                            "properties": {"half": "lower"}}],
        }],
    }],
})
write(os.path.join(D, "loot_table/blocks/relief_map.json"), {
    "type": "minecraft:block",
    "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:relief_map"}]}],
})


def drops_itself(name, keep_name=False):
    entry = {"type": "minecraft:item", "name": f"{NS}:{name}"}
    if keep_name:  # a chest or furnace renamed in an anvil keeps its name when broken
        entry["functions"] = [{"function": "minecraft:copy_components", "source": "block_entity",
                               "include": ["minecraft:custom_name"]}]
    write(os.path.join(D, f"loot_table/blocks/{name}.json"), {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [entry],
                   "conditions": [{"condition": "minecraft:survives_explosion"}]}],
    })


METAL_BLOCKS = [f"{metal}_{kind}" for metal in METALS for kind in ("furnace", "chest")]
for name in METAL_BLOCKS:
    drops_itself(name, keep_name=True)
drops_itself("workbench")
for glass in GLASS:
    drops_itself(glass)


def tag(root, path, names):
    write(os.path.join(root, f"tags/{path}.json"), {"replace": False, "values": [f"{NS}:{n}" for n in names]})


COMMON = os.path.join(ROOT, "src/main/resources/data/c")
tag(MC, "block/mineable/pickaxe", ["waystone", "gravestone"] + METAL_BLOCKS)
tag(MC, "block/mineable/axe", ["relief_map", "workbench"])
tag(MC, "block/impermeable", list(GLASS))
for kind in ("block", "item"):
    tag(COMMON, f"{kind}/glass_blocks", list(GLASS))
    tag(COMMON, f"{kind}/player_workstations/crafting_tables", ["workbench"])
    tag(COMMON, f"{kind}/chests", [f"{metal}_chest" for metal in METALS])


def unlock(name, item):
    """The recipe shows up in the recipe book once the player has picked up `item`, as vanilla recipes do."""
    write(os.path.join(D, f"advancement/recipes/{name}.json"), {
        "parent": "minecraft:recipes/root",
        "criteria": {
            "has_item": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": item}]}},
            "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": f"{NS}:{name}"}},
        },
        "requirements": [["has_the_recipe", "has_item"]],
        "rewards": {"recipes": [f"{NS}:{name}"]},
    })


def shaped(name, pattern, key, result, kind="minecraft:crafting_shaped", count=1, category="misc", unlocked_by=None):
    write(os.path.join(D, f"recipe/{name}.json"), {
        "type": kind,
        "category": category,
        "pattern": pattern,
        "key": {k: {"item": v} for k, v in key.items()},
        "result": {"id": result, "count": count},
    })
    # "B" is the block or backpack being improved, which says more than the metal around it.
    unlock(name, unlocked_by or key.get("B") or next(iter(key.values())))


def shapeless(name, ingredients, result, count=1, category="misc"):
    write(os.path.join(D, f"recipe/{name}.json"), {
        "type": "minecraft:crafting_shapeless",
        "category": category,
        "ingredients": [{"item": i} for i in ingredients],
        "result": {"id": result, "count": count},
    })
    unlock(name, ingredients[0])


# Each grade of furnace and chest is made from the grade below it, starting from the vanilla block.
RING = ["MMM", "MBM", "MMM"]
for kind, start, filler in (("furnace", "minecraft:furnace", "minecraft:smooth_stone"), ("chest", "minecraft:chest", "minecraft:glass")):
    shaped(f"iron_{kind}", RING, {"M": "minecraft:iron_ingot", "B": start}, f"{NS}:iron_{kind}")
    shaped(f"gold_{kind}", RING, {"M": "minecraft:gold_ingot", "B": f"{NS}:iron_{kind}"}, f"{NS}:gold_{kind}")
    shaped(f"diamond_{kind}", ["FDF", "DBD", "FDF"],
           {"F": filler, "D": "minecraft:diamond", "B": f"{NS}:gold_{kind}"}, f"{NS}:diamond_{kind}")
    shaped(f"netherite_{kind}", [" N ", " B ", " N "],
           {"N": "minecraft:netherite_ingot", "B": f"{NS}:diamond_{kind}"}, f"{NS}:netherite_{kind}")
# A crafting table turns into a workbench and back, one for one.
shapeless("workbench", ["minecraft:crafting_table"], f"{NS}:workbench")
shapeless("crafting_table_from_workbench", [f"{NS}:workbench"], "minecraft:crafting_table")
# Four glass make four connected glass. Stained glass keeps its colour, and clear connected glass can be dyed.
shaped("connected_glass", ["GG", "GG"], {"G": "minecraft:glass"}, f"{NS}:connected_glass", count=4, category="building")
for dye in DYES:
    shaped(f"{dye}_connected_glass", ["GG", "GG"], {"G": f"minecraft:{dye}_stained_glass"}, f"{NS}:{dye}_connected_glass", count=4,
           category="building")
    shaped(f"{dye}_connected_glass_from_dye", ["GGG", "GDG", "GGG"],
           {"G": f"{NS}:connected_glass", "D": f"minecraft:{dye}_dye"}, f"{NS}:{dye}_connected_glass", count=8, category="building")


shaped("waystone", [" E ", "SAS", "OOO"],
       {"E": "minecraft:ender_pearl", "S": "minecraft:stone_bricks", "A": "minecraft:amethyst_shard",
        "O": "minecraft:obsidian"}, f"{NS}:waystone", unlocked_by="minecraft:ender_pearl")
shaped("relief_map", ["PCP", "PMP", "SSS"],
       {"P": "minecraft:paper", "C": "minecraft:compass", "M": "minecraft:map", "S": "minecraft:stick"}, f"{NS}:relief_map",
       unlocked_by="minecraft:map")
shaped("warp_stone", [" A ", "AEA", " A "],
       {"A": "minecraft:amethyst_shard", "E": "minecraft:ender_eye"}, f"{NS}:warp_stone", unlocked_by="minecraft:ender_eye")
shaped("leather_backpack", ["SLS", "LCL", "LLL"],
       {"S": "minecraft:string", "L": "minecraft:leather", "C": "minecraft:chest"}, f"{NS}:leather_backpack",
       unlocked_by="minecraft:leather")
UPGRADE = f"{NS}:backpack_upgrade"
shaped("iron_backpack", ["III", "IBI", "III"],
       {"I": "minecraft:iron_ingot", "B": f"{NS}:leather_backpack"}, f"{NS}:iron_backpack", UPGRADE)
shaped("gold_backpack", ["III", "IBI", "III"],
       {"I": "minecraft:gold_ingot", "B": f"{NS}:iron_backpack"}, f"{NS}:gold_backpack", UPGRADE)
shaped("diamond_backpack", ["III", "IBI", "III"],
       {"I": "minecraft:diamond", "B": f"{NS}:gold_backpack"}, f"{NS}:diamond_backpack", UPGRADE)
shaped("netherite_backpack", [" I ", " B ", " I "],
       {"I": "minecraft:netherite_ingot", "B": f"{NS}:diamond_backpack"}, f"{NS}:netherite_backpack", UPGRADE)

for upgrade, top in (("pickup", "minecraft:hopper"), ("magnet", "minecraft:ender_pearl"), ("feeding", "minecraft:golden_carrot"),
                     ("refill", "minecraft:chest"), ("everlasting", "minecraft:crying_obsidian"),
                     ("compacting", "minecraft:piston")):
    shaped(f"{upgrade}_upgrade", [" T ", "ILI", " R "],
           {"T": top, "I": "minecraft:iron_ingot", "L": "minecraft:leather", "R": "minecraft:redstone"}, f"{NS}:{upgrade}_upgrade",
           unlocked_by=f"{NS}:leather_backpack")

# --- World generation ----------------------------------------------------------------------------
# Three sizes of treehouse share one structure set, so they never crowd each other. The giant one keeps
# the id it had before there were tiers. Smaller ones are commoner, and the game falls back to them
# where the ground is too rough for a bigger one.
TREEHOUSES = (("small_jungle_treehouse", "small", 5), ("large_jungle_treehouse", "large", 3), ("jungle_treehouse", "giant", 2))
for name, tier, weight in TREEHOUSES:
    write(os.path.join(D, f"worldgen/structure/{name}.json"), {
        "type": f"{NS}:treehouse",
        "tier": tier,
        "biomes": f"#{NS}:has_structure/jungle_treehouse",
        "step": "surface_structures",
        "spawn_overrides": {},
        "terrain_adaptation": "none",
    })
write(os.path.join(D, "worldgen/structure_set/jungle_treehouses.json"), {
    "structures": [{"structure": f"{NS}:{name}", "weight": weight} for name, tier, weight in TREEHOUSES],
    "placement": {"type": "minecraft:random_spread", "spacing": 28, "separation": 12, "salt": 1920384756},
})
# For "/locate structure #ltwessentials:jungle_treehouses", which finds the nearest of any size.
write(os.path.join(D, "tags/worldgen/structure/jungle_treehouses.json"),
      {"values": [f"{NS}:{name}" for name, tier, weight in TREEHOUSES]})
# Queen Evie's Treehouse, the top tier, is a cherry tree and has cherry groves to itself.
write(os.path.join(D, "worldgen/structure/queen_evies_treehouse.json"), {
    "type": f"{NS}:treehouse",
    "tier": "queen",
    "biomes": f"#{NS}:has_structure/queen_evies_treehouse",
    "step": "surface_structures",
    "spawn_overrides": {},
    "terrain_adaptation": "none",
})
write(os.path.join(D, "worldgen/structure_set/queen_evies_treehouses.json"), {
    "structures": [{"structure": f"{NS}:queen_evies_treehouse", "weight": 1}],
    "placement": {"type": "minecraft:random_spread", "spacing": 20, "separation": 10, "salt": 1407198255},
})
write(os.path.join(D, "tags/worldgen/biome/has_structure/queen_evies_treehouse.json"), {"values": ["minecraft:cherry_grove"]})
write(os.path.join(D, "tags/worldgen/biome/has_structure/jungle_treehouse.json"),
      {"values": ["minecraft:jungle", "minecraft:sparse_jungle", "minecraft:bamboo_jungle"]})


# The village plinth is a structure file, which is gzipped NBT. This writes just the tag kinds it needs.
class Int(int):
    pass


class Byte(int):
    pass


def nbt_payload(value):
    if isinstance(value, Byte):
        return 1, struct.pack(">b", value)
    if isinstance(value, Int):
        return 3, struct.pack(">i", value)
    if isinstance(value, str):
        raw = value.encode("utf-8")
        return 8, struct.pack(">H", len(raw)) + raw
    if isinstance(value, list):
        parts = [nbt_payload(v) for v in value]
        kind = parts[0][0] if parts else 0
        return 9, struct.pack(">bi", kind, len(parts)) + b"".join(p[1] for p in parts)
    if isinstance(value, dict):
        out = b""
        for key, item in value.items():
            kind, payload = nbt_payload(item)
            name = key.encode("utf-8")
            out += struct.pack(">bH", kind, len(name)) + name + payload
        return 10, out + b"\x00"
    raise TypeError(type(value))


def structure(path, size, blocks):
    """blocks: list of (x, y, z, block name, properties dict, block-entity nbt or None)."""
    palette, entries = [], []
    for x, y, z, name, props, nbt in blocks:
        state = {"Name": name}
        if props:
            state["Properties"] = dict(props)
        if state not in palette:
            palette.append(state)
        entry = {"pos": [Int(x), Int(y), Int(z)], "state": Int(palette.index(state))}
        if nbt:
            entry["nbt"] = nbt
        entries.append(entry)
    root = {"DataVersion": Int(3955), "size": [Int(v) for v in size], "palette": palette, "blocks": entries, "entities": []}
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with gzip.GzipFile(path, "wb", mtime=0) as f:
        f.write(b"\x0a\x00\x00" + nbt_payload(root)[1])


def stairs(facing):
    return {"facing": facing, "half": "bottom", "shape": "straight", "waterlogged": "false"}


SLAB = {"type": "bottom", "waterlogged": "false"}
STAIR_STATE = "minecraft:stone_brick_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]"
# A 3x3 stone plinth with the waystone in the middle. The jigsaw on the west side is where a village
# street joins; it turns into the stair named in final_state once the village is built.
structure(os.path.join(D, "structure/village/waystone.nbt"), (3, 3, 3), [
    (0, 0, 0, "minecraft:stone_brick_slab", SLAB, None),
    (2, 0, 0, "minecraft:stone_brick_slab", SLAB, None),
    (0, 0, 2, "minecraft:stone_brick_slab", SLAB, None),
    (2, 0, 2, "minecraft:stone_brick_slab", SLAB, None),
    (1, 0, 0, "minecraft:stone_brick_stairs", stairs("south"), None),
    (1, 0, 2, "minecraft:stone_brick_stairs", stairs("north"), None),
    (2, 0, 1, "minecraft:stone_brick_stairs", stairs("west"), None),
    (1, 0, 1, "minecraft:chiseled_stone_bricks", None, None),
    (0, 0, 1, "minecraft:jigsaw", {"orientation": "west_up"}, {
        "id": "minecraft:jigsaw", "name": "minecraft:building_entrance", "target": "minecraft:building_entrance",
        "pool": "minecraft:empty", "joint": "aligned", "final_state": STAIR_STATE}),
    (1, 1, 1, f"{NS}:waystone", {"half": "lower"}, {"id": f"{NS}:waystone", "generated": Byte(1)}),
    (1, 2, 1, f"{NS}:waystone", {"half": "upper"}, None),
])

# --- Lang ----------------------------------------------------------------------------------------
LANG = {
    "itemGroup.ltwessentials": "LTW Essentials",
    "key.categories.ltwessentials": "LTW Essentials",
    "key.ltwessentials.backpack": "Open Backpack",
    "key.ltwessentials.world_map": "Open World Map",
    "key.ltwessentials.new_waypoint": "New Waypoint Here",
    "key.ltwessentials.zoom_in": "Minimap Zoom In",
    "key.ltwessentials.zoom_out": "Minimap Zoom Out",
    "key.ltwessentials.toggle_minimap": "Toggle Minimap",
    "block.ltwessentials.waystone": "Waystone",
    "block.ltwessentials.relief_map": "Relief Map",
    "tooltip.ltwessentials.relief_map": "A 3D map of the land around it",
    "tooltip.ltwessentials.relief_map_hint": "Right-click to zoom. Place more beside it to extend the map.",
    "message.ltwessentials.relief_scale": "Each board now shows %s x %s blocks",
    "gui.ltwessentials.center": "Center on me",
    "gui.ltwessentials.places": "Places",
    "gui.ltwessentials.search": "Search places",
    "gui.ltwessentials.no_places": "No places found",
    "gui.ltwessentials.grid_on": "Grid: On",
    "gui.ltwessentials.grid_off": "Grid: Off",
    "gui.ltwessentials.teleport": "Teleport",
    "gui.ltwessentials.delete": "Delete",
    "gui.ltwessentials.marker_info": "%s  |  %s, %s, %s  |  %s m",
    "gui.ltwessentials.day_time": "Day %s, %s",
    "item.ltwessentials.warp_stone": "Warp Stone",
    "item.ltwessentials.leather_backpack": "Leather Backpack",
    "item.ltwessentials.iron_backpack": "Iron Backpack",
    "item.ltwessentials.gold_backpack": "Gold Backpack",
    "item.ltwessentials.diamond_backpack": "Diamond Backpack",
    "item.ltwessentials.netherite_backpack": "Netherite Backpack",
    "tooltip.ltwessentials.warp_stone": "Right-click to travel to any waystone you have activated.",
    "tooltip.ltwessentials.backpack": "%s / %s slots used",
    "tooltip.ltwessentials.backpack_hint": "Sneak + right-click to wear, or to set down on a block",
    "item.ltwessentials.pickup_upgrade": "Pickup Upgrade",
    "item.ltwessentials.magnet_upgrade": "Magnet Upgrade",
    "item.ltwessentials.feeding_upgrade": "Feeding Upgrade",
    "item.ltwessentials.refill_upgrade": "Refill Upgrade",
    "item.ltwessentials.everlasting_upgrade": "Everlasting Upgrade",
    "tooltip.ltwessentials.pickup_upgrade": "Items you pick up go into the backpack if it already holds some.",
    "tooltip.ltwessentials.magnet_upgrade": "Pulls nearby items and experience to you. Sneak to pause.",
    "tooltip.ltwessentials.feeding_upgrade": "Feeds you from the backpack when you are hungry.",
    "tooltip.ltwessentials.refill_upgrade": "Refills your hand from the backpack when a stack or tool runs out.",
    "tooltip.ltwessentials.everlasting_upgrade": "The dropped backpack never despawns and cannot be destroyed.",
    "item.ltwessentials.compacting_upgrade": "Compacting Upgrade",
    "tooltip.ltwessentials.compacting_upgrade": "Packs nine of an item into its block, such as ingots, if it can be unpacked again.",
    "tooltip.ltwessentials.upgrade_on": "On. Right-click to switch off.",
    "tooltip.ltwessentials.upgrade_off": "Off. Right-click to switch on.",
    "tooltip.ltwessentials.upgrade_hint": "Goes in a backpack's upgrade slot",
    "message.ltwessentials.backpack_in_use": "Someone else has this backpack open.",
    "gui.ltwessentials.wear": "Wear",
    "gui.ltwessentials.take_off": "Take off",
    "gui.ltwessentials.layer_surface": "Layer: Surface",
    "gui.ltwessentials.layer_cave": "Layer: Caves Y %s to %s",
    "tooltip.ltwessentials.food": "+%s hunger, +%s saturation",
    "message.ltwessentials.waystone_activated": "Waystone activated: %s",
    "message.ltwessentials.waystone_missing": "That waystone is gone.",
    "message.ltwessentials.waystone_other_dimension": "That waystone is in another dimension.",
    "message.ltwessentials.waystone_xp": "You need %s experience levels to travel.",
    "message.ltwessentials.leash_escaped": "You slipped the lead.",
    "message.ltwessentials.no_backpack": "You are not carrying a backpack.",
    "gui.ltwessentials.warp_stone": "Warp Stone",
    "gui.ltwessentials.waystone_empty": "No other waystones activated yet.",
    "gui.ltwessentials.rename": "Rename",
    "gui.ltwessentials.sort": "Sort",
    "gui.ltwessentials.world_map": "World Map",
    "gui.ltwessentials.world_map_hint": "Drag to pan, scroll to zoom, click a marker to select it, right-click to add a waypoint",
    "gui.ltwessentials.new_waypoint": "New Waypoint",
    "gui.ltwessentials.waypoint_name": "Waypoint %s",
    "gui.ltwessentials.death": "Death",
    "gui.ltwessentials.create": "Create",
    "block.ltwessentials.gravestone": "Gravestone",
    "message.ltwessentials.grave_placed": "Your items are in a gravestone at %s, %s, %s.",
    "message.ltwessentials.grave_not_yours": "This is %s's gravestone.",
    "gui.ltwessentials.grave_day": "Day %s",
    "block.ltwessentials.workbench": "Workbench",
    "tooltip.ltwessentials.workbench": "A crafting table that keeps its items and shows them",
    "block.ltwessentials.connected_glass": "Connected Glass",
    "tooltip.ltwessentials.furnace_speed": "Smelts %sx as fast as a furnace",
    "tooltip.ltwessentials.chest_slots": "%s slots",
    "key.ltwessentials.sort": "Sort Inventory",
    "key.ltwessentials.vein_mine": "Vein Mine (hold)",
    "gui.ltwessentials.sort_hint": "Sort (%s)",
    "gui.ltwessentials.elytra_slot": "Elytra slot",
}
for metal in METALS:
    LANG[f"block.ltwessentials.{metal}_furnace"] = f"{metal.capitalize()} Furnace"
    LANG[f"block.ltwessentials.{metal}_chest"] = f"{metal.capitalize()} Chest"
for dye, label in DYES.items():
    LANG[f"block.ltwessentials.{dye}_connected_glass"] = f"{label} Connected Glass"
LANG.update({
    "gui.ltwessentials.vein_mining": "Vein mining",
    "ltwessentials.configuration.title": "%s settings",
})


def config_names():
    """
    Labels for the settings screen (Mods > LTW Essentials > Config), read from the config class so
    the two cannot drift apart: "sneakToEscape" becomes "Sneak to escape". The screen shows each
    setting's comment as its tooltip by itself.
    """
    import re
    source = open(os.path.join(ROOT, "src/main/java/com/ltw/essentials/EssentialsConfig.java"), encoding="utf-8").read()
    names = set(re.findall(r'\.(?:push|define|defineInRange|defineEnum)\(\s*"(\w+)"', source))
    for name in sorted(names):
        words = re.sub(r"(?<=[a-z0-9])(?=[A-Z])", " ", name).split()
        label = " ".join(w if w.isupper() else w.lower() for w in words)
        label = label[0].upper() + label[1:]
        LANG.setdefault(f"{NS}.configuration.{name}", label.replace("Xp", "XP").replace(" xp", " XP"))


config_names()
write(os.path.join(A, "lang/en_us.json"), LANG)
print("generated assets for", NS)
