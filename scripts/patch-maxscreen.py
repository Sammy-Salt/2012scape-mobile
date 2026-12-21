#!/usr/bin/env python3
"""Offline client: do not cap the Resizable game area at 800x600 (Graphics Min/Low) or 1024x768 (Mid). The client does that
through the "maximum screen size" preference tied to the graphics preset (Class46.method935). Seen on the phone (log
20261220-234058): Min/Low left an 800x600 window in the middle of a 1450x720 screen. Always use the whole window; this
changes only the size of the game area, not any render quality setting."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "Class46.java"
s = p.read_text()
old = "i_1 = Class393.preferences.maxScreenSize.method12666();"
if s.count(old) != 1:
    raise SystemExit("Class46.method935 maxScreenSize read not found exactly once")
s = s.replace(old, "i_1 = 0;", 1)
p.write_text(s)
