#!/usr/bin/env python3
"""Make a Single RS 2012 desktop jar run on Java 17.

The desktop release is built for Java 19-24. This rewrites every class file
down to Java 17 (major version 61) and patches the few Java 21 APIs the game's
own code touches, after checking that nothing else it calls is missing from
Java 17 (see scripts/README-singleplayer.md).

  * Executors.newVirtualThreadPerTaskExecutor() -> Executors.newCachedThreadPool()
    (same descriptor, so renaming the method reference is enough)
  * java.lang.MatchException (Java 21) -> rs.compat.MatchException, a stand-in
    class that is added to the jar with --add
  * any further OLD=NEW string constants given with --swap

Usage: downgrade_jar.py IN.jar OUT.jar [--swap OLD=NEW]... [--add FILE=ENTRY]...
"""
import struct
import sys
import zipfile

TARGET_MAJOR = 61
SWAPS = {
    b"newVirtualThreadPerTaskExecutor": b"newCachedThreadPool",
    b"java/lang/MatchException": b"rs/compat/MatchException",
}
SIZES = {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5,
         15: 4, 16: 3, 17: 5, 18: 5, 19: 3, 20: 3}


def patch_class(data):
    """Returns (new_bytes, version_lowered, constants_swapped)."""
    lowered = False
    if struct.unpack(">H", data[6:8])[0] > TARGET_MAJOR:
        data = data[:6] + struct.pack(">H", TARGET_MAJOR) + data[8:]
        lowered = True
    if not any(key in data for key in SWAPS):
        return data, lowered, 0
    count = struct.unpack(">H", data[8:10])[0]
    pos, i, swapped = 10, 1, 0
    out = bytearray(data[:10])
    while i < count:
        tag = data[pos]
        if tag == 1:  # Utf8: the only entry whose length may change
            n = struct.unpack(">H", data[pos + 1:pos + 3])[0]
            text = data[pos + 3:pos + 3 + n]
            if text in SWAPS:
                new = SWAPS[text]
                out += b"\x01" + struct.pack(">H", len(new)) + new
                swapped += 1
            else:
                out += data[pos:pos + 3 + n]
            pos += 3 + n
        else:
            size = SIZES[tag]
            out += data[pos:pos + size]
            pos += size
            if tag in (5, 6):  # long/double take two constant-pool slots
                i += 1
        i += 1
    out += data[pos:]
    return bytes(out), True, swapped


def main(argv):
    positional, adds = [], []
    args = iter(argv)
    for arg in args:
        if arg == "--swap":
            old, new = next(args).split("=", 1)
            SWAPS[old.encode()] = new.encode()
        elif arg == "--add":
            adds.append(next(args).split("=", 1))
        else:
            positional.append(arg)
    src, dst = positional
    lowered = swapped_total = 0
    with zipfile.ZipFile(src) as zin, \
            zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as zout:
        for item in zin.infolist():
            name = item.filename
            # A modified jar can no longer match its signature.
            if name.startswith("META-INF/") and name.upper().endswith((".SF", ".RSA", ".DSA", ".EC")):
                continue
            data = zin.read(name)
            if name.endswith(".class") and not name.startswith("META-INF/versions/"):
                data, changed, swapped = patch_class(data)
                lowered += changed
                swapped_total += swapped
            info = zipfile.ZipInfo(name, item.date_time)
            info.compress_type = zipfile.ZIP_STORED if item.is_dir() else zipfile.ZIP_DEFLATED
            info.external_attr = item.external_attr
            zout.writestr(info, data)
        for path, entry in adds:
            with open(path, "rb") as f:
                zout.writestr(entry, f.read())
    print(f"{src.rsplit('/', 1)[-1]}: {lowered} classes lowered to Java 17, "
          f"{swapped_total} constants swapped, {len(adds)} files added")


if __name__ == "__main__":
    main(sys.argv[1:])
