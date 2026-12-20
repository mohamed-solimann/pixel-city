#!/usr/bin/env python3
"""Generates the city prop sprites (assets/props.png + props.json).

Trees, bushes, benches, bins, hydrants and planters, drawn with a small
deterministic noise so canopies and wood have texture instead of flat colour.

Run:  python3 tools/make_props_art.py
"""
import json
import struct
import zlib

SIZE = (512, 256)


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[(0, 0, 0, 0)] * w for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def rect(self, x, y, w, h, c):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self.set(xx, yy, c)

    def ellipse(self, cx, cy, rx, ry, c):
        for y in range(int(cy - ry), int(cy + ry) + 1):
            for x in range(int(cx - rx), int(cx + rx) + 1):
                dx = (x - cx) / max(rx, 0.001)
                dy = (y - cy) / max(ry, 0.001)
                if dx * dx + dy * dy <= 1.0:
                    self.set(x, y, c)


def noise(x, y, seed=0):
    n = (x * 374761393 + y * 668265263 + seed * 1442695040888963407) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def canopy(c, cx, cy, rx, ry, dark, mid, light, seed=0):
    """Layered leafy mass: dark underside, mid body, light speckles on top."""
    c.ellipse(cx, cy + 2, rx, ry, dark)
    c.ellipse(cx, cy, rx - 1, ry - 1, mid)
    for y in range(int(cy - ry), int(cy + ry) + 1):
        for x in range(int(cx - rx), int(cx + rx) + 1):
            dx = (x - cx) / max(rx, 0.001)
            dy = (y - cy) / max(ry, 0.001)
            if dx * dx + dy * dy > 1.0:
                continue
            n = noise(x, y, seed)
            if dy < -0.15 and n > 0.55:
                c.set(x, y, light)
            elif dy > 0.35 and n > 0.45:
                c.set(x, y, dark)
            elif n > 0.86:
                c.set(x, y, light)


