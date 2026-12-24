package id.jejak.lari;

import android.content.*;
import android.media.*;
import android.provider.MediaStore;
import java.nio.*;
import java.util.*;

/** Baca 30 detik dari tengah tiap lagu dan simpan temponya. Hanya jalan saat aplikasi terbuka dan tidak sedang lari. */
final class Beat {
    private static volatile boolean busy;
    static volatile boolean stop;

    static void scan(Context c, List<MusicService.Song> songs, Runnable each) {
        if (busy) return;
        busy = true; stop = false;
        Context a = c.getApplicationContext();
        Thread t = new Thread(() -> {
            try {
                Map<Long, Integer> done = Db.get(a).tempos();
                for (MusicService.Song s : songs) {
                    if (stop || RunService.live != null) break;
                    if (done.containsKey(s.id)) continue;
                    int b = 0;
                    try { b = read(a, s); } catch (Exception e) { android.util.Log.w("jejak", "tempo " + s.title + ": " + e); }
                    if (stop) break;
                    Db.get(a).tempo(s.id, b);
                    android.util.Log.d("jejak", "tempo " + s.title + " = " + b);
                    if (each != null) each.run();
                }
            } finally { busy = false; }
        }, "tempo");
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** Lagu online yang baru tersimpan di cache. */
    static void one(Context c, MusicService.Song s) {
        java.io.File f = YtCache.ready(c, s.vid);
        if (f == null || busy || RunService.live != null || Db.get(c).tempos().containsKey(s.id)) return;
        stop = false;
        try { int b = read(c, s); if (!stop) { Db.get(c).tempo(s.id, b); android.util.Log.d("jejak", "tempo " + s.title + " = " + b); } } catch (Exception e) { android.util.Log.w("jejak", "tempo " + s.title + ": " + e); }
    }

    private static int read(Context c, MusicService.Song s) throws java.io.IOException {
        MediaExtractor x = new MediaExtractor(); MediaCodec d = null;
        try {
            if (s.vid != null) x.setDataSource(YtCache.ready(c, s.vid).getPath());
            else x.setDataSource(c, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, s.id), null);
            MediaFormat f = null;
            for (int i = 0; i < x.getTrackCount() && f == null; i++) {
                MediaFormat q = x.getTrackFormat(i);
                if (String.valueOf(q.getString(MediaFormat.KEY_MIME)).startsWith("audio/")) { f = q; x.selectTrack(i); }
            }
            if (f == null) return 0;
            x.seekTo(Math.max(0, s.dur * 1000 / 2 - 15000000L), MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            int rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT), step = Math.max(1, rate / 22050);
            d = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            d.configure(f, null, null, 0); d.start();
            short[] pcm = new short[48000 * 30];
            int n = 0, skip = 0, sum = 0; boolean fed = false; MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long limit = System.nanoTime() + 20000000000L;
            while (n < Math.min(rate / step * 30, pcm.length) && !stop && System.nanoTime() < limit) {
                if (!fed) {
                    int i = d.dequeueInputBuffer(10000);
                    if (i >= 0) {
                        int k = x.readSampleData(d.getInputBuffer(i), 0);
                        if (k < 0) { d.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true; }
                        else { d.queueInputBuffer(i, 0, k, x.getSampleTime(), 0); x.advance(); }
                    }
                }
                int o = d.dequeueOutputBuffer(info, 10000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat q = d.getOutputFormat();
                    ch = q.getInteger(MediaFormat.KEY_CHANNEL_COUNT); rate = q.getInteger(MediaFormat.KEY_SAMPLE_RATE); step = Math.max(1, rate / 22050);
                }
                if (o < 0) continue;
                ByteBuffer b = d.getOutputBuffer(o); b.position(info.offset); b.limit(info.offset + info.size);
                ShortBuffer q = b.order(ByteOrder.nativeOrder()).asShortBuffer();
                while (q.remaining() >= ch && n < pcm.length) {
                    int v = 0;
                    for (int i = 0; i < ch; i++) v += q.get();
                    sum += v / ch;
                    if (++skip == step) { pcm[n++] = (short) (sum / step); skip = 0; sum = 0; }
                }
                d.releaseOutputBuffer(o, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
            return Tempo.bpm(pcm, n, rate / step);
        } finally {
            if (d != null) { try { d.stop(); } catch (IllegalStateException ignored) { } d.release(); }
            x.release();
        }
    }
}
