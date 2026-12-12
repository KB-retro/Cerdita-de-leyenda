#!/usr/bin/env python3
"""Busca en una carpeta (o ZIP) tu ROM USA y, si está, la traducción al español.

Uso: preparar_roms.py <carpeta_o_zip> <salida>
Escribe <salida>/us.sfc y, si encuentra la traducción, <salida>/es.sfc. Los archivos se
reconocen por su SHA-1 (el nombre da igual). La traducción puede ser la ROM ya parcheada o
un parche .ips/.bps que se aplica aquí a la ROM USA.
"""
import hashlib
import io
import os
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import aplicar_parche  # noqa: E402

SHA1_US = '6D4F10A8B10E10DBE624CB23CF03B88BB8252973'
SHA1_ES = '461FCBD700D1332009C0E85A7A136E2A8E4B111E'
EXT_ROM = ('.sfc', '.smc', '.bin', '.rom')
EXT_PARCHE = ('.ips', '.bps', '.ups', '.xdelta', '.vcdiff', '.delta')


def sin_cabecera(b):
    return b[0x200:] if len(b) & 0xfffff == 0x200 else b


def sha1(b):
    return hashlib.sha1(sin_cabecera(b)).hexdigest().upper()


def archivos(ruta):
    """(nombre, bytes) de todo lo que haya: carpetas, ZIPs y ZIPs dentro de ZIPs."""
    def de_zip(datos, prefijo):
        with zipfile.ZipFile(io.BytesIO(datos)) as z:
            for n in z.namelist():
                if n.endswith('/'):
                    continue
                d = z.read(n)
                if n.lower().endswith('.zip'):
                    yield from de_zip(d, prefijo + n + '/')
                else:
                    yield prefijo + n, d
    if os.path.isdir(ruta):
        for raiz, _, fs in os.walk(ruta):
            for f in fs:
                p = os.path.join(raiz, f)
                d = open(p, 'rb').read()
                if f.lower().endswith('.zip'):
                    yield from de_zip(d, p + '/')
                else:
                    yield p, d
    else:
        d = open(ruta, 'rb').read()
        if d[:2] == b'PK':
            yield from de_zip(d, '')
        else:
            yield ruta, d


def main(entrada, salida):
    roms, parches = {}, []
    for nombre, d in archivos(entrada):
        bajo = nombre.lower()
        if bajo.endswith(EXT_PARCHE):
            parches.append((nombre, d))
        elif bajo.endswith(EXT_ROM) or len(sin_cabecera(d)) in (0x100000, 0x200000):
            h = sha1(d)
            print('  %s  %s' % (h, nombre))
            roms.setdefault(h, (nombre, sin_cabecera(d)))
    if SHA1_US not in roms:
        sys.exit('ERROR: no está la ROM USA (SHA-1 %s). Revisa la carpeta de Dropbox.' % SHA1_US)
    os.makedirs(salida, exist_ok=True)
    us = roms[SHA1_US][1]
    open(os.path.join(salida, 'us.sfc'), 'wb').write(us)
    print('ROM USA: %s' % roms[SHA1_US][0])

    es = roms.get(SHA1_ES, (None, None))[1]
    if es is not None:
        print('Traducción al español (ROM): %s' % roms[SHA1_ES][0])
    else:
        # Probar cada parche sobre la ROM USA, con y sin cabecera, y sobre las demás ROMs encontradas
        bases = [us, b'\0' * 0x200 + us] + [r for h, (_, r) in roms.items() if h != SHA1_US]
        for nombre, p in parches:
            fn = aplicar_parche.aplicador(p)
            if fn is None:
                print('AVISO: formato de parche desconocido: %s' % nombre)
                continue
            for base in bases:
                try:
                    r = fn(base, p)
                except (ValueError, IndexError):
                    continue
                print('  parche %s → SHA-1 %s' % (nombre, sha1(r)))
                if sha1(r) == SHA1_ES:
                    es = sin_cabecera(r)
                    print('Traducción al español (parche): %s' % nombre)
                    break
            if es is not None:
                break
        if es is None and parches:
            print('AVISO: hay parches (%s) pero ninguno da la traducción española que admite zelda3 '
                  '(SHA-1 %s). Se compila solo en inglés.' % (', '.join(n for n, _ in parches), SHA1_ES))
    if es is not None:
        open(os.path.join(salida, 'es.sfc'), 'wb').write(es)
    else:
        print('Sin traducción al español: el juego irá en inglés.')


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
