package id.jejak.lari;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.graphics.Bitmap;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;

/** Widget musik: sampul, tombol putar, dan lirik berjalan. Isinya menyesuaikan ukuran widget. */
public final class MusicWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { paint(c); if (MusicService.live != null) MusicService.live.words(); }

    static ComponentName name(Context c) { return new ComponentName(c, MusicWidget.class); }
    static boolean on(Context c) { AppWidgetManager m = AppWidgetManager.getInstance(c); return m != null && m.getAppWidgetIds(name(c)).length > 0; }

    private static Bitmap art; private static String artOf;

    static void paint(Context c) {
        if (!on(c)) return;
        MusicService m = MusicService.live; MusicService.Saved old = m == null ? MusicService.saved(c) : null;
        MusicService.Song s = m != null ? m.song() : old != null ? old.song() : null;
        String t = s == null || s.thumb == null ? "" : s.thumb;
        if (!t.equals(artOf)) { artOf = t; art = null; if (!t.isEmpty()) Art.get(c, t, 300, b -> { if (t.equals(artOf)) { art = b; paint(c); } }); }
        Lyrics.Result r = m != null && Ui.pref(c).getBoolean("wLyric", true) ? m.lines() : null; int at = m == null ? -1 : m.lineAt();
        Map<SizeF, RemoteViews> v = new HashMap<>();
        for (int w : new int[]{140, 230}) for (int h : new int[]{50, 120, 190, 270, 380}) v.put(new SizeF(w, h), view(c, m, s, r, at, w, h));
        AppWidgetManager.getInstance(c).updateAppWidget(name(c), new RemoteViews(v));
    }

    private static RemoteViews view(Context c, MusicService m, MusicService.Song s, Lyrics.Result r, int at, int w, int h) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.music);
        v.setTextViewText(R.id.m_title, s == null ? "Belum ada lagu" : s.title);
        v.setTextViewText(R.id.m_artist, s == null ? "Ketuk untuk memilih" : s.artist);
        boolean words = r != null && h >= 120, cover = !words && h >= 190 && art != null;
        v.setViewVisibility(R.id.m_art, s != null && art != null && !cover ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.m_cover, cover ? View.VISIBLE : View.GONE);
        if (art != null) { v.setImageViewBitmap(R.id.m_art, art); if (cover) v.setImageViewBitmap(R.id.m_cover, art); }
        v.setViewVisibility(R.id.m_words, words ? View.VISIBLE : View.GONE);
        if (words) {
            int sp = Ui.pref(c).getInt("wSize", 16), n = Math.max(1, (int) ((h - 72) / (sp * 1.45)));
            v.setTextViewTextSize(R.id.m_words, android.util.TypedValue.COMPLEX_UNIT_SP, sp); v.setInt(R.id.m_words, "setMaxLines", n);
            v.setTextColor(R.id.m_words, r.synced ? 0x5CF4F6F3 : 0xFFF4F6F3); // termasuk titik tiga di ujung
            v.setTextViewText(R.id.m_words, lines(r, at, n));
        }
        boolean on = m != null && m.playing();
        v.setImageViewResource(R.id.m_play, on ? R.drawable.ic_pause : R.drawable.ic_play); v.setContentDescription(R.id.m_play, on ? "Jeda musik" : "Putar musik");
        v.setViewVisibility(R.id.m_play, s == null ? View.GONE : View.VISIBLE); v.setViewVisibility(R.id.m_next, s != null && w >= 230 ? View.VISIBLE : View.GONE);
        v.setOnClickPendingIntent(R.id.m_play, press(c, "toggle", 21)); v.setOnClickPendingIntent(R.id.m_next, press(c, "next", 22));
        v.setOnClickPendingIntent(R.id.m_root, PendingIntent.getActivity(c, 8, new Intent(c, MainActivity.class).setAction(MainActivity.MUSIC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE));
        return v;
    }

    /** Sudah dan sedang dinyanyikan: terang. Belum: pudar. Lirik tanpa waktu ditampilkan rata dari awal. */
    private static CharSequence lines(Lyrics.Result r, int at, int n) {
        SpannableStringBuilder b = new SpannableStringBuilder(); int from = !r.synced ? 0 : Math.max(0, at - (n > 3 ? 1 : 0));
        for (int i = from; i < Math.min(r.lines.size(), from + n); i++) {
            if (b.length() > 0) b.append('\n');
            int a = b.length(); b.append(r.lines.get(i).text);
            if (r.synced && i <= at) b.setSpan(new ForegroundColorSpan(0xFFF4F6F3), a, b.length(), 0);
        }
        return b;
    }

    private static PendingIntent press(Context c, String a, int code) {
        return PendingIntent.getForegroundService(c, code, new Intent(c, MusicService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE);
    }
}
