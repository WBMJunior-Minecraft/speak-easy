#!/usr/bin/env python3
"""Makes Speak Easy's mod icon from an in-game screenshot.

The screenshot needs the grin emoji (:grin:) as the first thing in a chat line at the top left,
and the chat box open with the picture button at the bottom right, like docs/icon-source.png.

The game draws each emoji's 32x32 picture larger on screen. The script finds both emoji,
reads one screen pixel from the middle of each of their 32x32 pixels, works out which pixels
are emoji and which are the chat background or the text shadow behind them, and then scales
the result up by nearest neighbour, so every pixel stays a sharp square. The picture goes over
the lower right of the grin.

    python3 scripts/make_icon.py docs/icon-source.png
    python3 scripts/make_icon.py docs/icon-source.png -o icon.png --size 384

Only needs Pillow (pip install pillow).
"""
import argparse
from pathlib import Path

from PIL import Image

TEXELS = 32  # Speak Easy's emoji pictures are 32x32
CANVAS = 48  # the icon's grid, in emoji pixels


def dist(a, b):
    return max(abs(x - y) for x, y in zip(a[:3], b[:3]))


def bbox(px, region, keep):
    x0, y0, x1, y1 = region
    found = [(x, y) for y in range(y0, y1) for x in range(x0, x1) if keep(px[x, y])]
    if not found:
        return None
    xs = [p[0] for p in found]
    ys = [p[1] for p in found]
    return min(xs), min(ys), max(xs) + 1, max(ys) + 1


def sample(px, x0, y0, size):
    """One screen pixel from the middle of each of the emoji's 32x32 pixels."""
    step = size / TEXELS
    return [[px[int(x0 + (i + 0.5) * step), int(y0 + (j + 0.5) * step)][:3] for i in range(TEXELS)] for j in range(TEXELS)]


def cut(grid, background_at, clear=12):
    """Turns sampled colors into a 32x32 picture with see-through background.

    background_at(i, j) is the color that was behind pixel (i, j) on screen. Starting from the
    outside, every pixel that shows only background is see-through. Of the pixels that border
    them, the game blended some with the background; those are kept when they are at least half
    emoji, with the blending taken back out. Everything inside stays exactly as sampled, so dark
    lines inside the emoji are never cut.
    """
    n = TEXELS
    near = lambda i, j: [(i + di, j + dj) for di, dj in ((1, 0), (-1, 0), (0, 1), (0, -1))
                         if 0 <= i + di < n and 0 <= j + dj < n]
    plain = lambda i, j: dist(grid[j][i], background_at(i, j)) < clear
    outside = set()
    todo = [(i, j) for i in range(n) for j in range(n) if (i in (0, n - 1) or j in (0, n - 1)) and plain(i, j)]
    while todo:
        q = todo.pop()
        if q in outside:
            continue
        outside.add(q)
        todo += [r for r in near(*q) if r not in outside and plain(*r)]
    # Edge pixels touch the outside or the picture's border.
    edge = {(i, j) for i in range(n) for j in range(n) if (i, j) not in outside
            and (i in (0, n - 1) or j in (0, n - 1) or any(r in outside for r in near(i, j)))}

    out = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    op = out.load()
    for j in range(n):
        for i in range(n):
            if (i, j) in outside:
                continue
            c = grid[j][i]
            if (i, j) in edge:
                bg = background_at(i, j)
                solid = [grid[y][x] for x, y in near(i, j) if (x, y) not in outside and (x, y) not in edge]
                if not solid:
                    continue
                ref = max(solid, key=lambda s: dist(s, bg))
                a = min(1.0, dist(c, bg) / max(1, dist(ref, bg)))
                if a < 0.5:
                    continue
                c = tuple(max(0, min(255, round(b + (x - b) / a))) for x, b in zip(c, bg))
            op[i, j] = c + (255,)
    return out


