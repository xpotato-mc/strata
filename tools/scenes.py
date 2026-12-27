"""Block-resolution terrain inspection. Only reads the scene GameTest output."""
import base64
import csv
import json
from pathlib import Path
import struct
import sys
import zlib

N = 384
SITES = {
    (42, 1664, -7552): '北の岬',
    (42, 0, 256): '峰の下を流れる川',
    (-731, 5888, 256): '東の湾',
    (-731, 2432, -1920): '山間の谷',
    (20261227, -1664, -6912): '北西の海岸',
    (20261227, -2816, 4480): '高原の尾根',
}


def corridor(mask, width, n=N):
    """Longest straight rectangle with every cell passable. No diagonal shortcuts."""
    best = dict(length=0)
    for axis in ('x', 'z'):
        runs = [0]*n
        for j in range(n):
            span = 0
            for i in range(n):
                runs[i] = runs[i]+1 if mask[j*n+i if axis == 'x' else i*n+j] else 0
                span = span+1 if runs[i] >= width else 0
                if span > best['length']:
                    a,b = i-span+1,j-width+1
                    x,z,w,h = (a,b,span,width) if axis == 'x' else (b,a,width,span)
                    best = dict(length=span,x=x,z=z,w=w,h=h)
    return best


def reveal(y, depth, n=N):
    # Approach a dry crest along a cardinal line. Look for the same water point
    # hidden 16 blocks earlier, visible now. No jumping across cliffs.
    best = None
    for dz,dx in [(0,1),(1,0),(0,-1),(-1,0)]:
        step = dz*n+dx
        for z in range(16,n-16,4):
            for x in range(16,n-16,4):
                i = x+z*n
                if depth[i] or depth[i-16*step]:
                    continue
                if any(depth[i-k*step] or abs(y[i-k*step]-y[i-(k+1)*step])>1 for k in range(16)):
                    continue
                reach = min(160, (n-1-x if dx>0 else x) if dx else (n-1-z if dz>0 else z))
                sky, behind = -999, -999
                eye, old = y[i]+1.62,y[i-16*step]+1.62
                for k in range(-15,1):
                    behind = max(behind,(y[i+k*step]-old)/(k+16))
                for k in range(1,reach+1):
                    j = i+k*step
                    slope = (y[j]-eye)/k
                    previous = (y[j]-old)/(k+16)
                    if (k>=24 and depth[j] and slope>sky and previous<behind-.01 and y[i]>y[j]+3
                            and slope>-.95 and 1<=j%n<n-1 and 1<=j//n<n-1
                            and all(depth[j+b*n+a] for b in (-1,0,1) for a in (-1,0,1))):
                        score = y[i]-y[j]+k*.25+min(10,(behind-previous)*100)
                        if not best or score>best[0]:
                            best = score,dict(x=x,z=z,dx=dx,dz=dz,distance=k,drop=y[i]-y[j])
                    sky=max(sky,slope)
                    behind=max(behind,previous)
                    if sky>=0:
                        break
    return best[1] if best else None


def waterway(depth, y, n=N):
    # Follow the mostly level surface closest to the window centre.
    origin = min((i for i,d in enumerate(depth) if d),
                 key=lambda i: (i%n-n//2)**2+(i//n-n//2)**2,default=None)
    if origin is None:
        return 0,0
    seen={origin}
    stack=[origin]
    edges=set()
    while stack:
        i=stack.pop()
        if i%n==0: edges.add('W')
        if i%n==n-1: edges.add('E')
        if i//n==0: edges.add('N')
        if i//n==n-1: edges.add('S')
        for j in (i-1,i+1,i-n,i+n):
            if not 0<=j<n*n or abs(i%n-j%n)>1 or not depth[j] or j in seen:
                continue
            if abs(y[j]-y[i])<=1:
                stack.append(j)
                seen.add(j)
    return len(seen),len(edges)


def inspect(root, site):
    seed,x,z = site
    raw = (root / ('scene_%d_%d_%d.bin'%site)).read_bytes()
    assert len(raw)==4*N*N
    floor,depth,open_air = zip(*struct.iter_unpack('<HBB',raw))
    y = [a-64+b for a,b in zip(floor,depth)]
    assert all(-65<=a<=319 for a in y)
    assert all(not ok or (t==62 and d>0) for ok,t,d in zip(open_air,y,depth))
    safe = [d>=10 and ok for d,ok in zip(depth,open_air)]
    # Remove the leading byte of each elevation where possible via deflate.
    routes = [corridor(safe,w) for w in (32,64)]
    for route in routes:
        if route['length']:
            assert all(safe[i+j*N] for i in range(route['x'],route['x']+route['w'])
                       for j in range(route['z'],route['z']+route['h']))
    jumps = [abs(y[i]-y[i-d]) for i in range(N*N) for d in (1,N)
             if (i%N if d==1 else i//N)>0 and not depth[i] and not depth[i-d]]
    cells,edges=waterway(depth,y)
    view = reveal(y,depth)
    row = dict(seed=seed,x=x,z=z,low=min(y),high=max(y),water=sum(d>0 for d in depth),
               connected=cells,edges=edges,deep=sum(safe),single=routes[0]['length'],double=routes[1]['length'],
               cliff8=sum(v>=8 for v in jumps),maxStep=max(jumps,default=0),
               viewX=view['x']+x-192 if view else '',viewZ=view['z']+z-192 if view else '')
    print(row,view)
    return dict(row=row,name=SITES[site],routes=routes,view=view,
                raw=base64.b64encode(zlib.compress(raw,9)).decode())


def main(root):
    scenes = [inspect(root,s) for s in SITES]
    if (root/"layout4").exists():
        for scene,site in zip(scenes,SITES):
            if site[1] not in (1664,5888,-1664):
                continue
            before=inspect(root/"layout4",site)["row"]
            after=scene["row"]
            print("COAST_COMPARE",site,[(k,before[k],after[k]) for k in ("deep","single","double")])
            assert all(after[k]>=before[k] for k in ("single","double")), "shipping corridor regression"
    with (root/'landscapes.csv').open('w') as f:
        writer=csv.DictWriter(f,scenes[0]['row'].keys())
        writer.writeheader()
        writer.writerows(s['row'] for s in scenes)
    template=Path(__file__).with_name('scenes.html').read_text()
    (root/'landscapes.html').write_text(template.replace('/*SCENES*/',json.dumps(scenes)))


if __name__=='__main__':
    main(Path(sys.argv[1]))
