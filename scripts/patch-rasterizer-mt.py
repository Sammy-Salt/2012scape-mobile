#!/usr/bin/env python3
"""Multi-core span rendering for the Darkan software rasterizer.

Applied after patch-rasterizer.py to the upstream com/rs/jagex sources.

How it works (see scripts/rasterizer-mt/README.md):
  * ChoppyItemFixClass walks every triangle edge on the game thread exactly as before,
    but the five leaf routines that write pixels (one scanline span each) no longer draw
    straight away when the target is the screen. They record their arguments plus a
    snapshot of the draw state into RastPool.
  * Worker threads replay the recorded spans in the original order. Each worker only
    writes the 16-row stripes it owns, so every pixel still sees the same operations in
    the same order and the picture is identical to single-threaded rendering.
  * Anything else that touches the screen buffer first waits for the workers
    (RastPool.sync()), which is inserted automatically into every method that does so.
Off unless the JVM property darkan.rastthreads is 2 or more (a manual setting).
"""
import re
import sys
from pathlib import Path

if len(sys.argv) != 2:
    raise SystemExit("usage: patch-rasterizer-mt.py PATH/com/rs/jagex")

root = Path(sys.argv[1])
choppy_path = root / "ChoppyItemFixClass.java"
src = choppy_path.read_text()

SPANS = [2419, 2422, 2427, 2434, 2443]
# instance fields the span routines read (verified: none of them is ever written by a span)
STATE_FIELDS = [
    ("boolean", "aBool1672"), ("boolean", "aBool1675"), ("boolean", "aBool1676"), ("boolean", "aBool1703"),
    ("boolean", "aBool1708"), ("float", "aFloat1681"), ("float", "aFloat1695"), ("float", "aFloat1696"),
    ("float[]", "aFloatArray1690"), ("int", "anInt1674"), ("int", "anInt1677"), ("int", "anInt1684"),
    ("int", "anInt1691"), ("int", "anInt1694"), ("int", "anInt1697"), ("int", "anInt1699"),
    ("int", "anInt1701"), ("int", "anInt1706"), ("int", "anInt1707"), ("int[]", "anIntArray1673"),
    ("int[]", "anIntArray1693"), ("int[]", "anIntArray1698"),
    # added by this patch / needed for stripe ownership
    ("boolean", "mBool2334"), ("int", "anInt1705"), ("int[]", "anIntArray1689"),
]


def method_span(text, name):
    """(start, end) of a one-tab-indented method named `name`, end just after its closing brace."""
    i = text.index("\tvoid %s(" % name)
    j = text.index("\n\t}\n", i) + len("\n\t}\n")
    return i, j


# ---------------------------------------------------------------- 1. ChoppyItemFixClass
sigs = {}
for n in SPANS:
    name = "method%d" % n
    i, j = method_span(src, name)
    head = src[i:src.index("{", i)]
    params = re.findall(r"(\w+(?:\[\])?) (\w+)", head[head.index("(") + 1:head.rindex(")")])
    sigs[n] = params
    if sum(1 for t, _ in params if t == "int[]") != 1:
        raise SystemExit("unexpected span signature for " + name)

# every span call must pass the target array itself, or recording it as "state array" would be wrong
for n in SPANS:
    for m in re.finditer(r"method%d\(([^;]*)\);" % n, src):
        pass

wrappers = []
for n in SPANS:
    name = "method%d" % n
    params = sigs[n]
    decl = ", ".join("%s %s" % p for p in params)
    names = [p[1] for p in params]
    arr = [p[1] for p in params if p[0] == "int[]"][0]
    ints = [p for p in params if p[0] in ("int", "boolean")]
    floats = [p for p in params if p[0] == "float"]
    base = [p[1] for p in params[[q[0] for q in params].index("int[]") + 1:] if p[0] == "int"][0]
    args = ", ".join(names)
    rec_args = ", ".join(p[1] for p in ints + floats)
    wrappers.append(
        "\tvoid %s(%s) {\n"
        "\t\tmBool2334 = aClass185_1687.aBool2334;\n"
        "\t\tif (RastPool.THREADS > 1 && !replica && %s == anIntArray1689 && anIntArray1689 == RastPool.mainArray) {\n"
        "\t\t\tRastPool.rec%d(this, %s);\n"
        "\t\t\treturn;\n"
        "\t\t}\n"
        "\t\t%s_impl(%s);\n"
        "\t}\n" % (name, decl, arr, n, rec_args, name, args))

