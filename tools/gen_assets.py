"""Generates textures, models, blockstates, loot tables, recipes, tags, worldgen and lang for LTW Essentials.

Run from the project root:  python tools/gen_assets.py .

Textures and models are art: they are written only when the file is missing, so anything
redrawn by hand or remodelled in Blockbench is left alone. Pass --force-art to overwrite them
with the generated placeholders again. Everything else is rewritten on every run.
"""
import gzip
import json
import os
import random
import struct
import sys

from PIL import Image

ARGS = [a for a in sys.argv[1:] if not a.startswith("--")]
FORCE_ART = "--force-art" in sys.argv
ROOT = ARGS[0] if ARGS else "."
NS = "ltwessentials"
A = os.path.join(ROOT, "src/main/resources/assets", NS)
D = os.path.join(ROOT, "src/main/resources/data", NS)
MC = os.path.join(ROOT, "src/main/resources/data/minecraft")

TIERS = {
    "leather": (150, 92, 52),
    "iron": (198, 198, 204),
    "gold": (238, 196, 60),
    "diamond": (92, 216, 210),
    "netherite": (74, 64, 70),
}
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


def png(name, fn, size=16):
    if keep_art(os.path.join(A, "textures", name + ".png")):
        return
    img = Image.new("RGBA", (size, size))
    px = img.load()
    rnd = random.Random(name)
    for y in range(size):
        for x in range(size):
            px[x, y] = fn(x, y, rnd)
    path = os.path.join(A, "textures", name + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def jitter(c, rnd, amt=8):
    return tuple(max(0, min(255, v + rnd.randint(-amt, amt))) for v in c[:3]) + (255,)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3])


