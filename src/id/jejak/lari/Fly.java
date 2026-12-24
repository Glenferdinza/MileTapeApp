package id.jejak.lari;

import android.graphics.*;
import android.media.*;
import android.view.Surface;
import java.io.*;
import java.util.*;

/** Tayangan ulang satu lari: kamera miring turun ke titik mulai, mengikuti rute, lalu naik melihat semuanya. Dipakai layar dan pembuat video. */
final class Fly {
    /** @param want petak ini diperlukan; false = cukup kalau sudah ada */
    interface Tiles { Bitmap at(int z, int x, int y, boolean want); }

    private static final int N = 700;
    private static final double IN = 2.0, OUT = 2.4, HOLD = 0.8;
    final double secs;
    private final Db.Run run; private final Tiles tiles;
    private final double[] wx = new double[N], wy = new double[N], cx, cy, head; private final boolean[] cut = new boolean[N]; private final long[] ms = new long[N];
    private final double midX, midY, spanX, spanY, follow, metre, dist;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bmp = new Paint(Paint.FILTER_BITMAP_FLAG);

    Fly(Db.Run run, List<RunEngine.Pt> pts, Tiles tiles) {
        this.run = run; this.tiles = tiles;
        // Titik diambil ulang berjarak sama supaya kecepatan kamera rata.
        int n = pts.size(); double[] len = new double[n];
        for (int i = 1; i < n; i++) len[i] = len[i - 1] + Math.max(1e-6, between(pts.get(i - 1), pts.get(i)));
        double all = Math.max(1, len[n - 1]), x0 = 1, x1 = 0, y0 = 1, y1 = 0; int j = 1;
        for (int i = 0; i < N; i++) {
            double at = all * i / (N - 1); while (j < n - 1 && len[j] < at) j++;
            RunEngine.Pt a = pts.get(j - 1), b = pts.get(j); double f = Math.max(0, Math.min(1, (at - len[j - 1]) / (len[j] - len[j - 1])));
            wx[i] = MapTile.wx(a.lon + (b.lon - a.lon) * f); wy[i] = MapTile.wy(a.lat + (b.lat - a.lat) * f); ms[i] = Math.round(a.m + (b.m - a.m) * f); cut[i] = a.seg != b.seg;
            x0 = Math.min(x0, wx[i]); x1 = Math.max(x1, wx[i]); y0 = Math.min(y0, wy[i]); y1 = Math.max(y1, wy[i]);
        }
        midX = (x0 + x1) / 2; midY = (y0 + y1) / 2; spanX = Math.max(1e-7, x1 - x0); spanY = Math.max(1e-7, y1 - y0); dist = all;
        metre = 1 / (40075017 * Math.cos(Math.toRadians(pts.get(0).lat)));
        cx = smooth(wx, 14); cy = smooth(wy, 14);
        double[] h = new double[N];
        for (int i = 0; i < N; i++) { int a = Math.max(0, i - 12), b = Math.min(N - 1, i + 20); double r = Math.atan2(cx[b] - cx[a], -(cy[b] - cy[a])); if (i > 0) while (r - h[i - 1] > Math.PI) r -= 2 * Math.PI; if (i > 0) while (r - h[i - 1] < -Math.PI) r += 2 * Math.PI; h[i] = r; }
        head = smooth(smooth(h, 45), 45);
        follow = Math.max(8, Math.min(18, all / 1000 * 2.4)); secs = IN + follow + OUT + HOLD;
    }
    private static double between(RunEngine.Pt a, RunEngine.Pt b) { double k = 111195; return Math.hypot((b.lat - a.lat) * k, (b.lon - a.lon) * k * Math.cos(Math.toRadians(a.lat))); }
    private static double[] smooth(double[] a, int r) {
        double[] o = new double[N];
        for (int i = 0; i < N; i++) { double s = 0; int c = 0; for (int k = Math.max(0, i - r); k <= Math.min(N - 1, i + r); k++) { s += a[k]; c++; } o[i] = s / c; }
        return o;
    }
    private static double ease(double x) { x = Math.max(0, Math.min(1, x)); return x * x * x * (x * (x * 6 - 15) + 10); }
    private static double mix(double a, double b, double f) { return a + (b - a) * f; }
    private static double at(double[] a, double i) { int k = (int) Math.min(N - 2, i); return mix(a[k], a[k + 1], i - k); }

