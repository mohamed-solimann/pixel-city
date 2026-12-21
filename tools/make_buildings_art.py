#!/usr/bin/env python3
"""Generates the building facades (assets/buildings.png + buildings.json).

2.5D pixel buildings: a front face, a darker side face, a roof with real
thickness and overhang, a cast shadow on the ground, and inset windows and
doors. Same names and sizes as the atlas entries they replace, so the city
generator is untouched.

Run:  python3 tools/make_buildings_art.py
"""
import json
import struct
import zlib

SIZE = (768, 512)

PALETTES = [
    dict(wall=(234, 216, 190, 255), wall_dark=(198, 176, 148, 255), side=(176, 154, 128, 255),
         roof=(198, 78, 64, 255), roof_top=(228, 108, 92, 255), roof_edge=(150, 52, 42, 255),
         shutter=(96, 132, 104, 255)),
    dict(wall=(216, 202, 176, 255), wall_dark=(184, 168, 142, 255), side=(160, 146, 122, 255),
         roof=(96, 112, 130, 255), roof_top=(126, 142, 160, 255), roof_edge=(70, 84, 100, 255),
         shutter=(126, 108, 96, 255)),
    dict(wall=(228, 200, 166, 255), wall_dark=(196, 168, 136, 255), side=(172, 146, 116, 255),
         roof=(80, 126, 90, 255), roof_top=(110, 158, 118, 255), roof_edge=(56, 96, 66, 255),
         shutter=(176, 152, 108, 255)),
    dict(wall=(210, 180, 154, 255), wall_dark=(178, 150, 126, 255), side=(154, 128, 106, 255),
         roof=(158, 94, 62, 255), roof_top=(188, 122, 86, 255), roof_edge=(118, 66, 42, 255),
         shutter=(88, 104, 120, 255)),
]

GLASS = (140, 190, 208, 255)
GLASS_DARK = (96, 142, 164, 255)
GLASS_LIGHT = (198, 232, 240, 255)
FRAME = (246, 244, 236, 255)
DOOR = (140, 92, 58, 255)
DOOR_DARK = (104, 64, 38, 255)
SHADOW = (86, 92, 88, 255)
AWNING_A = (204, 74, 70, 255)
AWNING_B = (242, 236, 224, 255)



WALL = 17         # the street-side wall strip, seen almost edge on
EDGE = 4          # roof edge band


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[(0, 0, 0, 0)] * w for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def rect(self, x, y, w, h, c):
        for yy in range(int(y), int(y + h)):
            for xx in range(int(x), int(x + w)):
                self.set(xx, yy, c)

    def hline(self, x, y, w, c):
        self.rect(x, y, w, 1, c)

    def vline(self, x, y, h, c):
        self.rect(x, y, 1, h, c)


def noise(x, y, seed=0):
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def shade(c, f):
    return (max(0, min(255, int(c[0] * f))), max(0, min(255, int(c[1] * f))),
            max(0, min(255, int(c[2] * f))), c[3])


def mix(a, b, t):
    return (int(a[0] + (b[0] - a[0]) * t), int(a[1] + (b[1] - a[1]) * t),
            int(a[2] + (b[2] - a[2]) * t), 255)


def texture(c, x, y, w, h, base, alt, seed, strength=0.1):
    for yy in range(int(y), int(y + h)):
        for xx in range(int(x), int(x + w)):
            if noise(xx, yy, seed) > 1.0 - strength:
                c.set(xx, yy, alt)


def drop_shadow(c, x, y, w, h, depth=3):
    """A top-down object casts its shadow down and to the right."""
    c.rect(x + 2, y + h, w, depth, (92, 96, 96, 255))
    c.rect(x + w, y + 2, depth, h, (92, 96, 96, 255))


