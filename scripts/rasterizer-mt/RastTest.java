package com.rs.jagex;

import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.Random;

/**
 * Pixel-exactness check for the multi-core rasterizer.
 * Run twice with the same seed, -Ddarkan.rastthreads=1 (reference) and =N, and compare the printed digests.
 * Draws random triangles of every kind through the real ChoppyItemFixClass entry points, with random state
 * changes and barrier points in between, then hashes the colour and depth buffers after every frame.
 */
public class RastTest {
	static final int W = 800, H = 540;

	static class TestRenderer extends JavaRenderer {
		TestRenderer() { super((ImageLoader) null); }
		int[][] tex = new int[64][];
		@Override boolean isHalfSize(int id) { return (id & 1) == 0; }
		@Override int[] method14359(int id) {
			if (id < 0 || id % 7 == 3) return null;
			int k = id & 63;
			if (tex[k] == null) {
				Random r = new Random(k * 31L + 5);
				int n = isHalfSize(id) ? 64 : size;
				int[] t = new int[n * n];
				for (int i = 0; i < t.length; i++) {
					int a = (k % 3 == 0) ? (r.nextInt(4) == 0 ? 0 : (r.nextInt(3) == 0 ? r.nextInt(256) : 255)) : 255;
					t[i] = a << 24 | r.nextInt(1 << 24);
				}
				tex[k] = t;
			}
			// the same texture id must always be the same size
			return tex[k].length == (isHalfSize(id) ? 4096 : size * size) ? tex[k] : (tex[k] = new int[isHalfSize(id) ? 4096 : size * size]);
		}
		@Override int method14361(int id) { return id % 3; }
		@Override int method14362(int id) { return id * 977 & 0xffff; }
		@Override boolean method14403(int id) { return (id & 2) != 0; }
		@Override public void method8429(int a, int b, int c, int d, int col) { }
	}

	static sun.misc.Unsafe unsafe() throws Exception {
		Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		return (sun.misc.Unsafe) f.get(null);
	}

