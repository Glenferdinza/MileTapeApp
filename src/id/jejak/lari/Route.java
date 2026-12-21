package id.jejak.lari;

import java.util.*;

/** Rute: sidik jari untuk mengenali rute yang sama, dan pencari jalur di jalan pada peta detail. */
public final class Route {
    static final int N = 32;

    /** 32 titik berjarak sama, lat lon berselang-seling. null kalau terlalu pendek. */
    public static double[] sig(List<RunEngine.Pt> p) {
        if (p.size() < 2 || p.get(p.size() - 1).d < 300) return null;
        double len = p.get(p.size() - 1).d; double[] o = new double[N * 2];
        for (int i = 0, k = 1; i < N; i++) {
            double at = len * i / (N - 1);
            while (k < p.size() - 1 && p.get(k).d < at) k++;
            RunEngine.Pt a = p.get(k - 1), b = p.get(k);
            double f = b.d <= a.d ? 1 : Math.max(0, Math.min(1, (at - a.d) / (b.d - a.d)));
            o[i * 2] = a.lat + (b.lat - a.lat) * f; o[i * 2 + 1] = a.lon + (b.lon - a.lon) * f;
        }
        return o;
    }

    public static String text(double[] s) {
        StringBuilder b = new StringBuilder();
        for (double v : s) b.append(b.length() > 0 ? " " : "").append(Math.round(v * 1e5) / 1e5);
        return b.toString();
    }

    public static double[] parse(String s) {
        if (s == null || s.isEmpty()) return null;
        String[] a = s.split(" "); double[] o = new double[a.length];
        try { for (int i = 0; i < o.length; i++) o[i] = Double.parseDouble(a[i]); } catch (NumberFormatException e) { return null; }
        return o.length >= 4 && o.length % 2 == 0 ? o : null;
    }

    /** Rute sama: panjang beda paling banyak 8% dan tiap titik dekat dengan titik padanannya. Arah harus sama. */
    public static boolean same(double[] a, double la, double[] b, double lb) {
        if (a == null || b == null || a.length != b.length || Math.abs(la - lb) > 0.08 * Math.max(la, lb)) return false;
        double sum = 0, worst = 0; int n = a.length / 2;
        for (int i = 0; i < n; i++) {
            double m = 1e9;
            // Titik padanan boleh bergeser sedikit karena jarak GPS tidak persis sama.
            for (int j = Math.max(0, i - 2); j <= Math.min(n - 1, i + 2); j++) m = Math.min(m, near(a, i, b, j));
            sum += m; worst = Math.max(worst, m);
        }
        return sum / n < 45 && worst < 160;
    }

    private static double near(double[] a, int i, double[] b, int j) {
        return j + 1 < b.length / 2 ? toSeg(a[i * 2], a[i * 2 + 1], b[j * 2], b[j * 2 + 1], b[j * 2 + 2], b[j * 2 + 3])
                : RunEngine.hav(a[i * 2], a[i * 2 + 1], b[j * 2], b[j * 2 + 1]);
    }

