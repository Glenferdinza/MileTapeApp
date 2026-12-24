package id.jejak.lari;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Layanan latar depan untuk mengunduh lagu/playlist meski layar mati atau terkunci. */
public final class DownloadService extends Service {
    static Runnable listener;
    static final Set<Runnable> watchers = new CopyOnWriteArraySet<>();   // tombol Unduh semua yang sedang tampil
    private static final ConcurrentLinkedQueue<MusicCatalog.Track> queue = new ConcurrentLinkedQueue<>();
    private static final Set<String> queuedKeys = ConcurrentHashMap.newKeySet();
    private static final Set<String> doneKeys = ConcurrentHashMap.newKeySet();
    private static final Set<String> failedKeys = ConcurrentHashMap.newKeySet();
    private static volatile String activeKey;
    private static volatile String activeTitle = "";
    private static volatile int activePct;
    private static volatile int batchTotal;
    private static volatile int batchDone;
    private static volatile boolean active;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler h = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    private int last, failed;
    private volatile boolean waiting;

    static String key(MusicCatalog.Track t) { return t.source + ":" + t.id; }
    static boolean isQueued(String k) { return queuedKeys.contains(k); }
    static boolean isDownloading(String k) { return k.equals(activeKey); }
    static boolean isDone(String k) { return doneKeys.contains(k); }
    /** Ingat unduhan lama. Lagu yang sudah dihapus dari HP boleh diunduh lagi. */
    static void remember(Context c) {
        Set<Long> have = new HashSet<>();
        for (MusicService.Song s : MusicService.library(c)) have.add(s.id);
        for (Map.Entry<String, Long> e : Db.get(c).got().entrySet()) {
            if (have.contains(e.getValue())) doneKeys.add(e.getKey());
            else { doneKeys.remove(e.getKey()); Db.get(c).lost(e.getKey()); }
        }
    }
    static boolean isFailed(String k) { return failedKeys.contains(k); }
    static int progress() { return activePct; }
    static boolean running() { return active; }
    static int batchTotal() { return batchTotal; }
    static int batchDone() { return batchDone; }

    static void enqueue(Context c, MusicCatalog.Track t) {
        String k = key(t);
        if (doneKeys.contains(k) || queuedKeys.contains(k) || k.equals(activeKey)) return;
        failedKeys.remove(k);
        queuedKeys.add(k);
        batchTotal++;
        queue.add(t);
        c.startForegroundService(new Intent(c, DownloadService.class));
        notifyUi(c);
    }

    static void enqueueAll(Context c, List<MusicCatalog.Track> list) {
        boolean added = false;
        for (MusicCatalog.Track t : list) {
            String k = key(t);
            if (!doneKeys.contains(k) && !queuedKeys.contains(k) && !k.equals(activeKey)) {
                failedKeys.remove(k);
                queuedKeys.add(k);
                batchTotal++;
                queue.add(t);
                added = true;
            }
        }
        if (added) {
            c.startForegroundService(new Intent(c, DownloadService.class));
            notifyUi(c);
        }
    }

    private static void notifyUi(Context c) { new Handler(Looper.getMainLooper()).post(DownloadService::tell); }
    private static void tell() { if (listener != null) listener.run(); for (Runnable r : watchers) r.run(); }

