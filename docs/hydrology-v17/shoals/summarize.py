"""Read regionalAudit -Pcurves output from stdin in a fresh directory."""
from collections import Counter, defaultdict
from statistics import mean
import sys

bars, flats = {}, {}
sites = []
lengths = defaultdict(list)
observed = Counter()
for line in sys.stdin:
    kind, *data = line.strip().split(',')
    if kind == 'BAR':
        seed, count, cells, *_ = data
        if seed in bars:
            raise ValueError(f'duplicate audit for {seed}')
        bars[seed] = int(count), int(cells)
    elif kind == 'TRAIN':
        sites.append(data)
    elif kind == 'FLAT':
        seed, count = data
        flats[seed] = int(count)
    elif kind == 'SHOAL':
        seed, x, z, width, length, breadth = data
        observed[seed] += 1
        group = '3-5' if int(width) <= 5 else '6-7' if int(width) <= 7 else '8-15'
        lengths[group].append(int(length))

groups = Counter(row[0] for row in sites)
if not bars or bars.keys() != flats.keys() or not groups.keys() <= bars.keys():
    raise ValueError('missing audit records')
if observed != Counter({s: n for s, (n, _) in bars.items()}):
    raise ValueError('island count mismatch')
with open('audit.csv', 'w', encoding='utf-8') as output:
    print('seed,islands,branch_columns,three_bar_sites,gravel_columns', file=output)
    for seed, (count, cells) in bars.items():
        print(seed, count, cells, groups[seed], flats[seed], sep=',', file=output)
with open('sites.csv', 'w', encoding='utf-8') as output:
    print('seed,x,z', file=output)
    for row in sites:
        print(*row, sep=',', file=output)
for group, values in sorted(lengths.items()):
    print(group, len(values), round(mean(values), 1))