    // Keadaan kamera untuk satu gambar
    private double tx, ty, scale, co, si, tc, ts, D; private float mx, my, W, H;
    /** Titik dunia ke layar: {x, y, perbesaran}. Perbesaran <= 0 berarti di belakang kamera. */
    private void spot(double x, double y, float[] o) {
        double u = (x - tx) * scale, v = (y - ty) * scale, a = u * co + v * si, b = -u * si + v * co, z = D - b * ts;
        if (z < D * 0.12) { o[2] = 0; return; }
        o[0] = (float) (mx + D * a / z); o[1] = (float) (my + D * b * tc / z); o[2] = (float) (D / z);
    }

    /** @param t detik sejak mulai  @param d piksel per dp  @param low ruang di bawah untuk tombol */
    void draw(Canvas c, float w, float h, float d, double t, float top, float low) {
        double[] cam = aim(w, h, d, t, top, low); double f = cam[0], i = cam[1], zoom = cam[2];
        c.drawColor(Ui.bg); ground(c, level(zoom));
        // Jauh di depan memudar ke warna latar.
        p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, h * 0.07f, 0, h * 0.32f, Ui.bg, Ui.a(Ui.bg, 0), Shader.TileMode.CLAMP)); c.drawRect(0, 0, w, h * 0.32f, p); p.setShader(null);
        line(c, 0, N - 1, 4 * d, Ui.a(Ui.fg, 90), true);
        line(c, 0, i, 9.5f * d, Ui.INK, false); line(c, 0, i, 6 * d, Ui.AC, false);
        float[] q = new float[3]; spot(wx[0], wy[0], q); if (q[2] > 0) ring(c, q, 7 * d, Ui.fg, Ui.bg);
        double km = run.dist * f;
        for (int k = 1; k <= (int) (run.dist / 1000) && k * 1000 <= km; k++) { int step = run.dist > 25000 ? 5 : run.dist > 12000 ? 2 : 1; if (k % step == 0) { double n = k * 1000 / run.dist * (N - 1); spot(at(wx, n), at(wy, n), q); if (q[2] > 0.3f) pin(c, q, d * Math.min(1.25f, Math.max(0.6f, q[2])), "" + k); } }
        spot(at(wx, i), at(wy, i), q); if (q[2] > 0) ring(c, q, 10 * d, Ui.PAPER, Ui.AC);
        hud(c, w, h, d, low, km, (long) at2(i));
    }
    /** Arahkan kamera untuk detik t. @return {bagian rute, indeks titik, zoom} */
    private double[] aim(float w, float h, float d, double t, float top, float low) {
        W = w; H = h; double f = Math.max(0, Math.min(1, (t - IN) / follow)), i = f * (N - 1), near = ease((t - 0.3) / (IN - 0.3)) * (1 - ease((t - IN - follow) / OUT));
        double side = 256 * d, tilt = Math.toRadians(mix(38, 56, near)), wide = Math.log(Math.min(w * 0.74 / spanX, (h - top - low) * 0.62 / (spanY * Math.cos(tilt))) / side) / Math.log(2);
        // Mendekat sampai laju di layar masih nyaman dilihat.
        double close = Math.max(wide, Math.min(16.4, Math.log(150 * d / (dist / follow * metre) / side) / Math.log(2)));
        double zoom = Math.max(3, Math.min(17, mix(Math.min(16.4, wide), close, near))), turn = at(head, i) * near;
        scale = side * Math.pow(2, zoom); tx = mix(midX, at(cx, i), near); ty = mix(midY, at(cy, i), near);
        co = Math.cos(turn); si = Math.sin(turn); tc = Math.cos(tilt); ts = Math.sin(tilt); D = h * 1.3; mx = w / 2; my = (float) mix(top + (h - top - low) * 0.5, h * 0.58, near);
        return new double[]{f, i, zoom};
    }
    private static int level(double zoom) { return (int) Math.max(5, Math.min(17, Math.round(zoom))); }
    /** Pesan petak untuk detik t tanpa menggambar. @return jumlah yang belum siap */
    int warm(float w, float h, float d, double t, float top, float low) { lack = 0; ground(null, level(aim(w, h, d, t, top, low)[2])); return lack; }
    private int lack;
    private double at2(double i) { long end = Math.max(1, ms[N - 1]); int k = (int) Math.min(N - 2, i); return mix(ms[k], ms[k + 1], i - k) * run.moving / end; }

    private void ground(Canvas c, int lv) {
        Matrix m = new Matrix(); m.setValues(new float[]{(float) D, (float) (-mx * ts), (float) (mx * D), 0, (float) (D * tc - my * ts), (float) (my * D), 0, (float) -ts, (float) D});
        Matrix r = new Matrix(); r.setValues(new float[]{(float) co, (float) si, 0, (float) -si, (float) co, 0, 0, 0, 1}); m.preConcat(r);
        int far = Math.max(3, lv - 1); double n = 1 << far, cell = scale / n, reach = 2.8 * H / scale;
        if (c != null) { c.save(); c.concat(m); }
        for (int x = (int) Math.max(0, (tx - reach) * n); x <= Math.min(n - 1, (tx + reach) * n); x++) for (int y = (int) Math.max(0, (ty - reach) * n); y <= Math.min(n - 1, (ty + reach) * n); y++) {
            double near = see(x / n, y / n, 1 / n); if (near == -9) continue;
            if (near < -0.55 * H) { tile(c, far, x, y); continue; }
            int k = 1 << lv - far; double b = n * k;
            for (int j = 0; j < k * k; j++) { int xx = x * k + j % k, yy = y * k + j / k; if (see(xx / b, yy / b, 1 / b) != -9) tile(c, lv, xx, yy); }
        }
        if (c != null) c.restore();
    }
    /** @return jarak ke depan bagian terdekat petak, atau -9 kalau tidak terlihat */
    private double see(double x, double y, double s) {
        double best = -1e9; int left = 0, right = 0, back = 0, fwd = 0;
        for (int i = 0; i < 4; i++) {
            double u = (x + (i & 1) * s - tx) * scale, v = (y + (i >> 1) * s - ty) * scale, a = u * co + v * si, b = -u * si + v * co, z = Math.max(D * 0.1, D - b * ts), e = W / 2 * z / D;
            if (a < -e) left++; if (a > e) right++; if (b > 0.75 * H) back++; if (b < -2.4 * H) fwd++; best = Math.max(best, b);
        }
        return left == 4 || right == 4 || back == 4 || fwd == 4 ? -9 : best == -9 ? -8.9 : best;
    }
    private void tile(Canvas c, int z, int x, int y) {
        double n = 1 << z; float l = (float) ((x / n - tx) * scale), t = (float) ((y / n - ty) * scale), s = (float) (scale / n);
        for (int up = 0; up <= 5 && z - up >= 3; up++) {
            Bitmap b = tiles.at(z - up, x >> up, y >> up, up == 0); if (c == null) { if (b == null) lack++; return; } if (b == null) continue;
            int k = b.getWidth() >> up, m = (1 << up) - 1; c.drawBitmap(b, new Rect((x & m) * k, (y & m) * k, ((x & m) + 1) * k, ((y & m) + 1) * k), new RectF(l, t, l + s + 1, t + s + 1), bmp); return;
        }
    }

    /** Garis di permukaan: makin jauh makin tipis. */
    private void line(Canvas c, int from, double to, float w, int color, boolean thin) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(thin ? Paint.Cap.BUTT : Paint.Cap.ROUND); p.setColor(color); float[] a = new float[3], b = new float[3]; spot(wx[from], wy[from], a);
        for (int i = from + 1; i <= Math.ceil(to); i++) {
            double k = Math.min(i, to); spot(at(wx, k), at(wy, k), b);
            if (i < to && !cut[i] && !cut[i + 1] && a[2] > 0 && b[2] > 0 && Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]) < w * 0.6f) continue; // terlalu pendek untuk terlihat
            if (a[2] > 0 && b[2] > 0 && !cut[i] && (a[1] < H * 1.3 || b[1] < H * 1.3)) { p.setStrokeWidth(w * Math.min(2.2f, (a[2] + b[2]) / 2)); c.drawLine(a[0], a[1], b[0], b[1], p); }
            float[] q = a; a = b; b = q;
        }
    }
    private void ring(Canvas c, float[] q, float r, int out, int in) { p.setStyle(Paint.Style.FILL); p.setColor(Ui.INK); c.drawCircle(q[0], q[1], r * 1.2f, p); p.setColor(out); c.drawCircle(q[0], q[1], r, p); p.setColor(in); c.drawCircle(q[0], q[1], r * 0.6f, p); }
    /** Penanda km berdiri tegak di atas permukaan. */
    private void pin(Canvas c, float[] q, float d, String s) {
        float y = q[1] - 30 * d; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(Ui.INK); c.drawLine(q[0], q[1], q[0], y, p);
        p.setStyle(Paint.Style.FILL); c.drawCircle(q[0], y, 14.5f * d, p); p.setColor(Ui.PAPER); c.drawCircle(q[0], y, 12.5f * d, p); p.setColor(Ui.INK); p.setTypeface(Ui.semi); p.setTextSize(14 * d); p.setTextAlign(Paint.Align.CENTER); c.drawText(s, q[0], y + 5 * d, p); p.setTextAlign(Paint.Align.LEFT);
    }

    private void hud(Canvas c, float w, float h, float d, float low, double m, long t) {
        float y = h - low, up = y - 190 * d; p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, up, 0, y - 60 * d, Ui.a(Ui.bg, 0), Ui.a(Ui.bg, 235), Shader.TileMode.CLAMP)); c.drawRect(0, up, w, h, p); p.setShader(null);
        text(c, MapStore.CREDIT, 20 * d, y - 12 * d, Ui.reg, 10.5f * d, Ui.a(Ui.fg, 190));
        String s = Fmt.km(m); text(c, s, 20 * d, y - 78 * d, Ui.semi, 60 * d, Ui.fg); float a = p.measureText(s); text(c, "km", 28 * d + a, y - 78 * d, Ui.med, 20 * d, Ui.fg);
        text(c, Fmt.time(t), 20 * d, y - 44 * d, Ui.semi, 22 * d, Ui.fg); text(c, m > 100 ? Fmt.pace(t / m) + " /km" : "", 130 * d, y - 44 * d, Ui.semi, 22 * d, Ui.fg);
        String day = Fmt.date(run.started, "d MMM yyyy"); p.setTypeface(Ui.reg); p.setTextSize(15 * d); text(c, day, w - 20 * d - p.measureText(day), y - 44 * d, Ui.reg, 15 * d, Ui.a(Ui.fg, 215));
    }
    private void text(Canvas c, String s, float x, float y, Typeface f, float z, int color) { p.setStyle(Paint.Style.FILL); p.setTypeface(f); p.setTextSize(z); p.setColor(color); c.drawText(s, x, y, p); }

    // ---------- Video ----------

    /** Tulis MP4 720 x 1280. Panggil di luar thread utama. @param go dipanggil dengan 0 sampai 1, balasan false = batal */
    boolean film(File out, java.util.function.Predicate<Float> go) throws IOException {
        int w = 720, h = 1280, fps = 30, n = (int) (secs * fps); MediaCodec e = MediaCodec.createEncoderByType("video/avc"); MediaMuxer x = null; Surface s = null; boolean on = false, done = false;
        try {
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface); f.setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000); f.setInteger(MediaFormat.KEY_FRAME_RATE, fps); f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1); f.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
            e.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); s = e.createInputSurface(); e.start(); on = true;
            x = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); MediaCodec.BufferInfo b = new MediaCodec.BufferInfo(); int track = -1, got = 0;
            for (int i = 0; i <= n; ) {
                if (i < n) {
                    if (!go.test(i / (float) n)) return false;
                    Canvas c = s.lockHardwareCanvas(); try { draw(c, w, h, w / 411f, i / (double) fps, 0, 24 * w / 411f); } finally { s.unlockCanvasAndPost(c); }
                } else e.signalEndOfInputStream();
                i++;
                // Tunggu gambar ini keluar dari penyandi sebelum mengirim yang berikutnya, supaya tidak ada yang terlewat. Waktunya dihitung dari urutan.
                for (int idle = 0; got < i || i > n; ) {
                    int k = e.dequeueOutputBuffer(b, 20000);
                    if (k == MediaCodec.INFO_TRY_AGAIN_LATER) { if (i <= n && ++idle > 4 || idle++ > 150) break; continue; }
                    if (k == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = x.addTrack(e.getOutputFormat()); x.start(); continue; }
                    if (k < 0) continue;
                    if (b.size > 0 && track >= 0 && (b.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) { b.presentationTimeUs = got++ * 1_000_000L / fps; x.writeSampleData(track, e.getOutputBuffer(k), b); }
                    e.releaseOutputBuffer(k, false);
                    if ((b.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) { done = true; break; }
                }
                if (done) break;
            }
            if (got < n * 0.9) throw new IOException("video hanya " + got + " dari " + n);
            x.stop(); return true;
        } catch (IllegalStateException | IllegalArgumentException q) { throw new IOException(q); }
        finally { if (on) try { e.stop(); } catch (IllegalStateException ignored) { } e.release(); if (s != null) s.release(); if (x != null) try { x.release(); } catch (IllegalStateException ignored) { } }
    }
}