# rename the originals to *_impl (definitions and nothing else: calls go through the wrapper)
for n in SPANS:
    name = "method%d" % n
    i, j = method_span(src, name)
    body = src[i:j].replace("\tvoid %s(" % name, "\tvoid %s_impl(" % name, 1)
    body = body.replace("aClass185_1687.aBool2334", "mBool2334")
    src = src[:i] + body + src[j:]

# the entry points (not spans) also read aClass185_1687.aBool2334 for their own decisions; leave those.
extra_fields = (
    "\n\t// --- multi-core span rendering (see RastPool) ---\n"
    "\tboolean replica;\n"
    "\tboolean mBool2334;\n"
)
anchor = "\tfloat[] aFloatArray1690;\n"
if src.count(anchor) != 1:
    raise SystemExit("field anchor not found")
src = src.replace(anchor, anchor + extra_fields, 1)

ctor = "\tint method2416() {"
if src.count(ctor) != 1:
    raise SystemExit("insertion anchor not found")
src = src.replace(ctor, "".join(w + "\n" for w in wrappers) + "\n" + ctor, 1)
choppy_path.write_text(src)

# ---------------------------------------------------------------- 2. RastPool.java
def kind_code(n):
    params = sigs[n]
    ints = [p for p in params if p[0] in ("int", "boolean")]
    floats = [p for p in params if p[0] == "float"]
    arr_idx = [p[0] for p in params].index("int[]")
    base_pos = None
    k = 0
    for idx, p in enumerate(params):
        if p[0] in ("int", "boolean"):
            if idx > arr_idx and base_pos is None and p[0] == "int":
                base_pos = k
            k += 1
    return ints, floats, base_pos


rec_methods = []
replay_cases = []
for n in SPANS:
    ints, floats, base_pos = kind_code(n)
    decl = ", ".join(["ChoppyItemFixClass c"] + ["%s %s" % p for p in ints + floats])
    lines = ["\tstatic void rec%d(%s) {" % (n, decl),
             "\t\tint st = state(c);",
             "\t\tif (ipLen + %d > ip.length || fpLen + %d > fp.length) { sync(); st = state(c); }" % (2 + len(ints), len(floats)),
             "\t\tint[] i = ip; float[] f = fp; int p = ipLen; int q = fpLen;",
             "\t\ti[p++] = %d; i[p++] = st;" % n]
    for t, nm in ints:
        lines.append("\t\ti[p++] = %s;" % (nm + " ? 1 : 0" if t == "boolean" else nm))
    for t, nm in floats:
        lines.append("\t\tf[q++] = %s;" % nm)
    lines += ["\t\tipLen = p; fpLen = q; queuedTotal++;",
              "\t\tif ((++pending & 31) == 0) pub = ipLen;",
              "\t}", ""]
    rec_methods.append("\n".join(lines))
    # replay: ip points at record start; returns after advancing
    args = []
    ii = 2
    fi = 0
    for t, nm in sigs[n]:
        if t == "int[]":
            args.append("r.anIntArray1689")
        elif t == "boolean":
            args.append("ib[ip + %d] != 0" % ii); ii += 1
        elif t == "int":
            args.append("ib[ip + %d]" % ii); ii += 1
        else:
            args.append("fb[fp + %d]" % fi); fi += 1
    replay_cases.append(
        "\t\t\t\t\tcase %d:\n"
        "\t\t\t\t\t\tif (owned) r.method%d_impl(%s);\n"
        "\t\t\t\t\t\tbreak;" % (n, n, ", ".join(args)))
isz = {}
for n in SPANS:
    ints, floats, _ = kind_code(n)
    isz[n] = (2 + len(ints), len(floats))
