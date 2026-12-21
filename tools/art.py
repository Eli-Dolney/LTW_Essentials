"""The mod's textures, painted in code. gen_assets.py saves what ``textures()`` returns.

Everything is drawn from palette ramps: six shades of one material, darkest first, with the hue
drifting a little from shadow to light. Light comes from the top left, so raised edges are bright
there and dark at the bottom right, and sunken ones the other way round.
"""
import random

from PIL import Image


def ramp(*shades):
    return [tuple(int(s[i:i + 2], 16) for i in (0, 2, 4)) for s in shades]


CLEAR = (0, 0, 0, 0)

METAL = {
    "iron": ramp("4b4d57", "73767f", "9a9da6", "bfc2c9", "dcdee3", "fafbfc"),
    "gold": ramp("7a4310", "ad6b18", "d89a26", "f3c23c", "fbde66", "fff6b4"),
    "diamond": ramp("0f5560", "1b8088", "2cabab", "4bd0c8", "86ebe0", "dcfff9"),
    "netherite": ramp("1b171b", "2b2529", "3b3438", "4c4448", "62575b", "85777a"),
}
# The contrasting metal used for corner caps, latches and grilles.
TRIM = {
    "iron": ramp("1f2128", "30333c", "464a55", "616672", "838994", "adb3bc"),
    "gold": ramp("33160a", "552a10", "7f451b", "a7652d", "c98b4d", "e8bd86"),
    "diamond": ramp("44506a", "6a7a92", "95a5b8", "bcc9d6", "dbe4ec", "ffffff"),
    "netherite": ramp("6a3a0e", "9c5f16", "c98d24", "e7b73c", "f8d766", "fff2ac"),
}
CLOTH = {
    "leather": ramp("3a1f11", "573019", "774526", "955d38", "b17850", "cd976c"),
    "iron": ramp("25282f", "383c45", "4e545e", "676e79", "848b96", "a5acb5"),
    "gold": ramp("40170f", "602417", "843622", "a64b2f", "c26742", "da8a60"),
    "diamond": ramp("0b2b3b", "113f53", "19586d", "247589", "3694a4", "58b7c0"),
    "netherite": ramp("141114", "1f1a1e", "2c262a", "3b3337", "4c4348", "61565b"),
}
BUCKLE = {"leather": TRIM["gold"], **METAL}
BUCKLE["netherite"] = TRIM["netherite"]
BEDROLL = {
    "leather": ramp("4d1210", "741d18", "9c2d22", "bd4431", "d66649", "e98f6c"),
    "iron": ramp("3e4a5c", "586a80", "788da3", "9bb0c2", "bccddb", "dde8f0"),
    "gold": ramp("6b5836", "8f7a4d", "b39e69", "d2c08c", "e8dbb0", "f8f1d4"),
    "diamond": ramp("7d97a6", "a0b9c5", "c0d5dd", "daeaee", "eef7f9", "ffffff"),
    "netherite": ramp("3a0c10", "5a1316", "821f1c", "a93423", "cf5a2c", "ee8c44"),
}
SLATE = ramp("1f232b", "323843", "49515d", "626c78", "808b95", "a4aeb5")
GRAVE = ramp("3a3e42", "565b5f", "73797c", "8e9496", "a8adae", "c4c8c7")
MOSS = ramp("2c3d1b", "3f5625", "567232", "6f8d40", "8aa753", "a9c26f")
WOOD = ramp("3a2512", "57391c", "77522a", "966d3c", "b48a52", "d0a96f")
DARKWOOD = ramp("20130a", "332010", "4a3019", "624325", "7b5833", "967047")
BRASS = ramp("5a3a10", "855a1a", "b38329", "d6a93f", "eccb68", "fbeaa4")
PAPER = ramp("8a7448", "ab9462", "c7b27e", "ddcb9b", "ebdeb6", "f7f0d3")
AMETHYST = ramp("2f1650", "4f2a83", "7444b8", "9a6bdc", "c39df3", "f1e2ff")


