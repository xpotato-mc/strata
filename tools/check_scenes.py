from scenes import corridor, reveal, waterway

n = 128
for horizontal in (True,False):
    mask = [4<=i%n<110 and 6<=i//n<38 if horizontal else
            4<=i//n<110 and 6<=i%n<38 for i in range(n*n)]
    assert corridor(mask,32,n)['length']==106
    assert corridor(mask,64,n)['length']==32
    mask[50+9*n if horizontal else 9+50*n]=False
    assert corridor(mask,32,n)['length']==59

# A walkable ridge obscures the far shore until the final ascent.
height=[62+max(0,20-abs(i%n-48)) for i in range(n*n)]
water=[10 if i%n>=70 else 0 for i in range(n*n)]
assert reveal(height,water,n)
assert not reveal(height,[0]*(n*n),n)

line = [int(i//n==64) for i in range(n*n)]
assert waterway(line,[62]*len(line),n)==(128,2)
assert waterway(line,[62 if i%n<50 else 64 for i in range(n*n)],n)==(78,1)
