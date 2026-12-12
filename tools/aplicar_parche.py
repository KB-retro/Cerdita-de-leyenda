#!/usr/bin/env python3
"""Aplica un parche IPS, BPS, UPS o xdelta a una ROM: aplicar_parche.py <rom> <parche> <salida>

Si la ROM lleva cabecera SMC (512 bytes) y el parche es para la ROM sin cabecera (o al revés),
prueba las dos variantes y se queda con la que el parche acepta (BPS comprueba el CRC).
"""
import os
import sys
import zlib


def ips(rom, parche):
    if parche[:5] != b'PATCH':
        raise ValueError('no es un IPS')
    out = bytearray(rom)
    i = 5
    while True:
        if parche[i:i + 3] == b'EOF':
            i += 3
            if len(parche) >= i + 3:  # extensión: tamaño final
                n = int.from_bytes(parche[i:i + 3], 'big')
                del out[n:]
            return bytes(out)
        off = int.from_bytes(parche[i:i + 3], 'big')
        size = int.from_bytes(parche[i + 3:i + 5], 'big')
        i += 5
        if size:
            datos = parche[i:i + size]
            i += size
        else:
            n = int.from_bytes(parche[i:i + 2], 'big')
            datos = parche[i + 2:i + 3] * n
            i += 3
        if len(out) < off + len(datos):
            out.extend(b'\0' * (off + len(datos) - len(out)))
        out[off:off + len(datos)] = datos


def bps(rom, parche):
    if parche[:4] != b'BPS1':
        raise ValueError('no es un BPS')
    pos = [4]

    def num():
        d, s = 0, 1
        while True:
            x = parche[pos[0]]
            pos[0] += 1
            d += (x & 0x7f) * s
            if x & 0x80:
                return d
            s <<= 7
            d += s

    src_size, dst_size = num(), num()
    meta = num()
    pos[0] += meta
    src_crc = int.from_bytes(parche[-12:-8], 'little')
    dst_crc = int.from_bytes(parche[-8:-4], 'little')
    if len(rom) != src_size or zlib.crc32(rom) != src_crc:
        raise ValueError('la ROM no es la que espera el parche BPS')
    out = bytearray(dst_size)
    o = src_rel = dst_rel = 0
    fin = len(parche) - 12
    while pos[0] < fin:
        d = num()
        cmd, n = d & 3, (d >> 2) + 1
        if cmd == 0:
            out[o:o + n] = rom[o:o + n]
            o += n
        elif cmd == 1:
            out[o:o + n] = parche[pos[0]:pos[0] + n]
            pos[0] += n
            o += n
        else:
            d = num()
            delta = (-1 if d & 1 else 1) * (d >> 1)
            if cmd == 2:
                src_rel += delta
                out[o:o + n] = rom[src_rel:src_rel + n]
                src_rel += n
                o += n
            else:
                dst_rel += delta
                for _ in range(n):
                    out[o] = out[dst_rel]
                    o += 1
                    dst_rel += 1
    if zlib.crc32(out) != dst_crc:
        raise ValueError('el resultado del parche BPS no es correcto')
    return bytes(out)


def ups(rom, parche):
    if parche[:4] != b'UPS1':
        raise ValueError('no es un UPS')
    pos = [4]

    def num():
        d, s = 0, 1
        while True:
            x = parche[pos[0]]
            pos[0] += 1
            d += (x & 0x7f) * s
            if x & 0x80:
                return d
            s <<= 7
            d += s

    a_size, b_size = num(), num()
    src_crc = int.from_bytes(parche[-12:-8], 'little')
    dst_crc = int.from_bytes(parche[-8:-4], 'little')
    if zlib.crc32(rom) != src_crc:
        raise ValueError('la ROM no es la que espera el parche UPS')
    out = bytearray(rom[:b_size].ljust(b_size, b'\0'))
    o = 0
    fin = len(parche) - 12
    while pos[0] < fin:
        o += num()
        while True:
            x = parche[pos[0]]
            pos[0] += 1
            if x == 0:
                o += 1
                break
            if o < b_size:
                out[o] = (out[o] if o < len(rom) else 0) ^ x
            o += 1
    if zlib.crc32(out) != dst_crc:
        raise ValueError('el resultado del parche UPS no es correcto')
    return bytes(out)


def xdelta(rom, parche):
    """xdelta3 / VCDIFF con el programa xdelta3 (apt install xdelta3)."""
    import shutil, subprocess, tempfile
    if parche[:3] != b'\xd6\xc3\xc4':
        raise ValueError('no es un xdelta')
    if not shutil.which('xdelta3'):
        raise ValueError('falta el programa xdelta3')
    with tempfile.TemporaryDirectory() as d:
        a, p, b = (os.path.join(d, n) for n in ('a', 'p', 'b'))
        open(a, 'wb').write(rom)
        open(p, 'wb').write(parche)
        if subprocess.run(['xdelta3', '-d', '-f', '-s', a, p, b], capture_output=True).returncode != 0:
            raise ValueError('xdelta3 no pudo aplicar el parche a esta ROM')
        return open(b, 'rb').read()


def aplicador(parche):
    """La función que aplica este parche, según su cabecera."""
    if parche[:4] == b'BPS1':
        return bps
    if parche[:4] == b'UPS1':
        return ups
    if parche[:3] == b'\xd6\xc3\xc4':
        return xdelta
    if parche[:5] == b'PATCH':
        return ips
    return None


def main(rom_path, parche_path, salida):
    rom = open(rom_path, 'rb').read()
    parche = open(parche_path, 'rb').read()
    fn = aplicador(parche)
    if fn is None:
        sys.exit('Formato de parche desconocido: %s' % parche_path)
    variantes = [rom]
    if len(rom) % 0x100000 == 0x200:
        variantes.append(rom[0x200:])
    else:
        variantes.append(b'\0' * 0x200 + rom)
    ultimo = None
    for v in variantes:
        try:
            open(salida, 'wb').write(fn(v, parche))
            return
        except ValueError as e:
            ultimo = e
    sys.exit('No se pudo aplicar %s: %s' % (parche_path, ultimo))


if __name__ == '__main__':
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
