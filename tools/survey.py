"""Render the game test survey without external packages."""
import csv
import json
import math
import statistics
import sys
from pathlib import Path

root = Path(sys.argv[1])


def read(name):
    with (root / (str(name) + '.csv')).open() as f:
        return list(csv.DictReader(f))


def grid(name, n, step):
    rows = read(name)
    assert len(rows) == n*n
    x, z = int(rows[0]['x']), int(rows[0]['z'])
    for i, r in enumerate(rows):
        assert (int(r['x']), int(r['z'])) == (x+i%n*step, z+i//n*step)
    return rows


def edges(n):
    for i in range(n*n):
        if i % n != n-1:
            yield i, i+1
        if i+n < n*n:
            yield i, i+n


def component(w, start, n, limit):
    seen = {start}
    stack = [start]
    while stack:
        i = stack.pop()
        for j in (i-1, i+1, i-n, i+n):
            if j < 0 or j >= n*n or abs(i%n-j%n) > 1 or j in seen:
                continue
            if w[j] and abs(w[j]-w[i]) <= limit:
                seen.add(j)
                stack.append(j)
    return seen


def percentile(values, q):
    return sorted(values)[math.ceil(len(values)*q)-1]


def span(mask, n):
    # Longest uninterrupted east-west or north-south transect.
    longest = 0
    for a in range(n):
        for start, step in [(a*n, 1), (a, n)]:
            count = 0
            for i in range(start, start+step*n, step):
                count = count+1 if mask[i] else 0
                longest = max(count, longest)
    return max(0, longest-1)*128


def survey(seed):
    rows = grid(seed, 128, 128)
    cx, cz = min(((int(r['x']), int(r['z'])) for r in rows if r['kind']=='RIVER'),
                 key=lambda p: p[0]**2+p[1]**2)
    base = [int(r['base']) for r in rows]
    floor = [int(r['floor']) for r in rows]
    sea = [r['kind'] == 'SEA' for r in rows]
    old_sea = [r['base_sea']=='true' for r in rows]
    water = [0]*(1024*1024)
    for r in read(f'{seed}-channel'):
        x, z = int(r['x'])-cx+512, int(r['z'])-cz+512
        assert 0 <= x < 1024 and 0 <= z < 1024 and not water[x+1024*z]
        water[x+1024*z] = int(r['water'])
    center = 512*1024+512
    assert water[center]
    connected = component(water, center, 1024, 999)
    gentle = component(water, center, 1024, 1)
    assert gentle <= connected
    drops = [abs(water[a]-water[b]) for a, b in edges(1024) if a in connected and b in connected]
    def reach(group):
        return round(max(math.hypot(i%1024-512, i//1024-512) for i in group))
    def relief(heights):
        return percentile([abs(heights[a]-heights[b]) for a, b in edges(128)
                           if min(heights[a],heights[b]) >= 63], .95)
    stats = dict(seed=seed, sea_pct=round(100*sum(sea)/len(rows),2), span_m=span(sea,128),
                 base_pct=round(100*sum(old_sea)/len(rows),2), base_span_m=span(old_sea,128),
                 vents=sum(r['belt']=='OCEAN' for r in rows), faults=sum(r['belt']=='FAULT' for r in rows),
                 deep_base=sum(ok and h<=22 for ok,h in zip(old_sea,base)),
                 deep_strata=sum(ok and h<=22 for ok,h in zip(sea,floor)),
                 peak_base=max(base), peak_strata=max(floor),
                 relief95_base=relief(base), relief95_strata=relief(floor),
                 x=cx, z=cz,
                 cells=len(connected), gentle=len(gentle), reach_m=reach(connected),
                 gentle_m=reach(gentle), step3=sum(d>=3 for d in drops), max_step=max(drops,default=0))
    print(stats)
    return dict(stats=stats,base=base,floor=floor,
                kinds=['BASE SEA RIDGE BANK RIVER LAKE GORGE'.split().index(r['kind']) for r in rows],
                channels=[[i,y,2 if i in gentle else 1 if i in connected else 0] for i,y in enumerate(water) if y])


data = [survey(s) for s in (42,-731,20261227)]
with (root/'summary.csv').open('w') as f:
    writer = csv.DictWriter(f, data[0]['stats'].keys())
    writer.writeheader()
    writer.writerows(d['stats'] for d in data)
times = read('timing')
assert len(times) == 56
metrics = {}
for key in ('through_surface_us','surface_us'):
    pairs = []
    for i in range(28):
        pair = [r for r in times if int(r['pair']) == i]
        assert len(pair)==2 and len({(r['x'],r['z']) for r in pair})==1
        by_mode = {r['mode']:int(r[key]) for r in pair}
        pairs.append((by_mode['vanilla'],by_mode['strata']))
    metrics[key] = [round(v/1000,3) for v in (
        statistics.median(a for a,b in pairs), statistics.median(b for a,b in pairs),
        statistics.median(b-a for a,b in pairs), percentile([b-a for a,b in pairs],.95))]
print(metrics)
template = Path(__file__).with_name('survey.html').read_text()
(root/'index.html').write_text(template.replace('/*DATA*/',json.dumps(data,separators=(',',':')))
                              .replace('/*TIMES*/',json.dumps(metrics)))
