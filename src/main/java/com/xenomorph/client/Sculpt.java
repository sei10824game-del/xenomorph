package com.xenomorph.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a box rig into sculpted skin. The ModelPart tree stays the skeleton (every animation keeps working); each box is only a hint:
 * at bake time it becomes a rounded, tapered hull, a hooked claw, a plate or a tube with smooth normals, and free-form lofts (craniums,
 * crests, blades) can be hung on any part. Every surface owns a private rectangle of the texture, so tools/bake can paint real anatomy.
 * Changing any geometry moves those rectangles: re-run tools/bake.sh afterwards.
 */
public final class Sculpt {
    /** Shape hints, carried through the box's texture offset. */
    public static final int HULL = 0, BLOCK = 1, TOOTH = 2, SPIKE = 3, CLAW = 4, TUBE = 5, BONE = 6, ROPE = 7, SOCKET = 8;
    public static final int LOFT = 20;             // loft material ids start here
    public static final int CRANIUM = 20, CREST = 21, BLADE = 22, MEMBRANE = 23, SKULL = 24, FLESH = 25, TRUNK = 26, LIMB = 27, FACE = 28, JAW = 29, FIN = 30, NECK = 31, PAW = 32;

    /** A closed-section loft: ring[r][k] = {x, y, z}; first and last ring are capped. */
    public static final class Loft {
        public final int kind; public final float[][][] ring; public final boolean capA, capB;
        public Loft(int kind, float[][][] ring, boolean capA, boolean capB) { this.kind = kind; this.ring = ring; this.capA = capA; this.capB = capB; }
    }

    /** One surface with its texture rectangle; per level of detail its unique vertices (8 floats: pos, normal, uv) and quads wound counter-clockwise from outside. */
    public static final class Patch {
        public int kind; public String path; public float w, h, px, py; public float size;
        float[][] lod = new float[3][], vert = new float[3][]; int[][] quad = new int[3][];
        public int quads(int l) { return quad[l].length / 4; }
        void index() {
            for (int l = 0; l < 3; l++) {
                float[] d = lod[l]; HashMap<Long, Integer> seen = new HashMap<>(); FloatBuf o = new FloatBuf(); int[] q = new int[d.length / 8];
                for (int i = 0; i < q.length; i++) { long key = 7; for (int j = 0; j < 8; j++) key = (key ^ Float.floatToIntBits(d[i * 8 + j] + 0f)) * 0x9E3779B97F4A7C15L ^ key >>> 29; Integer at = seen.get(key); if (at == null) { seen.put(key, at = seen.size()); for (int j = 0; j < 8; j++) o.add(d[i * 8 + j]); } q[i] = at; }
                for (int i = 0; i < q.length; i += 4) {
                    float[] a = new float[3], b = new float[3], n = new float[3]; for (int j = 0; j < 3; j++) { a[j] = d[(i + 2) * 8 + j] - d[i * 8 + j]; b[j] = d[(i + 3) * 8 + j] - d[(i + 1) * 8 + j]; for (int k = 0; k < 4; k++) n[j] += d[(i + k) * 8 + 3 + j]; }
                    if (dot(cross(a, b), n) < 0) { int t = q[i + 1]; q[i + 1] = q[i + 3]; q[i + 3] = t; }
                }
                vert[l] = o.done(); quad[l] = q;
            }
            lod = null;
        }
    }

