#!/usr/bin/env python3
"""Optional: skip the client's "CPU usage" sleep in its main loop (client.java, after Class383.method6511()).
The client sleeps 15/10/5/2 ms every frame when its CPU-usage preference is 0/1/2/3 (4 = no sleep). Measured on the
phone (log 20261220-073239): the game thread is in that sleep ~35% of its time (client.method11620:1861 = sleep(10)).
Only active with -Ddarkan.nosleep=true (manual setting); drawing/logic are untouched."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "client.java"
s = p.read_text()
old = "width = Class393.preferences.cpu.getValue();"
if s.count(old) != 1:
    raise SystemExit("client.java: CPU usage preference read not found exactly once")
s = s.replace(old, 'width = Boolean.getBoolean("darkan.nosleep") ? 4 : Class393.preferences.cpu.getValue();', 1)
p.write_text(s)
