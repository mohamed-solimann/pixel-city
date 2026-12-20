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


SIDE = 18         # width of the visible side face
ROOF = 20         # roof thickness on the front
GROUND = 8        # ground shadow strip


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[(0, 0, 0, 0)] * w for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def get(self, x, y):
        if 0 <= x < self.w and 0 <= y < self.h:
            return self.px[y][x]
        return (0, 0, 0, 0)

    def rect(self, x, y, w, h, c):
        for yy in range(int(y), int(y + h)):
            for xx in range(int(x), int(x + w)):
                self.set(xx, yy, c)

    def hline(self, x, y, w, c):
        self.rect(x, y, w, 1, c)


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


def texture(c, x, y, w, h, base, alt, seed, strength=0.12):
    for yy in range(int(y), int(y + h)):
        for xx in range(int(x), int(x + w)):
            if noise(xx, yy, seed) > 1.0 - strength:
                c.set(xx, yy, alt)


def plaster(c, x, y, w, h, pal, seed):
    """Wall with a warm sunlit top, a cool shadow low down and grain."""
    c.rect(x, y, w, h, pal["wall"])
    texture(c, x, y, w, h, pal["wall"], mix(pal["wall"], pal["wall_dark"], 0.45), seed, 0.05)
    # sun catches the upper third
    for i in range(3):
        c.hline(x, y + i, w, mix(pal["wall"], (255, 250, 235, 255), 0.16 - i * 0.05))
    # grime and shadow towards the ground
    for i in range(5):
        c.hline(x, y + h - 1 - i, w, shade(pal["wall"], 0.93 - i * 0.015))


def cast_shadow(c, x, y, w, h):
    """A soft shadow falling down and to the right, stepped like pixel art."""
    for i in range(GROUND):
        inset = i // 2
        col = shade(SHADOW, 0.75 + 0.05 * i)
        c.rect(x + 3 + inset, y + h - GROUND + i, w - 2 - inset * 2, 1, col)
    c.rect(x + w - 5, y + 10, 5, h - GROUND - 10, shade(SHADOW, 0.9))
    c.rect(x + w - 3, y + 12, 3, h - GROUND - 12, shade(SHADOW, 0.75))