class Canvas:
    def __init__(self, size=16, fill=CLEAR):
        self.size = size
        self.img = Image.new("RGBA", (size, size), self.rgba(fill))
        self.px = self.img.load()

    @staticmethod
    def rgba(c):
        return c if len(c) == 4 else (*c, 255)

    def dot(self, x, y, c):
        if 0 <= x < self.size and 0 <= y < self.size:
            self.px[x, y] = self.rgba(c)

    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                self.dot(i, j, c)

    def edge(self, x, y, w, h, top_left, bottom_right):
        """A one-pixel border lit from the top left."""
        self.rect(x, y, w, 1, top_left)
        self.rect(x, y, 1, h, top_left)
        self.rect(x, y + h - 1, w, 1, bottom_right)
        self.rect(x + w - 1, y, 1, h, bottom_right)

    def glyph(self, x, y, rows, colors):
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch in colors:
                    self.dot(x + i, y + j, colors[ch])


# --- Materials -----------------------------------------------------------------------------------
def metal(c, x, y, w, h, r, sheen=True, outline=True):
    """A polished plate: dark outline, bright bevel, and a diagonal band of reflected light."""
    for j in range(h):
        for i in range(w):
            shade = 3 if j < h * 0.6 else 2 if (j > h * 0.8 or (i + j) % 2) else 3
            if sheen and (i + j) % 11 in (3, 4) and j < h * 0.85:
                shade = 4
            c.dot(x + i, y + j, r[shade])
    inset = 1 if outline else 0
    c.edge(x + inset, y + inset, w - 2 * inset, h - 2 * inset, r[4], r[1])
    if outline:
        c.edge(x, y, w, h, r[1], r[0])
    c.dot(x + inset, y + inset, r[5])


def sunken(c, x, y, w, h, r, fill=2):
    c.rect(x, y, w, h, r[fill])
    c.edge(x, y, w, h, r[1], r[4])
    c.dot(x + w - 1, y, r[fill])
    c.dot(x, y + h - 1, r[fill])


def rivet(c, x, y, r):
    c.dot(x, y, r[5])
    c.dot(x, y + 1, r[1])