    /** Buang dari antrean. Lagu yang sedang diunduh tetap diselesaikan. null = semuanya. */
    static void cancel(Context c, Set<String> keys) {
        for (Iterator<MusicCatalog.Track> i = queue.iterator(); i.hasNext(); ) {
            String k = key(i.next());
            if ((keys == null || keys.contains(k)) && queuedKeys.contains(k)) { i.remove(); queuedKeys.remove(k); batchTotal--; }
        }
        notifyUi(c);
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        NotificationChannel ch = new NotificationChannel("unduh", "Unduhan Musik", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        PowerManager pm = getSystemService(PowerManager.class);
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jejak:unduh");
        wake.setReferenceCounted(false);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        startForeground(3, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        last = id;
        if (i != null && "batal".equals(i.getAction())) cancel(this, null);
        if (!active) {
            active = true;
            worker.execute(this::drain);
        }
        return START_NOT_STICKY;
    }

    /** Android membatasi layanan unduhan 6 jam sehari. Berhenti baik-baik, jangan sampai dipaksa tutup. */
    @Override public void onTimeout(int id, int type) { cancel(this, null); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }

    private boolean online() {
        android.net.ConnectivityManager m = getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
        return n != null && n.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    /** Sinyal hilang: tunggu sampai 15 menit. Ditolak: beri jeda, lalu coba lagi. */
    private android.net.Uri grab(MusicCatalog.Track t, MusicCatalog.Progress p) throws Exception {
        for (int i = 0; ; i++) {
            try { return MusicCatalog.downloadToDevice(this, t, p); }
            catch (IOException e) {
                if (i == 2) throw e;
                android.util.Log.w("jejak", "unduhan diulang: " + t.title + ", " + e);
                Thread.sleep(3000L * (i + 1));
                waiting = !online();
                if (waiting) { updateNote(); for (int s = 0; s < 300 && !online(); s++) Thread.sleep(3000); waiting = false; updateNote(); }
            }
        }
    }

    private void drain() {
        try {
            MusicCatalog.Track t;
            while ((t = queue.poll()) != null) {
                String k = key(t);
                activeKey = k;
                queuedKeys.remove(k);
                wake.acquire(30 * 60000L);
                activeTitle = t.title;
                activePct = 0;
                updateNote();
                h.post(DownloadService::tell);
                try {
                    android.net.Uri got = grab(t, pct -> {
                        if (pct == activePct) return;
                        activePct = pct;
                        if (pct % 10 == 0 || pct == 100) updateNote();
                        h.post(DownloadService::tell);
                    });
                    Db.get(this).got(k, ContentUris.parseId(got));
                    doneKeys.add(k);
                    batchDone++;
                    // Ambil lirik di latar belakang (best-effort) agar siap dipakai offline.
                    try { Lyrics.fetch(this, t.title, t.artist, t.durationSec, false); } catch (Exception ignored) { }
                } catch (Exception e) {
                    android.util.Log.w("jejak", "unduhan gagal: " + t.title, e);
                    failedKeys.add(k);
                    failed++;
                    batchDone++; // tetap dihitung supaya nomor urut di notifikasi maju
                } finally {
                    activeKey = null;
                    activePct = 0;
                    h.post(DownloadService::tell);
                }
            }
        } finally { h.post(this::finish); }
    }

    /** Di thread utama, sama seperti penambah antrean, supaya lagu yang masuk di detik terakhir tidak tertinggal. */
    private void finish() {
        if (!queue.isEmpty() && !worker.isShutdown()) { worker.execute(this::drain); return; }
        active = false;
        activeTitle = "";
        batchTotal = 0;
        batchDone = 0;
        if (wake.isHeld()) wake.release();
        tell();
        stopForeground(STOP_FOREGROUND_REMOVE);
        if (failed > 0) failNote(failed);
        failed = 0;
        stopSelf(last);
    }

    private void failNote(int n) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        getSystemService(NotificationManager.class).notify(4, new Notification.Builder(this, "unduh")
                .setSmallIcon(R.drawable.ic_music).setColor(Ui.AC)
                .setContentTitle(n + " lagu gagal diunduh")
                .setContentText("Cek internet, lalu ketuk unduh sekali lagi. Yang sudah tersimpan dilewati")
                .setAutoCancel(true).setContentIntent(open).build());
    }

    private void updateNote() {
        getSystemService(NotificationManager.class).notify(3, note());
    }

    private Notification note() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        String title = activeTitle.isEmpty() ? "Menyiapkan unduhan..." : "Mengunduh (" + Math.min(batchDone + 1, Math.max(1, batchTotal)) + "/" + Math.max(1, batchTotal) + ")";
        String text = activeTitle.isEmpty() ? "Menjaga unduhan tetap berjalan" : waiting ? "Menunggu internet" : activeTitle + ", " + activePct + "%";
        return new Notification.Builder(this, "unduh")
                .setSmallIcon(R.drawable.ic_music)
                .setColor(Ui.AC)
                .setContentTitle(title)
                .setContentText(text)
                .setProgress(100, activePct, activePct == 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Batalkan sisanya", PendingIntent.getService(this, 1, new Intent(this, DownloadService.class).setAction("batal"), PendingIntent.FLAG_IMMUTABLE)).build())
                .build();
    }

    @Override public void onDestroy() {
        if (wake != null && wake.isHeld()) wake.release();
        worker.shutdownNow();
        super.onDestroy();
    }
}