def pitched_roof(c, x, y, w, h, pal, seed):
    ridge = y + int(h * 0.46)
    # upper slope catches the sun, lower slope falls away
    c.rect(x, y, w, h, pal["roof_top"])
    texture(c, x, y, w, h, pal["roof_top"], pal["roof"], seed, 0.14)
    c.rect(x, ridge, w, h - (ridge - y), shade(pal["roof"], 0.82))
    texture(c, x, ridge, w, h - (ridge - y), pal["roof"], shade(pal["roof"], 0.9), seed + 3, 0.12)
    # tile rows with staggered joints
    for row in range(y + 4, y + h, 5):
        base = pal["roof_top"] if row < ridge else shade(pal["roof"], 0.82)
        c.hline(x, row, w, shade(base, 0.74))
        c.hline(x, row + 1, w, mix(base, (255, 250, 240, 255), 0.18))
        offset = (row // 5) % 2 * 4
        for col in range(x + offset, x + w, 8):
            c.vline(col, row - 4, 4, shade(base, 0.86))
    # ridge cap
    c.hline(x, ridge - 2, w, mix(pal["roof_top"], (255, 248, 232, 255), 0.45))
    c.hline(x, ridge - 1, w, shade(pal["roof_top"], 0.7))
    c.hline(x, ridge, w, shade(pal["roof"], 0.58))
    c.hline(x, ridge + 1, w, mix(pal["roof"], (30, 30, 34, 255), 0.22))
    # eaves: light on the top edge, shadow on the bottom
    c.hline(x, y, w, mix(pal["roof_top"], (255, 250, 235, 255), 0.25))
    c.hline(x, y + h - 3, w, shade(pal["roof"], 0.70))
    c.hline(x, y + h - 2, w, shade(pal["roof"], 0.54))
    c.hline(x, y + h - 1, w, shade(pal["roof"], 0.38))
    # parapet shadow falling inwards from the sun side
    for i in range(3):
        c.hline(x, y + i, w, mix(pal["roof_top"], (40, 40, 44, 255), 0.18 - i * 0.05))
    c.rect(x + w - 3, y, 3, h, mix(pal["roof_top"], (40, 40, 44, 255), 0.12))


def flat_roof(c, x, y, w, h, pal, seed):
    c.rect(x, y, w, h, mix(pal["roof"], (168, 164, 158, 255), 0.55))
    texture(c, x, y, w, h, mix(pal["roof"], (168, 164, 158, 255), 0.55),
            mix(pal["roof"], (140, 138, 134, 255), 0.5), seed, 0.12)
    # parapet: bright on the sun side, dark on the far side
    c.rect(x, y, w, EDGE, mix(pal["roof"], (255, 248, 232, 255), 0.28))
    c.rect(x, y + h - EDGE, w, EDGE, shade(pal["roof"], 0.62))
    c.rect(x, y, EDGE, h, mix(pal["roof"], (255, 248, 232, 255), 0.18))
    c.rect(x + w - EDGE, y, EDGE, h, shade(pal["roof"], 0.7))
    # gravel edge band just inside the parapet
    for k in range(EDGE, EDGE + 3):
        c.hline(x + k, y + k, w - k * 2, mix(pal["roof"], (196, 190, 180, 255), 0.25))
    # inner shadow from the parapet
    c.hline(x + EDGE, y + EDGE, w - EDGE * 2, shade(pal["roof"], 0.8))
    c.vline(x + w - EDGE - 1, y + EDGE, h - EDGE * 2, shade(pal["roof"], 0.82))


def water_tank(c, x, y):
    drop_shadow(c, x, y, 14, 12, 2)
    c.rect(x, y + 1, 14, 10, (150, 154, 158, 255))
    c.rect(x + 1, y, 12, 12, (176, 180, 184, 255))
    c.rect(x + 2, y + 1, 10, 4, (206, 210, 214, 255))
    c.rect(x + 2, y + 9, 10, 2, (140, 144, 148, 255))
    c.vline(x + 7, y + 1, 10, (160, 164, 168, 255))


def ac_unit(c, x, y, w=12, h=9):
    drop_shadow(c, x, y, w, h, 2)
    c.rect(x, y, w, h, (96, 100, 104, 255))          # dark casing
    c.rect(x + 1, y + 1, w - 2, h - 2, (132, 136, 140, 255))
    for k in range(2, h - 3, 2):
        c.hline(x + 2, y + k, w - 4, (84, 88, 92, 255))   # slats
    c.hline(x + 1, y + 1, w - 2, (172, 176, 180, 255))    # lit top edge
    c.vline(x + 1, y + 1, h - 2, (160, 164, 168, 255))
    c.rect(x + w - 4, y + h - 4, 3, 3, (72, 76, 80, 255))


def skylight(c, x, y, w=14, h=10):
    drop_shadow(c, x, y, w, h, 2)
    c.rect(x, y, w, h, (120, 124, 128, 255))
    c.rect(x + 1, y + 1, w - 2, h - 2, GLASS_DARK)
    c.rect(x + 1, y + 1, w - 2, h - 4, GLASS)
    for i in range(min(w - 4, h - 5)):
        c.set(x + 2 + i, y + 2 + i, GLASS_LIGHT)


def stair_hut(c, x, y, w=22, h=16):
    drop_shadow(c, x, y, w, h, 3)
    c.rect(x, y, w, h, (176, 172, 164, 255))
    c.rect(x + 1, y + 1, w - 2, h - 2, (198, 194, 186, 255))
    c.hline(x + 1, y + 1, w - 2, (218, 214, 206, 255))
    c.rect(x + w // 2 - 4, y + h - 6, 8, 5, (128, 122, 112, 255))
    c.hline(x + w // 2 - 4, y + h - 6, 8, (104, 98, 90, 255))


def planter(c, x, y, w=16, h=8):
    drop_shadow(c, x, y, w, h, 2)
    c.rect(x, y, w, h, (146, 108, 76, 255))
    c.rect(x + 1, y + 1, w - 2, h - 2, (176, 132, 92, 255))
    for k in range(2, w - 2, 4):
        c.rect(x + k, y + 2, 3, 4, (96, 148, 84, 255))
        c.set(x + k + 1, y + 1, (128, 178, 104, 255))


def wall_strip(c, x, y, w, h, pal, style, seed):
    """The street-side wall, seen almost edge on: shadowed, with a door."""
    c.rect(x, y, w, h, shade(pal["wall"], 0.52))
    texture(c, x, y, w, h, shade(pal["wall"], 0.52), shade(pal["wall_dark"], 0.60), seed, 0.09)
    c.rect(x, y, w, 5, shade(pal["wall"], 0.34))
    c.hline(x, y + 4, w, shade(pal["wall_dark"], 0.7))
    c.rect(x, y + h - 3, w, 3, shade(pal["wall_dark"], 0.86))
    if style == "shop":
        # awning projecting over the pavement, seen from above
        c.rect(x + 3, y - 6, w - 6, 7, AWNING_A)
        for i in range(x + 3, x + w - 6, 8):
            c.rect(i, y - 6, 4, 7, AWNING_B)
        c.hline(x + 3, y - 6, w - 6, (250, 244, 230, 255))
        c.rect(x + 3, y + 1, w - 6, 2, (120, 44, 40, 255))
        # big display window
        c.rect(x + 8, y + 4, w - 26, h - 8, (86, 92, 104, 255))
        c.rect(x + 9, y + 5, w - 28, h - 10, GLASS_DARK)
        c.rect(x + 9, y + 5, w - 28, 4, GLASS)
        c.rect(x + w - 16, y + 3, 10, h - 6, DOOR)
        c.hline(x + w - 16, y + 3, 10, (172, 120, 80, 255))
    else:
        c.rect(x + w // 2 - 6, y + 3, 11, h - 4, DOOR)
        c.hline(x + w // 2 - 6, y + 3, 11, (172, 120, 80, 255))
        c.rect(x + w // 2 - 5, y + h - 3, 9, 2, (150, 142, 128, 255))
        for wx in (x + 8, x + w - 22):
            c.rect(wx, y + 4, 13, h - 9, (96, 88, 80, 255))
            c.rect(wx + 1, y + 5, 11, h - 11, GLASS_DARK)
            c.rect(wx + 1, y + 5, 11, 3, GLASS)
    # the wall throws a shadow onto the pavement
    c.rect(x + 2, y + h, w - 2, 4, (88, 92, 92, 255))
    c.hline(x + 4, y + h + 4, w - 6, (104, 108, 108, 255))


def building(c, x, y, w, h, pal, style, seed):
    wall_y = y + h - WALL
    roof_h = h - WALL - 3
    if style == "pitched":
        pitched_roof(c, x, y, w, roof_h, pal, seed)
        # chimney with its shadow
        cx = x + w - 40
        drop_shadow(c, cx, y + 10, 18, 16, 3)
        c.rect(cx, y + 9, 18, 17, (146, 88, 78, 255))
        c.rect(cx + 1, y + 10, 16, 15, (182, 116, 100, 255))
        c.rect(cx + 2, y + 11, 14, 4, (204, 140, 122, 255))
        c.rect(cx + 5, y + 15, 8, 8, (64, 48, 44, 255))
        c.hline(cx, y + 9, 18, (120, 70, 62, 255))
        ac_unit(c, x + 16, y + 18, 18, 13)
        ac_unit(c, x + w - 62, y + h - 34, 16, 12)
        for k in range(3):
            vx = x + 14 + k * 17
            vy = y + h - 18
            c.rect(vx, vy, 4, 4, (150, 154, 158, 255))
            c.rect(vx + 1, vy + 1, 2, 2, (110, 114, 118, 255))
        if w > 100:
            skylight(c, x + 40, y + h - 30, 16, 11)
        if w > 120:
            ac_unit(c, x + w // 2 - 6, y + 20, 16, 12)
            planter(c, x + w // 2 + 16, y + 22, 14, 8)
    else:
        flat_roof(c, x, y, w, roof_h, pal, seed)
        stair_hut(c, x + w - 34, y + 8)
        water_tank(c, x + 14, y + 14)
        ac_unit(c, x + 34, y + 16)
        ac_unit(c, x + w - 44, y + roof_h - 26)
        skylight(c, x + 16, y + roof_h - 28)
        if style == "office":
            ac_unit(c, x + w // 2 - 6, y + roof_h // 2, 14, 11)
            skylight(c, x + w // 2 + 14, y + roof_h // 2 - 4)
        if style == "apartment":
            planter(c, x + 30, y + roof_h - 22, 18, 9)
            planter(c, x + 52, y + roof_h - 22, 14, 9)
        if w > 140:
            water_tank(c, x + w - 58, y + roof_h - 24)

    wall_strip(c, x, wall_y, w, WALL, pal, style, seed)


LAYOUT = [
    ("house_a", 128, 96, 0, "pitched"),
    ("house_b", 96, 96, 1, "pitched"),
    ("house_c", 128, 96, 2, "pitched"),
    ("house_d", 96, 96, 3, "pitched"),
    ("house_e", 96, 96, 0, "pitched"),
    ("shop_a", 128, 96, 1, "shop"),
    ("shop_b", 160, 96, 2, "shop"),
    ("shop_c", 96, 96, 3, "shop"),
    ("apartment", 160, 128, 0, "apartment"),
    ("apartment2", 128, 128, 1, "apartment"),
    ("office", 128, 128, 2, "office"),
    ("tower", 160, 160, 3, "apartment"),
]


def main():
    c = Canvas(*SIZE)
    rects = {}
    x = 3
    y = 3
    shelf = 0
    for name, w, h, pi, style in LAYOUT:
        if x + w > SIZE[0] - 3:
            x = 3
            y += shelf + 5
            shelf = 0
        building(c, x, y, w, h, PALETTES[pi], style, hash(name) & 0xFFFF)
        rects[name] = [x, y, w, h]
        x += w + 5
        shelf = max(shelf, h)

    rows = []
    for yy in range(SIZE[1]):
        row = bytearray([0])
        for xx in range(SIZE[0]):
            row += bytes(c.px[yy][xx])
        rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    ihdr = struct.pack(">IIBBBBB", SIZE[0], SIZE[1], 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    open("assets/buildings.png", "wb").write(png)
    json.dump({"rects": rects}, open("assets/buildings.json", "w"), indent=1)
    print("wrote assets/buildings.png with", len(rects), "buildings")


if __name__ == "__main__":
    main()