    /** Jarak titik ke ruas garis, meter. */
    static double toSeg(double la, double lo, double la1, double lo1, double la2, double lo2) {
        double my = 111195, mx = my * Math.cos(Math.toRadians(la));
        double ax = (lo1 - lo) * mx, ay = (la1 - la) * my, dx = (lo2 - lo1) * mx, dy = (la2 - la1) * my, q = dx * dx + dy * dy;
        double t = q == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / q));
        return Math.hypot(ax + dx * t, ay + dy * t);
    }

    /** Jarak ke garis rute terdekat, meter. */
    public static double away(double[] r, double lat, double lon) {
        double m = 1e9;
        for (int i = 0; i + 3 < r.length; i += 2) m = Math.min(m, toSeg(lat, lon, r[i], r[i + 1], r[i + 2], r[i + 3]));
        return m;
    }

    public static double length(double[] r) {
        double d = 0;
        for (int i = 0; i + 3 < r.length; i += 2) d += RunEngine.hav(r[i], r[i + 1], r[i + 2], r[i + 3]);
        return d;
    }

    // ---------- Jalur di jalan ----------

    /** Jaringan jalan dari petak zoom 14. Titik memakai koordinat dunia dalam satuan petak. */
    public static final class Net {
        private final Map<Long, Integer> ids = new HashMap<>();
        private final List<long[]> xy = new ArrayList<>();
        private final List<List<int[]>> to = new ArrayList<>();
        private static final int CELL = 4;     // titik sedekat ini dianggap sama, sekitar 2,4 m

        private int id(double x, double y) {
            long cx = Math.round(x / CELL), cy = Math.round(y / CELL), k = cx << 32 ^ cy & 0xffffffffL;
            Integer i = ids.get(k);
            for (int d = 0; i == null && d < 9; d++) i = ids.get(cx + d % 3 - 1 << 32 ^ cy + d / 3 - 1 & 0xffffffffL);
            if (i == null) { ids.put(k, i = xy.size()); xy.add(new long[]{cx * CELL, cy * CELL}); to.add(new ArrayList<>()); }
            return i;
        }

        public void add(MapTile t, int tx, int ty) {
            final int E = MapTile.EXTENT;
            for (MapTile.Feat f : t.feats) {
                if (f.kind < MapTile.SMALL || f.kind > MapTile.BIG) continue;
                for (int[] p : f.parts) for (int i = 0; i + 3 < p.length; i += 2) {
                    double[] s = {p[i], p[i + 1], p[i + 2], p[i + 3]};
                    if (!clip(s, E)) continue; // potong tepat di tepi supaya bersambung dengan petak sebelah
                    segs.add(new double[]{(double) tx * E + s[0], (double) ty * E + s[1], (double) tx * E + s[2], (double) ty * E + s[3], f.kind == MapTile.BIG ? 1.25 : 1});
                }
            }
        }

        private final List<double[]> segs = new ArrayList<>();
        private BitSet main = new BitSet();
        private static final int GRID = 256;
        private static final double TOL = 4;

        /** Panggil setelah semua petak masuk. Persimpangan di petak sering tidak punya titik bersama, jadi ruas dipotong di tiap perpotongan. */
        public Net link() {
            Map<Long, List<Integer>> grid = new HashMap<>();
            List<TreeSet<Double>> cuts = new ArrayList<>();
            for (int i = 0; i < segs.size(); i++) {
                double[] s = segs.get(i);
                cuts.add(new TreeSet<>(Arrays.asList(0.0, 1.0)));
                for (long gx = cell(Math.min(s[0], s[2]) - TOL); gx <= cell(Math.max(s[0], s[2]) + TOL); gx++)
                    for (long gy = cell(Math.min(s[1], s[3]) - TOL); gy <= cell(Math.max(s[1], s[3]) + TOL); gy++)
                        grid.computeIfAbsent(gx << 32 ^ gy, k -> new ArrayList<>()).add(i);
            }
            for (List<Integer> c : grid.values())
                for (int m = 0; m < c.size(); m++) for (int n = m + 1; n < c.size(); n++) cross(segs.get(c.get(m)), segs.get(c.get(n)), cuts.get(c.get(m)), cuts.get(c.get(n)));
            for (int i = 0; i < segs.size(); i++) {
                double[] s = segs.get(i); double len = Math.hypot(s[2] - s[0], s[3] - s[1]), last = -1; int prev = -1;
                for (double t : cuts.get(i)) {
                    int k = id(s[0] + (s[2] - s[0]) * t, s[1] + (s[3] - s[1]) * t);
                    if (prev >= 0 && prev != k) { int w = (int) Math.max(1, Math.round((t - last) * len * s[4])); to.get(prev).add(new int[]{k, w}); to.get(k).add(new int[]{prev, w}); }
                    prev = k; last = t;
                }
            }
            segs.clear();
            // Jalan yang terputus dari jaringan utama (halaman, gang buntu tertutup) tidak dipakai sebagai titik mulai.
            main = new BitSet(xy.size()); BitSet seen = new BitSet(xy.size());
            for (int i = 0; i < xy.size(); i++) {
                if (seen.get(i)) continue;
                BitSet g = new BitSet(); ArrayDeque<Integer> q = new ArrayDeque<>(); q.add(i); seen.set(i);
                while (!q.isEmpty()) { int k = q.poll(); g.set(k); for (int[] e : to.get(k)) if (!seen.get(e[0])) { seen.set(e[0]); q.add(e[0]); } }
                if (g.cardinality() > main.cardinality()) main = g;
            }
            return this;
        }

        private static long cell(double v) { return (long) Math.floor(v / GRID); }

        private static void cross(double[] a, double[] b, TreeSet<Double> ca, TreeSet<Double> cb) {
            double ax = a[2] - a[0], ay = a[3] - a[1], bx = b[2] - b[0], by = b[3] - b[1], la = Math.hypot(ax, ay), lb = Math.hypot(bx, by), det = ax * by - ay * bx;
            if (la == 0 || lb == 0) return;
            if (Math.abs(det) > 0.05 * la * lb) {
                double t = ((b[0] - a[0]) * by - (b[1] - a[1]) * bx) / det, u = ((b[0] - a[0]) * ay - (b[1] - a[1]) * ax) / det;
                if (t < -TOL / la || t > 1 + TOL / la || u < -TOL / lb || u > 1 + TOL / lb) return;
                ca.add(Math.max(0, Math.min(1, t))); cb.add(Math.max(0, Math.min(1, u)));
                return;
            }
            touch(a, la, b[0], b[1], ca); touch(a, la, b[2], b[3], ca); touch(b, lb, a[0], a[1], cb); touch(b, lb, a[2], a[3], cb);
        }

        private static void touch(double[] s, double len, double x, double y, TreeSet<Double> c) {
            double t = ((x - s[0]) * (s[2] - s[0]) + (y - s[1]) * (s[3] - s[1])) / (len * len);
            if (t > 0 && t < 1 && Math.hypot(s[0] + (s[2] - s[0]) * t - x, s[1] + (s[3] - s[1]) * t - y) <= TOL) c.add(t);
        }

        private static boolean clip(double[] s, double e) {
            double t0 = 0, t1 = 1, dx = s[2] - s[0], dy = s[3] - s[1];
            double[] p = {-dx, dx, -dy, dy}, q = {s[0], e - s[0], s[1], e - s[1]};
            for (int i = 0; i < 4; i++) {
                if (p[i] == 0) { if (q[i] < 0) return false; continue; }
                double r = q[i] / p[i];
                if (p[i] < 0) t0 = Math.max(t0, r); else t1 = Math.min(t1, r);
            }
            if (t0 > t1) return false;
            double x = s[0], y = s[1];
            s[0] = x + dx * t0; s[1] = y + dy * t0; s[2] = x + dx * t1; s[3] = y + dy * t1;
            return true;
        }

        private int nearest(double x, double y, double max) {
            int b = -1; double m = max;
            for (int i = 0; i < xy.size(); i++) { if (!main.get(i)) continue; double d = Math.hypot(xy.get(i)[0] - x, xy.get(i)[1] - y); if (d < m) { m = d; b = i; } }
            return b;
        }

        /** Jalur mengikuti jalan, lat lon berselang-seling termasuk kedua ujung. null kalau tidak ketemu atau memutar terlalu jauh. */
        public double[] path(double la1, double lo1, double la2, double lo2) {
            double w = (1 << 14) * (double) MapTile.EXTENT;
            double x1 = MapTile.wx(lo1) * w, y1 = MapTile.wy(la1) * w, x2 = MapTile.wx(lo2) * w, y2 = MapTile.wy(la2) * w;
            double unit = RunEngine.hav(la1, lo1, la1, lo1 + 360 / w), air = Math.hypot(x2 - x1, y2 - y1);
            int a = nearest(x1, y1, 150 / unit), b = nearest(x2, y2, 150 / unit);
            if (a < 0 || b < 0) return null;
            double limit = air * 4 + 400 / unit;
            double[] dist = new double[xy.size()]; Arrays.fill(dist, Double.MAX_VALUE);
            int[] from = new int[xy.size()]; Arrays.fill(from, -1);
            PriorityQueue<double[]> q = new PriorityQueue<>(Comparator.comparingDouble((double[] v) -> v[0]));
            dist[a] = 0; q.add(new double[]{0, a});
            while (!q.isEmpty()) {
                double[] h = q.poll(); int i = (int) h[1];
                if (i == b) break;
                double base = dist[i];
                if (h[0] > limit) return null;
                for (int[] e : to.get(i)) {
                    double d = base + e[1];
                    if (d >= dist[e[0]]) continue;
                    dist[e[0]] = d; from[e[0]] = i;
                    q.add(new double[]{d + Math.hypot(xy.get(e[0])[0] - xy.get(b)[0], xy.get(e[0])[1] - xy.get(b)[1]), e[0]});
                }
            }
            if (dist[b] == Double.MAX_VALUE) return null;
            ArrayDeque<double[]> o = new ArrayDeque<>();
            for (int i = b; i >= 0; i = from[i]) o.addFirst(new double[]{MapTile.lat(xy.get(i)[1] / w), MapTile.lon(xy.get(i)[0] / w)});
            double[] r = new double[o.size() * 2]; int k = 0;
            for (double[] v : o) { r[k++] = v[0]; r[k++] = v[1]; }
            return r;
        }

        public int size() { return main.cardinality(); }
    }
}
