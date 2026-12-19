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
source = source.replace(needle, replacement, 1)

# In method2434, avoid divisions whose results cannot affect the output.
# The depth reciprocal is unnecessary when depth testing is disabled, and
# texture coordinates are unnecessary when the pixel fails the depth test.
scanline_needle = """\
\t\t\t\tfloat f_37 = 1.0F / f_8;
\t\t\t\tfloat f_38 = 1.0F / f_10;
\t\t\t\tif (!bool_1 || f_37 < aFloatArray1690[i_5]) {
\t\t\t\t\tint i_39 = (int) (f_12 * f_38 * anInt1694);"""
scanline_replacement = """\
\t\t\t\t// Skip reciprocals when their results cannot affect this pixel.
\t\t\t\tfloat f_37 = bool_1 ? 1.0F / f_8 : 0.0F;
\t\t\t\tif (!bool_1 || f_37 < aFloatArray1690[i_5]) {
\t\t\t\t\tfloat f_38 = 1.0F / f_10;
\t\t\t\t\tint i_39 = (int) (f_12 * f_38 * anInt1694);"""
scanline_count = source.count(scanline_needle)
if scanline_count != 1:
    raise SystemExit(f"expected one method2434 scanline block, found {scanline_count}; upstream source changed")
source = source.replace(scanline_needle, scanline_replacement, 1)


# method2424 computes ten gradients per triangle edge. Reuse one reciprocal
# per edge instead of issuing ten divisions with the same denominator.
triangle_start = source.index("\tvoid method2424(")
triangle_end = source.index("\n\tvoid method2425(", triangle_start)
triangle = source[triangle_start:triangle_end]

vertex_old = """\
\t\t\tf_161 /= f_131;
\t\t\tf_171 /= f_141;
\t\t\tf_181 /= f_151;
\t\t\tf_191 /= f_131;
\t\t\tf_201 /= f_141;
\t\t\tf_211 /= f_151;"""
vertex_new = """\
\t\t\tfloat f_131_inv = 1.0F / f_131;
\t\t\tfloat f_141_inv = 1.0F / f_141;
\t\t\tfloat f_151_inv = 1.0F / f_151;
\t\t\tf_161 *= f_131_inv;
\t\t\tf_171 *= f_141_inv;
\t\t\tf_181 *= f_151_inv;
\t\t\tf_191 *= f_131_inv;
\t\t\tf_201 *= f_141_inv;
\t\t\tf_211 *= f_151_inv;"""
if triangle.count(vertex_old) != 1:
    raise SystemExit("expected one method2424 vertex normalization block")
triangle = triangle.replace(vertex_old, vertex_new, 1)

for denominator, assignment in [("f_53", "f_53 = f_510 - f_410;"), ("f_63", "f_63 = f_610 - f_510;")]:
    if triangle.count(assignment) != 1:
        raise SystemExit(f"expected one {assignment} in method2424")
    triangle = triangle.replace(assignment, assignment + f"\n\t\t\t\tfloat {denominator}_inv = 1.0F / ({denominator});", 1)
    triangle = triangle.replace(" / " + denominator + ";", " * " + denominator + "_inv;")

third = "float f_73 = f_410 - f_610;"
if triangle.count(third) != 1:
    raise SystemExit("expected one third-edge denominator")
triangle = triangle.replace(third, third + "\n\t\t\t\tfloat f_73_inv = 1.0F / (f_73);", 1)
triangle = triangle.replace(" / f_73;", " * f_73_inv;")

if triangle.count("_inv") < 3:
    raise SystemExit("triangle reciprocal optimization did not apply")

# Keep the destination row as an integer throughout each scanline run.
# Use exact source anchors rather than a broad whitespace regex: this upstream
# file is decompiled Java with stable tab indentation.
for edge in ("f_510", "f_610"):
    old = f"for (f_410 = anIntArray1685[(int) f_410]; --{edge} >= 0.0F; f_410 += anInt1705) {{"
    new = (
        "int i_scanline = anIntArray1685[(int) f_410];\n"
        "\t\t\t\t\t\tf_410 = i_scanline;\n"
        f"\t\t\t\t\t\tfor (; --{edge} >= 0.0F; f_410 += anInt1705, i_scanline += anInt1705) {{"
    )
    if triangle.count(old) != 2:
        raise SystemExit(f"expected two {edge} scanline loops, found {triangle.count(old)}")
    triangle = triangle.replace(old, new)

old_call = ", (int) f_410,"
if triangle.count(old_call) != 8:
    raise SystemExit(f"expected eight scanline destination casts, found {triangle.count(old_call)}")
triangle = triangle.replace(old_call, ", i_scanline,")

old_increment = "\t\t\t\t\t\t\tf_410 += anInt1705;"
new_increment = (
    old_increment + "\n"
    + old_increment[:-len("f_410 += anInt1705;")] + "i_scanline += anInt1705;"
)
if triangle.count(old_increment) != 4:
    raise SystemExit(f"expected four while-loop row increments, found {triangle.count(old_increment)}")
triangle = triangle.replace(old_increment, new_increment)

source = source[:triangle_start] + triangle + source[triangle_end:]

path.write_text(source)
print("patched ChoppyItemFixClass: skip mip reads, scanline reciprocals, triangle gradient divisions, and integer scanline row indexing")
