"""Check sampled wet crossings on proposed V12 trunk edges. Run from the repo root."""
from collections import deque
import csv
from pathlib import Path

base = Path("build/hydro-survey/hydrology")


def read(file):
    with file.open() as stream:
        return list(csv.DictReader(stream))


def route(grid, first, last, ok):
    if not ok(grid[first]) or not ok(grid[last]):
        return -1
    queue = deque([(first, 0)])
    seen = {first}
    while queue:
        (x, z), length = queue.popleft()
        if (x, z) == last:
            return length
        for q in ((x+4,z), (x,z+4), (x-4,z), (x,z-4)):
            if q in grid and q not in seen and ok(grid[q]):
                seen.add(q)
                queue.append((q,length+4))
    return -1


def main():
    files = sorted(base.glob("*.trace13.csv"))
    if not files:
        raise ValueError("No measured surveys")
    for file in files:
        seed = file.name.split(".")[0]
        rows = read(file)
        assert all(r['seed'] == seed for r in rows)
        peak = max(rows,key=lambda r:abs(int(r["mesh"])-int(r["final"])))
        print("WINDOW", seed, peak["x"], peak["z"], peak["raw"], peak["top"], peak["final"],
              peak["mesh"],sum(r['wet']=='true' for r in rows),len(rows),sep=",")
        large = base / (seed+".expanded13.csv")
        if not large.exists():
            continue
        grid = {(int(r["x"]),int(r["z"])):r for r in read(large)}
        assert all(grid[int(r["x"]),int(r["z"])]==r for r in rows)
        pts = {r["id"]:r for r in read(base/(seed+".4.valley12.csv"))}
        for i,a in pts.items():
            if a["next"]=="-1":
                continue
            b=pts[a["next"]]
            start,end=[(int(c["x"]),int(c["z"])) for c in (a,b)]
            if start not in grid or end not in grid or b["next"]=="-1":
                continue
            line=[grid[tuple((u*(16-k)+v*k)//16 for u,v in zip(start,end))] for k in range(17)]
            dry=lambda r:r["wet"]=="false"
            if all(map(dry,line)):
                continue
            low,high=int(b["stage"])-2,int(a["stage"])+6
            compatible=lambda r:dry(r) and low<=int(r["final"])<=high
            print("CROSSING",seed,i,a["next"],sum(not dry(r) for r in line),
                  route(grid,start,end,dry),route(grid,start,end,compatible),sep=",")


if __name__=="__main__":
    main()
