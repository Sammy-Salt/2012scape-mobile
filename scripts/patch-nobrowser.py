#!/usr/bin/env python3
"""Offline client: opening a web page (skill guide "More info", links) ended in Loader.showError -> a Swing
JOptionPane that is invisible on the phone and blocks the game thread forever.
Log 20261223-022922 (MEASURED): game thread parked in JOptionPane.showMessageDialog <- Loader.showError <-
Class186.method3082 <- ... <- CS2Interpreter. Here the message is only printed. UNTESTED on device."""
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "Class186.java"
s = p.read_text()
old = "SubInterface.suppliedApplet.showError(string_0);"
if s.count(old) != 2:
    raise SystemExit("showError call expected twice in Class186, found %d" % s.count(old))
s = s.replace(old, 'System.out.println("[web] link not opened (no browser in offline play): " + string_0);')
p.write_text(s)
