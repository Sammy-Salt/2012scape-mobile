#!/usr/bin/env python3
"""Offline client only: do not draw the website bar (Home/Forums/Support/Clans) at the top of the game window.
It is interface 548 component 2 (Fixed) and 746 component 239 (Resizable), found by decoding the cache."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "IComponentDefinitions.java"
s = p.read_text()
old = "\t\t\tIComponentDefinitions inter = component;\n"
if s.count(old) != 1:
    raise SystemExit("IComponentDefinitions.render loop header not found exactly once")
s = s.replace(old, old + "\t\t\tif (inter != null && (inter.idHash == ((548 << 16) | 2) || inter.idHash == ((746 << 16) | 239)))\n\t\t\t\tcontinue;\n", 1)
p.write_text(s)
