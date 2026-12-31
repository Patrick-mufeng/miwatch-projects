import struct, sys
p = sys.argv[1]
d = open(p, 'rb').read()
w, h, fmt = struct.unpack_from('<III', d, 0)
off = 16
print('size', w, h, 'fmt', fmt, 'bytes', len(d))
px = lambda x, y: d[off + 4*(y*w + x): off + 4*(y*w + x) + 3]
def bright(c): return max(c)
# Top-left corner: for the first rows, find the first non-black pixel.
for y in (0, 2, 5, 10, 20, 30, 40, 50, 60, 70, 80):
    row = [x for x in range(0, w) if bright(px(x, y)) > 24]
    print('row', y, 'first bright x =', row[0] if row else None)
print('--- top edge: first bright y at x=184')
col = [y for y in range(0, h) if bright(px(184, y)) > 24]
print(col[0] if col else None)
print('--- bottom-left: last bright y at x=184')
print(col[-1] if col else None)
print('--- left edge: first bright x at y=224')
r2 = [x for x in range(0, w) if bright(px(x, 224)) > 24]
print(r2[0] if r2 else None, r2[-1] if r2 else None)