	public static void main(String[] a) throws Exception {
		long seed = Long.parseLong(a[0]);
		int frames = Integer.parseInt(a[1]);
		int perFrame = Integer.parseInt(a[2]);
		sun.misc.Unsafe u = unsafe();
		TestRenderer ren = (TestRenderer) u.allocateInstance(TestRenderer.class);
		ren.tex = new int[64][];
		ren.size = 128;
		ren.width = W;
		ren.height = H;
		ren.anIntArray8979 = new int[W * H];
		ren.aFloatArray9010 = new float[W * H];
		Class185 c185 = (Class185) u.allocateInstance(Class185.class);
		c185.aBool2334 = true;
		c185.anInt2307 = 0x203040;
		ChoppyItemFixClass c = new ChoppyItemFixClass(ren, c185);
		for (int y = 0; y < c.anIntArray1685.length; y++) c.anIntArray1685[y] = y * W;
		Class335.anIntArray3916 = new int[65536];
		Random cr = new Random(99);
		for (int i = 0; i < 65536; i++) Class335.anIntArray3916[i] = cr.nextInt(1 << 24);
		RastPool.mainArray = ren.anIntArray8979;

		Random r = new Random(seed);
		MessageDigest md = MessageDigest.getInstance("SHA-1");
		int bad = 0;
		for (int fr = 0; fr < frames; fr++) {
			java.util.Arrays.fill(ren.anIntArray8979, 0xff101010);
			java.util.Arrays.fill(ren.aFloatArray9010, Float.MAX_VALUE);
			for (int n = 0; n < perFrame; n++) {
				// random draw state, as other code would set it between triangles
				c.aBool1708 = true;
				c.anInt1684 = c.aBool1708 ? (r.nextInt(4) == 0 ? W - r.nextInt(200) : W) : W;
				c.anInt1705 = W; c.anInt1700 = H - r.nextInt(3) * 30;
				c.anInt1674 = r.nextInt(256);
				c.aBool1675 = r.nextBoolean();
				c.aBool1676 = r.nextBoolean();
				c.aBool1672 = r.nextBoolean();
				c.aBool1703 = r.nextBoolean();
				c.anInt1677 = r.nextInt(1 << 24);
				c.anInt1688 = c.anInt1692 = c.anInt1704 = -1; // force texture rebinding like a texture change
				c.aBool1671 = r.nextInt(5) == 0;
				float[] y = new float[3], x = new float[3], z = new float[3], w = new float[3];
				int cx = r.nextInt(W + 100) - 50, cy = r.nextInt(H + 100) - 50, sz = 5 + r.nextInt(r.nextInt(8) == 0 ? 400 : 60);
				for (int i = 0; i < 3; i++) {
					x[i] = cx + r.nextInt(2 * sz) - sz;
					y[i] = cy + r.nextInt(2 * sz) - sz;
					z[i] = 1 + r.nextFloat() * 90;
					w[i] = 1 + r.nextFloat() * 40;
				}
				boolean d1 = r.nextInt(4) != 0, b2 = r.nextBoolean(), b3 = r.nextBoolean();
				int tid = r.nextInt(40), tid2 = r.nextInt(40), tid3 = r.nextInt(40);
				int col = r.nextInt() | (r.nextInt(3) == 0 ? 0 : 0xff000000);
				int kind = r.nextInt(5);
				try {
					switch (kind) {
					case 0:
						c.method2424(d1, b2, b3, y[0], y[1], y[2], x[0], x[1], x[2], z[0], z[1], z[2], w[0], w[1], w[2],
								r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(),
								col, col ^ 0x112233, col ^ 0x332211, r.nextInt(1 << 24), r.nextFloat() * 255, r.nextFloat() * 255, r.nextFloat() * 255, tid);
						break;
					case 1:
						c.method2425(d1, b2, b3, y[0], y[1], y[2], x[0], x[1], x[2], z[0], z[1], z[2],
								r.nextInt(1 << 24), r.nextInt(1 << 24), r.nextInt(1 << 24));
						break;
					case 2:
						c.method2428(d1, b2, b3, y[0], y[1], y[2], x[0], x[1], x[2], z[0], z[1], z[2], col);
						break;
					case 3:
						c.method2426(d1, b2, b3, y[0], y[1], y[2], x[0], x[1], x[2], z[0], z[1], z[2],
								r.nextInt(65536), r.nextInt(65536), r.nextInt(65536));
						break;
					default:
						c.method2421(y[0], y[1], y[2], x[0], x[1], x[2], z[0], z[1], z[2], w[0], w[1], w[2],
								r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat(),
								col, col ^ 0x112233, col ^ 0x332211, r.nextInt(1 << 24), r.nextFloat() * 255, r.nextFloat() * 255, r.nextFloat() * 255,
								tid, r.nextFloat(), tid2, r.nextFloat(), tid3, r.nextFloat());
					}
				} catch (Throwable t) {
					bad++; if (System.getProperty("dbg") != null) t.printStackTrace();
					RastPool.sync();
				}
				// the rest of the game (sprites, text, clears...) touching the screen between triangles
				if (r.nextInt(150) == 0) {
					RastPool.sync();
					int p = r.nextInt(W * H);
					ren.anIntArray8979[p] ^= 0x00ffffff;
				}
			}
			RastPool.sync(); // the presenter barrier
			md.reset();
			for (int p = 0; p < W * H; p += 7) {
				int v = ren.anIntArray8979[p];
				md.update((byte) v); md.update((byte) (v >> 8)); md.update((byte) (v >> 16)); md.update((byte) (v >> 24));
				int d = Float.floatToRawIntBits(ren.aFloatArray9010[p]);
				md.update((byte) d); md.update((byte) (d >> 8)); md.update((byte) (d >> 16)); md.update((byte) (d >> 24));
			}
			// also a full-buffer checksum so a single wrong pixel cannot hide between samples
			long h = 1125899906842597L;
			for (int p = 0; p < W * H; p++) h = 31 * h + ren.anIntArray8979[p] * 7 + Float.floatToRawIntBits(ren.aFloatArray9010[p]);
			StringBuilder sb = new StringBuilder();
			for (byte b : md.digest()) sb.append(String.format("%02x", b));
			int drawn = 0; for (int p = 0; p < W * H; p++) if (ren.anIntArray8979[p] != 0xff101010) drawn++;
			System.out.println("frame " + fr + " " + sb.substring(0, 12) + " " + Long.toHexString(h) + " drawn=" + drawn + " queued=" + RastPool.queuedTotal);
		}
		System.out.println("exceptions " + bad);
		System.exit(0);
	}
}
