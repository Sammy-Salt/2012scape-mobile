#!/usr/bin/env python3
"""Offline client: skip the shader-water draw when the water shader could not be created (gl4es). Measured on the phone
(log 20261220-224603): switching Graphics to High made HardwareGround call Class41_Sub1_Sub1.method15520 with a null shader
(NPE every frame, blank screen). With the guard the existing `else` branch (the normal non-shader water) is drawn.
Nothing changes when the shader exists."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "HardwareGround.java"
s = p.read_text()
old = "if (!aGraphicalRenderer_Sub2_8528.aBool8692 && (flags & 0x8) != 0) {"
if s.count(old) != 2:
    raise SystemExit("HardwareGround shader water condition not found exactly twice")
s = s.replace(old, "if (!aGraphicalRenderer_Sub2_8528.aBool8692 && (flags & 0x8) != 0 && aGraphicalRenderer_Sub2_8528.aClass41_Sub1_Sub1_8691 != null && aGraphicalRenderer_Sub2_8528.aClass41_Sub1_Sub1_8691.aClass101_9218 != null) {")
p.write_text(s)
