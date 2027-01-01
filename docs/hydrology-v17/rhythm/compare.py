"""Compare two complete RegionalAudit logs produced using ShoalProfileAudit."""
import collections
import sys


def read(path):
    rows = collections.defaultdict(list)
    with open(path, encoding='utf-8') as fp:
        for line in fp:
            name, *data = line.strip().split(',')
            if name in ('REGION', 'CURVE', 'PROFILE', 'BARPOS', 'BAR', 'FAN', 'FEEDER', 'TRAIN'):
                rows[name].append(tuple(data) if name == 'FAN' else tuple(map(int, data)))
    seeds = {s[0] for s in rows['REGION']}
    assert seeds
    for name in ('BAR', 'PROFILE', 'CURVE', 'REGION'):
        assert len(rows[name]) == len(seeds) and {s[0] for s in rows[name]} == seeds
    return rows


def report(rows, current):
    sites = collections.defaultdict(list)
    for seed, x, z, bx, bz, width, offset in rows['BARPOS']:
        sites[seed, x, z].append((width, offset))
    assert sum(b[1] for b in rows['BAR']) == len(rows['BARPOS'])
    # Count two arms at the same node once, including near the survey edge.
    counts = collections.Counter()
    for group in sites.values():
        width = group[0][0]
        assert all(w == width for w, _ in group)
        band = '3-5' if width < 6 else '6-7' if width < 8 else '8+'
        counts[band, len(group)] += 1
        if current:
            assert len(group) <= (1 if width < 6 else 2 if width < 8 else 3)
    print('bars,sites', len(rows['BARPOS']), len(sites))
    for band in ('3-5', '6-7', '8+'):
        print(band, *(counts[band, n] for n in (1, 2, 3)))
    singles = [abs(g[0][1]) for g in sites.values() if len(g) == 1]
    print('single centres within one block of grid', sum(v <= 2 for v in singles), len(singles))
    for key in ('PROFILE', 'CURVE'):
        print(key, *[sum(v) for v in list(zip(*rows[key]))[1:]])


old, new = map(read, sys.argv[1:])
for name in ('FAN', 'FEEDER'):
    assert sorted(old[name]) == sorted(new[name])
for name, end in [('REGION', 7), ('CURVE', 4)]:
    assert sorted(r[:end] for r in old[name]) == sorted(r[:end] for r in new[name])
assert sorted(r[5:] for r in old['CURVE']) == sorted(r[5:] for r in new['CURVE'])
for data in (old, new):
    report(data, data is new)

import csv
with open('comparison.csv', 'w', newline='', encoding='utf-8') as fp:
    writer = csv.writer(fp, lineterminator='\n')
    writer.writerow(['seed', 'old_bars', 'new_bars', 'old_trains', 'new_trains',
                     'axis_pairs', 'depth_steps', 'axis_points', 'constant16',
                     'shelf_contacts', 'bed_steps', 'open_straight', 'open_windows'])
    for seed, *profile in new['PROFILE']:
        def metrics(rows):
            return [sum(r[1] for r in rows['BAR'] if r[0] == seed),
                    sum(r[0] == seed for r in rows['TRAIN'])]
        a,b = metrics(old),metrics(new)
        curve = next(r for r in new['CURVE'] if r[0] == seed)
        writer.writerow([seed, a[0], b[0], a[1], b[1], *profile, *curve[13:15]])