def cut_grin(shot):
    """The grin from the chat line, without the chat background or the text shadow."""
    px = shot.load()
    w, h = shot.size
    dark = lambda p: max(p[:3]) < 0x20
    face = bbox(px, (0, 0, w // 4, h // 2), lambda p: dist(p, (0xFF, 0xCC, 0x4D)) <= 24)
    if face is None:
        raise SystemExit("Couldn't find the grin emoji at the top left of the screenshot.")
    # Grow from the yellow to everything that isn't chat background: the edges and the shadow.
    m = (face[2] - face[0]) // 3
    x0, y0, x1, y1 = bbox(px, (max(0, face[0] - m), max(0, face[1] - m), face[2] + m, face[3] + m), lambda p: not dark(p))
    # The emoji is 8 GUI pixels wide and its shadow sits 1 GUI pixel down and right, so the
    # two together are 9 GUI pixels wide.
    gui = (x1 - x0) / 9
    size = round(gui * 8)
    cut_grin.gui = gui
    grid = sample(px, x0, y0, size)
    chat_bg = px[x0 - 1, y0 + size // 2][:3]
    shift = round(TEXELS / 8)  # the shadow's offset, in emoji pixels

    def background_at(i, j):
        si, sj = i - shift, j - shift
        if 0 <= si < TEXELS and 0 <= sj < TEXELS:
            s = grid[sj][si]
            if dist(s, chat_bg) >= 48:
                # The shadow is the emoji at a quarter of its brightness.
                return tuple(v // 4 for v in s)
        return chat_bg

    return cut(grid, background_at)


def cut_picture(shot, gui):
    """The framed picture from the picture button, without the button's gray behind it.

    The button is a gray square with the 10 GUI pixel picture sprite drawn 1 GUI pixel in from
    its top left corner.
    """
    px = shot.load()
    w, h = shot.size
    region = (w * 9 // 10, h // 2, w, h)
    box = bbox(px, region, lambda p: p[0] > 0xA0 and 0x50 < p[1] < 0xB0 and p[0] - p[1] > 0x30 and p[0] - p[2] > 0x40)
    if box is None:
        raise SystemExit("Couldn't find the picture button at the bottom right of the screenshot.")
    fx0, fy0, fx1, fy1 = box
    dark = lambda p: max(p[:3]) < 0x30
    # Walk out from the frame to the button's left and top edges.
    cy, cx = (fy0 + fy1) // 2, (fx0 + fx1) // 2
    bx0 = fx0
    while bx0 > 0 and not dark(px[bx0 - 1, cy]):
        bx0 -= 1
    by0 = fy0
    while by0 > 0 and not dark(px[cx, by0 - 1]):
        by0 -= 1
    x0, y0 = bx0 + round(gui), by0 + round(gui)
    gray = px[bx0 + 1, cy][:3]
    return cut(sample(px, x0, y0, round(gui * 10)), lambda i, j: gray)


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("screenshot", type=Path)
    ap.add_argument("-o", "--out", type=Path, default=Path("icon.png"))
    ap.add_argument("--size", type=int, default=384, help="width and height of the icon, a multiple of 48 (default 384)")
    args = ap.parse_args()
    if args.size % CANVAS:
        raise SystemExit(f"--size has to be a multiple of {CANVAS}, so every pixel stays the same size.")

    shot = Image.open(args.screenshot).convert("RGB")
    grin = cut_grin(shot)
    pic = cut_picture(shot, cut_grin.gui)
    pic = pic.crop(pic.getbbox())

    # Both emoji keep their own 32x32 pixels, nothing is shrunk: the grin sits at the top left
    # of a 48x48 grid and the framed picture overlaps its lower right corner.
    canvas = Image.new("RGBA", (CANVAS, CANVAS), (0, 0, 0, 0))
    canvas.alpha_composite(grin, (0, 0))
    canvas.alpha_composite(pic, (CANVAS - pic.width, CANVAS - pic.height))

    canvas.resize((args.size, args.size), Image.NEAREST).save(args.out)
    print(f"Saved {args.out} ({args.size}x{args.size})")


if __name__ == "__main__":
    main()
