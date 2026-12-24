package id.jejak.lari;

import android.content.Context;
import android.media.MediaDataSource;
import java.io.*;
import java.net.*;
import java.util.*;

/** Audio online diunduh bertahap ke cache sambil diputar. Lagu yang sudah utuh diputar lagi tanpa internet. */
final class YtCache {
    private static final int CH = 256 * 1024;
    private static final Map<String, Load> live = new HashMap<>();

    static File dir(Context c) { File d = new File(c.getCacheDir(), "yt"); d.mkdirs(); return d; }
    static File ready(Context c, String vid) { File f = new File(dir(c), vid + ".m4a"); return f.exists() ? f : null; }

    static long size(Context c) { long n = 0; File[] l = dir(c).listFiles(); if (l != null) for (File f : l) n += f.length(); return n; }
    static synchronized void clear(Context c) { File[] l = dir(c).listFiles(); if (l != null) for (File f : l) if (!live.containsKey(f.getName().split("\\.")[0])) f.delete(); }

    /** Buang yang paling lama tidak diputar sampai muat di batasnya. */
    static synchronized void trim(Context c) {
        long cap = Ui.pref(c).getInt("ytCap", 300) * 1048576L, n = size(c);
        File[] l = dir(c).listFiles(); if (l == null) return;
        Arrays.sort(l, Comparator.comparingLong(File::lastModified));
        for (File f : l) {
            boolean part = f.getName().endsWith(".part");
            if (live.containsKey(f.getName().split("\\.")[0]) || !part && n <= cap) continue;
            n -= f.length(); f.delete();
        }
    }

    static synchronized Load open(Context c, String vid) {
        Load l = live.get(vid);
        if (l == null || l.err != null || l.quit) { l = new Load(c.getApplicationContext(), vid); live.put(vid, l); l.t.start(); }
        return l;
    }

    /** Hentikan unduhan yang tidak dipakai lagi. */
    static synchronized void only(String... keep) {
        Set<String> k = new HashSet<>(Arrays.asList(keep));
        for (Load l : live.values()) if (!k.contains(l.vid) && !l.hold) l.quit();
    }
    private static synchronized void gone(Load l) { if (live.get(l.vid) == l) live.remove(l.vid); }

    static final class Load {
        final String vid; final Context c; final Thread t;
        YtMusic.Stream st;
        volatile IOException err;
        volatile boolean done, quit, hold;     // hold = dipegang unduhan ke HP
        volatile int got, total;
        private boolean[] have; private RandomAccessFile f; private int want, users; private final File part;

        Load(Context c, String vid) { this.c = c; this.vid = vid; part = new File(dir(c), vid + "." + System.nanoTime() + ".part"); t = new Thread(this::run, "yt-" + vid); }

        /** Tunggu tautannya siap. Panggil di luar thread utama. */
        synchronized Load await() throws IOException {
            while (have == null && err == null && !quit) try { wait(); } catch (InterruptedException e) { throw new InterruptedIOException(); }
            if (err != null) throw err;
            if (quit) throw new InterruptedIOException();
            return this;
        }
        synchronized File finish(MusicCatalog.Progress p) throws IOException {
            await();
            while (!done && err == null && !quit) { try { wait(500); } catch (InterruptedException e) { throw new InterruptedIOException(); } if (p != null) p.onProgress(got * 99 / Math.max(1, total)); }
            if (!done) throw err != null ? err : new InterruptedIOException();
            return new File(dir(c), vid + ".m4a");
        }

        synchronized void quit() { quit = true; notifyAll(); t.interrupt(); }

