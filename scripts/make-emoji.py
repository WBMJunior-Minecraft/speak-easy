#!/usr/bin/env python3
"""Builds Speak Easy's emoji assets from Twemoji's SVGs and Emojibase's data.

Usage: make-emoji.py TWEMOJI_SVG_DIR EMOJIBASE_EN_DIR RESOURCES_DIR [SIZE]

TWEMOJI_SVG_DIR   the svg folder of the @twemoji/svg npm package (graphics CC-BY 4.0)
EMOJIBASE_EN_DIR  the en folder of the emojibase-data npm package (MIT)
RESOURCES_DIR     common/src/main/resources

Writes assets/speakeasy/textures/gui/sprites/emoji/<code>.png for every emoji that Twemoji draws
and that isn't a skin-tone variant, and assets/speakeasy/emoji/emoji.tsv with one line per emoji:
sprite name, the emoji itself, shortcodes (comma-separated, best first), group number, label.
Needs rsvg-convert (librsvg2-bin).
"""
import json
import os
import re
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor

SHORTCODE = re.compile(r"^[a-z0-9_+-]{1,40}$")


def twemoji_name(hexcode):
    parts = [p.lower().lstrip("0") or "0" for p in hexcode.split("-")]
    if "200d" not in parts:
        parts = [p for p in parts if p != "fe0f"]
    return "-".join(parts)


def load_shortcodes(path):
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    out = {}
    for hexcode, names in data.items():
        if isinstance(names, str):
            names = [names]
        out[hexcode] = [n.lower() for n in names]
    return out


def main():
    svg_dir, base_dir, res_dir = sys.argv[1], sys.argv[2], sys.argv[3]
    size = int(sys.argv[4]) if len(sys.argv) > 4 else 32
    with open(os.path.join(base_dir, "data.json"), encoding="utf-8") as f:
        data = json.load(f)
    sources = [load_shortcodes(os.path.join(base_dir, "shortcodes", n + ".json"))
               for n in ("iamcal", "github", "emojibase")]
    svgs = set(os.listdir(svg_dir))

    sprite_dir = os.path.join(res_dir, "assets", "speakeasy", "textures", "gui", "sprites", "emoji")
    table_dir = os.path.join(res_dir, "assets", "speakeasy", "emoji")
    os.makedirs(sprite_dir, exist_ok=True)
    os.makedirs(table_dir, exist_ok=True)

    rows, jobs, taken = [], [], set()
    for e in sorted(data, key=lambda x: (x.get("order") is None, x.get("order") or 0)):
        group = e.get("group")
        if group is None or group == 2:  # loose regional letters and skin-tone swatches
            continue
        name = twemoji_name(e["hexcode"])
        if name + ".svg" not in svgs:
            continue
        codes = []
        for src in sources:
            for c in src.get(e["hexcode"], []):
                if SHORTCODE.match(c) and c not in codes and c not in taken:
                    codes.append(c)
        if not codes:
            continue
        taken.update(codes)
        label = e["label"].replace("\t", " ")
        # Text-style symbols like (c) are only drawn when the sender asked for the emoji form.
        chars = e["emoji"] if e.get("type", 1) == 1 or "️" in e["emoji"] else ""
        rows.append("\t".join([name, chars, ",".join(codes), str(group), label]))
        jobs.append((os.path.join(svg_dir, name + ".svg"), os.path.join(sprite_dir, name + ".png")))

    def render(job):
        src, dst = job
        subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size), "-o", dst, src], check=True)

    with ThreadPoolExecutor(max_workers=os.cpu_count() or 4) as pool:
        list(pool.map(render, jobs))

    with open(os.path.join(table_dir, "emoji.tsv"), "w", encoding="utf-8", newline="\n") as f:
        f.write("# sprite\temoji\tshortcodes\tgroup\tlabel\n")
        f.write("# Made by scripts/make-emoji.py from Twemoji and Emojibase. See CREDITS.txt.\n")
        for r in rows:
            f.write(r + "\n")
    print(f"{len(rows)} emoji written at {size}px")


if __name__ == "__main__":
    main()
