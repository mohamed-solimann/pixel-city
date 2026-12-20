#!/usr/bin/env python3
"""Generates the player sprite sheet (assets/player.png + player.json).

4 directions x 3 walk frames, 20x28 px each, drawn from primitives so the
character can be re-coloured or re-proportioned by editing the palette below.
"""
import json, struct, zlib

W, H = 20, 28
DIRS = ["down", "up", "side"]
FRAMES = 3

PAL = {
    "outline": (26, 20, 32, 255),
    "hair":    (58, 40, 30, 255),
    "hair2":   (86, 60, 42, 255),
    "skin":    (242, 201, 155, 255),
    "skin2":   (208, 160, 118, 255),
    "shirt":   (58, 132, 214, 255),
    "shirt2":  (38, 100, 176, 255),
    "pants":   (46, 62, 96, 255),
    "pants2":  (34, 46, 74, 255),
    "shoe":    (30, 28, 38, 255),
    "eye":     (26, 20, 32, 255),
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
    swing = [0, 1, -1][frame]
    bob = 1 if frame == 1 else 0

    top = 1 + bob
    # legs
    lx, rx = 6, 11
    if direction == "side":
        c.rect(7 + swing, 19, 4, 7, "pants")
        c.rect(9 - swing, 19, 4, 7, "pants2")
        c.rect(7 + swing, 25, 4, 2, "shoe")
        c.rect(9 - swing, 25, 4, 2, "shoe")
    else:
        c.rect(lx, 19, 3, 7, "pants")
        c.rect(rx, 19, 3, 7, "pants2")
        c.rect(lx + (1 if swing > 0 else 0), 26, 3, 2, "shoe")
        c.rect(rx - (1 if swing < 0 else 0), 26, 3, 2, "shoe")

    # torso
    c.rect(5, 10 + bob, 10, 9, "shirt")
    c.rect(5, 10 + bob, 10, 2, "shirt2")
    c.rect(5, 17 + bob, 10, 2, "shirt2")

    # arms
    if direction == "side":
        c.rect(8, 11 + bob, 2, 6, "shirt2")
        c.rect(8, 17 + bob + max(0, swing), 2, 3, "skin")
    else:
        c.rect(3, 11 + bob - swing, 2, 6, "shirt2")
        c.rect(15, 11 + bob + swing, 2, 6, "shirt2")
        c.rect(3, 17 + bob - swing, 2, 3, "skin")
        c.rect(15, 17 + bob + swing, 2, 3, "skin")

    # head
    c.rect(5, top, 10, 9, "skin")
    if direction == "up":
        c.rect(4, top - 1, 12, 6, "hair")
        c.rect(4, top + 4, 12, 2, "hair2")
    else:
        c.rect(4, top - 1, 12, 3, "hair")
        c.rect(4, top - 1, 3, 6, "hair")
        c.rect(13, top - 1, 3, 6, "hair")
        if direction == "down":
            c.set(8, top + 4, "eye")
            c.set(11, top + 4, "eye")
            c.rect(9, top + 6, 2, 1, "skin2")
        else:
            c.set(7, top + 4, "eye")
            c.rect(6, top + 3, 1, 4, "skin2")

    # neck shadow
    c.rect(6, 9 + bob, 8, 1, "skin2")
    c.outline()
    return c


def png_bytes(canvases):
    total_w = W * FRAMES * len(DIRS)
    total_h = H
    rows = []
    for y in range(total_h):
        row = bytearray([0])
        for d in range(len(DIRS)):
            for f in range(FRAMES):
                for x in range(W):
                    row += bytes(canvases[d][f].px[y][x])
        rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(tag, data):
        out = struct.pack(">I", len(data)) + tag + data
        return out + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", total_w, total_h, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def main():
    canvases = []
    rects = {}
    for di, d in enumerate(DIRS):
        frames = []
        for f in range(FRAMES):
            frames.append(draw(d, f))
            name = "pc_" + d + "_" + str(f)
            x = (di * FRAMES + f) * W
            rects[name] = [x, 0, W, H]
        canvases.append(frames)

    open("assets/player.png", "wb").write(png_bytes(canvases))
    json.dump({"rects": rects}, open("assets/player.json", "w"), indent=1)
    print("wrote assets/player.png and player.json with", len(rects), "frames")


if __name__ == "__main__":
    main()