        private void run() {
            try {
                boolean low = Ui.pref(c).getBoolean("ytLow", false);
                YtMusic.Stream s = YtMusic.stream(c, vid, low);
                Db.get(c).ytGain(vid, s.loud);
                synchronized (this) { st = s; f = new RandomAccessFile(part, "rw"); total = (int) ((s.size + CH - 1) / CH); have = new boolean[total]; notifyAll(); }
                int fails = 0, fresh = 0;
                for (int k; (k = next()) >= 0 && !quit; ) {
                    try { fetch(k); fails = 0; }
                    catch (YtMusic.Http e) {
                        if (++fresh > 2) throw new YtMusic.Refused("audio ditolak " + e.code);
                        if (fresh == 2) YtMusic.renew();
                        YtMusic.Stream n = YtMusic.stream(c, vid, low);     // tautan kedaluwarsa atau IP HP berganti
                        if (n.size != st.size) throw new YtMusic.Refused("berkas berubah");
                        st = n;
                    } catch (InterruptedIOException e) { if (quit) return; YtMusic.pause(2000); }
                    catch (IOException e) { if (quit) return; YtMusic.pause(Math.min(15000, 1000L << Math.min(4, fails++))); }  // sinyal hilang: tunggu, jangan menyerah
                }
                if (quit) return;
                synchronized (this) {
                    f.getFD().sync();
                    // Berkas tetap terbuka untuk pemutar. Mengganti nama tidak memutusnya.
                    if (!part.renameTo(new File(dir(c), vid + ".m4a"))) throw new IOException("gagal menyimpan cache");
                    done = true; notifyAll();
                }
                trim(c);
            } catch (Exception e) {
                if (!quit) android.util.Log.w("jejak", "yt " + vid + ": " + e);
                synchronized (this) { err = e instanceof IOException ? (IOException) e : new IOException(e); notifyAll(); }
            } finally { gone(this); free(0); if (!done) part.delete(); }
        }

        /** Berkas ditutup setelah unduhan selesai dan tidak ada pemutar yang membacanya. */
        private synchronized void free(int by) {
            users += by;
            if (users == 0 && f != null && (done || quit || err != null)) try { f.close(); } catch (IOException ignored) { }
        }

        private synchronized int next() {
            for (int i = 0; i < total; i++) { int k = (want + i) % total; if (!have[k]) return k; }
            return -1;
        }

        private void fetch(int k) throws IOException {
            long a = (long) k * CH; int n = (int) Math.min(CH, st.size - a), p = 0;
            HttpURLConnection h = (HttpURLConnection) new URL(st.url).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(12000);
            h.setRequestProperty("User-Agent", st.ua); h.setRequestProperty("Accept-Encoding", "identity"); h.setRequestProperty("Range", "bytes=" + a + "-" + (a + n - 1));
            int code = h.getResponseCode();
            if (code != 206 && !(code == 200 && a == 0 && n == st.size)) { h.disconnect(); throw new YtMusic.Http(code); }
            byte[] b = new byte[n];
            try (InputStream in = h.getInputStream()) { int r; while (p < n && (r = in.read(b, p, n - p)) > 0) p += r; }
            if (p < n) throw new EOFException();
            synchronized (this) { f.seek(a); f.write(b); have[k] = true; got++; notifyAll(); }
        }
    }

    /** Pembaca untuk MediaPlayer. kill() wajib dipanggil sebelum reset(), supaya thread utama tidak ikut menunggu sinyal. */
    static final class Src extends MediaDataSource {
        final Load l; private volatile boolean dead;
        Src(Load l) { this.l = l; l.free(1); }
        void kill() { synchronized (l) { if (!dead) { dead = true; l.free(-1); } l.notifyAll(); } }
        @Override public long getSize() { return l.st.size; }
        @Override public int readAt(long pos, byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (pos >= l.st.size) return -1;
            int k = (int) (pos / CH);
            synchronized (l) {
                l.want = k;
                while (!l.have[k]) {
                    if (dead || l.quit || l.err != null) return -1;
                    try { l.wait(1000); } catch (InterruptedException e) { return -1; }
                }
                if (dead) return -1;
                l.f.seek(pos);
                return l.f.read(b, off, (int) Math.min(len, Math.min((k + 1L) * CH, l.st.size) - pos));
            }
        }
        @Override public void close() { kill(); }
    }
}
