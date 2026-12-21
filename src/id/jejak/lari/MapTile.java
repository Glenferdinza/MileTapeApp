package id.jejak.lari;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Petak peta. Membaca petak vektor OpenMapTiles, membuang gedung dan hal lain yang tidak dipakai pelari,
 *  lalu menyimpannya dalam bentuk ringkas. Tanpa kelas Android supaya bisa dipakai alat paket dan tes. */
public final class MapTile {
    public static final int WATER = 0, GREEN = 1, STREAM = 2, SMALL = 3, PATH = 4, MID = 5, BIG = 6, RAIL = 7, BORDER = 8, STREET = 9, PLACE = 10;
    public static final int EXTENT = 4096;

    public static final class Feat {
        public int kind, rank;                 // rank hanya untuk PLACE, kecil = penting
        public String name;
        public int[][] parts;                  // x,y berselang-seling, 0 sampai EXTENT
    }

    public final List<Feat> feats = new ArrayList<>();

    // ---------- Baca petak vektor (protobuf) ----------

    private static final class In {
        final byte[] b; int p, end;
        In(byte[] b, int p, int end) { this.b = b; this.p = p; this.end = end; }
        boolean more() { return p < end; }
        long var() { long r = 0; for (int s = 0; s < 64; s += 7) { byte x = b[p++]; r |= (long) (x & 127) << s; if (x >= 0) return r; } throw new IllegalStateException("varint"); }
        In sub() { int n = (int) var(); if (n < 0 || p + n > end) throw new IllegalStateException("panjang"); In i = new In(b, p, p + n); p += n; return i; }
        String str() { In i = sub(); return new String(b, i.p, i.end - i.p, StandardCharsets.UTF_8); }
        void skip(int wire) { if (wire == 0) var(); else if (wire == 1) p += 8; else if (wire == 2) sub(); else if (wire == 5) p += 4; else throw new IllegalStateException("wire"); }
    }

    /** @param shift buang sekian bit ketelitian; petak zoom kecil tidak butuh ketelitian penuh. */
    public static MapTile fromMvt(byte[] raw, int z, int shift) {
        MapTile t = new MapTile();
        In in = new In(raw, 0, raw.length);
        while (in.more()) {
            int tag = (int) in.var();
            if (tag >> 3 == 3 && (tag & 7) == 2) t.layer(in.sub(), z, shift); else in.skip(tag & 7);
        }
        t.feats.sort(Comparator.comparingInt((Feat f) -> f.kind).thenComparingInt(f -> f.rank));
        return t;
    }

    private void layer(In in, int z, int shift) {
        String name = ""; int extent = 4096;
        List<In> fs = new ArrayList<>(); List<String> keys = new ArrayList<>(); List<Object> vals = new ArrayList<>();
        while (in.more()) {
            int tag = (int) in.var();
            switch (tag >> 3) {
                case 1: name = in.str(); break;
                case 2: fs.add(in.sub()); break;
                case 3: keys.add(in.str()); break;
                case 4: vals.add(value(in.sub())); break;
                case 5: extent = (int) in.var(); break;
                default: in.skip(tag & 7);
            }
        }
        if (!USED.contains(name)) return;
        for (In f : fs) {
            Map<String, Object> a = new HashMap<>(); In geo = null; int type = 0;
            while (f.more()) {
                int tag = (int) f.var();
                if (tag >> 3 == 2) { In s = f.sub(); while (s.more()) { int k = (int) s.var(), v = (int) s.var(); a.put(keys.get(k), vals.get(v)); } }
                else if (tag >> 3 == 3) type = (int) f.var();
                else if (tag >> 3 == 4) geo = f.sub();
                else f.skip(tag & 7);
            }
            Feat o = pick(name, a, z);
            if (o == null || geo == null) continue;
            boolean want = o.kind <= GREEN ? type == 3 : o.kind == PLACE ? type == 1 : type == 2;
            if (!want) continue;
            o.parts = geometry(geo, extent, shift, type);
            if (o.parts.length > 0) feats.add(o);
        }
    }

    private static final Set<String> USED = new HashSet<>(Arrays.asList("water", "waterway", "landcover", "park", "landuse", "transportation", "transportation_name", "place", "boundary"));

    private static Object value(In v) {
        Object o = "";
        while (v.more()) {
            int tag = (int) v.var();
            if (tag >> 3 == 1) o = v.str();
            else if ((tag & 7) == 0) { long n = v.var(); o = tag >> 3 == 6 ? (n >>> 1) ^ -(n & 1) : n; }
            else v.skip(tag & 7);
        }
        return o;
    }

    private static String s(Map<String, Object> a, String k) { Object o = a.get(k); return o == null ? "" : o.toString(); }
    private static int n(Map<String, Object> a, String k, int def) { Object o = a.get(k); return o instanceof Long ? ((Long) o).intValue() : def; }

