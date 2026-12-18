#!/usr/bin/env python3
"""Apply the first pixel-preserving software-rasterizer fast path.

The three mip levels are currently fetched and shaded for every covered pixel,
even when a mip blend weight is exactly zero. This patch skips those texture
address calculations and memory reads for zero-weight levels. The arithmetic
for every non-zero contribution is deliberately unchanged.
"""
from pathlib import Path
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch-rasterizer.py PATH/ChoppyItemFixClass.java")

path = Path(sys.argv[1])
source = path.read_text()
needle = re.compile(
    r"""
    \s*int\ i_46\ =\ \(int\ \(f_44\ \*\ anInt1694\ \*\ aFloat1696\)\)\ \&\ anInt1691;\s*
    int\ i_47\ =\ \(int\ \(f_45\ \*\ anInt1694\ \*\ aFloat1696\)\)\ \&\ anInt1691;\s*
    int\ i_48\ =\ anIntArray1693\[i_46\ \+\ i_47\ \*\ anInt1694\];\s*
    i_46\ =\ \(int\ \(f_44\ \*\ anInt1701\ \*\ aFloat1695\)\)\ \&\ anInt1699;\s*
    i_47\ =\ \(int\ \(f_45\ \*\ anInt1701\ \*\ aFloat1695\)\)\ \&\ anInt1699;\s*
    int\ i_49\ =\ anIntArray1698\[i_46\ \+\ i_47\ \*\ anInt1701\];\s*
    i_46\ =\ \(int\ \(f_44\ \*\ anInt1706\ \*\ aFloat1681\)\)\ \&\ anInt1707;\s*
    i_47\ =\ \(int\ \(f_45\ \*\ anInt1706\ \*\ aFloat1681\)\)\ \&\ anInt1707;\s*
    int\ i_50\ =\ anIntArray1673\[i_46\ \+\ i_47\ \*\ anInt1706\];\s*
    float\ f_51\ =\ 1\.0F\ -\ \(f_25\ \+\ f_27\);
    """,
    re.VERBOSE,
)
replacement = """
                    float f_51 = 1.0F - (f_25 + f_27);
                    int i_48 = 0;
                    if (f_25 != 0.0F) {
                        int i_46 = (int) (f_44 * anInt1694 * aFloat1696) & anInt1691;
                        int i_47 = (int) (f_45 * anInt1694 * aFloat1696) & anInt1691;
                        i_48 = anIntArray1693[i_46 + i_47 * anInt1694];
                    }

                    int i_49 = 0;
                    if (f_27 != 0.0F) {
                        int i_46 = (int) (f_44 * anInt1701 * aFloat1695) & anInt1699;
                        int i_47 = (int) (f_45 * anInt1701 * aFloat1695) & anInt1699;
                        i_49 = anIntArray1698[i_46 + i_47 * anInt1701];
                    }

                    int i_50 = 0;
                    if (f_51 != 0.0F) {
                        int i_46 = (int) (f_44 * anInt1706 * aFloat1681) & anInt1707;
                        int i_47 = (int) (f_45 * anInt1706 * aFloat1681) & anInt1707;
                        i_50 = anIntArray1673[i_46 + i_47 * anInt1706];
                    }
"""
new_source, count = needle.subn(replacement, source, count=1)
if count != 1:
    raise SystemExit(f"expected exactly one mip-sampling block; found {count}; upstream source changed")
path.write_text(new_source)
print("patched ChoppyItemFixClass: skip zero-weight mip texture reads")
