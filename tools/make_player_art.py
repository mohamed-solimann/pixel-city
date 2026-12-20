#!/usr/bin/env python3
"""Generates the player sprite sheet (assets/player.png + player.json).

24x32, three directions (down / up / side) and a four-frame walk cycle.
Drawn from primitives with a fixed palette so proportions and colours can be
tuned in one place. The player wears a red cap and a teal shirt so he never
reads as one of the crowd.

Run:  python3 tools/make_player_art.py
"""
import json
import struct
import zlib

W, H = 24, 32
DIRS = ["down", "up", "side"]
FRAMES = 4

PAL = {
    "outline": (24, 18, 30, 255),
    "hair":    (52, 36, 26, 255),
    "hair2":   (78, 54, 38, 255),
    "skin":    (244, 204, 158, 255),
    "skin2":   (206, 158, 116, 255),
    "shirt":   (46, 196, 182, 255),
    "shirt2":  (28, 150, 142, 255),
    "shirt3":  (18, 106, 102, 255),
    "pants":   (58, 66, 96, 255),
    "pants2":  (40, 46, 70, 255),
    "cap":     (214, 72, 66, 255),
    "cap2":    (166, 46, 44, 255),
    "shoe":    (32, 30, 40, 255),
    "eye":     (24, 18, 30, 255),
}


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[(0, 0, 0, 0)] * w for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = PAL[c] if isinstance(c, str) else c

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
                        self.px[y][x] = PAL["outline"]
                        break


def draw(direction, frame):
    c = Canvas(W, H)
    swing = [0, 1, 0, -1][frame]
    bob = [0, 1, 0, 1][frame]

    feet = H - 1
    head_y = 1 + bob
    head_h = 10
    head_w = 11
    head_x = (W - head_w) // 2

    torso_top = head_y + head_h
    torso_bottom = feet - 9
    torso_w = 12
    torso_x = (W - torso_w) // 2

    # ---- legs
    leg_top = torso_bottom
    leg_h = feet - leg_top - 2
    if direction == "side":
        c.rect(torso_x + 1 + swing, leg_top, 4, leg_h, "pants")
        c.rect(torso_x + 5 - swing, leg_top, 4, leg_h, "pants2")
        c.rect(torso_x + 1 + swing, feet - 1, 5, 2, "shoe")
        c.rect(torso_x + 5 - swing, feet - 1, 5, 2, "shoe")
    else:
        c.rect(torso_x + 1, leg_top, 4, leg_h, "pants")
        c.rect(torso_x + torso_w - 5, leg_top, 4, leg_h, "pants2")
        c.rect(torso_x + 1 + (1 if swing > 0 else 0), feet - 1, 4, 2, "shoe")
        c.rect(torso_x + torso_w - 5 - (1 if swing < 0 else 0), feet - 1, 4, 2, "shoe")

    # ---- torso with three-tone shading
    c.rect(torso_x, torso_top, torso_w, torso_bottom - torso_top, "shirt")
    c.rect(torso_x, torso_top, torso_w, 1, "shirt2")
    c.rect(torso_x, torso_top + 1, 1, torso_bottom - torso_top - 1, "shirt2")
    c.rect(torso_x + torso_w - 1, torso_top + 1, 1, torso_bottom - torso_top - 1, "shirt3")
    c.rect(torso_x, torso_bottom - 2, torso_w, 2, "shirt3")
    c.rect(torso_x, torso_bottom - 3, torso_w, 1, "pants2")

    # ---- arms
    if direction == "side":
        c.rect(torso_x + 2, torso_top + 1, 3, 7, "shirt2")
        c.rect(torso_x + 2, torso_top + 8, 3, 3, "skin")
    else:
        c.rect(torso_x - 2, torso_top + 1 - swing, 2, 7, "shirt2")
        c.rect(torso_x + torso_w, torso_top + 1 + swing, 2, 7, "shirt2")
        c.rect(torso_x - 2, torso_top + 8 - swing, 2, 3, "skin")
        c.rect(torso_x + torso_w, torso_top + 8 + swing, 2, 3, "skin")

    # ---- head
    c.rect(head_x, head_y, head_w, head_h, "skin")
    c.rect(head_x, head_y + head_h - 1, head_w, 1, "skin2")
    c.rect(head_x + head_w - 1, head_y + 1, 1, head_h - 2, "skin2")

    # ---- red cap
    c.rect(head_x - 1, head_y - 1, head_w + 2, 4, "cap")
    c.rect(head_x - 1, head_y + 2, head_w + 2, 1, "cap2")
    if direction == "down":
        c.rect(head_x - 1, head_y + 3, head_w + 2, 1, "cap2")
        c.rect(head_x + 1, head_y + 3, head_w - 2, 1, "skin2")
    elif direction == "side":
        c.rect(head_x + head_w - 2, head_y + 3, 6, 2, "cap2")

    # ---- face
    if direction == "down":
        c.set(head_x + 3, head_y + 5, "eye")
        c.set(head_x + head_w - 4, head_y + 5, "eye")
        c.rect(head_x + 4, head_y + 7, 3, 1, "skin2")
    elif direction == "side":
        c.set(head_x + head_w - 4, head_y + 5, "eye")
        c.rect(head_x + head_w - 3, head_y + 4, 1, 4, "skin2")
    else:
        c.rect(head_x + 1, head_y + 1, head_w - 2, 3, "hair")

    c.outline()
    return c


def png_bytes(frames):
    cols = FRAMES * len(DIRS)
    rows = []
    for y in range(H):
        row = bytearray([0])
        for f in frames:
            for x in range(W):
                row += bytes(f.px[y][x])
        rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    ihdr = struct.pack(">IIBBBBB", W * cols, H, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def main():
    frames = []
    rects = {}
    for d in DIRS:
        for f in range(FRAMES):
            frames.append(draw(d, f))
            rects["pc_" + d + "_" + str(f)] = [len(frames) - 1]
    open("assets/player.png", "wb").write(png_bytes(frames))

    cols = FRAMES * len(DIRS)
    out = {}
    for i, key in enumerate(rects):
        out[key] = [(i % cols) * W, (i // cols) * H, W, H]
    json.dump({"rects": out}, open("assets/player.json", "w"), indent=1)
    print("wrote assets/player.png with", len(out), "frames")


if __name__ == "__main__":
    main()
