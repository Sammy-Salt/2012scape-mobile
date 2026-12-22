#!/usr/bin/env python3
"""Offline client: open the world map without switching the client to its software renderer.
Log 20261221-201357 (MEASURED): the map's CS2 script calls SpotAnimIndexLoader.method8862, which does
ParticleProducer.switchRenderType(0, true) (rebuild as software renderer, remembers the old one in anInt8021) and switches
back on close. On the phone the GPU view shows nothing in software mode and the rebuild recompiles ~76 shaders, so the
game looked frozen. Here the map is drawn by the renderer that is already running (UNTESTED on device)."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "SpotAnimIndexLoader.java"
s = p.read_text()
old = ("\t\tif (Class393.preferences.currentToolkit.getValue() != 0) {\n"
       "\t\t\tClass291_Sub1.anInt8021 = Class393.preferences.currentToolkit.getValue();\n"
       "\t\t\tParticleProducer.switchRenderType(0, true);\n"
       "\t\t} else\n"
       "\t\t\tClass122.method2111(false);\n")
if s.count(old) != 1:
    raise SystemExit("SpotAnimIndexLoader.method8862 toolkit switch not found exactly once")
s = s.replace(old, "\t\tClass122.method2111(false);\n", 1)
p.write_text(s)
