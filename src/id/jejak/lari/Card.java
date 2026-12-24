package id.jejak.lari;

import android.graphics.*;
import android.text.*;
import java.util.*;

/** Gambar untuk dibagikan. Elemennya tersusun sendiri, dan yang sudah digeser user memakai tempat pilihannya. Rute tanpa peta, jadi lokasinya tidak ikut terlihat. */
final class Card {
    static final int W = 1080, DATE = 0, ART = 1, TRACK = 2, KM = 3, TIME = 4, PACE = 5, SONGS = 6, N = 7;
    static final String[] NAME = {"Tanggal", "Sampul", "Rute", "Jarak", "Waktu", "Pace", "Lagu"};

    static final class Look {
        final String id, name; final int bg, fg, line; final boolean mid, slip;
        Look(String id, String name, int bg, int fg, int line, boolean mid, boolean slip) { this.id = id; this.name = name; this.bg = bg; this.fg = fg; this.line = line; this.mid = mid; this.slip = slip; }
    }
    static final Look[] LOOKS = {
            new Look("malam", "Malam", Ui.INK, Ui.PAPER, Ui.AC, false, false),
            new Look("bening", "Transparan", 0, Ui.PAPER, Ui.AC, true, false),
            new Look("beningtua", "Transparan gelap", 0, Ui.INK, Ui.INK, true, false),
            new Look("foto", "Foto", Ui.INK, Ui.PAPER, Ui.AC, false, false),
            new Look("album", "Album", Ui.INK, Ui.PAPER, Ui.AC, true, false),
            new Look("struk", "Struk", Ui.INK, Ui.INK, Ui.INK, true, true),
            new Look("kuning", "Kuning", Ui.AC, Ui.INK, Ui.INK, true, false),
            new Look("siang", "Siang", Ui.PAPER, Ui.INK, Ui.INK, false, false)};
    static Look look(String id) { for (Look l : LOOKS) if (l.id.equals(id)) return l; return LOOKS[0]; }

