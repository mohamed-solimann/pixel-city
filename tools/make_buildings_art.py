#!/usr/bin/env python3
"""Generates the building facades (assets/buildings.png + buildings.json).

Front elevations at 32px scale: tiled or flat roofs, plaster and brick walls
with noise, framed windows with sills, panelled doors with steps, shop awnings
and sign boards, balconies on apartments. Names match the original atlas names,
so the city generator picks them up unchanged.

Run:  python3 tools/make_buildings_art.py
"""
import json
import struct
import zlib

SIZE = (768, 512)

PALETTES = [
    dict(wall=(232, 214, 186, 255), wall2=(206, 186, 158, 255), roof=(196, 74, 62, 255),
         roof2=(160, 54, 46, 255), trim=(250, 244, 232, 255)),
    dict(wall=(214, 198, 170, 255), wall2=(188, 170, 142, 255), roof=(92, 106, 122, 255),
         roof2=(70, 82, 96, 255), trim=(240, 236, 226, 255)),
    dict(wall=(226, 196, 160, 255), wall2=(198, 168, 134, 255), roof=(76, 120, 84, 255),
         roof2=(56, 96, 66, 255), trim=(246, 240, 228, 255)),
    dict(wall=(206, 176, 150, 255), wall2=(178, 148, 124, 255), roof=(150, 88, 58, 255),
         roof2=(120, 66, 42, 255), trim=(244, 236, 224, 255)),
]

GLASS = (150, 198, 214, 255)
GLASS_DARK = (104, 150, 170, 255)
GLASS_LIGHT = (206, 236, 244, 255)
FRAME = (250, 248, 240, 255)
DOOR = (140, 92, 58, 255)
DOOR_DARK = (108, 66, 40, 255)
AWNING = [(206, 74, 70, 255), (244, 238, 226, 255)]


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


def texture(c, x, y, w, h, base, alt, seed, strength=0.28):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            if noise(xx, yy, seed) > 1.0 - strength:
                c.set(xx, yy, alt)


