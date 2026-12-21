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

# Resizable layout: the game area (interface 746 component 48) starts 50 px down to leave room for that bar; with the bar
# hidden, start it at the top and give it the full height (height mode 1 = parent height minus base height).
p = Path(sys.argv[1]) / "SkyboxIndexLoader.java"
s = p.read_text()
old = "\t\t\t\t\tcomponent.readValues(new ByteBuf(bytes_8));\n"
if s.count(old) != 1:
    raise SystemExit("SkyboxIndexLoader component decode not found exactly once")
s = s.replace(old, old + "\t\t\t\t\tif (component.idHash == ((746 << 16) | 48)) {\n\t\t\t\t\t\tcomponent.basePositionY = 0;\n\t\t\t\t\t\tcomponent.baseHeight = 0;\n\t\t\t\t\t}\n", 1)
p.write_text(s)
