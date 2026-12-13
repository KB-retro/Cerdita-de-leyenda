# Saca del icono del altavoz (arte de @Cerebrosolido) las versiones con 0, 1 y 2 ondas.
from PIL import Image
import numpy as np, math, sys
src = np.asarray(Image.open(sys.argv[1]).convert('RGBA')).astype(int)
H,W,_ = src.shape
cx, cy = 110, 108
claro_azul = (src[:,:,2] > src[:,:,0] + 60) & (src[:,:,2] > 110)
rng = np.random.default_rng(3)
fila = {y: [x for x in range(40, 222) if claro_azul[y,x]] for y in range(H)}
idx = np.zeros((H,W),int)
for y in range(32, 189):
    for x in range(143, 216):
        r = math.hypot(x-cx, y-cy)
        if 38 <= r <= 114: idx[y,x] = 1 if r < 60 else (2 if r < 81 else 3)
for nivel in range(4):
    img = src.copy()
    q = (idx > nivel)
    m = q & ~claro_azul
    d = m.copy(); d[1:,:] |= m[:-1,:]; d[:-1,:] |= m[1:,:]; d[:,1:] |= m[:,:-1]; d[:,:-1] |= m[:,1:]
    m = d & q
    for y, x in zip(*np.nonzero(m)):
        yy = y
        while not fila[yy]: yy += 1
        img[y,x,:3] = src[yy, rng.choice(fila[yy]), :3]
    Image.fromarray(img.astype(np.uint8), 'RGBA').save(f'{sys.argv[2]}{nivel}.png', optimize=True)
