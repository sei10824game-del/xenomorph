import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xenomorph.client.*;
import com.xenomorph.entity.*;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.stream.IntStream;

/** Geometry buffers for tools/bake/paint.py: per texel rest-pose position, normal, surface coordinates and ray-traced occlusion. args: outDir size caste... */
public class Bake {
    static final int F = 13;    // px py pz nx ny nz u v patch aoWide aoNear  axisTip(0..1 toward the patch's far end)  up
    static class Rec implements VertexConsumer {
        List<float[]> v = new ArrayList<>(); 
        public VertexConsumer vertex(double x, double y, double z) { return this; } public VertexConsumer color(int r, int g, int b, int a) { return this; }
        public VertexConsumer uv(float a, float b) { return this; } public VertexConsumer overlayCoords(int a, int b) { return this; } public VertexConsumer uv2(int a, int b) { return this; }
        public VertexConsumer normal(float a, float b, float c) { return this; } public void endVertex() { } public void defaultColor(int a, int b, int c, int d) { } public void unsetDefaultColor() { }
        @Override public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float w, int o, int l, float nx, float ny, float nz) { v.add(new float[]{x * 16, y * 16, z * 16, nx, ny, nz, u, w}); }
    }
    public static void main(String[] a) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        Path out = Path.of(a[0]); int N = Integer.parseInt(a[1]); Files.createDirectories(out);
        List<Caste> cs = new ArrayList<>(); for (int i = 2; i < a.length; i++) if (a[i].equals("all")) cs.addAll(List.of(Caste.values())); else if (!a[i].equals("small")) { String id = a[i]; cs.add(Arrays.stream(Caste.values()).filter(c -> c.id.equals(id)).findFirst().orElseThrow()); }
        if (Arrays.asList(a).contains("all") || Arrays.asList(a).contains("small")) for (var e : SmallSculpts.all().entrySet()) bake(e.getValue(), out.resolve(e.getKey()), 256, e.getKey());
        for (Caste c : cs) {
            XenoModel m = new XenoModel(XenoModel.create(c).bakeRoot(), c);
            m.pose(c, c.stance == 0 ? 0 : 1, Attack.NONE, 0, 0, 0, 50, 0, 0);
            bake(m.sculpt(), out.resolve(c.id), N, c.id);
        }
    }
    static void bake(Sculpt sk, Path out, int N, String id) throws Exception {
        Rec r = new Rec(); sk.renderAll(new PoseStack(), r);
        int[] owner = new int[r.v.size() / 4]; int q = 0;                       // which patch each quad belongs to: matched by its texture rectangle
        for (int i = 0; i < owner.length; i++) { float u = 0, v = 0; for (int k = 0; k < 4; k++) { float[] p = r.v.get(i * 4 + k); u += p[6] / 4; v += p[7] / 4; } u *= sk.atlas; v *= sk.atlas;
            owner[i] = -1; for (int j = 0; j < sk.patches.size(); j++) { var p = sk.patches.get(j); if (u >= p.px - .01f && u <= p.px + p.w + .01f && v >= p.py - .01f && v <= p.py + p.h + .01f) { owner[i] = j; break; } } }
        int T = owner.length * 2; float[][] tri = new float[T][];
        for (int i = 0; i < owner.length; i++) for (int k = 0; k < 2; k++) { float[] t = new float[24]; int[] ix = k == 0 ? new int[]{0, 1, 2} : new int[]{0, 2, 3}; for (int j = 0; j < 3; j++) System.arraycopy(r.v.get(i * 4 + ix[j]), 0, t, j * 8, 8); tri[i * 2 + k] = t; }
        float[] g = new float[N * N * F]; Arrays.fill(g, Float.NaN);
        for (int i = 0; i < T; i++) raster(tri[i], owner[i / 2], g, N, sk);
        Bvh b = new Bvh(tri);
        float[][] dirs = new float[48][]; Random rnd = new Random(4);
        for (int i = 0; i < dirs.length; i++) { double u = (i + .5) / dirs.length, ph = i * 2.399963; dirs[i] = new float[]{(float) (Math.sqrt(u) * Math.cos(ph)), (float) (Math.sqrt(u) * Math.sin(ph)), (float) Math.sqrt(1 - u)}; }
        IntStream.range(0, N).parallel().forEach(y -> { for (int x = 0; x < N; x++) { int o = (y * N + x) * F; if (Float.isNaN(g[o])) continue; ao(b, g, o, dirs); } });
        ByteBuffer bb = ByteBuffer.allocate(g.length * 4).order(ByteOrder.LITTLE_ENDIAN); bb.asFloatBuffer().put(g);
        try (FileChannel fc = FileChannel.open(Path.of(out + ".gbuf"), StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) { while (bb.hasRemaining()) fc.write(bb); }
        StringBuilder s = new StringBuilder("["); for (var p : sk.patches) s.append(s.length() > 1 ? "," : "").append(String.format(Locale.ROOT, "{\"kind\":%d,\"path\":\"%s\",\"w\":%.3f,\"h\":%.3f,\"size\":%.2f}", p.kind, p.path, p.w, p.h, p.size));
        Files.writeString(Path.of(out + ".json"), s.append("]").toString());
        System.out.printf(Locale.ROOT, "%s atlas=%.1f density=%.2f quads=%d/%d/%d patches=%d%n", id, sk.atlas, N / sk.atlas, sk.quads(0), sk.quads(1), sk.quads(2), sk.patches.size());
    }
    static void raster(float[] t, int own, float[] g, int N, Sculpt sk) {
        double x0 = t[6] * N, y0 = t[7] * N, x1 = t[14] * N, y1 = t[15] * N, x2 = t[22] * N, y2 = t[23] * N, d = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (Math.abs(d) < 1e-9) return;
        for (int y = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2)) - 1)); y <= Math.min(N - 1, Math.max(y0, Math.max(y1, y2)) + 1); y++) for (int x = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2)) - 1)); x <= Math.min(N - 1, Math.max(x0, Math.max(x1, x2)) + 1); x++) {
            double px = x + .5, py = y + .5, w1 = ((px - x0) * (y2 - y0) - (x2 - x0) * (py - y0)) / d, w2 = ((x1 - x0) * (py - y0) - (px - x0) * (y1 - y0)) / d, w0 = 1 - w1 - w2;
            double out = -Math.min(w0, Math.min(w1, w2)), tol = 0.75 * Math.max(1, Math.hypot(x1 - x0, y1 - y0) + Math.hypot(x2 - x0, y2 - y0)) / Math.abs(d);
            int o = (y * N + x) * F;
            if (out > 1e-6 && (out > Math.max(tol, .02) || !Float.isNaN(g[o]))) continue;          // border texels are only filled when nobody owns them
            w0 = Math.max(0, w0); w1 = Math.max(0, w1); w2 = Math.max(0, w2); double s = w0 + w1 + w2; w0 /= s; w1 /= s; w2 /= s;
            for (int k = 0; k < 6; k++) g[o + k] = (float) (t[k] * w0 + t[8 + k] * w1 + t[16 + k] * w2);
            double l = Math.sqrt(g[o + 3] * g[o + 3] + g[o + 4] * g[o + 4] + g[o + 5] * g[o + 5]) + 1e-9; for (int k = 3; k < 6; k++) g[o + k] /= l;
            var p = sk.patches.get(Math.max(0, own)); double u = (t[6] * w0 + t[14] * w1 + t[22] * w2) * sk.atlas - p.px, v = (t[7] * w0 + t[15] * w1 + t[23] * w2) * sk.atlas - p.py;
            g[o + 6] = (float) (u / p.w); g[o + 7] = (float) (v / p.h); g[o + 8] = own; g[o + 9] = 1; g[o + 10] = 1; g[o + 11] = 0; g[o + 12] = 0;
        }
    }
    static void ao(Bvh b, float[] g, int o, float[][] dirs) {
        float nx = g[o + 3], ny = g[o + 4], nz = g[o + 5]; float ax = Math.abs(nx) < .8f ? 1 : 0, ay = 1 - ax;
        float tx = ay * nz, ty = -ax * nz, tz = ax * ny - ay * nx, l = (float) Math.sqrt(tx * tx + ty * ty + tz * tz); tx /= l; ty /= l; tz /= l;
        float bx = ny * tz - nz * ty, by = nz * tx - nx * tz, bz = nx * ty - ny * tx; double wide = 0, near = 0;
        float ox = g[o] + nx * .12f, oy = g[o + 1] + ny * .12f, oz = g[o + 2] + nz * .12f;
        for (float[] d : dirs) { float h = b.hit(ox, oy, oz, tx * d[0] + bx * d[1] + nx * d[2], ty * d[0] + by * d[1] + ny * d[2], tz * d[0] + bz * d[1] + nz * d[2], 9f); wide += Math.min(1, h / 9f); near += Math.min(1, h / 1.6f); }
        g[o + 9] = (float) (wide / dirs.length); g[o + 10] = (float) (near / dirs.length);
    }
    static class Bvh {
        float[][] t; int[] ix; float[] bb; int[] lr; int n;
        Bvh(float[][] tri) { t = tri; ix = IntStream.range(0, tri.length).toArray(); bb = new float[tri.length * 12]; lr = new int[tri.length * 4]; build(0, tri.length); }
        int build(int s, int e) {
            int me = n++; float[] m = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
            for (int i = s; i < e; i++) for (int k = 0; k < 3; k++) for (int j = 0; j < 3; j++) { float v = t[ix[i]][k * 8 + j]; m[j] = Math.min(m[j], v); m[j + 3] = Math.max(m[j + 3], v); }
            System.arraycopy(m, 0, bb, me * 6, 6);
            if (e - s <= 4) { lr[me * 2] = -s - 1; lr[me * 2 + 1] = e; return me; }
            int ax = m[3] - m[0] > m[4] - m[1] ? (m[3] - m[0] > m[5] - m[2] ? 0 : 2) : (m[4] - m[1] > m[5] - m[2] ? 1 : 2);
            Integer[] tmp = new Integer[e - s]; for (int i = s; i < e; i++) tmp[i - s] = ix[i];
            Arrays.sort(tmp, Comparator.comparingDouble(i -> t[i][ax] + t[i][8 + ax] + t[i][16 + ax])); for (int i = s; i < e; i++) ix[i] = tmp[i - s];
            int mid = (s + e) / 2, L = build(s, mid), R = build(mid, e); lr[me * 2] = L; lr[me * 2 + 1] = R; return me;
        }
        float hit(float ox, float oy, float oz, float dx, float dy, float dz, float max) {
            int[] st = new int[64]; int sp = 0; st[sp++] = 0; float best = max, ix_ = 1 / dx, iy = 1 / dy, iz = 1 / dz;
            while (sp > 0) {
                int m = st[--sp], q = m * 6; float a = (bb[q] - ox) * ix_, b = (bb[q + 3] - ox) * ix_, c = (bb[q + 1] - oy) * iy, d = (bb[q + 4] - oy) * iy, e = (bb[q + 2] - oz) * iz, f = (bb[q + 5] - oz) * iz;
                float lo = Math.max(Math.max(Math.min(a, b), Math.min(c, d)), Math.min(e, f)), hi = Math.min(Math.min(Math.max(a, b), Math.max(c, d)), Math.max(e, f));
                if (hi < 0 || lo > hi || lo > best) continue;
                if (lr[m * 2] >= 0 && m * 2 < n * 2) { st[sp++] = lr[m * 2]; st[sp++] = lr[m * 2 + 1]; continue; }
                for (int i = -lr[m * 2] - 1; i < lr[m * 2 + 1]; i++) {
                    float[] z = t[ix[i]]; float e1x = z[8] - z[0], e1y = z[9] - z[1], e1z = z[10] - z[2], e2x = z[16] - z[0], e2y = z[17] - z[1], e2z = z[18] - z[2];
                    float px = dy * e2z - dz * e2y, py = dz * e2x - dx * e2z, pz = dx * e2y - dy * e2x, det = e1x * px + e1y * py + e1z * pz; if (Math.abs(det) < 1e-9) continue;
                    float inv = 1 / det, sx = ox - z[0], sy = oy - z[1], sz = oz - z[2], u = (sx * px + sy * py + sz * pz) * inv; if (u < 0 || u > 1) continue;
                    float qx = sy * e1z - sz * e1y, qy = sz * e1x - sx * e1z, qz = sx * e1y - sy * e1x, v = (dx * qx + dy * qy + dz * qz) * inv; if (v < 0 || u + v > 1) continue;
                    float w = (e2x * qx + e2y * qy + e2z * qz) * inv; if (w > 1e-3f && w < best) best = w;
                }
            }
            return best;
        }
    }
}
