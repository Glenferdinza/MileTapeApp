package id.jejak.lari;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class Share {
    static final int W = 1080, H = 1350;

    /** Garis rute tanpa peta, jadi lokasinya tidak ikut terlihat. Foto digelapkan rata supaya angkanya terbaca. */
    static Bitmap image(Db.Run r, List<RunEngine.Pt> pts, Bitmap photo, boolean story) {
        int h = story ? 1920 : H, y = story ? 390 : 0; // di story, bagian bawah tertutup tombol aplikasi
        Bitmap b = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Ui.INK);
        if (photo != null) {
            float k = Math.max(W / (float) photo.getWidth(), h / (float) photo.getHeight()), w = photo.getWidth() * k, t = photo.getHeight() * k;
            c.drawBitmap(photo, null, new RectF((W - w) / 2, (h - t) / 2, (W + w) / 2, (h + t) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
            c.drawColor(Ui.a(Ui.INK, 125));
        }
        if (story) Track.draw(c, pts, 150, 330, W - 150, 1120, 15, Ui.PAPER, Ui.INK, false); else Track.draw(c, pts, 130, 190, W - 130, 800, 14, Ui.PAPER, Ui.INK, false);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        text(c, p, Fmt.date(r.started, "EEEE, d MMMM yyyy"), 80, story ? 250 : 110, 36, Ui.med, Ui.a(Ui.PAPER, 225));
        String km = Fmt.km(r.dist);
        text(c, p, km, 72, 1110 + y, 220, Ui.semi, Ui.PAPER);
        float w = p.measureText(km);
        text(c, p, "km", 72 + w + 24, 1110 + y, 72, Ui.med, photo == null ? Ui.AC : Ui.PAPER);
        text(c, p, Fmt.time(r.moving), 80, 1230 + y, 64, Ui.semi, Ui.PAPER);
        text(c, p, "Waktu", 80, 1282 + y, 34, Ui.reg, Ui.a(Ui.PAPER, 215));
        text(c, p, Fmt.pace(r.moving / r.dist) + " /km", 460, 1230 + y, 64, Ui.semi, Ui.PAPER);
        text(c, p, "Pace rata-rata", 460, 1282 + y, 34, Ui.reg, Ui.a(Ui.PAPER, 215));
        return b;
    }

    static Bitmap recap(Recap r) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(Ui.INK);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        text(c, p, "Lari " + r.title, 80, 140, 52, Ui.semi, Ui.PAPER);
        String km = Fmt.km1(r.dist);
        text(c, p, km, 72, 400, 230, Ui.semi, Ui.PAPER);
        float w = p.measureText(km);
        text(c, p, "km", 72 + w + 24, 400, 72, Ui.med, Ui.AC);
        Ui.Bars.draw(c, new RectF(80, 500, W - 80, 1060), r.bars, r.labels, 30, Ui.PAPER, false);
        float x = 80;
        for (String[] s : new String[][]{{"" + r.runs, "Lari"}, {Fmt.hours(r.moving), "Waktu"}, {Fmt.pace(r.moving / r.dist), "Pace rata-rata"}}) {
            text(c, p, s[0], x, 1200, 60, Ui.semi, Ui.PAPER);
            text(c, p, s[1], x, 1254, 34, Ui.reg, Ui.a(Ui.PAPER, 180));
            x += 310;
        }
        return b;
    }

    private static void text(Canvas c, Paint p, String s, float x, float y, float size, Typeface t, int color) {
        p.setTypeface(t); p.setTextSize(size); p.setColor(color); c.drawText(s, x, y, p);
    }

    private static File file(Context c, Db.Run r, String ext) {
        File d = new File(c.getCacheDir(), "share");
        d.mkdirs();
        return new File(d, "lari-" + Fmt.date(r.started, "yyyy-MM-dd-HHmm") + ext);
    }

    static void png(Activity a, Db.Run r, Bitmap b, Runnable fail) { png(a, file(a, r, ".png"), b, fail); }

    static void png(Activity a, String name, Bitmap b, Runnable fail) {
        File d = new File(a.getCacheDir(), "share");
        d.mkdirs();
        png(a, new File(d, name + ".png"), b, fail);
    }

    private static void png(Activity a, File f, Bitmap b, Runnable fail) {
        new Thread(() -> {
            try (OutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            catch (IOException e) { a.runOnUiThread(fail); return; }
            a.runOnUiThread(() -> send(a, f, "image/png"));
        }).start();
    }

    static void gpx(Activity a, Db.Run r, List<RunEngine.Pt> pts, double trim, Runnable fail) {
        File f = file(a, r, trim > 0 ? "-samar.gpx" : ".gpx");
        try (OutputStream o = new FileOutputStream(f)) {
            o.write(Fmt.gpx(pts, "Lari " + Fmt.date(r.started, "d MMMM yyyy"), trim).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) { fail.run(); return; }
        send(a, f, "application/gpx+xml");
    }

    private static void send(Activity a, File f, String type) {
        Uri u = new Uri.Builder().scheme("content").authority("id.jejak.lari.files").path(f.getName()).build();
        Intent i = new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(f.getName(), u));
        a.startActivity(Intent.createChooser(i, null));
    }
}
