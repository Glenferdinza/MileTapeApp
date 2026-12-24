package id.jejak.lari;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.IOException;
import java.util.*;

/** Pemutar lagu di HP dan lagu online. Tetap jalan saat layar mati dan menerima tombol headset. */
public final class MusicService extends Service {
    static final class Song {
        long id, dur; String title, artist;
        String vid, thumb, artistId, albumId;  // hanya lagu online
    }

    static MusicService live;
    static Runnable listener;
    private static List<Song> next;            // antrean yang dititipkan oleh begin()
    private static int nextAt;

    private List<Song> queue = new ArrayList<>();
    private int at, fails;
    private MediaPlayer mp;
    private MediaSession ses;
    private AudioManager am;
    private AudioFocusRequest focus;
    private boolean ready, want, resumeOnGain;
    private int turn;                          // naik tiap ganti lagu, supaya hasil jaringan yang telat diabaikan
    private YtCache.Src src; private YtCache.Load feed;
    private boolean hls, filling; private long resume, last;
    private List<long[]> skips = new ArrayList<>();
    private float gain = 1;
    private android.graphics.Bitmap art;
    private android.media.audiofx.Equalizer eq;
    private PowerManager.WakeLock wake; private android.net.wifi.WifiManager.WifiLock wifi;
    private final java.util.concurrent.ExecutorService net = java.util.concurrent.Executors.newFixedThreadPool(2);
    String status;                             // keterangan singkat untuk layar pemutar, null kalau lancar
    static String failure;                     // pesan sekali tampil saat pemutar menyerah
    static int repeat;                         // 0 mati, 1 semua, 2 satu lagu
    long sleepAt; boolean sleepEnd;            // timer tidur
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable idle = this::close;
    private final BroadcastReceiver unplug = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); } // headset dicabut
    };

    static List<Song> library(Context c) {
        List<Song> l = new ArrayList<>();
        String[] p = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.RELATIVE_PATH};
        try (Cursor q = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, p,
                MediaStore.Audio.Media.IS_MUSIC + "!=0 AND " + MediaStore.Audio.Media.DURATION + ">=30000", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE")) {
            while (q != null && q.moveToNext()) {
                Song s = new Song();
                s.id = q.getLong(0); s.title = q.getString(1); s.dur = q.getLong(3);
                String a = q.getString(2), file = q.getString(4);
                if (MediaStore.UNKNOWN_STRING.equals(a)) a = null;
                if (file != null && "Music/Jejak/".equals(q.getString(5))) { String[] n = Fmt.song(file, s.title, a); s.title = n[0]; a = n[1]; }
                s.artist = a == null ? "Artis tidak diketahui" : a;
                l.add(s);
            }
            l.sort((x, y) -> x.title.compareToIgnoreCase(y.title));
        } catch (SecurityException ignored) { }
        return l;
    }

    /** Ada aplikasi lain yang memutar media. Suara panduan Jejak bukan jenis media, jadi tidak ikut terhitung. */
    static boolean otherPlaying(Context c) {
        for (AudioPlaybackConfiguration p : c.getSystemService(AudioManager.class).getActivePlaybackConfigurations())
            if (p.getAudioAttributes().getUsage() == AudioAttributes.USAGE_MEDIA) return true;
        return false;
    }

    static void begin(Context c, List<Song> songs, int index, boolean shuffle) {
        List<Song> q = new ArrayList<>(songs);
        if (shuffle) { Collections.shuffle(q); index = 0; }
        next = q; nextAt = index;
        c.startForegroundService(new Intent(c, MusicService.class).setAction("play"));
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        NotificationChannel ch = new NotificationChannel("musik", "Musik", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        am = getSystemService(AudioManager.class);
        AudioAttributes at = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(at).setOnAudioFocusChangeListener(this::onFocus, h).build();
        mp = new MediaPlayer();
        mp.setAudioAttributes(at);
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setOnPreparedListener(m -> {
            ready = true; fails = 0; status = null;
            if (song().dur <= 0) { song().dur = Math.max(0, m.getDuration()); meta(); if (song().vid != null) { Song s = song(); net.execute(() -> Db.get(this).ytPut(s)); } }
            volume(); if (resume > 0) { m.seekTo(resume, MediaPlayer.SEEK_CLOSEST); resume = 0; }
            if (want) starts();
            changed();
        });
        mp.setOnCompletionListener(m -> {
            if (!ready) return;
            if (feed != null && feed.err != null && !hls) { resume = m.getCurrentPosition(); ready = false; viaHls(); } // terpotong di tengah, bukan selesai
            else ended();
        });
        mp.setOnErrorListener((m, a, b) -> { android.util.Log.w("jejak", "pemutar " + a + " " + b); ready = false; if (song().vid != null && !hls && feed != null) { resume = last; viaHls(); } else skipBroken(); return true; });
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jejak:musik"); wake.setReferenceCounted(false);
        wifi = getSystemService(android.net.wifi.WifiManager.class).createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "jejak:musik"); wifi.setReferenceCounted(false);
        equalize();
        ses = new MediaSession(this, "Jejak");
        ses.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { play(); }
            @Override public void onPause() { pause(); }
            @Override public void onStop() { close(); }
            @Override public void onSkipToNext() { go(1); }
            @Override public void onSkipToPrevious() { prev(); }
            @Override public void onSeekTo(long ms) { seek(ms); }
            @Override public void onCustomAction(String a, Bundle b) { volume(MusicService.this, am.getStreamVolume(AudioManager.STREAM_MUSIC) + ("vol+".equals(a) ? 1 : -1)); }
        });
        registerReceiver(unplug, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), RECEIVER_NOT_EXPORTED);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? "" : String.valueOf(i.getAction());
        if (a.equals("play") && next != null) {
            queue = next; at = nextAt; next = null; filling = false; prepared = null; recent.clear(); fails = 0;
            live = this;
            startForeground(2, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            ses.setActive(true);
            load(true);
        } else if (live == null) stopSelf();
        else if (a.equals("toggle")) toggle();
        else if (a.equals("next")) go(1);
        else if (a.equals("prev")) prev();
        return START_NOT_STICKY;
    }

    Song song() { return queue.get(at); }
    boolean playing() { return want; }
    long positionMs() { return ready ? mp.getCurrentPosition() : 0; }

    List<Song> queue() { return queue; }
    int index() { return at; }
    boolean buffering() { return want && !ready; }

    private void load(boolean start) {
        ready = false; want = start; hls = false; resume = last = 0; skips = new ArrayList<>(); gain = 1; art = null; status = null;
        int k = ++turn; Song s = song();
        if (start && am.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) want = false;
        if (src != null) src.kill();
        src = null; feed = null;
        mp.reset();
        try {
            if (s.vid == null) { mp.setDataSource(this, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, s.id)); mp.prepareAsync(); }
            else online(s, k);
        } catch (IOException | RuntimeException e) { skipBroken(); return; }
        meta();
        if (s.thumb != null) Art.get(this, s.thumb, 480, b -> { if (k == turn && live == this) { art = b; meta(); changed(); } });
        changed();
    }

    private void meta() {
        MediaMetadata.Builder b = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, song().title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, song().artist).putLong(MediaMetadata.METADATA_KEY_DURATION, song().dur);
        if (art != null) b.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        ses.setMetadata(b.build());
    }

    // ---------- Lagu online ----------

    /** Urutan sumber: unduhan di HP, cache, lalu internet. */
    private void online(Song s, int k) {
        net.execute(() -> {
            Db db = Db.get(this);
            db.ytPlayed(s);
            Long own = DownloadService.isDone("yt:" + s.vid) ? db.got().get("yt:" + s.vid) : null;
            java.io.File f = own != null ? null : YtCache.ready(this, s.vid);
            if (own != null || f != null) {
                if (f != null) f.setLastModified(System.currentTimeMillis());
                float g = db.ytGain(s.vid);
                h.post(() -> {
                    if (k != turn || live != this) return;
                    loud(g);
                    try {
                        if (own != null) mp.setDataSource(this, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, own));
                        else try (java.io.FileInputStream in = new java.io.FileInputStream(f)) { mp.setDataSource(in.getFD()); }
                        mp.prepareAsync();
                    } catch (IOException | RuntimeException e) { skipBroken(); }
                });
                return;
            }
            YtCache.only(s.vid);
            YtCache.Load l = YtCache.open(this, s.vid);
            try {
                l.await();
                h.post(() -> {
                    if (k != turn || live != this) return;
                    loud(l.st.loud); feed = l; src = new YtCache.Src(l);
                    try { mp.setDataSource(src); mp.prepareAsync(); } catch (RuntimeException e) { skipBroken(); }
                });
            } catch (IOException e) { h.post(() -> { if (k == turn && live == this) failed(e); }); }
        });
        if (Ui.pref(this).getBoolean("ytSkip", true)) net.execute(() -> {
            try { List<long[]> l = YtMusic.skips(s.vid, s.dur); h.post(() -> { if (k == turn) skips = l; }); } catch (Exception e) { android.util.Log.d("jejak", "sponsorblock " + e); }
        });
    }

    /** Ditolak YouTube: lompat. Sinyal hilang: putar yang sudah tersimpan, atau tunggu dan coba lagi. */
    private void failed(IOException e) {
        if (e instanceof YtMusic.Refused || e instanceof YtMusic.Http) { android.util.Log.w("jejak", song().title + " ditolak: " + e.getMessage()); YtMusic.renew(); skipBroken(); return; }
        for (int i = 1; i < queue.size(); i++) {
            int j = (at + i) % queue.size(); Song s = queue.get(j);
            if (s.vid == null || DownloadService.isDone("yt:" + s.vid) || YtCache.ready(this, s.vid) != null) { at = j; load(want); return; }
        }
        status = "Menunggu internet"; changed();
        int k = turn; h.postDelayed(() -> { if (k == turn && live == this) load(want); }, 5000);
    }

    /** Berkas biasa terpotong: putar lagu yang sama lewat HLS. */
    private void viaHls() {
        android.util.Log.w("jejak", "pindah ke HLS dari " + resume); hls = true; int k = turn; YtCache.Load l = feed;
        if (src != null) src.kill();
        mp.reset(); status = "Mencoba jalur lain"; changed();
        net.execute(() -> {
            try {
                String u = YtMusic.hlsAudio(l.st);
                h.post(() -> {
                    if (k != turn || live != this) return;
                    try { mp.setDataSource(this, Uri.parse(u), Map.of("User-Agent", l.st.ua)); mp.prepareAsync(); } catch (IOException | RuntimeException e) { skipBroken(); }
                });
            } catch (IOException e) { h.post(() -> { if (k == turn && live == this) skipBroken(); }); }
        });
    }

    /** Lagu yang direkam lebih keras dari patokan YouTube dikecilkan, supaya volumenya rata. */
    private void loud(float db) { gain = Ui.pref(this).getBoolean("ytNorm", true) && db > 0 ? (float) Math.pow(10, -Math.min(db, 15) / 20) : 1; }
    private void volume() { mp.setVolume(vol * gain, vol * gain); }

    private void starts() {
        mp.start();
        float sp = Ui.pref(this).getFloat("ytSpeed", 1);
        try { if (sp != 1 || mp.getPlaybackParams().getSpeed() != 1) mp.setPlaybackParams(new PlaybackParams().setSpeed(sp).setPitch(1)); } catch (RuntimeException e) { android.util.Log.w("jejak", "kecepatan " + e); }
        h.removeCallbacks(beat1); h.post(beat1);
    }

    void speed(float v) { Ui.pref(this).edit().putFloat("ytSpeed", v).apply(); if (ready && want) starts(); changed(); }

    /** Preset equalizer bawaan HP. -1 = mati. */
    void equalize() {
        int p = Ui.pref(this).getInt("eq", -1);
        try {
            if (eq != null) { eq.release(); eq = null; }
            if (p < 0) return;
            eq = new android.media.audiofx.Equalizer(0, mp.getAudioSessionId());
            if (p < eq.getNumberOfPresets()) { eq.usePreset((short) p); eq.setEnabled(true); }
        } catch (RuntimeException e) { android.util.Log.w("jejak", "equalizer " + e); }
    }

    /** Tiap detik selama musik jalan: lewati bagian bukan musik, siapkan lagu berikutnya, cek timer. */
    private final Runnable beat1 = new Runnable() {
        @Override public void run() {
            if (!want || live != MusicService.this) return;
            h.postDelayed(this, 1000);
            if (sleepAt > 0 && System.currentTimeMillis() >= sleepAt) { sleepAt = 0; pause(); return; }
            if (!ready) return;
            int p = mp.getCurrentPosition(); last = p;
            for (long[] s : skips) if (p >= s[0] && p < s[1] - 300) { if (s[1] >= mp.getDuration() - 1000) ended(); else seek(s[1]); return; }
            ahead();
        }
    };

    private String prepared, timed;
    private void ahead() {
        if (at >= queue.size() - 2 && repeat == 0 && !filling && song().vid != null && Ui.pref(this).getBoolean("ytAuto", true)) fill();
        if (feed != null && feed.done && !song().vid.equals(timed)) { timed = song().vid; Song s = song(); net.execute(() -> Beat.one(this, s)); }
        if (feed != null && !feed.done && !hls || at + 1 >= queue.size()) return;
        String v = queue.get(at + 1).vid;
        if (v == null || v.equals(prepared) || DownloadService.isDone("yt:" + v)) return;
        prepared = v; String now = song().vid == null ? "" : song().vid;
        net.execute(() -> { if (YtCache.ready(this, v) == null) { YtCache.only(now, v); YtCache.open(this, v); } });
    }

    /** Antrean hampir habis: sambung dengan lagu serupa. */
    private void fill() {
        filling = true; List<Song> q = queue; String seed = q.get(q.size() - 1).vid;
        if (seed == null) return;               // ujung antrean lagu lokal
        net.execute(() -> {
            try {
                List<Song> l = YtMusic.radio(this, seed);
                h.post(() -> {
                    filling = false; if (queue != q || live != this) return;
                    Set<Long> have = new HashSet<>(); for (Song s : q) have.add(s.id);
                    int n = 0; for (Song s : l) if (have.add(s.id)) { q.add(s); n++; }
                    if (n == 0) filling = true;
                    changed();
                });
            } catch (Exception e) { h.postDelayed(() -> filling = false, 15000); }
        });
    }

    private void ended() {
        if (sleepEnd) { sleepEnd = false; ready = false; load(false); return; }
        if (repeat == 2) { mp.seekTo(0); starts(); changed(); return; }
        if (repeat == 0 && beat <= 0 && at == queue.size() - 1 && song().vid != null) { load(false); return; } // antrean online habis: berhenti, jangan putar ulang diam-diam
        go(1);
    }

    void seek(long ms) { if (ready) { last = ms; mp.seekTo(ms, MediaPlayer.SEEK_CLOSEST_SYNC); changed(); } }
    void open(int i) { if (i >= 0 && i < queue.size()) { at = i; load(true); } }
    void add(List<Song> l, boolean next) { if (next) queue.addAll(at + 1, l); else queue.addAll(l); prepared = null; recent.clear(); changed(); }
    void cut(int i) { if (i == at || i < 0 || i >= queue.size()) return; queue.remove(i); if (i < at) at--; prepared = null; recent.clear(); changed(); }
    void mix() { Collections.shuffle(queue.subList(at + 1, queue.size())); prepared = null; recent.clear(); changed(); }
    void repeat(int m) { repeat = m; filling = false; changed(); }
    void sleep(int min) { sleepEnd = min < 0; sleepAt = min > 0 ? System.currentTimeMillis() + min * 60000L : 0; changed(); }

    /** File rusak atau sudah dihapus: lompat. Berhenti kalau semua lagu gagal. */
    private void skipBroken() {
        if (++fails >= Math.min(queue.size(), 8)) { failure = song().title + " tidak bisa diputar. Coba lagi sebentar, atau pilih lagu lain."; close(); return; }
        int k = turn; h.post(() -> { if (live == this && k == turn) { at = (at + 1) % queue.size(); load(want); } });
    }

    // ---------- Ikut ritme ----------

    private double beat;                       // irama yang dicari, 0 = urutan biasa
    private final ArrayDeque<Integer> recent = new ArrayDeque<>();

    /** @param now ganti lagu sekarang kalau temponya jauh dari yang dicari (pergantian interval). */
    void rhythm(double spm, boolean now) {
        beat = spm;
        if (!now || spm <= 0 || !want) return;
        int[] b = bpms();
        if (b[at] > 0 && Tempo.off(b[at], spm) <= 15) return;
        int i = Tempo.pick(b, spm, recent);
        if (i >= 0 && i != at && (b[at] <= 0 || Tempo.off(b[i], spm) + 8 < Tempo.off(b[at], spm))) jump(i);
    }

    private int[] bpms() {
        Map<Long, Integer> m = Db.get(this).tempos(); int[] b = new int[queue.size()];
        for (int i = 0; i < b.length; i++) b[i] = m.getOrDefault(queue.get(i).id, 0);
        return b;
    }

    private void jump(int i) {
        recent.addLast(at);
        while (recent.size() > Math.min(8, queue.size() / 2)) recent.removeFirst();
        android.util.Log.d("jejak", "ritme " + Math.round(beat) + ": " + queue.get(i).title);
        at = i; load(true);
    }

    private void go(int by) {
        if (by > 0 && beat > 0) {
            Set<Integer> r = new HashSet<>(recent); r.add(at);
            int i = Tempo.pick(bpms(), beat, r);
            if (i >= 0 && i != at) { jump(i); return; }
        }
        at = Math.floorMod(at + by, queue.size()); load(true);
    }

    private void prev() { if (ready && mp.getCurrentPosition() > 4000) { mp.seekTo(0); changed(); } else go(-1); }

    void skip() { go(1); }
    void before() { prev(); }
    int session() { return mp.getAudioSessionId(); }

    void toggle() { if (want) pause(); else play(); }

    private void play() {
        if (am.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        want = true; h.removeCallbacks(fader); vol = goal = 1; volume();
        if (ready) starts();
        changed();
    }

    private void pause() {
        want = false; resumeOnGain = false;
        if (ready && mp.isPlaying()) mp.pause();
        changed();
    }

    private float vol = 1, goal = 1;
    /** Volume turun atau naik bertahap, sekitar 0,3 detik. */
    private final Runnable fader = new Runnable() {
        @Override public void run() {
            vol = goal > vol ? Math.min(goal, vol + 0.08f) : Math.max(goal, vol - 0.08f);
            volume();
            if (vol != goal) h.postDelayed(this, 30); else android.util.Log.d("jejak", "volume musik " + vol);
        }
    };

    private void fade(float to) { goal = to; h.removeCallbacks(fader); h.post(fader); }

    private void onFocus(int f) {
        // Suara km dari aplikasi ini sendiri: Android tidak mengecilkan otomatis, jadi dikecilkan di sini.
        if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) fade(0.3f);
        else if (f == AudioManager.AUDIOFOCUS_GAIN) { fade(1); if (resumeOnGain) { resumeOnGain = false; play(); } }
        else { boolean was = want; pause(); resumeOnGain = was && f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT; }
    }

    private void changed() {
        if (live != this) return;
        h.removeCallbacks(idle);
        if (!want) h.postDelayed(idle, 20 * 60000L);
        // Layar mati di sela lagu: CPU dan Wi-Fi harus tetap bangun untuk mengambil lagu berikutnya.
        if (want) { wake.acquire(30 * 60000L); if (song().vid != null) wifi.acquire(); } else { if (wake.isHeld()) wake.release(); if (wifi.isHeld()) wifi.release(); }
        long pos = ready ? mp.getCurrentPosition() : 0;
        ses.setPlaybackState(new PlaybackState.Builder().setState(!want ? PlaybackState.STATE_PAUSED : ready ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_BUFFERING, pos, Ui.pref(this).getFloat("ytSpeed", 1))
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP)
                .addCustomAction("vol-", "Kecilkan volume", R.drawable.ic_vol_down).addCustomAction("vol+", "Besarkan volume", R.drawable.ic_vol_up).build());
        getSystemService(NotificationManager.class).notify(2, note());
        if (listener != null) listener.run();
    }

    /** Kalau Android menahan volume di batas aman headset, dialog sistemnya dimunculkan supaya bisa disetujui. */
    static void volume(Context c, int v) {
        AudioManager m = c.getSystemService(AudioManager.class); int s = AudioManager.STREAM_MUSIC;
        v = Math.max(m.getStreamMinVolume(s), Math.min(m.getStreamMaxVolume(s), v));
        try { m.setStreamVolume(s, v, 0); if (m.getStreamVolume(s) < v) m.setStreamVolume(s, v, AudioManager.FLAG_SHOW_UI); } catch (SecurityException ignored) { }
    }

    private Notification.Action act(int icon, String t, String a, int code) {
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), t,
                PendingIntent.getService(this, code, new Intent(this, MusicService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build();
    }

    private Notification note() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "musik").setSmallIcon(R.drawable.ic_music).setColor(Ui.AC).setLargeIcon(art).setContentTitle(song().title).setContentText(status != null ? status : song().artist)
                .setContentIntent(open).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).setShowWhen(false)
                .addAction(act(R.drawable.ic_prev, "Sebelumnya", "prev", 11))
                .addAction(act(want ? R.drawable.ic_pause : R.drawable.ic_play, want ? "Jeda" : "Putar", "toggle", 12))
                .addAction(act(R.drawable.ic_next, "Berikutnya", "next", 13))
                .setStyle(new Notification.MediaStyle().setMediaSession(ses.getSessionToken()).setShowActionsInCompactView(0, 1, 2)).build();
    }

    void close() {
        live = null; want = false; turn++;
        h.removeCallbacks(idle);
        if (src != null) src.kill();
        YtCache.only();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        if (listener != null) listener.run();
    }

    @Override public void onDestroy() {
        if (live == this) live = null;
        h.removeCallbacksAndMessages(null);
        am.abandonAudioFocusRequest(focus);
        unregisterReceiver(unplug);
        if (src != null) src.kill();
        if (eq != null) eq.release();
        if (wake.isHeld()) wake.release();
        if (wifi.isHeld()) wifi.release();
        net.shutdownNow();
        ses.release(); mp.release();
        super.onDestroy();
    }
}
