#!/usr/bin/env python3
"""Generates the pedestrian sprite sheet (assets/people.png + people.json).

Six archetypes with different heights, builds, hair, headwear and clothing, so
the crowd never looks like a row of the main character. Each archetype has
3 directions x 3 walk frames.

Run:  python3 tools/make_people_art.py
"""
import json
import struct
import zlib

W, H = 20, 30
DIRS = ["down", "up", "side"]
FRAMES = 3

OUTLINE = (26, 20, 32, 255)

SKIN = [
    (242, 201, 155, 255),
    (214, 165, 120, 255),
    (168, 116, 78, 255),
]
SKIN_SHADE = [
    (208, 160, 118, 255),
    (180, 132, 92, 255),
    (136, 90, 58, 255),
]
HAIR = [
    (58, 40, 30, 255),
    (30, 26, 24, 255),
    (120, 84, 48, 255),
    (196, 190, 184, 255),
]

# name, height, build, hair, headwear, top, top2, bottom, skin index
ARCHETYPES = [
    dict(name="man_blue", h=30, build=1.0, hair=0, hat=None, top=(58, 132, 214, 255),
         top2=(38, 100, 176, 255), bottom=(46, 62, 96, 255), skin=0, dress=False, bag=False),
    dict(name="woman_red", h=28, build=0.9, hair=2, hat=None, top=(206, 78, 84, 255),
         top2=(170, 56, 62, 255), bottom=(206, 78, 84, 255), skin=1, dress=True, bag=True),
    dict(name="man_green", h=29, build=1.25, hair=1, hat="cap", top=(70, 150, 96, 255),
         top2=(48, 118, 72, 255), bottom=(58, 58, 70, 255), skin=2, dress=False, bag=False),
    dict(name="woman_hijab", h=28, build=0.95, hair=0, hat="hijab", top=(226, 190, 92, 255),
         top2=(196, 158, 64, 255), bottom=(88, 96, 130, 255), skin=1, dress=False, bag=True),
    dict(name="kid_purple", h=23, build=0.85, hair=0, hat=None, top=(148, 112, 206, 255),
         top2=(120, 88, 176, 255), bottom=(62, 84, 132, 255), skin=0, dress=False, bag=False),
    dict(name="old_beige", h=29, build=1.05, hair=3, hat=None, top=(206, 186, 148, 255),
         top2=(174, 154, 118, 255), bottom=(96, 92, 88, 255), skin=1, dress=False, bag=False),
]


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

    def outline(self):
        src = [row[:] for row in self.px]
        for y in range(self.h):
            for x in range(self.w):
                if src[y][x][3] != 0:
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < self.w and 0 <= ny < self.h and src[ny][nx][3] != 0:
                        self.px[y][x] = OUTLINE
                        break


