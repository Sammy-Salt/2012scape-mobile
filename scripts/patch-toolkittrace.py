#!/usr/bin/env python3
"""Diagnostic only: print who asks the client to rebuild its renderer (Class231.method3914). Seen in log 20261221-154105:
tapping the map orb was followed by a canvas swap and a full shader reload; this names the caller next time."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "Class231.java"
s = p.read_text()
old = "\tstatic void method3914(int renderType, String loadingText, boolean bool_2) {\n"
if s.count(old) != 1:
    raise SystemExit("Class231.method3914 not found exactly once")
s = s.replace(old, old + "\t\tSystem.out.println(\"[toolkit] renderer rebuild requested, type \" + renderType);\n\t\tnew Throwable(\"[toolkit] caller\").printStackTrace(System.out);\n", 1)
p.write_text(s)