    final Db.Run run; final List<RunEngine.Pt> pts; final List<MusicService.Song> songs; // songs: hanya yang dipilih
    int more;                                              // lagu yang tidak ditampilkan
    final Map<String, Bitmap> arts = new HashMap<>();
    Look look = LOOKS[0]; boolean story; Bitmap photo;
    final boolean[] on = new boolean[N];
    final float[][] at = new float[N][];                   // {tengah x, tengah y, skala} dari user, 0 sampai 1; null = otomatis
    private final TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] box = new float[N][];

    Card(Db.Run run, List<RunEngine.Pt> pts, List<MusicService.Song> songs) { this.run = run; this.pts = pts; this.songs = songs; }

    int h() { return story ? 1920 : 1350; }

    /** Elemen yang ada isinya. */
    boolean has(int k) { return k == TRACK ? pts.size() > 1 : k == SONGS ? !songs.isEmpty() : k != ART || covers().size() > 0; }
    boolean shown(int k) { return on[k] && has(k) && (k != ART || look.id.equals("album")); }

    private List<Bitmap> covers() {
        List<Bitmap> l = new ArrayList<>();
        for (MusicService.Song s : songs) { Bitmap b = arts.get(s.thumb); if (b != null && !l.contains(b)) l.add(b); }
        return l.size() >= 4 ? l.subList(0, 4) : l.isEmpty() ? l : l.subList(0, 1);
    }

    /** Sampul dan rute bersebelahan. */
    private boolean duo() { return shown(ART) && shown(TRACK); }
    private float inner() { return look.slip ? 700 : W - 160; }

    /** Ukuran asli tiap elemen. Tinggi rute dan sampul mengikuti ruang yang tersisa. */
    private float[] size(int k, float free) {
        float w = inner();
        switch (k) {
            case DATE: font(look.slip ? Ui.reg : Ui.med, 36); return new float[]{p.measureText(date()), 44};
            case ART: { float s = Math.min(duo() ? (w - 44) / 2 : w, free); return new float[]{s, s}; }
            case TRACK: return new float[]{duo() ? (w - 44) / 2 : w, free};
            case KM: { float z = big(); font(Ui.semi, z); float a = p.measureText(Fmt.km(run.dist)); font(Ui.med, z * 0.33f); return new float[]{a + z * 0.11f + p.measureText("km"), z * 0.84f}; }
            case SONGS: return new float[]{w, (look.slip ? 40 : 0) + 54 + 56 * songs.size() + (more > 0 ? 48 : 0)};
            default: if (look.slip) return new float[]{w, 58};
                font(Ui.semi, 64); float a = p.measureText(value(k)); font(Ui.reg, 34); return new float[]{Math.max(a, p.measureText(label(k))), 112};
        }
    }
    private float big() { return look.slip ? 150 : look.id.equals("album") ? 170 : 220; }
    private String date() { return Fmt.date(run.started, "EEEE, d MMMM yyyy"); }
    private String value(int k) { return k == TIME ? Fmt.time(run.moving) : Fmt.pace(run.moving / run.dist) + " /km"; }
    private String label(int k) { return k == TIME ? "Waktu" : "Pace rata-rata"; }

    /** Hitung tempat semua elemen: {kiri, atas, lebar, tinggi, skala}. */
    float[][] place() {
        float top = look.slip ? slipTop() + 70 : story ? 250 : 70, end = look.slip ? slipEnd() - 70 : h() - (story ? 300 : 70), gap = look.slip ? 34 : 44, used = 0; int flex = 0, rows = 0;
        boolean pair = !look.slip && shown(TIME) && shown(PACE);
        for (int k = 0; k < N; k++) if (shown(k)) {
            if (k == PACE && pair || k == TRACK && duo()) continue;
            rows++; if (k == TRACK || k == ART) flex++; else used += size(k, 0)[1];
        }
        float room = end - top - used - gap * Math.max(0, rows - 1), free = flex == 0 ? 0 : Math.max(200, Math.min(duo() ? (inner() - 44) / 2 : story ? 900 : 760, room / flex)), y = top + Math.max(0, (room - free * flex) / 2);
        for (int k = 0; k < N; k++) {
            box[k] = null; if (!shown(k)) continue;
            float[] s = size(k, free); float x = look.mid ? (W - s[0]) / 2 : 80;
            if (pair && k == TIME) x = look.mid ? W / 2f - 210 - s[0] / 2 : 80;
            if (pair && k == PACE) { x = look.mid ? W / 2f + 210 - s[0] / 2 : 460; y -= size(TIME, 0)[1] + gap; }
            if (duo() && k == ART) x = 80 + (inner() - 44) / 2 - s[0];
            if (duo() && k == TRACK) { x = 80 + (inner() + 44) / 2; y -= size(ART, free)[1] + gap; }
            box[k] = new float[]{x, y, s[0], s[1], 1}; y += s[1] + gap;
            if (at[k] != null) { float z = at[k][2]; box[k] = new float[]{at[k][0] * W - s[0] * z / 2, at[k][1] * h() - s[1] * z / 2, s[0] * z, s[1] * z, z}; }
        }
        return box;
    }

    private float slipTop() { return story ? 230 : 50; }
    private float slipEnd() { return h() - (story ? 280 : 50); }

    void draw(Canvas c) {
        if (look.bg != 0) c.drawColor(look.bg);
        if (look.id.equals("foto") && photo != null) {
            float k = Math.max(W / (float) photo.getWidth(), h() / (float) photo.getHeight()), w = photo.getWidth() * k, t = photo.getHeight() * k;
            c.drawBitmap(photo, null, new RectF((W - w) / 2, (h() - t) / 2, (W + w) / 2, (h() + t) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
            c.drawColor(Ui.a(Ui.INK, 125)); // digelapkan rata supaya angkanya terbaca
        }
        if (look.slip) slip(c);
        float[][] b = place();
        for (int k = 0; k < N; k++) if (b[k] != null) { c.save(); c.translate(b[k][0], b[k][1]); c.scale(b[k][4], b[k][4]); one(c, k, b[k][2] / b[k][4], b[k][3] / b[k][4]); c.restore(); }
    }

    /** Kertas struk dengan tepi sobek di atas dan bawah. */
    private void slip(Canvas c) {
        float l = 110, r = W - 110, t = slipTop(), e = slipEnd(), z = 20; Path q = new Path(); q.moveTo(l, t);
        int n = Math.round((r - l) / z);
        for (int i = 1; i <= n; i++) q.lineTo(l + (r - l) * i / n, t + (i % 2) * z);
        for (int i = n; i >= 0; i--) q.lineTo(l + (r - l) * i / n, e - (i % 2) * z);
        q.close(); p.setColor(Ui.PAPER); p.setStyle(Paint.Style.FILL); c.drawPath(q, p);
    }

    private void one(Canvas c, int k, float w, float h) {
        int dim = Ui.a(look.fg, 205);
        switch (k) {
            case DATE: text(c, date(), 0, 35, look.slip ? Ui.reg : Ui.med, 36, dim); break;
            case ART: {
                List<Bitmap> l = covers(); int n = l.size() >= 4 ? 2 : 1; float g = 12, s = (w - g * (n - 1)) / n; Paint f = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
                for (int i = 0; i < n * n; i++) {
                    Bitmap b = l.get(i); float x = i % n * (s + g), y = i / n * (s + g), z = s / (b.getWidth() == b.getHeight() ? b.getWidth() : b.getWidth() * 9 / 16f); Matrix m = new Matrix(); m.setScale(z, z); m.postTranslate(x + (s - b.getWidth() * z) / 2, y + (s - b.getHeight() * z) / 2);
                    BitmapShader q = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); q.setLocalMatrix(m); f.setShader(q); c.drawRoundRect(x, y, x + s, y + s, 24, 24, f);
                }
                break;
            }
            case TRACK: Track.draw(c, pts, 30, 30, w - 30, h - 30, look.id.equals("kuning") ? 20 : 14, look.fg, look.slip ? Ui.PAPER : look.bg != 0 ? look.bg : look.fg == Ui.PAPER ? Ui.INK : Ui.PAPER, false, look.line); break;
            case KM: { float z = big(); String s = Fmt.km(run.dist); text(c, s, 0, z * 0.73f, Ui.semi, z, look.fg); font(Ui.semi, z); text(c, "km", p.measureText(s) + z * 0.11f, z * 0.73f, Ui.med, z * 0.33f, look.line); break; }
            case SONGS: songs(c, w, dim); break;
            default:
                if (look.slip) { text(c, label(k), 0, 42, Ui.reg, 36, dim); font(Ui.semi, 40); text(c, value(k), w - p.measureText(value(k)), 42, Ui.semi, 40, look.fg); return; }
                font(Ui.semi, 64); float a = p.measureText(value(k)); font(Ui.reg, 34); float b = p.measureText(label(k));
                text(c, value(k), look.mid ? (w - a) / 2 : 0, 50, Ui.semi, 64, look.fg); text(c, label(k), look.mid ? (w - b) / 2 : 0, 102, Ui.reg, 34, dim);
        }
    }

    private void songs(Canvas c, float w, int dim) {
        float y = 0;
        if (look.slip) { p.setColor(dim); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setPathEffect(new DashPathEffect(new float[]{14, 12}, 0)); c.drawLine(0, 6, w, 6, p); p.setPathEffect(null); p.setStyle(Paint.Style.FILL); y = 40; }
        line(c, "Lagu saat lari", null, y + 32, w, 32, dim, dim); y += 54;
        for (MusicService.Song s : songs) { line(c, s.title, s.artist, y + 40, w, 38, look.fg, dim); y += 56; }
        if (more > 0) line(c, "dan " + more + " lagu lain", null, y + 34, w, 32, dim, dim);
    }

    /** Judul tebal lalu artis, dipendekkan supaya muat. Struk menaruh artis di kanan. */
    private void line(Canvas c, String s, String sub, float y, float w, float z, int color, int dim) {
        Typeface f = sub == null ? Ui.reg : Ui.semi; font(f, z); String t = TextUtils.ellipsize(s, p, sub == null || sub.isEmpty() ? w : w * 0.62f, TextUtils.TruncateAt.END).toString(); float a = p.measureText(t);
        String u = ""; float b = 0; if (sub != null && !sub.isEmpty()) { font(Ui.reg, z * 0.9f); u = TextUtils.ellipsize(sub, p, w - a - 22, TextUtils.TruncateAt.END).toString(); b = p.measureText(u) + 22; }
        float x = look.mid && !look.slip ? (w - a - b) / 2 : 0;
        text(c, t, x, y, f, z, color); if (b > 0) text(c, u, look.slip ? w - b + 22 : x + a + 22, y, Ui.reg, z * 0.9f, dim);
    }

    private void font(Typeface t, float z) { p.setTypeface(t); p.setTextSize(z); }
    private void text(Canvas c, String s, float x, float y, Typeface t, float z, int color) { font(t, z); p.setColor(color); c.drawText(s, x, y, p); }

    Bitmap bitmap() { Bitmap b = Bitmap.createBitmap(W, h(), Bitmap.Config.ARGB_8888); draw(new Canvas(b)); return b; }

    // ---------- Susunan user ----------
    String save() {
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < N; k++) if (at[k] != null) b.append(k).append(',').append(at[k][0]).append(',').append(at[k][1]).append(',').append(at[k][2]).append(';');
        return b.toString();
    }
    void restore(String s) {
        Arrays.fill(at, null);
        for (String q : s.split(";")) try { String[] a = q.split(","); if (a.length == 4) move(Integer.parseInt(a[0]), Float.parseFloat(a[1]), Float.parseFloat(a[2]), Float.parseFloat(a[3])); } catch (RuntimeException ignored) { }
    }
    /** Tengah elemen tidak pernah keluar dari gambar. */
    void move(int k, float x, float y, float z) { at[k] = new float[]{Math.max(0, Math.min(1, x)), Math.max(0, Math.min(1, y)), Math.max(0.4f, Math.min(2.5f, z))}; }
}
