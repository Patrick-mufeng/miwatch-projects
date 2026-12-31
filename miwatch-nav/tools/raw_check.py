import struct, sys
d = open(sys.argv[1], 'rb').read()
w, h = struct.unpack_from('<II', d, 0)
off = 16
def px(x, y): return tuple(d[off + 4*(y*w + x): off + 4*(y*w + x) + 3])
G = (33, 223, 66)
print('size', w, h)
row0 = [x for x in range(w) if px(x, 0) == G]
print('row 0 green from x=%d to %d' % (row0[0], row0[-1]))
col0 = [y for y in range(h) if px(0, y) == G]
print('col 0 green from y=%d to %d' % (col0[0], col0[-1]))
diag = [i for i in range(40) if px(i, i) == G]
print('diagonal green from %d to %d' % (diag[0], diag[-1]))
diag2 = [i for i in range(40) if px(w-1-i, h-1-i) == G]
print('bottom-right diagonal green from %d to %d' % (diag2[0], diag2[-1]))
print('expected: 62 on the edges, 62*(1-0.707)=18 on the diagonal')