def draw(a, direction, frame):
    c = Canvas(W, H)
    swing = [0, 1, -1][frame]
    bob = 1 if frame == 1 else 0

    height = a["h"]
    feet = H - 1
    top = feet - height + 1
    skin = SKIN[a["skin"]]
    skin2 = SKIN_SHADE[a["skin"]]

    head_h = 8 if height < 26 else 9
    head_w = int(9 * a["build"])
    head_x = (W - head_w) // 2
    head_y = top + bob

    torso_top = head_y + head_h + 1
    torso_bottom = feet - 7
    torso_w = max(8, int(10 * a["build"]))
    torso_x = (W - torso_w) // 2

    # legs
    leg_top = torso_bottom
    leg_h = feet - leg_top - 1
    if direction == "side":
        c.rect(torso_x + 1 + swing, leg_top, 3, leg_h, a["bottom"])
        c.rect(torso_x + 4 - swing, leg_top, 3, leg_h, a["top2"])
        c.rect(torso_x + 1 + swing, feet - 1, 4, 2, OUTLINE)
        c.rect(torso_x + 4 - swing, feet - 1, 4, 2, OUTLINE)
    else:
        c.rect(torso_x, leg_top, 3, leg_h, a["bottom"])
        c.rect(torso_x + torso_w - 3, leg_top, 3, leg_h, a["top2"])
        c.rect(torso_x + (1 if swing > 0 else 0), feet - 1, 3, 2, OUTLINE)
        c.rect(torso_x + torso_w - 3 - (1 if swing < 0 else 0), feet - 1, 3, 2, OUTLINE)

    # torso / dress
    c.rect(torso_x, torso_top, torso_w, torso_bottom - torso_top, a["top"])
    c.rect(torso_x, torso_top, torso_w, 2, a["top2"])
    if a["dress"]:
        skirt_w = torso_w + 4
        c.rect((W - skirt_w) // 2, torso_bottom - 4, skirt_w, 5, a["top"])
        c.rect((W - skirt_w) // 2, torso_bottom - 1, skirt_w, 2, a["top2"])

    # arms
    if direction == "side":
        c.rect(torso_x + 1, torso_top + 1, 2, 6, a["top2"])
        c.rect(torso_x + 1, torso_top + 7, 2, 3, skin)
    else:
        c.rect(torso_x - 2, torso_top + 1 - swing, 2, 6, a["top2"])
        c.rect(torso_x + torso_w, torso_top + 1 + swing, 2, 6, a["top2"])
        c.rect(torso_x - 2, torso_top + 7 - swing, 2, 3, skin)
        c.rect(torso_x + torso_w, torso_top + 7 + swing, 2, 3, skin)

    # bag
    if a["bag"] and direction != "up":
        bx = torso_x + torso_w - 1 if direction == "down" else torso_x + torso_w
        c.rect(bx, torso_top + 5, 4, 5, (120, 78, 58, 255))
        c.rect(bx, torso_top + 5, 4, 1, (92, 58, 42, 255))

    # head
    c.rect(head_x, head_y, head_w, head_h, skin)
    c.rect(head_x, head_y + head_h - 1, head_w, 1, skin2)

    hair = HAIR[a["hair"]]
    if a["hat"] == "hijab":
        scarf = a["top2"]
        c.rect(head_x - 1, head_y - 1, head_w + 2, head_h, scarf)
        c.rect(head_x, head_y + 2, head_w, head_h - 2, skin)
        c.rect(head_x - 1, head_y + head_h - 3, head_w + 2, 3, scarf)
        if direction != "up":
            c.rect(head_x + 1, head_y + 3, head_w - 2, head_h - 4, skin)
    elif a["hat"] == "cap":
        c.rect(head_x - 1, head_y - 1, head_w + 2, 3, (58, 72, 120, 255))
        c.rect(head_x - 1, head_y + 2, head_w + 2, 1, (40, 50, 88, 255))
        if direction == "down":
            c.rect(head_x - 1, head_y + 2, head_w + 3, 1, (40, 50, 88, 255))
    elif direction == "up":
        c.rect(head_x, head_y - 1, head_w, head_h - 2, hair)
    else:
        c.rect(head_x, head_y - 1, head_w, 3, hair)
        c.rect(head_x - 1, head_y, 2, 4, hair)
        c.rect(head_x + head_w - 1, head_y, 2, 4, hair)

    # face
    if direction == "down" and a["hat"] != "hijab":
        c.set(head_x + 2, head_y + 4, OUTLINE)
        c.set(head_x + head_w - 3, head_y + 4, OUTLINE)
        c.rect(head_x + head_w // 2 - 1, head_y + 6, 2, 1, skin2)
    elif direction == "down" and a["hat"] == "hijab":
        c.set(head_x + 3, head_y + 4, OUTLINE)
        c.set(head_x + head_w - 4, head_y + 4, OUTLINE)
    elif direction == "side":
        c.set(head_x + head_w - 3, head_y + 4, OUTLINE)
        c.rect(head_x + head_w - 2, head_y + 3, 1, 4, skin2)

    c.outline()
    return c


def png_bytes(grid, cols):
    total_w = W * cols
    total_h = H * ((len(grid) + cols - 1) // cols)
    rows = []
    for row_index in range(total_h // H):
        for y in range(H):
            row = bytearray([0])
            for col in range(cols):
                idx = row_index * cols + col
                for x in range(W):
                    if idx < len(grid):
                        row += bytes(grid[idx].px[y][x])
                    else:
                        row += b"\x00\x00\x00\x00"
            rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    ihdr = struct.pack(">IIBBBBB", total_w, total_h, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def main():
    grid = []
    rects = {}
    for a in ARCHETYPES:
        for d in DIRS:
            for f in range(FRAMES):
                grid.append(draw(a, d, f))
                rects["pp_" + a["name"] + "_" + d + "_" + str(f)] = [len(grid) - 1]

    cols = FRAMES * len(DIRS)
    open("assets/people.png", "wb").write(png_bytes(grid, cols))

    # rects are computed from the grid position, so keep the json in the same order
    out = {}
    for i, key in enumerate(rects):
        row = i // cols
        col = i % cols
        out[key] = [col * W, row * H, W, H]
    json.dump({"rects": out, "archetypes": [a["name"] for a in ARCHETYPES]},
              open("assets/people.json", "w"), indent=1)
    print("wrote assets/people.png", len(out), "frames,", len(ARCHETYPES), "archetypes")


if __name__ == "__main__":
    main()
