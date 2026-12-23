#!/usr/bin/env python3
"""Offline client: talking to Major Nigel Corothers (Burthorpe) starts a cutscene and the game crashed.
Log 20261223-155156 (MEASURED): "Jagex Error: ArrayIndexOutOfBounds Index -1 out of bounds for length 1024" at
Class250.method4298:197 (hint arrow on an NPC while drawing the cutscene's entities). In a cutscene the loop index runs over
CUTSCENE_ENTITIES, so `i_10 - i_7` (index into NPC_UPDATE_INDICES) can be negative. The game then shows an invisible
error dialog and hangs. The lookup is bounds-checked here. UNTESTED on device."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "Class250.java"
s = p.read_text()
old = "client.NPC_UPDATE_INDICES[i_10 - i_7] == class180_121.targetIndex"
if s.count(old) != 1:
    raise SystemExit("hint arrow NPC lookup expected once in Class250, found %d" % s.count(old))
new = "i_10 - i_7 >= 0 && i_10 - i_7 < client.NPC_UPDATE_INDICES.length && client.NPC_UPDATE_INDICES[i_10 - i_7] == class180_121.targetIndex"
p.write_text(s.replace(old, new))
