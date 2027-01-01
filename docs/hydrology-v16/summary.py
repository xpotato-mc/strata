"""Summarize ReachSurvey output from stdin."""
import csv
import sys
from collections import defaultdict

groups = defaultdict(list)
for row in csv.DictReader(sys.stdin):
    if row['kind'] == 'STREAM':
        groups[row['seed']].append({k:int(v) for k,v in row.items() if k!='kind'})
out = csv.writer(sys.stdout, lineterminator='\n')
out.writerow('seed,stream,both1,both2,both3,nearby3,side3,near_flat,narrow,narrow_both3,fall,fall_both3'.split(','))
for seed,rows in [*sorted(groups.items()), ('TOTAL',sum(groups.values(),[]))]:
    def both(r):
        return min(r['left'], r['right'])
    out.writerow([seed,len(rows),*(sum(both(r)>=v for r in rows) for v in (1,2,3)),
                  sum(r['best']>=3 for r in rows),
                  sum(both(r)<=-3 and max(r['left'],r['right'])>=3 for r in rows),
                  sum(max(abs(r['left']),abs(r['right']))<=2 for r in rows),
                  *(sum(r[k] and both(r)>=v for r in rows) for k in ('narrow','fall') for v in (-100,3))])