# --- Textures ------------------------------------------------------------------------------------
def waystone_stone(x, y, rnd):
    if y % 8 == 7 or (x + (4 if (y // 8) % 2 else 0)) % 8 == 7:
        return jitter((78, 82, 86), rnd, 4)
    return jitter((122, 128, 132), rnd, 7)


RUNES = {(6, 3), (7, 3), (8, 3), (9, 4), (6, 5), (7, 5), (8, 5), (6, 6), (6, 7), (7, 8), (8, 8), (9, 8),
         (7, 11), (8, 11), (6, 12), (9, 12), (7, 13), (8, 13)}


def waystone_rune(x, y, rnd):
    if (x, y) in RUNES:
        return jitter((110, 235, 225), rnd, 10)
    if x in (3, 12):
        return jitter((88, 92, 98), rnd, 4)
    return jitter((112, 118, 124), rnd, 6)


def waystone_cap(x, y, rnd):
    if x in (0, 15) or y in (0, 15):
        return jitter((60, 64, 70), rnd, 4)
    return jitter((92, 98, 106), rnd, 5)


def waystone_gem(x, y, rnd):
    d = abs(x - 7.5) + abs(y - 7.5)
    return jitter((150, 250, 240) if d < 4 else (70, 190, 200), rnd, 8)


def waystone_item(x, y, rnd):
    if 6 <= x <= 9 and y == 1:
        return jitter((120, 240, 230), rnd, 8)
    if 4 <= x <= 11 and 2 <= y <= 4:
        return jitter((88, 94, 102), rnd, 5)
    if 5 <= x <= 10 and 5 <= y <= 12:
        if (x, y) in {(7, 6), (8, 7), (7, 8), (8, 9), (7, 10)}:
            return jitter((110, 235, 225), rnd, 8)
        return jitter((118, 124, 130), rnd, 6)
    if 2 <= x <= 13 and 13 <= y <= 14:
        return jitter((84, 90, 96), rnd, 5)
    return CLEAR


def warp_stone(x, y, rnd):
    d = abs(x - 7.5) + abs(y - 7.5)
    if d > 6.5:
        return CLEAR
    if d > 5.2:
        return jitter((70, 40, 120), rnd, 6)
    if d < 2:
        return jitter((225, 200, 255), rnd, 8)
    return jitter((150, 100, 225) if (x + y) % 3 else (175, 130, 240), rnd, 8)


def backpack(base):
    dark = shade(base, 0.62)
    light = shade(base, 1.18)

    def fn(x, y, rnd):
        # Carry loop on top.
        if y in (1, 2) and x in (6, 9) or (y == 1 and 6 <= x <= 9):
            return jitter(dark, rnd, 4)
        body = 3 <= x <= 12 and 3 <= y <= 14 and not ((x in (3, 12)) and y in (3, 14))
        if not body:
            return CLEAR
        if x in (3, 12) or y in (3, 14):
            return jitter(dark, rnd, 4)
        if y <= 7:  # flap
            if y == 7:
                return jitter(dark, rnd, 4)
            return jitter(light, rnd, 6)
        if 7 <= x <= 8 and 7 <= y <= 9:  # buckle
            return jitter((235, 215, 120), rnd, 6)
        if 5 <= x <= 10 and 10 <= y <= 12:  # front pocket
            return jitter(dark if y == 10 or x in (5, 10) else shade(base, 0.85), rnd, 4)
        return jitter(base, rnd, 6)

    return fn


def backpack_block(base):
    """32x32 sheet for the placed and worn backpack. Regions match the UVs in models/block/backpack.json."""
    dark = shade(base, 0.6)
    mid = shade(base, 0.82)
    light = shade(base, 1.16)
    gold = (235, 215, 120)

    def inside(x, y, rx, ry, w, h):
        return rx <= x < rx + w and ry <= y < ry + h

    def fn(x, y, rnd):
        if inside(x, y, 0, 0, 10, 12):  # front
            if x in (0, 9) or y in (0, 11):
                return jitter(dark, rnd, 4)
            if y == 5:
                return jitter(dark, rnd, 4)
            if y < 5:
                return jitter(light, rnd, 5)
            if 4 <= x <= 5 and 6 <= y <= 7:
                return jitter(gold, rnd, 5)
            return jitter(base, rnd, 6)
        if inside(x, y, 10, 0, 10, 12):  # back
            edge = x in (10, 19) or y in (0, 11)
            return jitter(dark if edge else mid, rnd, 5)
        if inside(x, y, 20, 0, 6, 12):  # side
            if y in (0, 11) or x in (20, 25):
                return jitter(dark, rnd, 4)
            return jitter(light if y < 5 else base, rnd, 6)
        if inside(x, y, 0, 12, 10, 6):  # top
            edge = x in (0, 9) or y in (12, 17)
            return jitter(dark if edge else light, rnd, 5)
        if inside(x, y, 10, 12, 10, 6):  # bottom
            return jitter(dark, rnd, 4)
        if inside(x, y, 0, 18, 6, 5):  # pocket front
            if x in (0, 5) or y in (18, 22):
                return jitter(dark, rnd, 4)
            if y == 19 and 2 <= x <= 3:
                return jitter(gold, rnd, 5)
            return jitter(mid, rnd, 5)
        if inside(x, y, 6, 18, 1, 5) or inside(x, y, 0, 23, 6, 1):  # pocket sides, top and bottom
            return jitter(dark, rnd, 4)
        if inside(x, y, 20, 12, 3, 10):  # straps
            return jitter(dark if x == 22 else shade(base, 0.7), rnd, 4)
        if inside(x, y, 24, 12, 4, 2):  # handle
            return jitter(dark, rnd, 4)
        return CLEAR

    return fn


UPGRADES = {
    "pickup": ((96, 170, 96), ["..##..", "..##..", "######", ".####.", "..##..", "......"]),
    "magnet": ((200, 70, 70), ["##..##", "##..##", "##..##", "##..##", "######", ".####."]),
    "feeding": ((214, 150, 70), ["..##..", ".####.", "######", "######", ".####.", "..##.."]),
    "refill": ((80, 140, 210), [".####.", "#....#", "#..###", "#...#.", "#.....", ".####."]),
    "everlasting": ((150, 110, 215), [".#..#.", "#.##.#", "#.##.#", "#.##.#", "#.##.#", ".#..#."]),
}


def upgrade_icon(color, glyph):
    def fn(x, y, rnd):
        if not (2 <= x <= 13 and 2 <= y <= 13) or (x in (2, 13) and y in (2, 13)):
            return CLEAR
        if x in (2, 13) or y in (2, 13):
            return jitter((58, 60, 66), rnd, 4)
        if x in (3, 12) or y in (3, 12):
            return jitter((176, 180, 188), rnd, 5)
        gx, gy = x - 5, y - 5
        if 0 <= gx < 6 and 0 <= gy < 6 and glyph[gy][gx] == "#":
            return jitter(color, rnd, 8)
        return jitter((224, 226, 230), rnd, 4)

    return fn


def relief_board(x, y, rnd):
    """The board a relief map stands on: a wooden frame around parchment."""
    if x in (0, 15) or y in (0, 15):
        return jitter((92, 62, 34), rnd, 6)
    if x in (1, 14) or y in (1, 14):
        return jitter((134, 96, 54), rnd, 6)
    return jitter((217, 201, 160), rnd, 5)


def relief_item(x, y, rnd):
    """A framed scrap of country: meadow, a river, a snow-capped hill with its shaded side."""
    if not (1 <= x <= 14 and 1 <= y <= 14):
        return CLEAR
    if x in (1, 14) or y in (1, 14):
        return jitter((92, 62, 34), rnd, 6)
    if abs((x - 3) - (13 - y) * 0.6) < 1.1:
        return jitter((64, 118, 228), rnd, 8)
    dx, dy = x - 9.5, y - 6.5
    peak = dx * dx + dy * dy
    if peak < 2.2:
        return jitter((244, 246, 250), rnd, 4)
    if peak < 9.5:
        return jitter((126, 128, 132) if dx + dy > 0 else (164, 166, 170), rnd, 6)
    return jitter((110, 168, 76) if (x + y) % 5 else (92, 150, 64), rnd, 7)


METALS = {k: v for k, v in TIERS.items() if k != "leather"}
DYES = {
    "white": "White", "orange": "Orange", "magenta": "Magenta", "light_blue": "Light Blue", "yellow": "Yellow",
    "lime": "Lime", "pink": "Pink", "gray": "Gray", "light_gray": "Light Gray", "cyan": "Cyan", "purple": "Purple",
    "blue": "Blue", "brown": "Brown", "green": "Green", "red": "Red", "black": "Black",
}


def gravestone(x, y, rnd):
    if rnd.random() < 0.09:
        return jitter((98, 102, 106), rnd, 5)
    return jitter((140, 144, 148), rnd, 7)


def plate(base, x, y, rnd):
    """A riveted metal plate: dark rim, a lighter bevel inside it, rivets in the corners."""
    if x in (0, 15) or y in (0, 15):
        return jitter(shade(base, 0.55), rnd, 4)
    if (x, y) in {(2, 2), (13, 2), (2, 13), (13, 13)}:
        return jitter(shade(base, 1.25), rnd, 4)
    if x == 1 or y == 1:
        return jitter(shade(base, 1.15), rnd, 4)
    if x == 14 or y == 14:
        return jitter(shade(base, 0.75), rnd, 4)
    return jitter(base, rnd, 6)


def furnace_side(base):
    def fn(x, y, rnd):
        if y in (7, 8) and 1 <= x <= 14:
            return jitter(shade(base, 0.7 if y == 7 else 1.1), rnd, 4)
        return plate(base, x, y, rnd)

    return fn


def furnace_top(base):
    def fn(x, y, rnd):
        if 5 <= x <= 10 and 5 <= y <= 10:
            edge = x in (5, 10) or y in (5, 10)
            return jitter(shade(base, 0.6 if edge else 0.85), rnd, 4)
        return plate(base, x, y, rnd)

    return fn


def furnace_front(base, lit):
    def fn(x, y, rnd):
        # Vent slots above the firebox.
        if y in (3, 5) and 4 <= x <= 11:
            return jitter((28, 26, 28), rnd, 3)
        # The firebox mouth: an arch with a lighter lip round it.
        mouth = 4 <= x <= 11 and 8 <= y <= 13 and not (y == 8 and x in (4, 11))
        lip = 3 <= x <= 12 and 7 <= y <= 14 and not (y == 7 and x in (3, 12))
        if mouth:
            if not lit:
                return jitter((24, 22, 24), rnd, 3)
            heat = (13 - y) / 5.0
            return jitter((255, int(230 - 120 * heat), int(90 - 70 * heat)), rnd, 10)
        if lip:
            return jitter(shade(base, 0.6), rnd, 4)
        return plate(base, x, y, rnd)

    return fn


def chest_side(base, latch):
    def fn(x, y, rnd):
        if y in (6, 7):  # where the lid meets the body
            return jitter(shade(base, 0.5 if y == 6 else 0.8), rnd, 4)
        if latch and 7 <= x <= 8 and 5 <= y <= 9:
            return jitter((236, 236, 240) if base[0] > 180 and base[2] < 120 else (238, 206, 92), rnd, 5)
        if x in (1, 2, 13, 14):  # corner straps
            return jitter(shade(base, 0.7), rnd, 4)
        if y in (2, 15):
            return jitter(shade(base, 0.6), rnd, 4)
        return jitter(base if y > 7 else shade(base, 1.12), rnd, 6)

    return fn


def chest_top(base):
    def fn(x, y, rnd):
        if x in (1, 14) or y in (1, 14):
            return jitter(shade(base, 0.6), rnd, 4)
        if x in (2, 13) or y in (2, 13):
            return jitter(shade(base, 0.8), rnd, 4)
        return jitter(shade(base, 1.12), rnd, 6)

    return fn


def workbench_top(x, y, rnd):
    """Planks with a three by three mat of tiles, each four pixels square, where the grid's items lie."""
    if 2 <= x <= 13 and 2 <= y <= 13:
        edge = (x - 2) % 4 in (0, 3) or (y - 2) % 4 in (0, 3)
        return jitter((112, 84, 48) if edge else (196, 170, 118), rnd, 5)
    if x in (0, 15) or y in (0, 15):
        return jitter((96, 70, 38), rnd, 5)
    return jitter((162, 130, 78), rnd, 6)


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

    def fn(x, y, rnd):
        if stained:  # white, coloured in game by the block's dye
            if framed(x, y):
                return (255, 255, 255, 225)
            return (255, 255, 255, 150 if (x, y) in GLINTS else 105)
        if framed(x, y):
            return (214, 234, 240, 255)
        return (236, 246, 250, 255) if (x, y) in GLINTS else CLEAR

    return fn


png("block/gravestone", gravestone)
png("block/workbench_top", workbench_top)
for metal, color in METALS.items():
    png(f"block/{metal}_furnace_side", furnace_side(color))
    png(f"block/{metal}_furnace_top", furnace_top(color))
    png(f"block/{metal}_furnace_front", furnace_front(color, False))
    png(f"block/{metal}_furnace_front_on", furnace_front(color, True))
    png(f"block/{metal}_chest_side", chest_side(color, False))
    png(f"block/{metal}_chest_front", chest_side(color, True))
    png(f"block/{metal}_chest_top", chest_top(color))
for kind in ("frame", "along_u", "along_v", "dot", "none"):
    png(f"block/glass/clear_{kind}", glass_tile(kind, False))
    png(f"block/glass/stained_{kind}", glass_tile(kind, True))
png("block/relief_map", relief_board)
png("item/relief_map", relief_item)
png("block/waystone_stone", waystone_stone)
png("block/waystone_rune", waystone_rune)
png("block/waystone_cap", waystone_cap)
png("block/waystone_gem", waystone_gem)
png("item/waystone", waystone_item)
png("item/warp_stone", warp_stone)
for tier, color in TIERS.items():
    png(f"item/{tier}_backpack", backpack(color))
    png(f"block/{tier}_backpack", backpack_block(color), 32)
for upgrade, (color, glyph) in UPGRADES.items():
    png(f"item/{upgrade}_upgrade", upgrade_icon(color, glyph))


# --- Models and blockstates ----------------------------------------------------------------------
def faces(texture, names="north south east west up down"):
    return {n: {"texture": texture} for n in names.split()}


def sides(texture, rect):
    return {n: {"uv": rect, "texture": texture} for n in ("north", "south", "east", "west")}


TEX = {
    "particle": f"{NS}:block/waystone_stone",
    "stone": f"{NS}:block/waystone_stone",
    "rune": f"{NS}:block/waystone_rune",
    "cap": f"{NS}:block/waystone_cap",
    "gem": f"{NS}:block/waystone_gem",
}
# The lower half's model is the whole two-block pillar (y 0 to 32), so it opens as one piece in
# Blockbench. The upper half draws nothing; it only supplies break particles.
model(os.path.join(A, "models/block/waystone_lower.json"), {
    "parent": "minecraft:block/block",
    "textures": TEX,
    "elements": [
        {"from": [0, 0, 0], "to": [16, 4, 16], "faces": faces("#stone")},
        {"from": [3, 4, 3], "to": [13, 16, 13], "faces": faces("#rune", "north south east west")},
        # Above y 16 the game cannot work the UVs out from the box, so they are spelled out.
        {"from": [3, 16, 3], "to": [13, 25, 13], "faces": sides("#rune", [3, 7, 13, 16])},
        {"from": [2, 25, 2], "to": [14, 29, 14],
         "faces": {**sides("#cap", [2, 3, 14, 7]), "up": {"uv": [2, 2, 14, 14], "texture": "#cap"},
                   "down": {"uv": [2, 2, 14, 14], "texture": "#cap"}}},
        {"from": [5, 29, 5], "to": [11, 32, 11],
         "faces": {**sides("#gem", [5, 0, 11, 3]), "up": {"uv": [5, 5, 11, 11], "texture": "#gem"}}},
    ],
})
model(os.path.join(A, "models/block/waystone_upper.json"), {"textures": {"particle": f"{NS}:block/waystone_stone"}})


def uv(x, y, w, h):
    """Pixel rectangle on the 32x32 backpack sheet as model UVs, which always run 0 to 16."""
    return [x / 2, y / 2, (x + w) / 2, (y + h) / 2]


def box(start, end, **sides):
    return {"from": start, "to": end,
            "faces": {side: {"uv": rect, "texture": "#pack"} for side, rect in sides.items()}}


# One shape for every tier; each tier's model only swaps the texture. North is the buckle side.
STRAP = dict(south=uv(20, 12, 2, 10), east=uv(22, 12, 1, 10), west=uv(22, 12, 1, 10), up=uv(20, 12, 2, 1), down=uv(20, 12, 2, 1))
model(os.path.join(A, "models/block/backpack.json"), {
    "parent": "minecraft:block/block",
    "textures": {"pack": f"{NS}:block/leather_backpack", "particle": "#pack"},
    "elements": [
        box([3, 0, 5], [13, 12, 11], north=uv(0, 0, 10, 12), south=uv(10, 0, 10, 12), east=uv(20, 0, 6, 12),
            west=uv(20, 0, 6, 12), up=uv(0, 12, 10, 6), down=uv(10, 12, 10, 6)),
        box([5, 1, 4], [11, 6, 5], north=uv(0, 18, 6, 5), east=uv(6, 18, 1, 5), west=uv(6, 18, 1, 5),
            up=uv(0, 23, 6, 1), down=uv(0, 23, 6, 1)),
        box([4, 1, 11], [6, 11, 12], **STRAP),
        box([10, 1, 11], [12, 11, 12], **STRAP),
        box([6, 12, 7], [10, 13, 9], north=uv(24, 12, 4, 1), south=uv(24, 12, 4, 1), east=uv(24, 12, 2, 1),
            west=uv(24, 12, 2, 1), up=uv(24, 12, 4, 2)),
    ],
})
for tier in TIERS:
    model(os.path.join(A, f"models/block/{tier}_backpack.json"),
          {"parent": f"{NS}:block/backpack", "textures": {"pack": f"{NS}:block/{tier}_backpack"}})
    write(os.path.join(A, f"blockstates/{tier}_backpack.json"), {"variants": {
        f"facing={facing}": {"model": f"{NS}:block/{tier}_backpack", **({"y": turn} if turn else {})}
        for facing, turn in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
write(os.path.join(A, "blockstates/waystone.json"), {"variants": {
    "half=lower": {"model": f"{NS}:block/waystone_lower"},
    "half=upper": {"model": f"{NS}:block/waystone_upper"},
}})
# The relief map's board. The terrain on top is drawn by code (ReliefMapRenderer), not by this model.
RELIEF = {"board": f"{NS}:block/relief_map", "particle": f"{NS}:block/relief_map"}
model(os.path.join(A, "models/block/relief_map.json"), {
    "parent": "minecraft:block/block",
    "textures": RELIEF,
    "elements": [
        {"from": [0, 0, 0], "to": [16, 1, 16], "faces": faces("#board")},
        {"from": [0, 1, 0], "to": [16, 2, 1], "faces": faces("#board", "north south east west up")},
        {"from": [0, 1, 15], "to": [16, 2, 16], "faces": faces("#board", "north south east west up")},
        {"from": [0, 1, 1], "to": [1, 2, 15], "faces": faces("#board", "east west up")},
        {"from": [15, 1, 1], "to": [16, 2, 15], "faces": faces("#board", "east west up")},
    ],
})
write(os.path.join(A, "blockstates/relief_map.json"), {"variants": {
    f"facing={facing}": {"model": f"{NS}:block/relief_map", **turn}
    for facing, turn in (("up", {}), ("down", {"x": 180}), ("north", {"x": 90}), ("east", {"x": 90, "y": 90}),
                         ("south", {"x": 90, "y": 180}), ("west", {"x": 90, "y": 270}))}})

FACING = (("north", 0), ("east", 90), ("south", 180), ("west", 270))


def turned(model_name, turn):
    return {"model": model_name, **({"y": turn} if turn else {})}


def block_item(name, parent=None):
    model(os.path.join(A, f"models/item/{name}.json"), {"parent": parent or f"{NS}:block/{name}"})


# Gravestone: a base slab, the headstone, and a narrower cap. North is the carved side.
model(os.path.join(A, "models/block/gravestone.json"), {
    "parent": "minecraft:block/block",
    "textures": {"stone": f"{NS}:block/gravestone", "particle": f"{NS}:block/gravestone"},
    "elements": [
        {"from": [1, 0, 3], "to": [15, 2, 13], "faces": faces("#stone")},
        {"from": [3, 2, 6], "to": [13, 13, 10], "faces": faces("#stone", "north south east west up")},
        {"from": [4, 13, 6], "to": [12, 15, 10], "faces": faces("#stone", "north south east west up")},
    ],
})
write(os.path.join(A, "blockstates/gravestone.json"), {"variants": {
    f"facing={facing}": turned(f"{NS}:block/gravestone", turn) for facing, turn in FACING}})

for metal in METALS:
    for lit in ("", "_on"):
        model(os.path.join(A, f"models/block/{metal}_furnace{lit}.json"), {
            "parent": "minecraft:block/orientable",
            "textures": {"top": f"{NS}:block/{metal}_furnace_top", "front": f"{NS}:block/{metal}_furnace_front{lit}",
                         "side": f"{NS}:block/{metal}_furnace_side"},
        })
    write(os.path.join(A, f"blockstates/{metal}_furnace.json"), {"variants": {
        f"facing={facing},lit={lit}": turned(f"{NS}:block/{metal}_furnace" + ("_on" if lit == "true" else ""), turn)
        for facing, turn in FACING for lit in ("false", "true")}})
    block_item(f"{metal}_furnace")

    # Chest: one box two pixels smaller than a block, with a latch on the north side.
    model(os.path.join(A, f"models/block/{metal}_chest.json"), {
        "parent": "minecraft:block/block",
        "textures": {"side": f"{NS}:block/{metal}_chest_side", "front": f"{NS}:block/{metal}_chest_front",
                     "top": f"{NS}:block/{metal}_chest_top", "particle": f"{NS}:block/{metal}_chest_side"},
        "elements": [
            {"from": [1, 0, 1], "to": [15, 14, 15], "faces": {
                "north": {"texture": "#front"}, "south": {"texture": "#side"}, "east": {"texture": "#side"},
                "west": {"texture": "#side"}, "up": {"texture": "#top"}, "down": {"texture": "#top"}}},
            {"from": [7, 7, 0], "to": [9, 11, 1], "faces": {
                side: {"uv": [7, 5, 9, 9] if side == "north" else [7, 5, 8, 9], "texture": "#front"}
                for side in ("north", "east", "west", "up", "down")}},
        ],
    })
    write(os.path.join(A, f"blockstates/{metal}_chest.json"), {"variants": {
        f"facing={facing}": turned(f"{NS}:block/{metal}_chest", turn) for facing, turn in FACING}})
    block_item(f"{metal}_chest")

# The workbench borrows the crafting table's sides and adds its own top, so the two can be told apart.
model(os.path.join(A, "models/block/workbench.json"), {
    "parent": "minecraft:block/cube",
    "textures": {"particle": "minecraft:block/crafting_table_front", "north": "minecraft:block/crafting_table_front",
                 "south": "minecraft:block/crafting_table_side", "east": "minecraft:block/crafting_table_side",
                 "west": "minecraft:block/crafting_table_front", "up": f"{NS}:block/workbench_top",
                 "down": "minecraft:block/oak_planks"},
})
write(os.path.join(A, "blockstates/workbench.json"), {"variants": {"": {"model": f"{NS}:block/workbench"}}})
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

ITEMS = ["relief_map", "waystone", "warp_stone"] + [f"{t}_backpack" for t in TIERS] + [f"{u}_upgrade" for u in UPGRADES]
for item in ITEMS:
    model(os.path.join(A, f"models/item/{item}.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{item}"}})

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
                     ("refill", "minecraft:chest"), ("everlasting", "minecraft:crying_obsidian")):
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
