package id.jejak.lari;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Sampul lagu dan album: diunduh seukuran tampilannya, lalu disimpan di memori dan cache. */
final class Art {
    private static final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 10)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService pool = Executors.newFixedThreadPool(3);
    private static final Handler h = new Handler(Looper.getMainLooper());

    /** Server gambar Google mengirim ukuran apa pun yang diminta di ujung alamat. */
    private static String sized(String u, int px) { return u.contains("googleusercontent.com") || u.contains("ggpht.com") ? u.replaceFirst("=[^=/]*$", "") + "=w" + px + "-h" + px + "-l90-rj" : u; }

    static void into(ImageView v, String url, int px) {
        String k = url == null || url.isEmpty() ? "" : sized(url, px);
        if (k.equals(v.getTag())) return;
        v.setTag(k); v.setImageDrawable(null);
        if (k.isEmpty()) return;
        Bitmap m = mem.get(k);
        if (m != null) { v.setImageBitmap(m); return; }
        Context c = v.getContext().getApplicationContext();
        pool.execute(() -> {
            if (!k.equals(v.getTag())) return; // baris sudah dipakai lagu lain
            Bitmap b = get(c, k, px);
            if (b != null) h.post(() -> { if (k.equals(v.getTag())) { v.setImageBitmap(b); if (android.animation.ValueAnimator.areAnimatorsEnabled()) { v.setImageAlpha(255); v.setAlpha(0f); v.animate().alpha(1).setDuration(160); } } });
        });
    }

    static void get(Context c, String url, int px, Consumer<Bitmap> then) {
        if (url == null || url.isEmpty()) return;
        Context a = c.getApplicationContext();
        pool.execute(() -> { Bitmap b = get(a, sized(url, px), px); if (b != null) h.post(() -> then.accept(b)); });
    }

    private static Bitmap get(Context c, String k, int px) {
        Bitmap b = mem.get(k);
        if (b != null) return b;
        File d = new File(c.getCacheDir(), "art"), f = new File(d, Integer.toHexString(k.hashCode()) + "_" + k.length());
        try {
            byte[] raw;
            if (f.exists()) try (InputStream in = new FileInputStream(f)) { raw = in.readAllBytes(); }
            else {
                HttpURLConnection h = (HttpURLConnection) new URL(k).openConnection();
                h.setConnectTimeout(8000); h.setReadTimeout(12000);
                try (InputStream in = h.getInputStream()) { raw = in.readAllBytes(); } finally { h.disconnect(); }
                d.mkdirs();
                File t = new File(d, f.getName() + "." + Thread.currentThread().getId());
                try (OutputStream o = new FileOutputStream(t)) { o.write(raw); }
                t.renameTo(f);
            }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            int s = 1; while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= px) s *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = s; o.inPreferredConfig = Bitmap.Config.RGB_565;
            b = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            if (b != null) mem.put(k, b); else f.delete();
        } catch (IOException | RuntimeException e) { android.util.Log.d("jejak", "sampul " + e); }
        return b;
    }

    /** Cache sampul dibatasi 40 MB. */
    static void trim(Context c) {
        File[] l = new File(c.getCacheDir(), "art").listFiles(); if (l == null) return;
        long n = 0; for (File f : l) n += f.length();
        java.util.Arrays.sort(l, java.util.Comparator.comparingLong(File::lastModified));
        for (File f : l) { if (n < 40 << 20) break; n -= f.length(); f.delete(); }
    }
}