def window(c, x, y, w, h, pal, shutters=False, box=False):
    """Recessed window: shadow lip, frame, three-tone glass, sill, optional extras."""
    c.rect(x - 1, y - 1, w + 2, h + 2, shade(pal["wall_dark"], 0.72))   # recess
    c.rect(x, y + 1, w, h - 1, FRAME)
    c.rect(x + 2, y + 3, w - 4, h - 4, GLASS_DARK)
    c.rect(x + 2, y + 3, w - 4, h - 7, GLASS)
    # diagonal reflection
    for i in range(min(w - 6, h - 8)):
        c.set(x + 3 + i, y + 4 + i, GLASS_LIGHT)
    c.rect(x + w // 2 - 1, y + 3, 2, h - 4, FRAME)
    c.hline(x + 2, y + h // 2, w - 4, FRAME)
    # sill with a shadow under it
    c.rect(x - 2, y + h, w + 4, 2, (214, 206, 192, 255))
    c.hline(x - 2, y + h + 2, w + 4, shade(pal["wall_dark"], 0.8))
    if shutters:
        for side in (0, 1):
            sx = x - 6 if side == 0 else x + w + 1
            c.rect(sx, y + 1, 5, h - 1, pal["shutter"])
            for k in range(2, h - 2, 3):
                c.hline(sx, y + k, 5, shade(pal["shutter"], 0.82))
    if box:
        c.rect(x - 1, y + h + 2, w + 2, 4, (150, 96, 62, 255))
        c.rect(x - 1, y + h + 2, w + 2, 1, (186, 126, 84, 255))
        for k in range(x, x + w, 4):
            c.set(k + 1, y + h + 3, (92, 140, 74, 255))
            c.set(k + 2, y + h + 4, (212, 96, 110, 255))


def door(c, x, y, w, h, pal):
    c.rect(x - 1, y - 1, w + 2, h + 1, shade(pal["wall_dark"], 0.7))
    c.rect(x, y, w, h, DOOR)
    c.rect(x + 1, y + 1, w - 2, 2, (172, 120, 80, 255))
    c.rect(x + 2, y + 5, w - 4, h // 3 - 2, DOOR_DARK)
    c.rect(x + 2, y + h // 2 + 3, w - 4, h // 3 - 2, DOOR_DARK)
    c.rect(x + w - 4, y + h // 2 - 1, 2, 2, (246, 214, 120, 255))
    c.rect(x - 3, y + h, w + 6, 3, (206, 198, 184, 255))
    c.hline(x - 3, y + h + 3, w + 6, (150, 142, 128, 255))


def roof(c, x, y, w, h, pal, seed, style):
    """Roof with real thickness, an overhang, tiles and rooftop clutter."""
    top_h = 11
    # the slab, lifted at the back for depth
    for i in range(w + 8):
        lift = int(6 * (1.0 - i / max(1, w + 7)))
        c.rect(x - 4 + i, y + lift, 1, top_h + 2 - lift, pal["roof_top"])
    texture(c, x - 4, y, w + 8, top_h + 2, pal["roof_top"], pal["roof"], seed, 0.18)
    if style == "pitched":
        for row in range(y + 2, y + top_h + 2, 4):
            c.hline(x - 4, row, w + 8, shade(pal["roof_top"], 0.9))
        for col in range(x - 2, x + w + 4, 6):
            for row in range(y + 1, y + top_h + 1):
                c.set(col + (row // 4) % 2 * 3, row, shade(pal["roof_top"], 0.84))
    # ridge highlight along the back edge
    c.hline(x - 4, y, w + 8, mix(pal["roof_top"], (255, 250, 240, 255), 0.35))
    # fascia: the visible thickness of the roof
    c.rect(x - 4, y + top_h + 2, w + 8, h - top_h - 2, pal["roof"])
    c.hline(x - 4, y + top_h + 2, w + 8, pal["roof_edge"])
    c.hline(x - 4, y + h - 2, w + 8, shade(pal["roof_edge"], 0.85))
    c.hline(x - 4, y + h - 1, w + 8, shade(pal["roof_edge"], 0.7))
    if style == "pitched":
        for row in range(y + top_h + 4, y + h - 3, 4):
            c.hline(x - 3, row, w + 6, shade(pal["roof_edge"], 0.9))
        # chimney with its own shadow
        cx = x + w - 26
        c.rect(cx, y - 2, 10, 9, (150, 96, 84, 255))
        c.rect(cx + 1, y - 1, 8, 7, (176, 116, 100, 255))
        c.rect(cx - 1, y - 3, 12, 3, (120, 74, 64, 255))
    else:
        # flat roof: parapet, water tank on legs, AC unit, vent
        c.rect(x + 3, y + 1, w + 2, 2, shade(pal["roof_top"], 0.85))
        c.rect(x + 8, y - 1, 12, 6, (176, 180, 184, 255))
        c.rect(x + 9, y, 10, 4, (206, 210, 214, 255))
        c.rect(x + 9, y + 4, 10, 1, (140, 144, 148, 255))
        c.rect(x + w - 24, y - 2, 8, 9, (150, 154, 158, 255))
        c.rect(x + w - 23, y - 1, 6, 7, (196, 200, 204, 255))
        for k in range(3):
            c.hline(x + w - 22, y + k * 2, 4, (150, 154, 158, 255))
    # roof shadow thrown down the wall
    c.rect(x, y + h, w, 5, shade(pal["wall_dark"], 0.78))
    c.hline(x, y + h + 5, w, shade(pal["wall_dark"], 0.88))


def awning(c, x, y, w):
    # sloped top, striped front with a scalloped edge, shadow underneath
    for i in range(6):
        c.rect(x, y + i, w, 1, mix(AWNING_B, AWNING_A, 0.15 + i * 0.12))
    c.rect(x, y + 6, w, 5, AWNING_A)
    for i in range(0, w, 10):
        c.rect(x + i, y + 6, 5, 5, AWNING_B)
    for i in range(0, w, 5):
        c.rect(x + i, y + 11, 3, 2, AWNING_A if (i // 5) % 2 == 0 else AWNING_B)
    c.rect(x, y + 13, w, 3, (128, 44, 40, 255))


def building(c, x, y, w, h, pal, style, seed):
    cast_shadow(c, x, y, w, h)

    body_w = w - SIDE - 2
    body_x = x
    roof_h = ROOF
    wall_y = y + roof_h + 4
    wall_h = (y + h - GROUND) - wall_y

    # ---- side face (darker, its own narrow windows)
    c.rect(body_x + body_w, wall_y, SIDE, wall_h, pal["side"])
    texture(c, body_x + body_w, wall_y, SIDE, wall_h, pal["side"], pal["wall_dark"], seed + 5, 0.16)
    c.rect(body_x + body_w, wall_y, 1, wall_h, shade(pal["wall_dark"], 0.8))
    for i in range(3):
        c.hline(body_x + body_w, wall_y + i, SIDE, mix(pal["side"], (255, 250, 235, 255), 0.12 - i * 0.04))
    var = 0
    sy = wall_y + 9
    while sy + 13 < y + h - GROUND - 4:
        c.rect(body_x + body_w + 4, sy, 10, 13, shade(pal["side"], 0.66))
        c.rect(body_x + body_w + 5, sy + 1, 8, 11, GLASS_DARK)
        c.rect(body_x + body_w + 5, sy + 1, 8, 4, GLASS)
        c.hline(body_x + body_w + 4, sy + 13, 10, shade(pal["side"], 0.85))
        sy += 24
        var += 1

    # ---- front wall
    plaster(c, body_x, wall_y, body_w, wall_h, pal, seed)
    c.hline(body_x, wall_y, body_w, shade(pal["wall_dark"], 0.85))
    c.rect(body_x, y + h - GROUND - 4, body_w, 4, pal["wall_dark"])     # plinth
    c.hline(body_x, y + h - GROUND - 5, body_w, shade(pal["wall_dark"], 0.8))
    # drainpipe
    c.rect(body_x + 2, wall_y, 3, wall_h - 4, shade(pal["wall_dark"], 0.86))
    c.rect(body_x + 2, wall_y, 1, wall_h - 4, shade(pal["wall_dark"], 0.95))

    roof(c, body_x, y, body_w + SIDE, roof_h, pal, seed, style)

    if style == "shop":
        c.rect(body_x + 4, wall_y + 3, body_w - 8, 9, (52, 54, 70, 255))
        c.rect(body_x + 5, wall_y + 4, body_w - 10, 7, (86, 90, 112, 255))
        for i in range(body_x + 8, body_x + body_w - 12, 8):
            c.rect(i, wall_y + 6, 4, 3, (244, 226, 150, 255))
            c.rect(i + 1, wall_y + 9, 2, 1, (200, 180, 120, 255))
        awning(c, body_x + 2, wall_y + 13, body_w - 4)
        wx = body_x + 7
        wy = wall_y + 30
        ww = body_w - 18
        wh = wall_h - 36
        c.rect(wx - 1, wy - 1, ww + 2, wh + 2, shade(pal["wall_dark"], 0.7))
        c.rect(wx, wy, ww, wh, FRAME)
        c.rect(wx + 2, wy + 2, ww - 4, wh - 4, GLASS_DARK)
        c.rect(wx + 2, wy + 2, ww - 4, wh - 10, GLASS)
        for i in range(min(ww - 8, wh - 12)):
            c.set(wx + 4 + i, wy + 4 + i, GLASS_LIGHT)
        c.rect(wx + ww // 2 - 1, wy + 2, 2, wh - 4, FRAME)
        for k in range(2):
            c.hline(wx + 3, wy + wh - 10 + k * 4, ww - 6, (206, 186, 150, 255))
        door(c, body_x + body_w - 20, y + h - GROUND - 24, 14, 24, pal)
        return

    if style == "apartment":
        cols = max(2, (body_w - 16) // 32)
        rows = max(1, (wall_h - 18) // 26)
        for r in range(rows):
            for col in range(cols):
                wx = body_x + 12 + col * ((body_w - 20) // cols)
                wy = wall_y + 10 + r * 26
                window(c, wx, wy, 17, 14, pal)
                if r < rows - 1:
                    # balcony rail
                    c.rect(wx - 3, wy + 17, 23, 2, (176, 178, 182, 255))
                    c.hline(wx - 3, wy + 16, 23, (208, 210, 214, 255))
                    for k in range(0, 23, 4):
                        c.set(wx - 3 + k, wy + 15, (160, 162, 166, 255))
                    c.rect(wx + 1, wy + 14, 4, 3, (96, 148, 84, 255))
                    c.rect(wx + 1, wy + 13, 3, 1, (128, 178, 104, 255))
        door(c, body_x + body_w // 2 - 8, y + h - GROUND - 24, 15, 24, pal)
        return

    if style == "office":
        cols = max(2, (body_w - 12) // 22)
        rows = max(1, (wall_h - 14) // 20)
        for r in range(rows):
            for col in range(cols):
                wx = body_x + 8 + col * ((body_w - 16) // cols)
                wy = wall_y + 8 + r * 20
                c.rect(wx - 1, wy - 1, 16, 14, shade(pal["wall_dark"], 0.72))
                c.rect(wx, wy, 14, 12, GLASS_DARK)
                c.rect(wx, wy, 14, 9, GLASS)
                for i in range(9):
                    c.set(wx + 1 + i, wy + 1 + i, GLASS_LIGHT)
                c.hline(wx, wy + 12, 14, (214, 206, 192, 255))
        door(c, body_x + body_w // 2 - 8, y + h - GROUND - 24, 15, 24, pal)
        return

    # plain house: two windows, shutters on the outer ones, flower boxes
    slots = max(2, (body_w - 18) // 34)
    rows = 2 if wall_h >= 62 else 1
    door_x = body_x + body_w // 2 - 8
    for r in range(rows):
        for i in range(slots):
            wx = body_x + 12 + i * ((body_w - 22) // slots)
            if r == rows - 1 and wx + 17 > door_x - 6 and wx < door_x + 21:
                continue
            window(c, wx, wall_y + 12 + r * 24, 17, 14, pal,
                   shutters=(i == 0 or i == slots - 1), box=(r == 0))
    door(c, door_x, y + h - GROUND - 26, 15, 26, pal)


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
