package id.jejak.lari;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Gambar garis rute. Dipakai layar lari, detail, daftar riwayat, dan gambar share. */
final class Track extends View {
    List<RunEngine.Pt> pts = new ArrayList<>();
    boolean live;
    String thumb;
    private final float dp = getResources().getDisplayMetrics().density;

    Track(Context c) { super(c); }

    @Override protected void onDraw(Canvas c) {
        if (thumb != null) { drawThumb(c); return; }
        float p = 28 * dp;
        draw(c, pts, p, p, getWidth() - p, getHeight() - p - 14 * dp, 5 * dp, Ui.fg, Ui.bg, live);
        scale(c);
    }

    /** Tengah lat/lon, meter per derajat, lebar dan tinggi rute dalam meter. */
    private static double[] box(List<RunEngine.Pt> pts) {
        double a = 90, b = -90, l = 180, r = -180;
        for (RunEngine.Pt p : pts) { a = Math.min(a, p.lat); b = Math.max(b, p.lat); l = Math.min(l, p.lon); r = Math.max(r, p.lon); }
        double my = 111195, mx = my * Math.cos(Math.toRadians((a + b) / 2));
        return new double[]{(a + b) / 2, (l + r) / 2, my, mx, Math.max(60, (r - l) * mx), Math.max(60, (b - a) * my)};
    }

    static void draw(Canvas c, List<RunEngine.Pt> pts, float l, float t, float r, float b, float w, int fg, int bg, boolean live) { draw(c, pts, l, t, r, b, w, fg, bg, live, Ui.AC); }
    static void draw(Canvas c, List<RunEngine.Pt> pts, float l, float t, float r, float b, float w, int fg, int bg, boolean live, int line) {
        if (pts.isEmpty() || r <= l || b <= t) return;
        double[] x = box(pts);
        double s = Math.min((r - l) / x[4], (b - t) / x[5]);
        float cx = (l + r) / 2, cy = (t + b) / 2, px = 0, py = 0;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(line);
        Path path = new Path();
        int seg = -1;
        for (int i = 0; i < pts.size(); i++) {
            RunEngine.Pt q = pts.get(i);
            float qx = cx + (float) ((q.lon - x[1]) * x[3] * s), qy = cy - (float) ((q.lat - x[0]) * x[2] * s);
            if (q.seg != seg) { path.moveTo(qx, qy); seg = q.seg; }
            else if (Math.hypot(qx - px, qy - py) < w * 0.4 && i < pts.size() - 1) continue;
            else path.lineTo(qx, qy);
            px = qx; py = qy;
        }
        c.drawPath(path, p);
        RunEngine.Pt a = pts.get(0);
        // Awal: cincin. Akhir atau posisi sekarang: titik penuh.
        float ax = cx + (float) ((a.lon - x[1]) * x[3] * s), ay = cy - (float) ((a.lat - x[0]) * x[2] * s);
        p.setStyle(Paint.Style.FILL); p.setColor(fg); c.drawCircle(ax, ay, w * 1.25f, p);
        p.setColor(bg); c.drawCircle(ax, ay, w * 0.65f, p);
        float k = live ? 1.9f : 1.5f;
        p.setColor(bg); c.drawCircle(px, py, w * k, p);
        p.setColor(live ? Ui.AC : fg); c.drawCircle(px, py, w * (k - 0.5f), p);
    }

    private void scale(Canvas c) {
        if (pts.isEmpty()) return;
        float p = 28 * dp;
        double[] x = box(pts);
        double s = Math.min((getWidth() - 2 * p) / x[4], (getHeight() - 2 * p - 14 * dp) / x[5]);
        int m = 10;
        for (int v : new int[]{20, 50, 100, 200, 500, 1000, 2000, 5000}) if (v * s < 96 * dp) m = v;
        float y = getHeight() - 16 * dp, x0 = 18 * dp, x1 = x0 + (float) (m * s);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setColor(Ui.dim()); q.setStrokeWidth(1.5f * dp);
        c.drawLine(x0, y, x1, y, q); c.drawLine(x0, y - 4 * dp, x0, y, q); c.drawLine(x1, y - 4 * dp, x1, y, q);
        q.setTypeface(Ui.med); q.setTextSize(12 * dp);
        c.drawText(m >= 1000 ? m / 1000 + " km" : m + " m", x1 + 6 * dp, y + 1 * dp, q);
    }

    /** Versi mini rute untuk daftar: maksimal 60 titik, koordinat 0 sampai 100. */
    static String thumb(List<RunEngine.Pt> pts) {
        if (pts.size() < 2) return "";
        double[] x = box(pts);
        double s = 100 / Math.max(x[4], x[5]);
        StringBuilder b = new StringBuilder();
        int n = Math.min(60, pts.size()), seg = -1;
        for (int i = 0; i < n; i++) {
            RunEngine.Pt q = pts.get((int) ((long) i * (pts.size() - 1) / (n - 1)));
            if (q.seg != seg) { b.append("M "); seg = q.seg; }
            b.append(Math.round(50 + (q.lon - x[1]) * x[3] * s)).append(' ').append(Math.round(50 - (q.lat - x[0]) * x[2] * s)).append(' ');
        }
        return b.toString().trim();
    }

    private void drawThumb(Canvas c) {
        if (thumb.isEmpty()) return;
        String[] a = thumb.split(" ");
        float p = 9 * dp, s = (Math.min(getWidth(), getHeight()) - 2 * p) / 100;
        Path path = new Path();
        boolean move = true;
        for (int i = 0; i + 1 < a.length; i += 2) {
            if (a[i].equals("M")) { move = true; i++; }
            float x = p + Integer.parseInt(a[i]) * s, y = p + Integer.parseInt(a[i + 1]) * s;
            if (move) path.moveTo(x, y); else path.lineTo(x, y);
            move = false;
        }
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(2.5f * dp); q.setStrokeCap(Paint.Cap.ROUND); q.setStrokeJoin(Paint.Join.ROUND); q.setColor(Ui.ac());
        c.drawPath(path, q);
    }
}
