#!/usr/bin/env python3
"""Exact speed-up: remember the last texture nodes looked up by JavaRenderer.method14359.

The stock lookup takes a lock and walks the LRU hash for every textured triangle (about 15% of the
game thread in profiles). The memo is a 256-slot table of the same Node_Sub27 objects; it is emptied
whenever the real cache can drop or replace entries, so it can never hand back a texture the real
cache would not. The returned pixel array and the 'used this frame' mark are identical."""
import re, sys
from pathlib import Path

p = Path(sys.argv[1]) / "JavaRenderer.java"
s = p.read_text()

field_anchor = "\tLRUCache cachedTextures;\n"
if s.count(field_anchor) != 1:
    raise SystemExit("cachedTextures field not found")
s = s.replace(field_anchor, field_anchor + "\tfinal Node_Sub27[] texMemo = new Node_Sub27[256];\n", 1)

old = """\tint[] method14359(int textureId) {
\t\tNode_Sub27 class282_sub27;
\t\tsynchronized (cachedTextures) {"""
new = """\tint[] method14359(int textureId) {
\t\tNode_Sub27 class282_sub27 = texMemo[textureId & 255];
\t\tif (class282_sub27 != null && class282_sub27.anInt7695 == textureId) {
\t\t\tclass282_sub27.aBool7693 = true;
\t\t\treturn class282_sub27.anIntArray7694;
\t\t}
\t\tsynchronized (cachedTextures) {"""
if s.count(old) != 1:
    raise SystemExit("method14359 header not found")
s = s.replace(old, new, 1)

old = "\t\t\t\tcachedTextures.put(class282_sub27, textureId | -9223372036854775808L);\n\t\t\t}\n\t\t}\n"
new = ("\t\t\t\tcachedTextures.put(class282_sub27, textureId | -9223372036854775808L);\n"
       "\t\t\t\tjava.util.Arrays.fill(texMemo, null);\n"
       "\t\t\t}\n\t\t\ttexMemo[textureId & 255] = class282_sub27;\n\t\t}\n")
if s.count(old) != 1:
    raise SystemExit("method14359 put block not found")
s = s.replace(old, new, 1)

n1 = s.count("cachedTextures.method3858(5);")
n2 = s.count("cachedTextures.method3859();")
if n1 < 1 or n2 < 1:
    raise SystemExit("cache maintenance calls not found")
s = s.replace("cachedTextures.method3858(5);", "cachedTextures.method3858(5); java.util.Arrays.fill(texMemo, null);")
s = s.replace("cachedTextures.method3859();", "cachedTextures.method3859(); java.util.Arrays.fill(texMemo, null);")
p.write_text(s)
print("texture memo applied (%d aging sites, %d clear sites)" % (n1, n2))
