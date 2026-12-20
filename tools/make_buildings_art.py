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
         roof=(198, 78, 64, 255), roof_top=(228, 108, 92, 255), roof_edge=(150, 52, 42, 255)),
    dict(wall=(216, 202, 176, 255), wall_dark=(184, 168, 142, 255), side=(160, 146, 122, 255),
         roof=(96, 112, 130, 255), roof_top=(126, 142, 160, 255), roof_edge=(70, 84, 100, 255)),
    dict(wall=(228, 200, 166, 255), wall_dark=(196, 168, 136, 255), side=(172, 146, 116, 255),
         roof=(80, 126, 90, 255), roof_top=(110, 158, 118, 255), roof_edge=(56, 96, 66, 255)),
    dict(wall=(210, 180, 154, 255), wall_dark=(178, 150, 126, 255), side=(154, 128, 106, 255),
         roof=(158, 94, 62, 255), roof_top=(188, 122, 86, 255), roof_edge=(118, 66, 42, 255)),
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

SIDE = 16         # width of the visible side face
ROOF = 17         # roof thickness on the front
GROUND = 6        # ground shadow strip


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


def noise(x, y, seed=0):
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def texture(c, x, y, w, h, base, alt, seed, strength=0.12):
    for yy in range(int(y), int(y + h)):
        for xx in range(int(x), int(x + w)):
            if noise(xx, yy, seed) > 1.0 - strength:
                c.set(xx, yy, alt)


