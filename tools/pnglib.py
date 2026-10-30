import struct, zlib

def read_png(path):
    d = open(path, 'rb').read()
    assert d[:8] == b'\x89PNG\r\n\x1a\n'
    pos = 8; idat = b''; meta = {}
    while pos + 8 <= len(d):
        ln = struct.unpack('>I', d[pos:pos+4])[0]
        typ = d[pos+4:pos+8]
        data = d[pos+8:pos+8+ln]
        if typ == b'IHDR':
            w,h,depth,ctype = struct.unpack('>IIBB', data[:10])
            meta = dict(w=w,h=h,depth=depth,ctype=ctype)
        elif typ == b'IDAT':
            idat += data
        pos += 12 + ln
    raw = zlib.decompress(idat)
    w,h,depth,ctype = meta['w'],meta['h'],meta['depth'],meta['ctype']
    bpp = {0:1,2:3,3:1,4:2,6:4}[ctype]
    stride = w*bpp
    out = []; prev = bytearray(stride)
    p = 0
    for y in range(h):
        f = raw[p]; p += 1
        line = bytearray(raw[p:p+stride]); p += stride
        for x in range(stride):
            a = line[x-bpp] if x >= bpp else 0
            b = prev[x]
            c = prev[x-bpp] if x >= bpp else 0
            if f == 1: line[x] = (line[x]+a) & 255
            elif f == 2: line[x] = (line[x]+b) & 255
            elif f == 3: line[x] = (line[x]+(a+b)//2) & 255
            elif f == 4:
                pa,pb,pc = abs(b-c),abs(a-c),abs(a+b-2*c)
                pr = a if pa<=pb and pa<=pc else (b if pb<=pc else c)
                line[x] = (line[x]+pr) & 255
        prev = line
        out.append(bytes(line))
    px = [[tuple(out[y][x*bpp:(x+1)*bpp]) for x in range(w)] for y in range(h)]
    if ctype == 6: px = [[(r,g,b,a) for (r,g,b,a) in row] for row in px]
    return px, w, h

def write_png(path, px, w, h):
    raw = b''
    for y in range(h):
        raw += b'\x00'
        for x in range(w):
            r,g,b,a = px[y][x]
            raw += bytes((r,g,b,a))
    idat = zlib.compress(raw, 9)
    def chunk(t, d):
        c = t + d
        return struct.pack('>I', len(d)) + c + struct.pack('>I', zlib.crc32(c) & 0xffffffff)
    ihdr = struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0)
    open(path,'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', ihdr) + chunk(b'IDAT', idat) + chunk(b'IEND', b''))

def render(px, w, h):
    for y in range(h):
        row = ''
        for x in range(w):
            r,g,b,a = px[y][x]
            row += '.' if a < 16 else ('#' if (r+g+b)/3 < 70 else ('*' if (r+g+b)/3 < 150 else ' '))
        print(row)
