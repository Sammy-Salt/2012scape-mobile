#!/usr/bin/env python3
"""Apply a zero-weight mip-level fast path to ChoppyItemFixClass."""
from pathlib import Path
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch-rasterizer.py PATH/ChoppyItemFixClass.java")

path = Path(sys.argv[1])
source = path.read_text()
needle = """\
\t\t\t\t\tint i_46 = (int) (f_44 * anInt1694 * aFloat1696) & anInt1691;
\t\t\t\t\tint i_47 = (int) (f_45 * anInt1694 * aFloat1696) & anInt1691;
\t\t\t\t\tint i_48 = anIntArray1693[i_46 + i_47 * anInt1694];
\t\t\t\t\ti_46 = (int) (f_44 * anInt1701 * aFloat1695) & anInt1699;
\t\t\t\t\ti_47 = (int) (f_45 * anInt1701 * aFloat1695) & anInt1699;
\t\t\t\t\tint i_49 = anIntArray1698[i_46 + i_47 * anInt1701];
\t\t\t\t\ti_46 = (int) (f_44 * anInt1706 * aFloat1681) & anInt1707;
\t\t\t\t\ti_47 = (int) (f_45 * anInt1706 * aFloat1681) & anInt1707;
\t\t\t\t\tint i_50 = anIntArray1673[i_46 + i_47 * anInt1706];
\t\t\t\t\tfloat f_51 = 1.0F - (f_25 + f_27);"""
replacement = """\
\t\t\t\t\tfloat f_51 = 1.0F - (f_25 + f_27);
\t\t\t\t\tint i_48 = 0;
\t\t\t\t\tif (f_25 != 0.0F) {
\t\t\t\t\t\tint i_46 = (int) (f_44 * anInt1694 * aFloat1696) & anInt1691;
\t\t\t\t\t\tint i_47 = (int) (f_45 * anInt1694 * aFloat1696) & anInt1691;
\t\t\t\t\t\ti_48 = anIntArray1693[i_46 + i_47 * anInt1694];
\t\t\t\t\t}

\t\t\t\t\tint i_49 = 0;
\t\t\t\t\tif (f_27 != 0.0F) {
\t\t\t\t\t\tint i_46 = (int) (f_44 * anInt1701 * aFloat1695) & anInt1699;
\t\t\t\t\t\tint i_47 = (int) (f_45 * anInt1701 * aFloat1695) & anInt1699;
\t\t\t\t\t\ti_49 = anIntArray1698[i_46 + i_47 * anInt1701];
\t\t\t\t\t}

\t\t\t\t\tint i_50 = 0;
\t\t\t\t\tif (f_51 != 0.0F) {
\t\t\t\t\t\tint i_46 = (int) (f_44 * anInt1706 * aFloat1681) & anInt1707;
\t\t\t\t\t\tint i_47 = (int) (f_45 * anInt1706 * aFloat1681) & anInt1707;
\t\t\t\t\t\ti_50 = anIntArray1673[i_46 + i_47 * anInt1706];
\t\t\t\t\t}"""
count = source.count(needle)
if count != 1:
    raise SystemExit(f"expected one mip sampling block, found {count}; upstream source changed")
path.write_text(source.replace(needle, replacement, 1))
print("patched ChoppyItemFixClass: skip zero-weight mip texture reads")
