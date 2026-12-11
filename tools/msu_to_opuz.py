#!/usr/bin/env python3
"""Convierte un pack MSU-1 (.pcm) al formato OPUZ de zelda3 (~10 % del tamaño).

Uso: msu_to_opuz.py <carpeta_pcm> <carpeta_salida>
Acepta cualquier prefijo (alttp_msu-1.pcm, zelda3-1.pcm, …) y escribe alttp_msu-N.opuz.
Usa las funciones de third_party/zelda3/other/msu/encode_opus.py (pip: opuslib samplerate numpy).
"""
import concurrent.futures
import os
import re
import shutil
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
try:
    import opuslib  # noqa: F401
except ImportError:  # copia de tools/instalar_python.sh
    sys.path.insert(0, os.path.join(ROOT, 'work/pylib/opuslib-3.0.1'))
import warnings
warnings.filterwarnings('ignore', category=SyntaxWarning)
src = open(os.path.join(ROOT, 'third_party/zelda3/other/msu/encode_opus.py')).read()
# Solo las funciones y la tabla de repeticiones, sin el bucle de su ejemplo
ns = {}
exec(compile(src.split('def task(')[0], 'encode_opus.py', 'exec'), ns)

PISTA = re.compile(r'^(.*?)[-_ ]?(\d+)\.pcm$', re.I)


def main(entrada, salida):
    os.makedirs(salida, exist_ok=True)
    trabajo = []
    for nombre in sorted(os.listdir(entrada)):
        m = PISTA.match(nombre)
        if m:
            trabajo.append((int(m.group(2)), os.path.join(entrada, nombre)))
    if not trabajo:
        sys.exit('No hay pistas .pcm en %s' % entrada)
    tmp = os.path.join(salida, '.tmp')
    os.makedirs(tmp, exist_ok=True)

    def una(t):
        n, ruta = t
        rep = ns['kMsuTracksWithRepeat']
        repeat = n >= len(rep) or rep[n]
        dst_pcm = os.path.join(tmp, 'alttp_msu-%d.pcm' % n)
        shutil.copyfile(ruta, dst_pcm)
        ns['convert_to_opuz'](dst_pcm, repeat)
        os.replace(os.path.join(tmp, 'alttp_msu-%d.opuz' % n), os.path.join(salida, 'alttp_msu-%d.opuz' % n))
        os.remove(dst_pcm)

    with concurrent.futures.ThreadPoolExecutor(max_workers=os.cpu_count()) as ex:
        for f in concurrent.futures.as_completed([ex.submit(una, t) for t in trabajo]):
            f.result()
    shutil.rmtree(tmp, ignore_errors=True)
    print('%d pistas convertidas a OPUZ en %s' % (len(trabajo), salida))


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
