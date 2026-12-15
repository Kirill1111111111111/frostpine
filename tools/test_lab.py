"""Generate an air-filled 5×5×5 GameTest structure (test resources only)."""
import gzip
import struct
import sys
from pathlib import Path


def name(text):
    return struct.pack(">H", len(text)) + text.encode("ascii")


def integer(field, value):
    return b"\x03" + name(field) + struct.pack(">i", value)


def sequence(field, kind, items):
    return b"\x09" + name(field) + struct.pack(">Bi", kind, len(items)) + b"".join(items)


def vector(field, *xyz):
    return sequence(field, 3, [struct.pack(">i", n) for n in xyz])


def generate():
    blocks = [
        vector("pos", x, y, z) + integer("state", 0) + b"\x00"
        for y in range(5) for x in range(5) for z in range(5)
    ]
    palette = [b"\x08" + name("Name") + name("minecraft:air") + b"\x00"]
    structure = (
        b"\x0a\x00\x00" + integer("DataVersion", 3955) + vector("size", 5, 5, 5)
        + sequence("palette", 10, palette) + sequence("blocks", 10, blocks)
        + sequence("entities", 10, []) + b"\x00"
    )
    output = Path(sys.argv[1]) if len(sys.argv) > 1 else (
        Path(__file__).resolve().parents[1] / "src/gametest/resources/data/frostpine/structure/winter_lab.nbt"
    )
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(gzip.compress(structure, mtime=0))


if __name__ == "__main__":
    generate()
