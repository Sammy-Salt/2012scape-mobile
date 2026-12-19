#!/usr/bin/env python3
"""Lets the client's own OpenGL renderer (JAGGLRenderer) run on Android when -Ddarkan.gpu=true.

 * LibraryLoader.getLoader() returns a loader that maps the client's "jaggl"/"jaclib" native libraries to the
   launcher's libjaggl.so (-Ddarkan.gpulib=<path>); the real loader needs the original desktop cache index.
 * GraphicsToolkitPreference picks toolkit 5 (JAGGL) instead of the Android/safe-mode renderer.
 * The renderer start-up failure (which silently falls back to the software renderer) is now printed.
Nothing changes unless darkan.gpu is set."""
import re, sys
from pathlib import Path

root = Path(sys.argv[1])

# 1. library loader
p = root / "LibraryLoader.java"
s = p.read_text()
old = "\tstatic LibraryLoader getLoader() {\n"
if s.count(old) != 1:
    raise SystemExit("LibraryLoader.getLoader not found")
s = s.replace(old, old + "\t\tif (Boolean.getBoolean(\"darkan.gpu\"))\n\t\t\treturn GpuLibraryLoader.INSTANCE;\n", 1)
p.write_text(s)

(root / "GpuLibraryLoader.java").write_text('''package com.rs.jagex;

/** Maps the client's native GL helper libraries onto the launcher's libjaggl.so. */
final class GpuLibraryLoader implements LibraryLoader {
	static final GpuLibraryLoader INSTANCE = new GpuLibraryLoader();
	private boolean loaded, failed;

	private static boolean ours(String n) {
		return "jaggl".equals(n) || "jaclib".equals(n);
	}

	@Override
	public boolean containsLibrary(String name) {
		return ours(name);
	}

	@Override
	public boolean hasDxLibrary() {
		return false;
	}

	@Override
	public synchronized boolean loadLibrary(String name) {
		if (!ours(name))
			return false;
		if (loaded)
			return true;
		if (failed)
			return false;
		try {
			System.load(System.getProperty("darkan.gpulib"));
			loaded = true;
			System.out.println("[gpu] native GL bridge loaded");
		} catch (Throwable t) {
			failed = true;
			System.out.println("[gpu] cannot load native GL bridge: " + t);
		}
		return loaded;
	}

	@Override
	public boolean unload() {
		return true;
	}
}
''')

# 2. toolkit preference
p = root / "GraphicsToolkitPreference.java"
s = p.read_text()
n = s.count('Boolean.getBoolean("darkan.android")')
if n < 5:
    raise SystemExit("unexpected GraphicsToolkitPreference")
s = s.replace('Boolean.getBoolean("darkan.android")', 'android()')
helper = ('\tstatic boolean gpu() {\n\t\treturn Boolean.getBoolean("darkan.gpu");\n\t}\n\n'
          '\tstatic boolean android() {\n\t\treturn Boolean.getBoolean("darkan.android") && !gpu();\n\t}\n\n')
anchor = "\tpublic GraphicsToolkitPreference(GamePreferences class282_sub54_1) {"
s = s.replace(anchor, helper + anchor, 1)
# valid values in GPU mode: 0 (software, used as the fallback) or 5 (client's OpenGL renderer)
s = s.replace("\tpublic int checkValid(int i_1) {\n", "\tpublic int checkValid(int i_1) {\n\t\tif (gpu())\n\t\t\treturn i_1 == 0 ? 0 : 5;\n", 1)
s = s.replace("\tint getDefaultValue() {\n\t\taBool7914 = true;\n", "\tint getDefaultValue() {\n\t\taBool7914 = true;\n\t\tif (gpu())\n\t\t\treturn 5;\n", 1)
s = s.replace("\t\tif (value < 0 || value > 5)\n\t\t\tvalue = getDefaultValue();\n",
              "\t\tif (value < 0 || value > 5)\n\t\t\tvalue = getDefaultValue();\n\t\tif (gpu() && value != 0 && value != 5)\n\t\t\tvalue = 5;\n\t\tif (gpu() && value == 0 && !Boolean.getBoolean(\"darkan.gpu.keepsoftware\"))\n\t\t\tvalue = 5;\n", 1)
s = s.replace("\t\tvalue = android() ? 0 : i_1 * -754033619 * -859024475;", "\t\tvalue = android() ? 0 : (gpu() ? (i_1 == 0 ? 0 : 5) : i_1 * -754033619 * -859024475);", 1)
s = s.replace("\t\taBool7914 = true;\n\t\treturn android() ? 0 : 2;", "\t\taBool7914 = true;\n\t\treturn android() ? 0 : (gpu() ? 5 : 2);")
s = s.replace("\t\tvalue = android() ? 0 : i_1;", "\t\tvalue = android() ? 0 : (gpu() ? (i_1 == 0 ? 0 : 5) : i_1);", 1)
p.write_text(s)

# 3. show why the hardware renderer failed
p = root / "Node_Sub17_Sub1.java"
s = p.read_text()
old = "\t\t\t\t} catch (Throwable throwable_14) {\n\t\t\t\t\tint i_9 = Class393"
if s.count(old) != 1:
    raise SystemExit("renderer fallback catch not found")
s = s.replace(old, "\t\t\t\t} catch (Throwable throwable_14) {\n\t\t\t\t\tSystem.out.println(\"[gpu] renderer \" + renderType + \" failed, falling back\");\n\t\t\t\t\tthrowable_14.printStackTrace(System.out);\n\t\t\t\t\tint i_9 = Class393", 1)
p.write_text(s)
# 4. offline mode forces the software renderer (safe mode); not when the GPU setting is on
p = root / "IndexLoaders.java"
s = p.read_text()
old = 'client.aBool7465 = Boolean.getBoolean("darkan.singlePlayer") || Class393.preferences.safeMode.getValue() == 1;'
if s.count(old) != 1:
    raise SystemExit("safe mode switch not found")
s = s.replace(old, 'client.aBool7465 = !Boolean.getBoolean("darkan.gpu") && (Boolean.getBoolean("darkan.singlePlayer") || Class393.preferences.safeMode.getValue() == 1);')
p.write_text(s)
print("gpu patch applied")
