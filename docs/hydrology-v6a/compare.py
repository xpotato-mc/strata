"""Compare origin-grid snapshots of the same terrain for prototypes 5 and 6A."""
from pathlib import Path
from struct import Struct
import sys
import zlib

HEADER = Struct(">iqiii")
NODE = Struct(">8iB")
FINE = 129**2


def read(path, version):
    data = path.read_bytes()
    if zlib.crc32(data[:-8]) != int.from_bytes(data[-8:], "big"):
        raise ValueError(f"Bad checksum in {path}")
    fmt, seed, layout, sea, size = HEADER.unpack_from(data)
    if fmt != version or seed != int(path.stem) or size < FINE:
        raise ValueError(f"Wrong version, seed or size in {path}")
    return (seed, layout, sea, size), list(NODE.iter_unpack(
        data[HEADER.size:HEADER.size + NODE.size * FINE]))


def state(node):
    flags = node[-1]
    return 0 if not flags & 1 else 2 if flags & 4 else 1


def compare(before, after):
    print("seed,ok5,ok6,held5,held6,lost,fixed,new,unknown5,unknown6,changedBasin")
    totals = [0] * 10
    for path in sorted(before.glob("*.cache")):
        header, old = read(path, 0x53540501)
        other, new = read(after / path.name, 0x53540601)
        if header != other:
            raise ValueError(f"Different worlds for {path}")
        counts = [0] * 10
        for a, b in zip(old, new, strict=True):
            if a[:3] != b[:3] or (a[-1] ^ b[-1]) & 8:
                raise ValueError(f"Terrain mismatch at {a[:2]}")
            x, y = state(a), state(b)
            flags = (x == 2, y == 2, x == 1, y == 1, x == 2 and y != 2,
                     x == 1 and y == 2, x == 0 and y == 2,
                     a[-1] >> 4 == 2, b[-1] >> 4 == 2,
                     x == y == 2 and a[5] != b[5])
            if flags[4]:
                print("Lost", path.stem, a[:2], "to state", y, file=sys.stderr)
            counts = [n + v for n, v in zip(counts, flags, strict=True)]
        print(path.stem, *counts, sep=",")
        totals = [n + v for n, v in zip(totals, counts, strict=True)]
    print("Total", *totals, sep=",")


if __name__ == "__main__":
    compare(Path(sys.argv[1]), Path(sys.argv[2]))
