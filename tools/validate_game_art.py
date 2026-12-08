#!/usr/bin/env python3
"""Fail CI early if new production pixel-art sheets break the shared sprite spec."""
import json
import pathlib
import struct
import sys

root = pathlib.Path("app/src/main/assets/game_art")
catalog = json.loads((root / "catalog.json").read_text(encoding="utf-8"))
errors = []

def check(condition, message):
    if not condition:
        errors.append(message)

check(catalog.get("schema") == 1, "Unsupported graphics catalog version")
check(catalog.get("tileSize") == 16, "World tile grid must stay 16px")
directions = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"]
check(catalog.get("directions") == directions, "Missing or unordered 8-way facings")
hero = catalog["actors"]["hero"]
size = hero["frameSize"]
px, py = hero["footPivot"]
check(size == 96, "Hero logical canvas must be 96x96")
check(0 <= px < size and 0 <= py < size, "Hero footPivot outside sprite canvas")
check(0.1 <= hero["sceneScale"] <= 1.5, "Invalid hero scene scale")

for name, clip in hero["animations"].items():
    check(1 <= clip["frames"] <= 32, f"Bad frames for {name}")
    check(30 <= clip["frameMs"] <= 1000, f"Bad frame timing for {name}")

actor_dir = root / "actors" / "hero"
if actor_dir.exists():
    for image in actor_dir.rglob("*.png"):
        rel = image.relative_to(actor_dir).parts
        check(len(rel) == 3, f"Bad sheet path {image}: expected action/direction/layer.png")
        if len(rel) != 3:
            continue
        action, direction, layer_file = rel
        check(action in hero["animations"], f"Unknown action in {image}")
        check(direction in directions, f"Unknown direction in {image}")
        if action not in hero["animations"]:
            continue
        binary = image.read_bytes()[:32]
        check(binary[:8] == b"\x89PNG\r\n\x1a\n", f"Not a PNG: {image}")
        if len(binary) < 26 or binary[:8] != b"\x89PNG\r\n\x1a\n":
            continue
        width, height, depth, mode = struct.unpack(">IIBB", binary[16:26])
        expected = size * hero["animations"][action]["frames"]
        check(width == expected and height == size,
              f"{image}: expected {expected}x{size}, got {width}x{height}")
        check(depth == 8 and mode == 6, f"{image}: expected 8-bit transparent RGBA")
    for action in hero["animations"]:
        used = [direction for direction in directions
                if (actor_dir / action / direction / "base.png").is_file()]
        if used:
            check(len(used) == 8, f"{action}: base needs all 8 directions, got {used}")
        for direction in directions:
            folder = actor_dir / action / direction
            if folder.exists() and any(folder.glob("*.png")):
                check((folder / "base.png").is_file(),
                      f"{action}/{direction}: equipment exists without base layer")

if errors:
    for error in errors:
        print("ART VALIDATION ERROR:", error, file=sys.stderr)
    sys.exit(1)
print("Game art catalog and all present sprites are valid")