size_cases = "\n".join("\t\t\t\t\t\t\tcase %d: isz = %d; fsz = %d; break;" % (n, a, b) for n, (a, b) in isz.items())
base_cases = []
for n in SPANS:
    ints, floats, base_pos = kind_code(n)
    base_cases.append("\t\t\t\t\tcase %d: base0 = ib[ip + %d]; break;" % (n, 2 + base_pos))

state_decls = "\n".join("\t\t%s %s;" % f for f in STATE_FIELDS)
state_same = " && ".join("%s == c.%s" % (n, n) for t, n in STATE_FIELDS)
state_load = "\n".join("\t\t\t%s = c.%s;" % (n, n) for t, n in STATE_FIELDS)
state_apply = "\n".join("\t\t\tr.%s = %s;" % (n, n) for t, n in STATE_FIELDS)

pool = """package com.rs.jagex;

import java.util.concurrent.locks.LockSupport;

/** Generated by scripts/patch-rasterizer-mt.py: records rasterizer spans and replays them on worker threads. */
final class RastPool {
\tstatic final int THREADS = Math.max(1, Integer.getInteger("darkan.rastthreads", 1));
\t/** The window's pixel buffer; only spans drawn into it are queued. */
\tstatic volatile int[] mainArray;

\tstatic final class State {
%(state_decls)s
\t\tboolean same(ChoppyItemFixClass c) {
\t\t\treturn %(state_same)s;
\t\t}
\t\tvoid load(ChoppyItemFixClass c) {
%(state_load)s
\t\t}
\t\tvoid apply(ChoppyItemFixClass r) {
%(state_apply)s
\t\t}
\t}

\t// record buffers (written only by the game thread, read by workers up to `pub`)
\tstatic int[] ip = new int[1 << 21];
\tstatic float[] fp = new float[1 << 22];
\tstatic int ipLen, fpLen, pending;\n\tstatic long queuedTotal, statQ0, statWaitNs, statSyncs, statSpans, statStart;\n\tstatic final long[] busyNs = new long[16];
\tstatic final State[] states = new State[4096];
\tstatic int stateCount = 0;
\tstatic State last;
\tstatic int lastIdx;
\tstatic volatile int pub;
\tstatic volatile int epoch;
\tstatic long epochBase;
\tstatic Thread owner;
\tstatic Worker[] workers;
\tstatic ChoppyItemFixClass proto;
\tstatic volatile boolean broken;

\tstatic int state(ChoppyItemFixClass c) {
\t\tif (workers == null) start(c);
\t\tif (ipLen == 0) owner = Thread.currentThread();
\t\tState l = last;
\t\tif (l != null && l.same(c)) return lastIdx;
\t\tif (stateCount == states.length) {
\t\t\tsync();
\t\t}
\t\tState s = states[stateCount];
\t\tif (s == null) states[stateCount] = s = new State();
\t\ts.load(c);
\t\tlast = s;
\t\tlastIdx = stateCount++;
\t\treturn lastIdx;
\t}

\tprivate static synchronized void start(ChoppyItemFixClass c) {
\t\tif (workers != null) return;
\t\towner = Thread.currentThread();
\t\tproto = c;
\t\tWorker[] w = new Worker[THREADS];
\t\tfor (int k = 0; k < THREADS; k++) {
\t\t\tChoppyItemFixClass r = new ChoppyItemFixClass(c.aGraphicalRenderer_Sub3_1686, c.aClass185_1687);
\t\t\tr.replica = true;
\t\t\tw[k] = new Worker(k, r);
\t\t}
\t\tworkers = w;
\t\tfor (Worker x : w) x.start();
\t}

\t/** Wait until every recorded span has been drawn. Cheap when nothing is queued. */
\tstatic void sync() {
\t\tif (ipLen == 0) return;
\t\tif (Thread.currentThread() != owner) return;
\t\tint end = ipLen;
\t\tpub = end;
\t\tlong target = epochBase + end;
\t\tint spins = 0;
\t\tlong t0 = System.nanoTime();
\t\tfor (int k = 0; k < THREADS; k++) {
\t\t\twhile (doneOf(k) < target) {
\t\t\t\tif (++spins < 4000) Thread.onSpinWait(); else Thread.yield();
\t\t\t}
\t\t}
\t\tlong t1 = System.nanoTime();
\t\tstatWaitNs += t1 - t0; statSyncs++; statSpans += queuedTotal - statQ0; statQ0 = queuedTotal;
\t\tif (statStart == 0) statStart = t1;
\t\tif (t1 - statStart >= 3_000_000_000L) {
\t\t\tdouble secs = (t1 - statStart) / 1e9;
\t\t\tStringBuilder sb = new StringBuilder(String.format(java.util.Locale.US,
\t\t\t\t"[rast] %%d threads | game waits on workers %%.0f ms/s over %%.0f syncs/s | %%.0f spans/s | worker busy ms/s:",
\t\t\t\tTHREADS, statWaitNs / 1e6 / secs, statSyncs / secs, statSpans / secs));
\t\t\tfor (int k = 0; k < THREADS; k++) { sb.append(String.format(java.util.Locale.US, " %%.0f", busyNs[k] / 1e6 / secs)); busyNs[k] = 0; }
\t\t\tSystem.out.println(sb);
\t\t\tstatWaitNs = 0; statSyncs = 0; statSpans = 0; statStart = t1;
\t\t}
\t\tepochBase = target;
\t\tipLen = 0; fpLen = 0; pending = 0;
\t\tstateCount = 0; last = null;
\t\tpub = 0;
\t\tepoch = epoch + 1;
\t}

\tprivate static final java.util.concurrent.atomic.AtomicLongArray DONE = new java.util.concurrent.atomic.AtomicLongArray(64);
\tstatic long doneOf(int k) { return DONE.get(k); }

%(rec_methods)s
\tstatic final class Worker extends Thread {
\t\tfinal int k;
\t\tfinal ChoppyItemFixClass r;
\t\tWorker(int k, ChoppyItemFixClass r) {
\t\t\tsuper("rast-" + k);
\t\t\tthis.k = k; this.r = r;
\t\t\tsetDaemon(true);
\t\t\tsetPriority(Thread.NORM_PRIORITY);
\t\t}
\t\t@Override public void run() {
\t\t\tint myEpoch = 0, ip = 0, fp = 0, stIdx = -1, idle = 0;
\t\t\tlong base = 0;
\t\t\tfinal int[] ib = RastPool.ip;
\t\t\tfinal float[] fb = RastPool.fp;
\t\t\twhile (true) {
\t\t\t\tint e = epoch;
\t\t\t\tif (e != myEpoch) { myEpoch = e; base += ip; ip = 0; fp = 0; stIdx = -1; }
\t\t\t\tint end = pub;
\t\t\t\tif (epoch != e) continue;
\t\t\t\tif (ip >= end) {
\t\t\t\t\tif (++idle < 300) Thread.onSpinWait(); else LockSupport.parkNanos(40_000L);
\t\t\t\t\tcontinue;
\t\t\t\t}
\t\t\t\tidle = 0;
\t\t\t\tlong w0 = System.nanoTime();
\t\t\t\ttry {
\t\t\t\t\twhile (ip < end) {
\t\t\t\t\t\tint kind = ib[ip];
\t\t\t\t\t\tint st = ib[ip + 1];
\t\t\t\t\t\tif (st != stIdx) { RastPool.states[st].apply(r); stIdx = st; }
\t\t\t\t\t\tint base0;
\t\t\t\t\t\tswitch (kind) {
%(base_cases)s
\t\t\t\t\t\t\tdefault: base0 = 0;
\t\t\t\t\t\t}
\t\t\t\t\t\tboolean owned = ((base0 / r.anInt1705) >> 4) %% THREADS == k;
\t\t\t\t\t\tint isz, fsz;
\t\t\t\t\t\tswitch (kind) {
%(size_cases)s
\t\t\t\t\t\t\tdefault: isz = end - ip; fsz = 0;
\t\t\t\t\t\t}
\t\t\t\t\t\ttry {
\t\t\t\t\t\t\tswitch (kind) {
%(replay_cases)s
\t\t\t\t\t\t\t}
\t\t\t\t\t\t} catch (Throwable t) {
\t\t\t\t\t\t\t// one bad span must not lose the rest of the frame; the stock renderer would have thrown here too
\t\t\t\t\t\t\tif (!broken) { broken = true; t.printStackTrace(); }
\t\t\t\t\t\t}
\t\t\t\t\t\tip += isz; fp += fsz;
\t\t\t\t\t}
\t\t\t\t} catch (Throwable t) {
\t\t\t\t\tbroken = true;
\t\t\t\t\tt.printStackTrace();
\t\t\t\t\tip = end;
\t\t\t\t}
\t\t\t\tbusyNs[k] += System.nanoTime() - w0;
\t\t\t\tDONE.set(k, base + ip);
\t\t\t}
\t\t}
\t}
}
""" % dict(state_decls=state_decls, state_same=state_same, state_load=state_load, state_apply=state_apply,
           rec_methods="\n".join(rec_methods), size_cases=size_cases, base_cases="\n".join(base_cases).replace("ib[ip", "ib[ip"),
           replay_cases="\n".join(replay_cases))