def window(c, x, y, w, h):
    """Inset window: shadow lip at the top, frame, glass, sill below."""
    c.rect(x, y, w, h, (110, 96, 84, 255))          # recess shadow
    c.rect(x + 1, y + 2, w - 2, h - 2, FRAME)
    c.rect(x + 2, y + 4, w - 4, h - 5, GLASS)
    c.rect(x + 2, y + 4, w - 4, 3, GLASS_LIGHT)
    c.rect(x + 2, y + h - 4, w - 4, 2, GLASS_DARK)
    c.rect(x + w // 2 - 1, y + 4, 2, h - 5, FRAME)
    c.rect(x - 1, y + h, w + 2, 2, (206, 198, 184, 255))


def door(c, x, y, w, h):
    c.rect(x, y, w, h, (104, 88, 74, 255))
    c.rect(x + 1, y + 2, w - 2, h - 2, DOOR)
    c.rect(x + 1, y + 2, w - 2, 2, (168, 116, 78, 255))
    c.rect(x + 3, y + 6, w - 6, h // 3, DOOR_DARK)
    c.rect(x + 3, y + h // 2 + 4, w - 6, h // 4, DOOR_DARK)
    c.set(x + w - 4, y + h // 2 + 2, (240, 208, 120, 255))
    c.rect(x - 2, y + h, w + 4, 2, (206, 198, 184, 255))


def roof(c, x, y, w, h, pal, seed, style):
    """Roof top surface plus a front fascia with thickness."""
    top_h = 10
    for i in range(w + 6):
        lift = int(5 * (1.0 - i / max(1, w + 5)))
        c.rect(x - 3 + i, y + lift, 1, top_h + 2 - lift, pal["roof_top"])
    texture(c, x - 3, y, w + 6, top_h + 2, pal["roof_top"], pal["roof"], seed, 0.16)
    c.rect(x - 3, y + top_h + 2, w + 6, h - top_h - 2, pal["roof"])
    c.rect(x - 3, y + top_h + 2, w + 6, 2, pal["roof_edge"])
    c.rect(x - 3, y + h - 3, w + 6, 3, pal["roof_edge"])
    if style == "pitched":
        for row in range(y + top_h + 2, y + h - 2, 4):
            c.rect(x - 2, row, w + 2, 1, pal["roof_edge"])
    else:
        # flat roof: parapet, water tank and AC unit on top
        c.rect(x + 4, y + 1, 10, 5, (170, 174, 178, 255))
        c.rect(x + w - 16, y + 1, 9, 5, (150, 154, 158, 255))
        c.rect(x + w - 15, y + 2, 7, 3, (198, 202, 206, 255))
    # shadow the roof throws on the wall below
    c.rect(x, y + h, w, 4, (118, 104, 90, 255))


def awning(c, x, y, w):
    c.rect(x, y, w, 4, AWNING_B)
    for i in range(0, w, 8):
        c.rect(x + i, y, 4, 4, AWNING_A)
    c.rect(x, y + 4, w, 4, AWNING_A)          # front face of the awning
    for i in range(0, w, 8):
        c.rect(x + i + 2, y + 4, 3, 4, AWNING_B)
    c.rect(x, y + 8, w, 2, (150, 52, 48, 255))  # shadow under it


def building(c, x, y, w, h, pal, style, seed):
    # ground shadow: bottom and right
    c.rect(x + 4, y + h - GROUND, w - 2, GROUND, SHADOW)
    c.rect(x + w - 4, y + 8, 4, h - 8, SHADOW)

    body_w = w - SIDE - 2
    body_x = x
    roof_h = ROOF
    wall_y = y + roof_h + 3
    wall_h = h - GROUND - wall_y + y

    # side face
    c.rect(body_x + body_w, wall_y, SIDE, wall_h, pal["side"])
    texture(c, body_x + body_w, wall_y, SIDE, wall_h, pal["side"], pal["wall_dark"], seed + 5, 0.14)
    c.rect(body_x + body_w, wall_y, 1, wall_h, pal["wall_dark"])
    var = 0
    while wall_h > 46 and wall_y + 10 + var * 22 + 11 < y + h - GROUND - 6:
        c.rect(body_x + body_w + 3, wall_y + 10 + var * 22, 9, 11, (86, 104, 114, 255))
        c.rect(body_x + body_w + 3, wall_y + 10 + var * 22, 9, 3, (128, 152, 164, 255))
        var += 1

    # front wall
    c.rect(body_x, wall_y, body_w, wall_h, pal["wall"])
    texture(c, body_x, wall_y, body_w, wall_h, pal["wall"], pal["wall_dark"], seed, 0.10)
    c.rect(body_x, wall_y, body_w, 2, pal["wall_dark"])
    c.rect(body_x, wall_y + wall_h - 2, body_w, 2, pal["wall_dark"])

    # roof over everything
    roof(c, body_x, y, body_w + SIDE, roof_h, pal, seed, style)

    if style == "shop":
        # sign band
        c.rect(body_x + 4, wall_y + 2, body_w - 8, 8, (60, 60, 76, 255))
        c.rect(body_x + 5, wall_y + 3, body_w - 10, 6, (92, 94, 116, 255))
        for i in range(body_x + 8, body_x + body_w - 10, 7):
            c.rect(i, wall_y + 5, 3, 3, (240, 228, 150, 255))
        awning(c, body_x + 2, wall_y + 12, body_w - 4)
        # display window
        wx = body_x + 6
        wy = wall_y + 24
        ww = body_w - 14
        wh = wall_h - 30
        c.rect(wx, wy, ww, wh, (110, 96, 84, 255))
        c.rect(wx + 1, wy + 2, ww - 2, wh - 2, FRAME)
        c.rect(wx + 2, wy + 4, ww - 4, wh - 5, GLASS)
        c.rect(wx + 2, wy + 4, ww - 4, 4, GLASS_LIGHT)
        c.rect(wx + 2, wy + wh - 6, ww - 4, 3, GLASS_DARK)
        door(c, body_x + body_w - 18, y + h - GROUND - 22, 13, 22)
        return

    if style == "apartment":
        cols = max(2, (body_w - 14) // 30)
        rows = max(1, (wall_h - 16) // 22)
        for r in range(rows):
            for col in range(cols):
                wx = body_x + 10 + col * ((body_w - 18) // cols)
                wy = wall_y + 7 + r * 22
                window(c, wx, wy, 16, 13)
                if r < rows - 1:
                    c.rect(wx - 2, wy + 15, 20, 2, (188, 186, 190, 255))
                    c.rect(wx - 2, wy + 13, 2, 3, (158, 156, 162, 255))
                    c.rect(wx + 16, wy + 13, 2, 3, (158, 156, 162, 255))
        door(c, body_x + body_w // 2 - 7, y + h - GROUND - 22, 14, 22)
        return

    if style == "office":
        cols = max(2, (body_w - 10) // 20)
        rows = max(1, (wall_h - 12) // 18)
        for r in range(rows):
            for col in range(cols):
                wx = body_x + 7 + col * ((body_w - 14) // cols)
                wy = wall_y + 6 + r * 18
                c.rect(wx, wy, 14, 12, (104, 96, 88, 255))
                c.rect(wx + 1, wy + 1, 12, 10, GLASS)
                c.rect(wx + 1, wy + 1, 12, 3, GLASS_LIGHT)
                c.rect(wx, wy + 12, 14, 2, (206, 198, 184, 255))
        door(c, body_x + body_w // 2 - 7, y + h - GROUND - 22, 14, 22)
        return

    # plain house
    slots = max(2, (body_w - 16) // 32)
    rows = 2 if wall_h >= 58 else 1
    for r in range(rows):
        for i in range(slots):
            wx = body_x + 10 + i * ((body_w - 20) // slots)
            window(c, wx, wall_y + 9 + r * 20, 16, 13)
    c.rect(body_x, y + h - GROUND - 4, body_w, 4, pal["wall_dark"])
    door(c, body_x + body_w // 2 - 7, y + h - GROUND - 24, 14, 24)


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