    private static Feat pick(String layer, Map<String, Object> a, int z) {
        Feat f = new Feat();
        String c = s(a, "class");
        switch (layer) {
            case "water": f.kind = WATER; return f;
            case "waterway": f.kind = STREAM; return "tunnel".equals(s(a, "brunnel")) ? null : f;
            case "landcover": f.kind = GREEN; return c.equals("wood") || c.equals("grass") && z >= 12 ? f : null;
            case "park": f.kind = GREEN; return z >= 9 ? f : null;
            case "landuse": f.kind = GREEN; return z >= 12 && (c.equals("pitch") || c.equals("cemetery") || c.equals("track") || c.equals("stadium")) ? f : null;
            case "boundary": f.kind = BORDER; return n(a, "admin_level", 9) <= 4 && n(a, "maritime", 0) == 0 ? f : null;
            case "transportation":
                if (c.endsWith("_construction") || c.equals("ferry") || c.equals("aerialway")) return null;
                f.kind = c.equals("motorway") || c.equals("trunk") || c.equals("primary") ? BIG : c.equals("secondary") || c.equals("tertiary") ? MID
                        : c.equals("path") || c.equals("track") ? PATH : c.equals("rail") || c.equals("transit") ? RAIL : c.equals("pier") ? PATH : SMALL;
                return f;
            case "transportation_name":
                f.kind = STREET; f.name = s(a, "name");
                return z >= 12 && !f.name.isEmpty() ? f : null;
            case "place":
                f.kind = PLACE; f.name = s(a, "name:id").isEmpty() ? s(a, "name") : s(a, "name:id");
                int base = c.equals("country") ? 0 : c.equals("state") || c.equals("province") ? 10 : c.equals("city") ? 20 : c.equals("town") ? 40 : c.equals("suburb") || c.equals("village") ? 60 : c.equals("island") ? 50 : 80;
                f.rank = base + Math.min(19, n(a, "rank", 19));
                return f.name.isEmpty() || c.equals("continent") ? null : f;
            default: return null;
        }
    }

    private static int[][] geometry(In g, int extent, int shift, int type) {
        List<int[]> out = new ArrayList<>();
        int[] cur = new int[64]; int n = 0, x = 0, y = 0;
        while (g.more()) {
            int c = (int) g.var(), cmd = c & 7, cnt = c >>> 3;
            if (cmd == 7) continue; // penutup poligon: jalur ditutup saat digambar
            for (int i = 0; i < cnt; i++) {
                int dx = (int) g.var(), dy = (int) g.var();
                x += (dx >>> 1) ^ -(dx & 1); y += (dy >>> 1) ^ -(dy & 1);
                if (cmd == 1) { flush(out, cur, n, type); n = 0; }
                int qx = (int) Math.round(x * (double) EXTENT / extent) >> shift << shift, qy = (int) Math.round(y * (double) EXTENT / extent) >> shift << shift;
                if (n >= 2 && cur[n - 2] == qx && cur[n - 1] == qy) continue;
                if (n + 2 > cur.length) cur = Arrays.copyOf(cur, n * 2);
                cur[n++] = qx; cur[n++] = qy;
            }
        }
        flush(out, cur, n, type);
        return out.toArray(new int[0][]);
    }

    private static void flush(List<int[]> out, int[] c, int n, int type) {
        if (n >= (type == 1 ? 2 : type == 2 ? 4 : 6)) out.add(Arrays.copyOf(c, n));
    }

    // ---------- Bentuk ringkas ----------

    public byte[] pack(int shift) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(shift);
        put(b, feats.size());
        for (Feat f : feats) {
            b.write(f.kind);
            if (f.kind == PLACE) b.write(f.rank);
            if (f.kind >= STREET) { byte[] s = f.name.getBytes(StandardCharsets.UTF_8); put(b, s.length); b.write(s, 0, s.length); }
            put(b, f.parts.length);
            for (int[] p : f.parts) {
                put(b, p.length / 2);
                int x = 0, y = 0;
                for (int i = 0; i < p.length; i += 2) {
                    int qx = p[i] >> shift, qy = p[i + 1] >> shift;
                    zig(b, qx - x); zig(b, qy - y); x = qx; y = qy;
                }
            }
        }
        Deflater d = new Deflater(9, true); d.setInput(b.toByteArray()); d.finish();
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] buf = new byte[8192];
        while (!d.finished()) o.write(buf, 0, d.deflate(buf));
        d.end();
        return o.toByteArray();
    }

    public static MapTile unpack(byte[] z) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(z.length * 3); byte[] buf = new byte[8192];
        try (InflaterInputStream i = new InflaterInputStream(new ByteArrayInputStream(z), new Inflater(true))) { for (int n; (n = i.read(buf)) > 0; ) o.write(buf, 0, n); }
        byte[] b = o.toByteArray();
        MapTile t = new MapTile();
        try {
            In in = new In(b, 1, b.length); int shift = b[0], n = (int) in.var();
            for (int k = 0; k < n; k++) {
                Feat f = new Feat(); f.kind = in.b[in.p++];
                if (f.kind == PLACE) f.rank = in.b[in.p++];
                if (f.kind >= STREET) f.name = in.str();
                f.parts = new int[(int) in.var()][];
                for (int i = 0; i < f.parts.length; i++) {
                    int[] p = f.parts[i] = new int[(int) in.var() * 2]; int x = 0, y = 0;
                    for (int j = 0; j < p.length; j += 2) {
                        int dx = (int) in.var(), dy = (int) in.var();
                        x += (dx >>> 1) ^ -(dx & 1); y += (dy >>> 1) ^ -(dy & 1); p[j] = x << shift; p[j + 1] = y << shift;
                    }
                }
                t.feats.add(f);
            }
        } catch (RuntimeException e) { throw new IOException("petak rusak", e); }
        return t;
    }

    private static void put(ByteArrayOutputStream b, int v) { while ((v & ~127) != 0) { b.write(v & 127 | 128); v >>>= 7; } b.write(v); }
    private static void zig(ByteArrayOutputStream b, int v) { put(b, v << 1 ^ v >> 31); }

    // ---------- Proyeksi ----------

    public static double wx(double lon) { return (lon + 180) / 360; }
    public static double wy(double lat) { double s = Math.sin(Math.toRadians(lat)); return 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI); }
    public static double lon(double wx) { return wx * 360 - 180; }
    public static double lat(double wy) { return Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * wy)))); }
}