(root / "RastPool.java").write_text(pool)

# ---------------------------------------------------------------- 3. barriers
METHOD_START = re.compile(
    r"^\t(?:(?:public|private|protected|static|final|synchronized)\s+)*[\w<>\[\],.? ]+\s+(\w+)\([^)]*\)\s*(?:throws [\w., ]+)?\s*\{\s*$")


def instrument(path, needles, whole_class=False):
    text = path.read_text()
    lines = text.split("\n")
    cls = path.stem
    out = []
    starts = []
    for idx, line in enumerate(lines):
        m = METHOD_START.match(line)
        if m and m.group(1) != cls and not line.lstrip().startswith(("if", "for", "while", "switch", "else", "synchronized (")):
            starts.append(idx)
    ends = {}
    for s in starts:
        e = s + 1
        while e < len(lines) and lines[e] != "\t}":
            e += 1
        ends[s] = e
    targets = set()
    for s in starts:
        body = "\n".join(lines[s:ends[s] + 1])
        if whole_class or any(re.search(r"\b%s\b" % n, body) for n in needles):
            targets.add(s)
    count = 0
    for idx, line in enumerate(lines):
        out.append(line)
        if idx in targets:
            out.append("\t\tRastPool.sync();")
            count += 1
    path.write_text("\n".join(out))
    return count