    private static Field CUBES, CHILDREN, POLYS, VERTS, VU;
    /** By name (dev or production): other mods mix fields of their own into these classes, so a guess by type picks up theirs. */
    private static Field field(Class<?> c, String dev, String srg) throws ReflectiveOperationException {
        Field f; try { f = c.getDeclaredField(srg); } catch (NoSuchFieldException e) { f = c.getDeclaredField(dev); }
        f.setAccessible(true); return f;
    }
    private static void reflect() throws ReflectiveOperationException {
        CHILDREN = field(ModelPart.class, "children", "f_104213_"); POLYS = field(ModelPart.Cube.class, "polygons", "f_104341_");
        VERTS = field(POLYS.getType().getComponentType(), "vertices", "f_104359_");
        VU = field(VERTS.getType().getComponentType(), "u", "f_104372_");
        CUBES = field(ModelPart.class, "cubes", "f_104212_");
    }
    @SuppressWarnings("unchecked") static Map<String, ModelPart> children(ModelPart p) { try { if (CUBES == null) reflect(); return (Map<String, ModelPart>) CHILDREN.get(p); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
    @SuppressWarnings("unchecked") static List<ModelPart.Cube> cubes(ModelPart p) { try { if (CUBES == null) reflect(); return (List<ModelPart.Cube>) CUBES.get(p); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
    private static int hint(ModelPart.Cube c, int texW) {
        try {
            float u = Float.MAX_VALUE; Object ps = POLYS.get(c);
            for (int i = 0; i < Array.getLength(ps); i++) { Object vs = VERTS.get(Array.get(ps, i)); for (int k = 0; k < Array.getLength(vs); k++) u = Math.min(u, VU.getFloat(Array.get(vs, k))); }
            return Math.round(u * texW);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    public final List<Patch> patches = new ArrayList<>();
    private final IdentityHashMap<ModelPart, Patch[]> skin = new IdentityHashMap<>();
    private final IdentityHashMap<ModelPart, ModelPart[]> kids = new IdentityHashMap<>();
    public final float atlas;                 // side of the square atlas in model units
    private final ModelPart root;

    public Sculpt(ModelPart root, int texW, Map<String, List<Loft>> lofts) {
        this.root = root;
        collect(root, "", texW, lofts);
        atlas = pack();
        for (Patch p : patches) for (float[] m : p.lod) for (int i = 0; i < m.length; i += 8) { m[i + 6] = (p.px + m[i + 6]) / atlas; m[i + 7] = (p.py + m[i + 7]) / atlas; }
        for (Patch p : patches) p.index();
    }

    private void collect(ModelPart p, String path, int texW, Map<String, List<Loft>> lofts) {
        List<Patch> mine = new ArrayList<>();
        for (ModelPart.Cube c : cubes(p)) { Patch q = sculptBox(c, hint(c, texW)); if (q != null) mine.add(q); }
        for (Loft l : lofts.getOrDefault(path, List.of())) mine.add(loft(l));
        for (Patch q : mine) q.path = path;
        patches.addAll(mine);
        if (!mine.isEmpty()) skin.put(p, mine.toArray(new Patch[0]));
        Map<String, ModelPart> ch = new java.util.TreeMap<>(children(p));       // sorted: the atlas layout must be identical in the game and in the baker
        kids.put(p, ch.values().toArray(new ModelPart[0]));
        for (var e : ch.entrySet()) collect(e.getValue(), path.isEmpty() ? e.getKey() : path + "/" + e.getKey(), texW, lofts);
    }

    // ------------------------------------------------------------------ boxes -> organic primitives
    private static Patch sculptBox(ModelPart.Cube c, int hint) {
        float[] lo = {c.minX, c.minY, c.minZ}, hi = {c.maxX, c.maxY, c.maxZ}, d = {hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2]}, m = {(hi[0] + lo[0]) / 2, (hi[1] + lo[1]) / 2, (hi[2] + lo[2]) / 2};
        int lg = d[0] >= d[1] && d[0] >= d[2] ? 0 : d[1] >= d[2] ? 1 : 2, sh = d[0] <= d[1] && d[0] <= d[2] ? 0 : d[1] <= d[2] ? 1 : 2;
        if (lg == sh) lg = (sh + 1) % 3;
        int md = 3 - lg - sh;
        boolean pointed = hint == TOOTH || hint == SPIKE || hint == CLAW || hint == ROPE;
        boolean plate = !pointed && d[sh] < 0.45f * d[md];
        int ax = plate ? sh : lg, u = (ax + 1) % 3, v = (ax + 2) % 3;
        float a = d[u] / 2, b = d[v] / 2, len = d[ax], cross = Math.max(d[u], d[v]);
        int K = pointed ? (cross > 1.4f ? 6 : 4) : cross > 5 ? 12 : cross > 1.9f ? 8 : cross > 0.85f ? 6 : 4;
        float[] at, sc; float bend = 0;
        if (pointed) {
            boolean up = Math.abs(hi[ax]) >= Math.abs(lo[ax]);                   // the tip is the end farther from the joint
            if (hint == ROPE) { at = new float[]{0, 0.12f, 0.7f, 1}; sc = new float[]{0.7f, 1.1f, 0.8f, 0.25f}; }
            else { at = new float[]{0, 0.45f, 1}; sc = new float[]{1.12f, 0.8f, 0.07f}; }
            if (!up) for (int i = 0; i < at.length; i++) at[i] = 1 - at[i];
            if (hint == CLAW) bend = 0.16f * len;
        } else if (plate) { at = new float[]{0, 0.35f, 0.65f, 1}; float in = 1 - Math.min(0.3f, 0.5f * len / Math.max(0.2f, Math.min(a, b) * 2)); sc = new float[]{in, 1, 1, in}; }
        else {
            float in = Math.min(0.3f, 0.42f * Math.min(a, b) * 2 / len);
            switch (hint) {
                case BLOCK -> { at = new float[]{0, in * 0.6f, 1 - in * 0.6f, 1}; sc = new float[]{0.84f, 1, 1, 0.84f}; }
                case TUBE -> { at = new float[]{0, 1}; sc = new float[]{1, 0.96f}; }
                case BONE -> { at = new float[]{0, in * 0.5f, 1 - in * 0.5f, 1}; sc = new float[]{0.86f, 1.04f, 0.96f, 0.82f}; }
                default -> { at = new float[]{0, in, 0.55f, 1 - in, 1}; sc = new float[]{0.72f, 1.0f, 1.04f, 0.96f, 0.68f}; }
            }
        }
        float cut = (hint == BLOCK ? 0.34f : plate ? 0.5f : 0.585f) * Math.min(a, b);
        float[][][] ring = new float[at.length][K][3];
        for (int r = 0; r < at.length; r++) for (int k = 0; k < K; k++) {
            float cu, cv;
            if (K == 4) { cu = (k == 0 || k == 3 ? 1 : -1) * a; cv = (k < 2 ? 1 : -1) * b; }
            else if (K == 8) {
                int q = k / 2; boolean first = (k & 1) == 0;                     // corner-cut rectangle, counter-clockwise from +u
                float su = q == 0 || q == 3 ? 1 : -1, sv = q < 2 ? 1 : -1; boolean onU = (q & 1) == 0 ? first : !first;
                cu = su * (onU ? a : a - cut); cv = sv * (onU ? b - cut : b);
            } else {
                float th = (k + (K == 6 ? 0.5f : 0)) * Mth.TWO_PI / K, cs = Mth.cos(th), sn = Mth.sin(th), e = hint == BLOCK ? 0.55f : 0.78f;   // superellipse: fuller than a circle, softer than a box
                cu = a * Math.signum(cs) * (float) Math.pow(Math.abs(cs), e); cv = b * Math.signum(sn) * (float) Math.pow(Math.abs(sn), e);
            }
            float[] p = ring[r][k];
            p[ax] = lo[ax] + len * at[r]; p[u] = m[u] + cu * sc[r]; p[v] = m[v] + cv * sc[r];
            if (bend != 0) { float t = Math.abs(at[r] - at[0]); p[1] += bend * t * t; }
        }
        Patch q = build(ring, true, !pointed, hint);
        q.size = Math.max(d[0], Math.max(d[1], d[2]));
        return q;
    }

    private static Patch loft(Loft l) { Patch q = build(l.ring, l.capA, l.capB, l.kind); q.size = 99; return q; }

    /** Skins a ring grid: smooth normals from the grid's tangents, UV = (perimeter, length), three levels of detail. */
    private static Patch build(float[][][] g, boolean capA, boolean capB, int kind) {
        int R = g.length, K = g[0].length;
        float[] per = new float[R]; float maxPer = 0;
        for (int r = 0; r < R; r++) { for (int k = 0; k < K; k++) per[r] += dist(g[r][k], g[r][(k + 1) % K]); maxPer = Math.max(maxPer, per[r]); }
        float[][] cen = new float[R][3];
        for (int r = 0; r < R; r++) for (int k = 0; k < K; k++) for (int i = 0; i < 3; i++) cen[r][i] += g[r][k][i] / K;
        float ca = capA ? Math.max(0.3f, per[0] / 8f) : 0, cb = capB ? Math.max(0.3f, per[R - 1] / 8f) : 0;
        float[] vv = new float[R]; vv[0] = ca;
        for (int r = 1; r < R; r++) { float s = 0; for (int k = 0; k < K; k++) s = Math.max(s, dist(g[r][k], g[r - 1][k])); vv[r] = vv[r - 1] + Math.max(0.15f, s); }
        float[][][] n = new float[R][K][];
        for (int r = 0; r < R; r++) for (int k = 0; k < K; k++) {
            float[] a = sub(g[r][(k + 1) % K], g[r][(k + K - 1) % K]), b = sub(g[Math.min(R - 1, r + 1)][k], g[Math.max(0, r - 1)][k]);
            float[] c = cross(a, b); float l = len(c); float[] rad = sub(g[r][k], cen[r]);
            if (l < 1e-6f) { c = rad; l = Math.max(1e-6f, len(c)); }
            if (dot(c, rad) < 0) { c[0] = -c[0]; c[1] = -c[1]; c[2] = -c[2]; }
            for (int i = 0; i < 3; i++) c[i] /= l;
            n[r][k] = c;
        }
        float[] axis = sub(cen[R - 1], cen[0]); float al = Math.max(1e-6f, len(axis)); for (int i = 0; i < 3; i++) axis[i] /= al;
        float[] na = {-axis[0], -axis[1], -axis[2]};
        if (capA) for (int k = 0; k < K; k++) n[0][k] = blend(n[0][k], na, 0.5f);           // cap rims roll over softly
        if (capB) for (int k = 0; k < K; k++) n[R - 1][k] = blend(n[R - 1][k], axis, 0.5f);
        Patch q = new Patch(); q.kind = kind; q.w = maxPer; q.h = vv[R - 1] + cb;
        for (int lod = 0; lod < 3; lod++) {
            FloatBuf o = new FloatBuf();
            int ks = lod == 0 || K < 6 || lod == 1 && K < 10 ? 1 : kind >= LOFT || lod == 1 ? K % 4 == 0 && lod == 2 && K > 14 ? 4 : 2 : K % 4 == 0 ? K / 4 : K == 6 ? 2 : Math.max(1, K / 5);
            int[] rs = lod == 0 ? range(R) : kind >= LOFT ? every(R, R > 14 ? lod * 3 - 1 : lod == 1 ? 2 : 3) : R <= 3 ? new int[]{0, R - 1} : lod == 1 ? new int[]{0, 1, R - 2, R - 1} : new int[]{1, R - 2};
            for (int i = 0; i + 1 < rs.length; i++) for (int k = 0; k < K; k += ks) {
                int r0 = rs[i], r1 = rs[i + 1], k1 = Math.min(K, k + ks);
                put(o, g, n, r0, k, K, maxPer, vv); put(o, g, n, r0, k1, K, maxPer, vv); put(o, g, n, r1, k1, K, maxPer, vv); put(o, g, n, r1, k, K, maxPer, vv);
            }
            if (lod == 0 || kind >= LOFT && lod == 1) {
                if (capA) cap(o, g[0], n[0], cen[0], na, K, maxPer, vv[0], 0);
                if (capB) cap(o, g[R - 1], n[R - 1], cen[R - 1], axis, K, maxPer, vv[R - 1], q.h);
            }
            q.lod[lod] = o.done();
        }
        return q;
    }
    private static void put(FloatBuf o, float[][][] g, float[][][] n, int r, int k, int K, float W, float[] v) { float[] p = g[r][k % K], m = n[r][k % K]; o.add(p[0], p[1], p[2], m[0], m[1], m[2], W * k / K, v[r]); }
    private static void cap(FloatBuf o, float[][] ring, float[][] n, float[] c, float[] ax, int K, float W, float v0, float v1) {
        for (int k = 0; k < K; k += 2) {                                         // two fan triangles per quad
            float[] a = ring[k], b = ring[(k + 1) % K], d = ring[(k + 2) % K];
            o.add(c[0], c[1], c[2], ax[0], ax[1], ax[2], W * (k + 1) / K, v1);
            o.add(a[0], a[1], a[2], n[k][0], n[k][1], n[k][2], W * k / K, v0);
            o.add(b[0], b[1], b[2], n[(k + 1) % K][0], n[(k + 1) % K][1], n[(k + 1) % K][2], W * (k + 1) / K, v0);
            o.add(d[0], d[1], d[2], n[(k + 2) % K][0], n[(k + 2) % K][1], n[(k + 2) % K][2], W * (k + 2) / K, v0);
        }
    }
    private static int[] range(int n) { int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = i; return a; }
    private static int[] every(int n, int s) { List<Integer> l = new ArrayList<>(); for (int i = 0; i < n - 1; i += s) l.add(i); l.add(n - 1); return l.stream().mapToInt(i -> i).toArray(); }
    private static float dist(float[] a, float[] b) { return len(sub(a, b)); }
    private static float[] sub(float[] a, float[] b) { return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    private static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static float len(float[] a) { return (float) Math.sqrt(dot(a, a)); }
    private static float[] cross(float[] a, float[] b) { return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static float[] blend(float[] a, float[] b, float t) { float[] c = {a[0] * (1 - t) + b[0] * t, a[1] * (1 - t) + b[1] * t, a[2] * (1 - t) + b[2] * t}; float l = Math.max(1e-6f, len(c)); c[0] /= l; c[1] /= l; c[2] /= l; return c; }
    private static final class FloatBuf { float[] a = new float[512]; int n; void add(float... f) { if (n + f.length > a.length) a = java.util.Arrays.copyOf(a, a.length * 2); for (float x : f) a[n++] = x; } float[] done() { return java.util.Arrays.copyOf(a, n); } }

    // ------------------------------------------------------------------ atlas: tallest-first shelves in the smallest square that fits
    private static final float PAD = 0.6f;
    private float pack() {
        List<Patch> o = new ArrayList<>(patches);
        o.sort((a, b) -> { int c = Float.compare(b.h, a.h); return c != 0 ? c : Float.compare(b.w, a.w); });      // stable: ties keep tree order
        float area = 0, widest = 0; for (Patch p : o) { area += (p.w + PAD) * (p.h + PAD); widest = Math.max(widest, p.w + PAD); }
        for (float side = Math.max(widest, (float) Math.sqrt(area)); ; side *= 1.02f) if (shelves(o, side)) return side;
    }
    private static boolean shelves(List<Patch> o, float side) {
        List<float[]> sh = new ArrayList<>(); float top = 0;                     // shelf = {y, height, usedX}
        for (Patch p : o) {
            float w = p.w + PAD, h = p.h + PAD; float[] best = null;
            for (float[] s : sh) if (h <= s[1] && s[2] + w <= side && (best == null || s[1] < best[1])) best = s;
            if (best == null) { if (top + h > side || w > side) return false; best = new float[]{top, h, 0}; sh.add(best); top += h; }
            p.px = best[2] + PAD / 2; p.py = best[0] + PAD / 2; best[2] += w;
        }
        return true;
    }

    // ------------------------------------------------------------------ drawing
    /** The ordinary textured pass. */
    public void render(PoseStack ps, VertexConsumer vc, int light, int overlay, float r, float g, float b, float a, int lod) { draw(root, ps, vc, light, overlay, r, g, b, a, lod, false); }
    public void renderAll(PoseStack ps, VertexConsumer vc) { draw(root, ps, vc, 0, 0, 1, 1, 1, 1, 0, false); }
    /** Sheen pass: the same skin, but textured with a reflection sphere looked up per vertex, so highlights slide over the body as it or the camera moves. */
    public void renderSheen(PoseStack ps, VertexConsumer vc, float r, float g, float b, int lod) { draw(root, ps, vc, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, r, g, b, 1, lod, true); }

    private static float[] T = new float[4096];                                       // render thread only
    /** Skip back faces. Only valid while the pose stack is relative to the eye, i.e. in the world and not in a GUI. */
    public boolean cull;
    /** Colour of single parts in a glow pass (first three, 0..1); parts it does not know stay dark. The pass leaves the place it drew them at in the last three. */
    Map<ModelPart, float[]> glow;
    private void draw(ModelPart p, PoseStack ps, VertexConsumer vc, int light, int overlay, float r, float g, float b, float a, int lod, boolean sheen) {
        if (!p.visible) return;
        ps.pushPose(); p.translateAndRotate(ps);
        Patch[] own = skin.get(p);
        float[] lit = glow == null ? null : glow.get(p);
        if (own != null && !p.skipDraw && (glow == null || lit != null)) {
            float R = lit == null ? r : r * lit[0], G = lit == null ? g : g * lit[1], B = lit == null ? b : b * lit[2];
            Matrix4f m = ps.last().pose(); Matrix3f q = ps.last().normal();
            if (lit != null) { lit[3] = m.m30() - 0.2f * m.m10(); lit[4] = m.m31() - 0.2f * m.m11(); lit[5] = m.m32() - 0.2f * m.m12(); }
            for (Patch s : own) {
                if (lod == 2 && s.size < 1.6f || lod == 1 && s.size < 0.7f || sheen && (s.kind == ROPE || s.kind == SOCKET)) continue;
                float[] d = s.vert[lod]; int[] ix = s.quad[lod]; int n = d.length / 8; if (T.length < n * 8) T = new float[n * 12];
                float[] t = T;
                for (int i = 0; i < d.length; i += 8) {
                    float x = d[i] / 16f, y = d[i + 1] / 16f, z = d[i + 2] / 16f, nx = d[i + 3], ny = d[i + 4], nz = d[i + 5];
                    float X = m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), Y = m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), Z = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
                    float NX = q.m00() * nx + q.m10() * ny + q.m20() * nz, NY = q.m01() * nx + q.m11() * ny + q.m21() * nz, NZ = q.m02() * nx + q.m12() * ny + q.m22() * nz;
                    float inv = Mth.invSqrt(NX * NX + NY * NY + NZ * NZ + 1e-9f); NX *= inv; NY *= inv; NZ *= inv;
                    float u = d[i + 6], v = d[i + 7];
                    if (sheen) {
                        float il = Mth.invSqrt(X * X + Y * Y + Z * Z + 1e-9f), vx = X * il, vy = Y * il, vz = Z * il, dn = 2 * (vx * NX + vy * NY + vz * NZ);
                        float rx = vx - dn * NX, ry = vy - dn * NY, rz = vz - dn * NZ + 1, k = 0.5f * Mth.invSqrt(rx * rx + ry * ry + rz * rz + 1e-6f);
                        u = rx * k + 0.5f; v = 0.5f - ry * k;
                    }
                    t[i] = X; t[i + 1] = Y; t[i + 2] = Z; t[i + 3] = NX; t[i + 4] = NY; t[i + 5] = NZ; t[i + 6] = u; t[i + 7] = v;
                }
                for (int i = 0; i < ix.length; i += 4) {
                    int a0 = ix[i] * 8, a1 = ix[i + 1] * 8, a2 = ix[i + 2] * 8, a3 = ix[i + 3] * 8;
                    if (cull) {                                                      // closed surfaces: what faces away from the eye can never be seen
                        float ax = t[a2] - t[a0], ay = t[a2 + 1] - t[a0 + 1], az = t[a2 + 2] - t[a0 + 2], bx = t[a3] - t[a1], by = t[a3 + 1] - t[a1 + 1], bz = t[a3 + 2] - t[a1 + 2];
                        if ((ay * bz - az * by) * (t[a0] + t[a2]) + (az * bx - ax * bz) * (t[a0 + 1] + t[a2 + 1]) + (ax * by - ay * bx) * (t[a0 + 2] + t[a2 + 2]) > 0) continue;
                    }
                    for (int k = 0; k < 4; k++) { int o = ix[i + k] * 8; vc.vertex(t[o], t[o + 1], t[o + 2], R, G, B, a, t[o + 6], t[o + 7], overlay, light, t[o + 3], t[o + 4], t[o + 5]); }
                }
            }
        }
        for (ModelPart c : kids.get(p)) draw(c, ps, vc, light, overlay, r, g, b, a, lod, sheen);
        ps.popPose();
    }

    private final int[] count = new int[3];
    public int quads(int lod) { if (count[lod] == 0) for (Patch p : patches) count[lod] += p.quads(lod); return count[lod]; }
    public static Map<String, List<Loft>> lofts() { return new LinkedHashMap<>(); }
}
