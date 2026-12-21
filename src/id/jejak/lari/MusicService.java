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

/** Pemutar lagu yang ada di HP. Tetap jalan saat layar mati dan menerima tombol headset. */
public final class MusicService extends Service {
    static final class Song { long id, dur; String title, artist; }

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
        mp.setOnPreparedListener(m -> { ready = true; fails = 0; if (want) m.start(); changed(); });
        mp.setOnCompletionListener(m -> { if (ready) go(1); });
        mp.setOnErrorListener((m, a, b) -> { ready = false; skipBroken(); return true; });
        ses = new MediaSession(this, "Jejak");
        ses.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { play(); }
            @Override public void onPause() { pause(); }
            @Override public void onStop() { close(); }
            @Override public void onSkipToNext() { go(1); }
            @Override public void onSkipToPrevious() { prev(); }
            @Override public void onSeekTo(long ms) { if (ready) { mp.seekTo((int) ms); changed(); } }
        });
        registerReceiver(unplug, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), RECEIVER_NOT_EXPORTED);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? "" : String.valueOf(i.getAction());
        if (a.equals("play") && next != null) {
            queue = next; at = nextAt; next = null;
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

    private void load(boolean start) {
        ready = false; want = start;
        if (start && am.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) want = false;
        try {
            mp.reset();
            mp.setDataSource(this, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song().id));
            mp.prepareAsync();
        } catch (IOException | RuntimeException e) { skipBroken(); return; }
        ses.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, song().title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, song().artist).putLong(MediaMetadata.METADATA_KEY_DURATION, song().dur).build());
        changed();
    }

    /** File rusak atau sudah dihapus: lompat. Berhenti kalau semua lagu gagal. */
    private void skipBroken() {
        if (++fails >= queue.size()) { close(); return; }
        h.post(() -> { if (live == this) { at = (at + 1) % queue.size(); load(want); } });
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

    void toggle() { if (want) pause(); else play(); }

    private void play() {
        if (am.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        want = true; h.removeCallbacks(fader); vol = goal = 1; mp.setVolume(1, 1);
        if (ready) mp.start();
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
            mp.setVolume(vol, vol);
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
        long pos = ready ? mp.getCurrentPosition() : 0;
        ses.setPlaybackState(new PlaybackState.Builder().setState(want ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, 1)
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP).build());
        getSystemService(NotificationManager.class).notify(2, note());
        if (listener != null) listener.run();
    }

    private Notification.Action act(int icon, String t, String a, int code) {
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), t,
                PendingIntent.getService(this, code, new Intent(this, MusicService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build();
    }

    private Notification note() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "musik").setSmallIcon(R.drawable.ic_music).setColor(Ui.AC).setContentTitle(song().title).setContentText(song().artist)
                .setContentIntent(open).setVisibility(Notification.VISIBILITY_PUBLIC).setOnlyAlertOnce(true).setShowWhen(false)
                .addAction(act(R.drawable.ic_prev, "Sebelumnya", "prev", 11))
                .addAction(act(want ? R.drawable.ic_pause : R.drawable.ic_play, want ? "Jeda" : "Putar", "toggle", 12))
                .addAction(act(R.drawable.ic_next, "Berikutnya", "next", 13))
                .setStyle(new Notification.MediaStyle().setMediaSession(ses.getSessionToken()).setShowActionsInCompactView(0, 1, 2)).build();
    }

    void close() {
        live = null; want = false;
        h.removeCallbacks(idle);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        if (listener != null) listener.run();
    }

    @Override public void onDestroy() {
        if (live == this) live = null;
        h.removeCallbacksAndMessages(null);
        am.abandonAudioFocusRequest(focus);
        unregisterReceiver(unplug);
        ses.release(); mp.release();
        super.onDestroy();
    }
}