def stone(c, x, y, w, h, r, seed, low=2, high=3, chips=0.06):
    """Rough stone. Shades come in clumps two pixels wide, as a mason's marks would leave them."""
    rnd = random.Random(seed)
    clump = {}
    for j in range(h):
        for i in range(w):
            key = ((i + (j // 2) % 2) // 2, j // 2)
            if key not in clump:
                clump[key] = rnd.choice((low, high, high))
            shade = clump[key]
            roll = rnd.random()
            if roll < chips:
                shade = max(0, shade - 1)
            elif roll > 1 - chips:
                shade = min(5, shade + 1)
            c.dot(x + i, y + j, r[shade])


def cloth(c, x, y, w, h, r, shade=3):
    """Leather or canvas: soft shading towards the bottom and a stitched seam just inside the edge."""
    for j in range(h):
        for i in range(w):
            s = shade if j < h * 0.55 else shade - 1 if (j > h * 0.8 or (i + j) % 2 == 0) else shade
            c.dot(x + i, y + j, r[s])
    c.edge(x, y, w, h, r[shade + 1], r[shade - 2])


def planks(c, x, y, w, h, r, seed, board=4):
    rnd = random.Random(seed)
    for j in range(h):
        row = j // board
        for i in range(w):
            shade = 2 if j % board == board - 1 else 4 if j % board == 0 else 3
            if 0 < j % board < board - 1 and rnd.random() < 0.22:
                shade = 2
            if j % board != board - 1 and (i + row * 7) % 16 == 5:
                shade = 1
            c.dot(x + i, y + j, r[shade])


# --- Blocks --------------------------------------------------------------------------------------
def chest_side(name, front):
    """Lid in rows 2 to 6, body in rows 7 to 15; the model shows columns 1 to 14."""
    r, t = METAL[name], TRIM[name]
    c = Canvas(fill=r[1])
    metal(c, 1, 2, 14, 5, r)
    metal(c, 1, 7, 14, 9, r)
    if front:
        c.rect(6, 5, 4, 2, t[1])
        c.rect(6, 7, 4, 4, t[1])
        c.edge(6, 7, 4, 4, t[2], t[0])
        for x in (4, 11):
            rivet(c, x, 11, r)
    else:
        sunken(c, 5, 9, 6, 5, r)
    return c


def chest_top(name):
    r, t = METAL[name], TRIM[name]
    c = Canvas(fill=r[1])
    metal(c, 1, 1, 14, 14, r)
    sunken(c, 4, 4, 8, 8, r, 3)
    # A small lozenge of the trim metal set into the middle, so the grade shows from above.
    c.glyph(6, 6, [".##.", "#++#", "#+-#", ".--."], {"#": t[2], "+": t[4], "-": t[1]})
    return c


def chest_inside():
    c = Canvas(fill=DARKWOOD[1])
    for y in range(16):
        for x in range(16):
            c.dot(x, y, DARKWOOD[0 if x % 5 == 4 or y > 13 else 1 if (x + y) % 3 else 2])
    return c


def trim(name):
    """Small parts of the contrasting metal: caps (0,0 3x3), latch (4,0 2x4), bars (7,0 1x8), rail (0,9 16x2)."""
    t = TRIM[name]
    c = Canvas(fill=t[2])
    c.rect(0, 0, 3, 3, t[3])
    c.edge(0, 0, 3, 3, t[4], t[1])
    c.dot(0, 0, t[5])
    c.dot(1, 1, t[3])
    c.rect(4, 0, 2, 4, t[3])
    c.rect(4, 0, 2, 1, t[5])
    c.dot(4, 1, t[4])
    c.dot(5, 2, t[0])
    c.rect(4, 3, 2, 1, t[1])
    for y in range(8):
        c.dot(7, y, t[4 if y == 1 else 3 if y < 5 else 2])
    c.rect(0, 9, 16, 1, t[4])
    c.rect(0, 10, 16, 1, t[2])
    return c


def furnace_side(name):
    r, t = METAL[name], TRIM[name]
    c = Canvas()
    metal(c, 0, 0, 16, 10, r)
    c.rect(0, 10, 16, 1, t[4])
    c.rect(0, 11, 16, 1, t[1])
    metal(c, 0, 12, 16, 4, r, sheen=False)
    for x in (2, 13):
        rivet(c, x, 2, r)
        rivet(c, x, 7, r)
    for x in range(3, 13, 3):
        c.dot(x, 10, t[5])
    return c


def furnace_top(name):
    r, t = METAL[name], TRIM[name]
    c = Canvas()
    metal(c, 0, 0, 16, 16, r)
    for x, y in ((2, 2), (13, 2), (2, 12), (13, 12)):
        rivet(c, x, y, r)
    # The flue: a round grate in a trim collar.
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if d < 3.4:
                c.dot(x, y, (18, 16, 18) if x % 2 else t[1])
            elif d < 4.6:
                c.dot(x, y, t[4] if x + y < 15 else t[1])
    return c


def furnace_front(name, lit):
    """The model cuts the firebox out of columns 4 to 11, rows 7 to 13."""
    r, t = METAL[name], TRIM[name]
    c = Canvas()
    metal(c, 0, 0, 16, 16, r)
    slot = [(255, 214, 110), (240, 120, 30)] if lit else [(20, 18, 20), (36, 32, 36)]
    for y in (2, 4):
        c.rect(4, y, 8, 1, slot[0])
        c.dot(4, y, slot[1])
        c.dot(11, y, slot[1])
        c.rect(4, y + 1, 8, 1, r[4])
    c.rect(3, 6, 10, 9, t[1])
    c.edge(3, 6, 10, 9, t[3], t[0])
    for x in (1, 14):
        rivet(c, x, 12, r)
    return c


def furnace_inside():
    """Sooty firebrick."""
    brick = ramp("120e0e", "1d1716", "2b211f", "3a2c28", "4a3832", "5c463d")
    c = Canvas()
    for y in range(16):
        for x in range(16):
            joint = y % 3 == 2 or (x + (3 if (y // 3) % 2 else 0)) % 6 == 5
            c.dot(x, y, brick[0 if joint else 2 if (x * 7 + y * 3) % 5 else 3])
    return c


RUNES = [["#..#", "#.#.", ".##.", ".#.#"], [".##.", "#..#", "..#.", ".#.."], ["#.#.", "###.", "..#.", "..##"]]


def waystone_sheet():
    """32 pixels square. Core face 0,0 8x17; corner post 8,0 2x17; prong 10,0 2x4; cap 0,18 12x2; glow 16,0 8x17."""
    c = Canvas(32)
    s = SLATE
    stone(c, 0, 0, 8, 17, s, "core", 1, 2, 0.04)
    c.rect(0, 0, 8, 1, s[0])
    c.rect(0, 0, 1, 17, s[0])
    c.rect(7, 0, 1, 17, s[0])
    for index, rows in enumerate(RUNES):
        y = 2 + index * 5
        c.glyph(2, y, rows, {"#": s[0]})
        # The glow is white and coloured in game. It is only drawn for players who have activated the stone.
        c.glyph(18, y, rows, {"#": (255, 255, 255)})
    stone(c, 8, 0, 2, 17, s, "post", 3, 4, 0.05)
    for y in range(17):
        c.dot(9, y, s[2])
    c.rect(8, 16, 2, 1, s[1])
    c.rect(10, 0, 2, 4, s[3])
    c.rect(10, 0, 2, 1, s[5])
    c.dot(11, 1, s[2])
    c.dot(11, 2, s[2])
    c.rect(10, 3, 2, 1, s[1])
    c.rect(0, 18, 12, 1, s[5])
    c.rect(0, 19, 12, 1, s[2])
    for x in (0, 11):
        c.dot(x, 18, s[4])
    return c


def waystone_stone():
    """Dressed slabs, for the steps and the cap seen from above. The lowest rows double as the steps' sides."""
    c = Canvas()
    s = SLATE
    stone(c, 0, 0, 16, 16, s, "slab", 2, 3)
    c.edge(0, 0, 16, 16, s[4], s[1])
    c.rect(0, 13, 16, 1, s[4])
    c.rect(0, 15, 16, 1, s[1])
    for x in (5, 10):
        c.dot(x, 14, s[1])
        c.dot(x, 15, s[0])
    return c


def waystone_gem():
    """White facets, tinted in game."""
    c = Canvas()
    for y in range(16):
        for x in range(16):
            u, v = x % 8, y % 8
            level = 255 if u + v < 5 else 214 if u > v else 176 if u + v < 11 else 146
            c.dot(x, y, (level, level, level))
    for i in range(16):
        c.dot(i, 15 - i, (255, 255, 255))
    return c


def gravestone():
    c = Canvas()
    stone(c, 0, 0, 16, 16, GRAVE, "grave", 2, 3)
    rnd = random.Random("moss")
    for y in range(16):
        for x in range(16):
            if rnd.random() < 0.02 + max(0, y - 10) * 0.07:
                c.dot(x, y, MOSS[rnd.choice((1, 2, 3))])
    return c


def gravestone_face():
    """Columns 3 to 12, rows 1 to 12: a border, and a smooth lighter panel for the name and day."""
    c = gravestone()
    g = GRAVE
    c.edge(3, 1, 10, 12, g[4], g[1])
    c.rect(4, 4, 8, 7, g[4])
    c.edge(4, 4, 8, 7, g[2], g[5])
    c.glyph(6, 1, [".##.", "####", ".##."], {"#": g[1]})
    for x, y, shade in ((3, 12, 2), (4, 12, 3), (5, 12, 2), (3, 11, 3), (12, 12, 2), (11, 12, 1), (12, 10, 2), (3, 9, 1)):
        c.dot(x, y, MOSS[shade])
    return c


def workbench_top():
    """A framed top with a three by three mat of tiles, each four pixels square, where the grid's items lie."""
    c = Canvas()
    w, d = WOOD, DARKWOOD
    c.rect(0, 0, 16, 16, w[2])
    c.edge(0, 0, 16, 16, w[4], w[1])
    c.edge(1, 1, 14, 14, w[0], w[3])
    for row in range(3):
        for col in range(3):
            x, y = 2 + col * 4, 2 + row * 4
            light = (row + col) % 2 == 0
            c.rect(x, y, 4, 4, PAPER[3 if light else 2])
            c.edge(x, y, 4, 4, PAPER[4 if light else 3], PAPER[1])
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        c.dot(x, y, d[3])
    return c


def workbench_side(drawers):
    """Table edge in rows 0 to 3, legs at the sides, and the panel between them in rows 4 to 13."""
    c = Canvas()
    w, d = WOOD, DARKWOOD
    planks(c, 0, 4, 16, 12, w, "bench" + str(drawers))
    c.rect(0, 0, 16, 4, w[3])
    c.rect(0, 0, 16, 1, w[5])
    c.rect(0, 1, 16, 1, w[4])
    c.rect(0, 3, 16, 1, w[1])
    for x in (0, 13):
        c.rect(x, 4, 3, 12, d[3])
        c.rect(x, 4, 1, 12, d[4])
        c.rect(x + 2, 4, 1, 12, d[1])
        c.rect(x, 4, 3, 1, d[0])
    c.rect(3, 14, 10, 1, d[4])
    c.rect(3, 15, 10, 1, d[1])
    c.rect(3, 4, 10, 1, w[0])
    if drawers:
        for y in (5, 10):
            c.rect(4, y, 8, 4, w[3])
            c.edge(4, y, 8, 4, w[4], w[1])
        c.rect(3, 9, 10, 1, w[0])
    else:
        # A hammer and a saw hung on the panel.
        steel, dark = METAL["iron"], TRIM["iron"]
        c.glyph(4, 6, ["+++#", ".oo.", ".o..", ".o..", ".o..", ".-.."],
                {"+": steel[4], "#": steel[1], "o": d[4], "-": d[1]})
        c.glyph(9, 5, ["oo-", "o.o", "++#", "++-", "++#", ".+-", ".+#"], {"o": d[4], "+": steel[4], "#": steel[2], "-": dark[2]})
    return c


def relief_map():
    """The board a relief map stands on: parchment in an oak frame with brass corners."""
    c = Canvas()
    rnd = random.Random("parchment")
    for y in range(16):
        for x in range(16):
            c.dot(x, y, PAPER[4 if rnd.random() < 0.2 else 3])
    for i in range(3, 14, 4):  # faint survey lines
        c.rect(i, 1, 1, 14, PAPER[2])
        c.rect(1, i, 14, 1, PAPER[2])
    c.edge(0, 0, 16, 16, WOOD[3], WOOD[1])
    c.edge(1, 1, 14, 14, WOOD[1], WOOD[4])
    for cx in (0, 14):
        for cy in (0, 14):
            c.rect(cx, cy, 2, 2, BRASS[3])
            c.dot(cx, cy, BRASS[5])
            c.dot(cx + 1, cy + 1, BRASS[1])
    return c


def backpack_sheet(tier):
    """32x32 sheet for the placed, worn and held backpack. gen_assets.py's PACK table names the regions."""
    r, b, roll = CLOTH[tier], BUCKLE[tier], BEDROLL[tier]
    c = Canvas(32)
    # Body: front, back, side, bottom.
    cloth(c, 0, 0, 10, 9, r)
    cloth(c, 10, 0, 10, 9, r, 2)
    cloth(c, 20, 0, 6, 9, r)
    cloth(c, 0, 9, 10, 6, r, 2)
    # Flap: front, side, top. Stitches run round its edge.
    cloth(c, 10, 9, 11, 5, r, 4)
    cloth(c, 21, 9, 7, 5, r, 4)
    cloth(c, 0, 15, 11, 7, r, 4)
    for x in range(12, 20, 2):
        c.dot(x, 12, r[2])
    for x in range(22, 27, 2):
        c.dot(x, 12, r[2])
    c.rect(2, 16, 1, 5, r[2])
    c.rect(8, 16, 1, 5, r[2])
    # Pockets.
    cloth(c, 11, 15, 6, 5, r)
    c.rect(11, 16, 6, 1, r[1])
    c.dot(13, 17, b[4])
    c.dot(14, 17, b[2])
    cloth(c, 17, 15, 2, 5, r)
    cloth(c, 19, 15, 4, 5, r)
    c.rect(19, 16, 4, 1, r[1])
    c.rect(11, 20, 6, 2, r[4])
    # Shoulder straps.
    c.rect(23, 14, 2, 10, r[1])
    c.rect(23, 14, 1, 10, r[2])
    c.rect(23, 19, 2, 1, b[3])
    c.rect(25, 14, 1, 10, r[0])
    # Bedroll: side with two buckled ties, then the rolled end.
    c.rect(0, 22, 12, 1, roll[4])
    c.rect(0, 23, 12, 1, roll[3])
    c.rect(0, 24, 12, 1, roll[1])
    for x in (2, 9):
        c.rect(x, 22, 1, 3, r[1])
        c.dot(x, 23, b[4])
    c.glyph(12, 22, ["+##", "#-#", "##-"], {"+": roll[4], "#": roll[3], "-": roll[1]})
    # Clasp and corner caps in the grade's metal.
    c.rect(26, 0, 2, 3, b[3])
    c.rect(26, 0, 2, 1, b[5])
    c.dot(27, 1, b[1])
    c.rect(26, 2, 2, 1, b[1])
    c.rect(26, 3, 2, 2, b[3])
    c.dot(26, 3, b[5])
    c.dot(27, 4, b[1])
    return c


# --- Items ---------------------------------------------------------------------------------------
def warp_stone():
    a = AMETHYST
    c = Canvas()
    c.glyph(2, 1, [
        "....oooo....",
        "..oo+##-oo..",
        ".o++####--o.",
        ".o+##oo##-o.",
        "o+##o**o##-o",
        "o+#o*WW*o#-o",
        "o##o*WW*o--o",
        "o###o**o#--o",
        ".o###oo#--o.",
        ".o-####---o.",
        "..oo----oo..",
        "....oooo....",
    ], {"o": a[0], "+": a[4], "#": a[3], "-": a[1], "*": (57, 214, 214), "W": (232, 255, 251)})
    c.dot(4, 2, a[5])
    c.dot(3, 4, a[5])
    for x, y in ((1, 1), (14, 3), (13, 13)):
        c.dot(x, y, a[4])
    return c


def relief_item():
    grass, water, rock, snow = MOSS, ramp("143a78", "1d55a8", "2f78d0", "57a0ea", "8cc6f7", "c8e8ff"), GRAVE, (246, 250, 252)
    c = Canvas()
    c.rect(1, 3, 14, 11, grass[3])
    for x in range(1, 15):
        for y in range(3, 14):
            if (x * 5 + y * 3) % 7 == 0:
                c.dot(x, y, grass[2])
    for x, y in ((3, 13), (3, 12), (4, 11), (4, 10), (3, 9), (2, 8), (2, 7), (1, 6)):
        c.rect(x, y, 2, 1, water[3])
        c.dot(x + 1, y, water[2])
    c.glyph(5, 1, [
        "....W....",
        "...WWs...",
        "..WW#s...",
        "..++#-W..",
        ".+++#-Ws.",
        ".++##-+#-",
        "+++##--#-",
        "+++##---.",
    ], {"W": snow, "s": (188, 204, 216), "+": rock[4], "#": rock[3], "-": rock[1]})
    c.edge(0, 13, 16, 2, WOOD[4], WOOD[1])
    c.rect(0, 5, 1, 9, WOOD[3])
    c.rect(15, 5, 1, 9, WOOD[1])
    for x in (0, 14):
        c.rect(x, 13, 2, 2, BRASS[3])
        c.dot(x, 13, BRASS[5])
    return c


UPGRADES = {
    "pickup": (ramp("174a22", "257234", "3a9c49", "5cc164", "8ddf8a", "cdf7c4"), [
        "...##...", "...+#...", "...+#...", ".+++###.", "..++##..", "...+#...", "#......#", "########"]),
    "magnet": (ramp("5a1014", "8a1a1e", "b92c2c", "dc4a42", "f0776a", "ffc0b4"), [
        "WW....WW", "ww....ww", "+#....+#", "+#....+#", "+#....+#", "+##..##-", ".+####-.", "..#---.."]),
    "feeding": (ramp("6a3208", "96500f", "c4761b", "e69c33", "f7c262", "ffe9b0"), [
        ".....g.g", "....ggg.", "...+#g..", "..++##..", ".++##-..", ".+##-...", "+##-....", "#-......"]),
    "refill": (ramp("10305e", "1c4c8c", "2d6fba", "4a94dc", "7fbcf2", "cbe6ff"), [
        "..+###..", ".+#..#+.", "+#....#.", "+#..####", "......##", ".#....#-", ".+#..#-.", "..###-.."]),
    "everlasting": (AMETHYST, [
        "........", ".++..##.", "+..##..#", "+..##..-", "#..##..-", "#..##..-", ".##..--.", "........"]),
    "compacting": (ramp("4a3a10", "7a621c", "a88a2c", "cfb044", "ecd272", "fff3bc"), [
        "..+###..", "...##...", "........", "+++####-", "+####---", "........", "...+#...", "..####.."]),
}


def upgrade(name):
    """A module: steel casing, dark window, bright symbol, and two contacts along the bottom."""
    r, rows = UPGRADES[name]
    steel = METAL["iron"]
    c = Canvas()
    c.rect(1, 1, 14, 13, steel[2])
    c.edge(1, 1, 14, 13, r[1], r[0])
    c.edge(2, 2, 12, 11, steel[4], steel[1])
    c.rect(3, 3, 10, 9, (30, 31, 38))
    for x, y in ((1, 1), (14, 1), (1, 13), (14, 13)):
        c.dot(x, y, CLEAR)
    c.dot(2, 2, steel[5])
    c.glyph(4, 3, rows, {"+": r[5], "#": r[3], "-": r[2], "W": steel[5], "w": steel[3], "g": (112, 196, 84)})
    for x in (4, 10):
        c.rect(x, 14, 2, 1, BRASS[3])
        c.dot(x, 14, BRASS[5])
    return c


# --- Interface -----------------------------------------------------------------------------------
def textures():
    """Every painted texture by path under textures/, as a Canvas."""
    out = {
        "block/gravestone": gravestone(), "block/gravestone_face": gravestone_face(),
        "block/workbench_top": workbench_top(), "block/workbench_front": workbench_side(True),
        "block/workbench_side": workbench_side(False), "block/relief_map": relief_map(),
        "block/waystone": waystone_sheet(), "block/waystone_stone": waystone_stone(), "block/waystone_gem": waystone_gem(),
        "block/chest_inside": chest_inside(), "block/furnace_inside": furnace_inside(),
        "item/warp_stone": warp_stone(), "item/relief_map": relief_item(),
    }
    for name in METAL:
        out[f"block/{name}_furnace_side"] = furnace_side(name)
        out[f"block/{name}_furnace_top"] = furnace_top(name)
        out[f"block/{name}_furnace_front"] = furnace_front(name, False)
        out[f"block/{name}_furnace_front_on"] = furnace_front(name, True)
        out[f"block/{name}_chest_side"] = chest_side(name, False)
        out[f"block/{name}_chest_front"] = chest_side(name, True)
        out[f"block/{name}_chest_top"] = chest_top(name)
        out[f"block/{name}_trim"] = trim(name)
    for tier in CLOTH:
        out[f"block/{tier}_backpack"] = backpack_sheet(tier)
    for name in UPGRADES:
        out[f"item/{name}_upgrade"] = upgrade(name)
    return out
