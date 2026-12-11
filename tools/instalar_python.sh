#!/bin/sh
# Paquetes de Python que usan tools/make_assets.sh (zelda3 restool) y tools/msu_to_opuz.py.
# opuslib 3.0.1 no compila con setuptools modernos, pero es Python puro (ctypes sobre libopus):
# se descarga el código fuente y se usa desde work/pylib.
set -eu
cd "$(dirname "$0")/.."
pip3 install -q ${PIP_EXTRA:-} Pillow PyYAML samplerate numpy
if [ ! -d work/pylib/opuslib-3.0.1/opuslib ]; then
  mkdir -p work/pylib
  pip3 download -q --no-deps --no-binary :all: opuslib==3.0.1 -d work/pylib
  tar xzf work/pylib/opuslib-3.0.1.tar.gz -C work/pylib
fi
echo "Python listo (necesita también libopus: apt install libopus0)"