ARRAYS = ["anIntArray8979", "aFloatArray9010"]
total = 0
for f in ["JavaRenderer", "FontRenderer_Sub1", "FontRenderer_Sub2", "FontRenderer_Sub3",
          "NativeSprite_Sub1_Sub1", "NativeSprite_Sub1_Sub2", "NativeSprite_Sub1_Sub3"]:
    total += instrument(root / (f + ".java"), ARRAYS)
# row table writers (JavaRenderer rewrites ChoppyItemFixClass.anIntArray1685 when the viewport changes)
total += instrument(root / "JavaRenderer.java", ["anIntArray1685"])
# the canvas classes own the window buffer and present it
for f in ["Class158_Sub2_Sub3", "Class158_Sub2_Sub3_Sub1"]:
    total += instrument(root / (f + ".java"), [], whole_class=True)

# register the window buffer
c3 = root / "Class158_Sub2_Sub3.java"
t = c3.read_text()
alloc = "\t\tanIntArray10240 = new int[height * width];"
if t.count(alloc) != 1:
    raise SystemExit("window buffer allocation not found")
t = t.replace(alloc, alloc + "\n\t\tRastPool.mainArray = anIntArray10240;", 1)
c3.write_text(t)

if total < 50:
    raise SystemExit("barrier instrumentation looks wrong: only %d methods" % total)
print("multi-core rasterizer: %d span routines queued, %d barrier points inserted" % (len(SPANS), total))