def window(c, x, y, w=18, h=15, sill=True):
    c.rect(x, y, w, h, FRAME)
    c.rect(x + 2, y + 2, w - 4, h - 4, GLASS)
    c.rect(x + 2, y + 2, w - 4, 3, GLASS_LIGHT)
    c.rect(x + w // 2 - 1, y + 2, 2, h - 4, FRAME)
    c.rect(x + 2, y + h // 2 - 1, w - 4, 1, FRAME)
    c.rect(x + 2, y + h - 5, w - 4, 3, GLASS_DARK)
    if sill:
        c.rect(x - 1, y + h, w + 2, 2, (198, 190, 176, 255))


def door(c, x, y, w=14, h=22):
    c.rect(x, y, w, h, DOOR)
    c.rect(x + 1, y + 1, w - 2, h - 2, (160, 108, 70, 255))
    c.rect(x + 3, y + 4, w - 6, 6, DOOR_DARK)
    c.rect(x + 3, y + 12, w - 6, 6, DOOR_DARK)
    c.set(x + w - 4, y + 11, (238, 206, 120, 255))
    c.rect(x - 2, y + h, w + 4, 3, (200, 196, 188, 255))


def pitched_roof(c, x, y, w, h, pal, seed):
    c.rect(x, y, w, h, pal["roof"])
    light = tuple(min(255, int(v * 1.22)) for v in pal["roof"][:3]) + (255,)
    for row in range(0, h, 6):
        c.rect(x, y + row, w, 1, pal["roof2"])
        for col in range((row // 6) % 2 * 4, w, 8):
            c.rect(x + col, y + row + 1, 6, 4, light)
    texture(c, x, y, w, h, pal["roof"], pal["roof2"], seed, 0.2)
    c.rect(x, y, w, 3, pal["roof2"])
    # chimney
    cx = x + w // 3
    c.rect(cx, y - 6, 8, 8, (150, 96, 82, 255))
    c.rect(cx, y - 6, 8, 2, (120, 74, 62, 255))


def flat_roof(c, x, y, w, h, pal, seed):
    c.rect(x, y, w, h, (188, 186, 182, 255))
    texture(c, x, y, w, h, (188, 186, 182, 255), (168, 166, 162, 255), seed, 0.25)
    c.rect(x, y, w, 4, (156, 154, 150, 255))
    c.rect(x, y + h - 3, w, 3, (140, 138, 134, 255))
    # rooftop props
    c.rect(x + w - 34, y + 5, 14, 10, (170, 172, 176, 255))
    c.rect(x + w - 33, y + 6, 12, 8, (206, 208, 212, 255))
    c.rect(x + 10, y + 5, 12, 12, (110, 132, 146, 255))
    c.rect(x + 11, y + 6, 10, 10, (150, 178, 190, 255))
    c.rect(x + 10, y + 5, 12, 2, (86, 104, 116, 255))


def awning(c, x, y, w):
    c.rect(x, y, w, 7, AWNING[0])
    for i in range(0, w, 8):
        c.rect(x + i, y, 4, 7, AWNING[1])
    c.rect(x, y + 7, w, 2, (120, 44, 42, 255))
    for i in range(0, w, 8):
        c.rect(x + i + 1, y + 9, 4, 2, AWNING[1])


def sign_board(c, x, y, w, pal, seed):
    c.rect(x, y, w, 9, (58, 58, 74, 255))
    c.rect(x + 1, y + 1, w - 2, 7, (86, 88, 110, 255))
    for i in range(x + 4, x + w - 4, 6):
        c.rect(i, y + 3, 3, 3, (238, 226, 150, 255))


def shop_front(c, x, y, w, h, pal, seed, with_sign=True):
    if with_sign:
        sign_board(c, x + 6, y + 2, w - 12, pal, seed)
    awning(c, x + 4, y + 13, w - 8)
    # big display window
    wx = x + 8
    wy = y + 24
    ww = w - 16
    wh = h - 34
    c.rect(wx, wy, ww, wh, FRAME)
    c.rect(wx + 2, wy + 2, ww - 4, wh - 4, GLASS)
    c.rect(wx + 2, wy + 2, ww - 4, 4, GLASS_LIGHT)
    c.rect(wx + 2, wy + wh - 8, ww - 4, 6, GLASS_DARK)
    c.rect(wx + ww // 2 - 1, wy + 2, 2, wh - 4, FRAME)
    # door to the side
    door(c, x + w - 24, y + h - 24, 14, 24)


def facade(c, x, y, w, h, pal, style, seed):
    """style: 'house' | 'shop' | 'apartment' | 'office'"""
    roof_h = max(10, int(h * 0.22))
    wall_y = y + roof_h
    wall_h = h - roof_h

    if style in ("house", "shop"):
        pitched_roof(c, x, y, w, roof_h, pal, seed)
    else:
        flat_roof(c, x, y, w, roof_h, pal, seed)

    c.rect(x, wall_y, w, wall_h, pal["wall"])
    texture(c, x, wall_y, w, wall_h, pal["wall"], pal["wall2"], seed, 0.10)
    c.rect(x, wall_y, w, 2, pal["trim"])
    c.rect(x, y + h - 3, w, 3, pal["wall2"])

    if style == "shop":
        shop_front(c, x, wall_y, w, wall_h, pal, seed)
        return

    if style == "office":
        cols = max(2, (w - 12) // 22)
        rows = max(1, (wall_h - 10) // 20)
        for r in range(rows):
            for col in range(cols):
                wx = x + 8 + col * ((w - 16) // cols)
                wy = wall_y + 8 + r * 20
                c.rect(wx, wy, 16, 14, GLASS_DARK)
                c.rect(wx + 1, wy + 1, 14, 12, GLASS)
                c.rect(wx + 1, wy + 1, 14, 3, GLASS_LIGHT)
                c.rect(wx, wy + 14, 16, 2, pal["trim"])
        door(c, x + w // 2 - 8, y + h - 22, 16, 22)
        return

    if style == "apartment":
        cols = max(2, (w - 16) // 30)
        rows = max(1, (wall_h - 26) // 24)
        for r in range(rows):
            for col in range(cols):
                wx = x + 12 + col * ((w - 24) // cols)
                wy = wall_y + 8 + r * 24
                window(c, wx, wy, 18, 15)
                if r < rows - 1:
                    c.rect(wx - 2, wy + 17, 20, 2, (176, 176, 180, 255))
                    c.rect(wx - 2, wy + 15, 2, 4, (150, 150, 156, 255))
                    c.rect(wx + 16, wy + 15, 2, 4, (150, 150, 156, 255))
        door(c, x + w // 2 - 8, y + h - 24, 16, 24)
        return

    # plain house: two or three windows and a door
    slots = max(2, (w - 20) // 34)
    for i in range(slots):
        wx = x + 12 + i * ((w - 24) // slots)
        window(c, wx, wall_y + 8, 18, 15)
    door(c, x + w // 2 - 8, y + h - 26, 16, 26)


LAYOUT = [
    ("house_a", 128, 96, 0, "house"),
    ("house_b", 96, 96, 1, "house"),
    ("house_c", 128, 96, 2, "house"),
    ("house_d", 96, 96, 3, "house"),
    ("house_e", 96, 96, 0, "house"),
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
    x = 2
    y = 2
    shelf = 0
    for name, w, h, pi, style in LAYOUT:
        if x + w > SIZE[0] - 2:
            x = 2
            y += shelf + 4
            shelf = 0
        facade(c, x, y, w, h, PALETTES[pi], style, hash(name) & 0xFFFF)
        rects[name] = [x, y, w, h]
        x += w + 4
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