def trunk(c, x, top, bottom, width, seed=0):
    bark = (108, 74, 46, 255)
    bark_dark = (82, 54, 32, 255)
    bark_light = (136, 98, 62, 255)
    c.rect(x, top, width, bottom - top, bark)
    for y in range(top, bottom):
        for xx in range(x, x + width):
            n = noise(xx, y, seed + 3)
            if n > 0.7:
                c.set(xx, y, bark_dark)
            elif n > 0.35:
                c.set(xx, y, bark_light)
    c.rect(x + width // 2, top, 1, bottom - top, bark_dark)


def tree(c, ox, oy, w, h, palette, seed):
    dark, mid, light = palette
    trunk_w = max(4, w // 8)
    trunk_x = ox + w // 2 - trunk_w // 2
    trunk(c, trunk_x, oy + h // 2, oy + h - 1, trunk_w, seed)
    # branches
    c.rect(trunk_x - 2, oy + h // 2, 2, 5, (82, 54, 32, 255))
    c.rect(trunk_x + trunk_w, oy + h // 2 - 2, 2, 5, (82, 54, 32, 255))
    canopy(c, ox + w / 2, oy + h * 0.34, w / 2 - 1, h * 0.36, dark, mid, light, seed)
    canopy(c, ox + w * 0.32, oy + h * 0.46, w * 0.26, h * 0.22, dark, mid, light, seed + 1)
    canopy(c, ox + w * 0.70, oy + h * 0.44, w * 0.24, h * 0.20, dark, mid, light, seed + 2)


def bush(c, ox, oy, w, h, palette, seed):
    dark, mid, light = palette
    canopy(c, ox + w / 2, oy + h * 0.58, w / 2 - 1, h * 0.42, dark, mid, light, seed)
    canopy(c, ox + w * 0.3, oy + h * 0.7, w * 0.24, h * 0.3, dark, mid, light, seed + 4)


def bench(c, ox, oy, w, h, seed, back=True):
    wood = (176, 116, 66, 255)
    wood_dark = (138, 86, 46, 255)
    metal = (74, 78, 88, 255)
    # seat slats
    c.rect(ox, oy + h - 8, w, 3, wood)
    c.rect(ox, oy + h - 5, w, 2, wood_dark)
    if back:
        c.rect(ox, oy + h - 16, w, 3, wood)
        c.rect(ox, oy + h - 13, w, 2, wood_dark)
        c.rect(ox + 2, oy + h - 16, 2, 8, metal)
        c.rect(ox + w - 4, oy + h - 16, 2, 8, metal)
    # legs
    c.rect(ox + 2, oy + h - 3, 2, 3, metal)
    c.rect(ox + w - 4, oy + h - 3, 2, 3, metal)
    for y in range(oy + h - 8, oy + h):
        for x in range(ox, ox + w):
            if noise(x, y, seed) > 0.75:
                c.set(x, y, wood_dark)


def planter(c, ox, oy, w, h, seed):
    soil = (96, 66, 44, 255)
    pot = (168, 116, 78, 255)
    pot_dark = (136, 90, 58, 255)
    c.rect(ox, oy + h - 10, w, 10, pot)
    c.rect(ox, oy + h - 10, w, 2, pot_dark)
    c.rect(ox + 2, oy + h - 12, w - 4, 3, soil)
    for i in range(w):
        n = noise(ox + i, oy, seed)
        if n > 0.55:
            c.set(ox + i, oy + h - 14, (232, 120, 140, 255) if n > 0.8 else (120, 190, 96, 255))


def bin_(c, ox, oy, w, h, seed):
    body = (86, 104, 96, 255)
    lid = (64, 78, 72, 255)
    c.rect(ox, oy + 4, w, h - 6, body)
    c.rect(ox - 1, oy + 1, w + 2, 4, lid)
    for y in range(oy + 6, oy + h - 2):
        for x in range(ox, ox + w):
            if noise(x, y, seed) > 0.7:
                c.set(x, y, (72, 88, 82, 255))


def hydrant(c, ox, oy, w, h, seed):
    red = (204, 66, 62, 255)
    dark = (160, 42, 40, 255)
    c.rect(ox + 3, oy + 6, w - 6, h - 8, red)
    c.rect(ox + 2, oy + 2, w - 4, 4, red)
    c.rect(ox + 4, oy, w - 8, 2, dark)
    c.rect(ox, oy + 8, 3, 3, dark)
    c.rect(ox + w - 3, oy + 8, 3, 3, dark)
    c.rect(ox + 3, oy + h - 3, w - 6, 2, dark)


def streetlight(c, ox, oy, w, h, seed):
    pole = (108, 112, 124, 255)
    pole_dark = (78, 82, 94, 255)
    c.rect(ox + w // 2 - 1, oy + 6, 3, h - 7, pole)
    c.rect(ox + w // 2 - 1, oy + 6, 1, h - 7, pole_dark)
    c.rect(ox + w // 2 - 1, oy, 9, 3, pole_dark)
    c.rect(ox + w // 2 + 6, oy + 2, 4, 3, (250, 240, 180, 255))
    c.rect(ox + w // 2 - 4, oy + h - 2, 9, 2, pole_dark)


TREES = [
    ("tree_a", 48, 58, ((38, 92, 52, 255), (58, 132, 66, 255), (96, 176, 88, 255)), 11),
    ("tree_b", 42, 52, ((44, 88, 60, 255), (70, 140, 84, 255), (120, 186, 104, 255)), 23),
    ("tree_c", 46, 56, ((96, 74, 34, 255), (168, 122, 46, 255), (214, 170, 70, 255)), 37),
    ("tree_small_a", 34, 42, ((40, 96, 56, 255), (62, 136, 70, 255), (104, 180, 92, 255)), 41),
    ("tree_small_b", 30, 38, ((46, 90, 62, 255), (74, 142, 86, 255), (126, 190, 108, 255)), 53),
    ("bush_a", 28, 22, ((40, 96, 56, 255), (62, 136, 70, 255), (108, 182, 94, 255)), 61),
    ("bush_b", 24, 18, ((44, 88, 60, 255), (70, 140, 84, 255), (120, 186, 104, 255)), 67),
]


def main():
    c = Canvas(*SIZE)
    rects = {}
    x = 1
    y = 1
    for name, w, h, palette, seed in TREES:
        if name.startswith("bush"):
            bush(c, x, y, w, h, palette, seed)
        else:
            tree(c, x, y, w, h, palette, seed)
        rects[name] = [x, y, w, h]
        x += w + 2
        if x > SIZE[0] - 60:
            x = 1
            y += 62

    x = 1
    y = 130
    bench(c, x, y, 30, 20, 71, back=True)
    rects["bench_a"] = [x, y, 30, 20]
    x += 32
    bench(c, x, y + 4, 24, 14, 73, back=False)
    rects["bench_b"] = [x, y + 4, 24, 14]
    x += 26
    planter(c, x, y, 26, 24, 79)
    rects["planter_a"] = [x, y, 26, 24]
    x += 28
    bin_(c, x, y + 6, 16, 18, 83)
    rects["bin_a"] = [x, y + 6, 16, 18]
    x += 18
    hydrant(c, x, y + 8, 14, 16, 89)
    rects["hydrant_a"] = [x, y + 8, 14, 16]
    x += 16
    streetlight(c, x, y, 22, 46, 97)
    rects["streetlight_a"] = [x, y, 22, 46]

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
    open("assets/props.png", "wb").write(png)
    json.dump({"rects": rects}, open("assets/props.json", "w"), indent=1)
    print("wrote assets/props.png with", len(rects), "props")


if __name__ == "__main__":
    main()
