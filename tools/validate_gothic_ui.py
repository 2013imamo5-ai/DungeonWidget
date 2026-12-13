"""Verify the independently illustrated PNG UI assets before building."""
from pathlib import Path
import struct
import zlib

folder = Path("app/src/main/assets/ui/gothic")
expected = {
    "logo": (500, 110), "divider": (320, 23), "panel": (256, 191),
    "button": (157, 120), "selected": (160, 88),
    "expedition": (80, 77), "loot": (80, 61), "camp": (74, 80),
    "hero": (72, 80), "settings": (80, 78),
}
for name, size in expected.items():
    data = (folder / (name + ".png")).read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", name
    assert struct.unpack(">II", data[16:24]) == size, name
    offset = 8
    alpha = False
    complete = False
    while offset + 12 <= len(data):
        length = struct.unpack(">I", data[offset:offset+4])[0]
        typ = data[offset+4:offset+8]
        end = offset+8+length
        assert end+4 <= len(data), name
        assert zlib.crc32(data[offset+4:end]) & 0xffffffff == struct.unpack(">I", data[end:end+4])[0], name
        alpha |= typ == b"tRNS" or (typ == b"IHDR" and data[offset+17] in (4,6))
        offset = end+4
        if typ == b"IEND":
            complete = True
            break
    assert complete and alpha, (name, "missing alpha or incomplete PNG")
print("Validated 10 transparent Gothic PNG assets.")
