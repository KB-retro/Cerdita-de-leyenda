#!/usr/bin/env python3
"""Descomprime un archivo (o copia una carpeta) en <destino>, abriendo también los comprimidos que
haya dentro (un .zip dentro del .zip de una carpeta de Dropbox, por ejemplo).

Uso: extraer.py <archivo_o_carpeta> <destino>
.zip con Python; .7z y .rar con el programa 7z si está instalado (p7zip-full).
Al terminar lista lo que hay, para ver en el registro qué se ha recibido.
"""
import os
import shutil
import subprocess
import sys
import zipfile

COMPRIMIDOS = ('.zip', '.7z', '.rar')


def es_zip(ruta):
    with open(ruta, 'rb') as f:
        return f.read(2) == b'PK'


def descomprimir(ruta, destino):
    os.makedirs(destino, exist_ok=True)
    if es_zip(ruta):
        with zipfile.ZipFile(ruta) as z:
            for info in z.infolist():
                # nada de rutas absolutas ni ".." dentro del ZIP
                nombre = os.path.normpath(info.filename).lstrip('/\\')
                if nombre.startswith('..'):
                    continue
                z.extract(info, destino)
        return True
    if shutil.which('7z'):
        r = subprocess.run(['7z', 'x', '-y', '-o' + destino, ruta], stdout=subprocess.DEVNULL)
        return r.returncode == 0
    print('AVISO: no se puede abrir %s (instala 7z o súbelo como .zip)' % os.path.basename(ruta))
    return False


def main(origen, destino):
    if os.path.exists(destino):
        shutil.rmtree(destino)
    if os.path.isdir(origen):
        shutil.copytree(origen, destino)
    elif not descomprimir(origen, destino):
        os.makedirs(destino, exist_ok=True)
        shutil.copy(origen, destino)
    # Comprimidos dentro de comprimidos, hasta 4 niveles
    for _ in range(4):
        hay = False
        for raiz, _, fs in os.walk(destino):
            for f in fs:
                p = os.path.join(raiz, f)
                if f.lower().endswith(COMPRIMIDOS) or (not os.path.splitext(f)[1] and es_zip(p)):
                    if descomprimir(p, os.path.splitext(p)[0] + '_'):
                        os.remove(p)
                        hay = True
        if not hay:
            break
    # Lista para el registro
    todos = []
    for raiz, _, fs in os.walk(destino):
        for f in fs:
            p = os.path.join(raiz, f)
            todos.append((os.path.relpath(p, destino), os.path.getsize(p)))
    todos.sort()
    print('Contenido (%d archivos):' % len(todos))
    for n, t in todos[:40]:
        print('  %12d  %s' % (t, n))
    if len(todos) > 40:
        print('  … y %d más' % (len(todos) - 40))


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
