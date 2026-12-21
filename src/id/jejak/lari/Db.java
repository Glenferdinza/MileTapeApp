package id.jejak.lari;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

final class Db extends SQLiteOpenHelper {
    static final class Run {
        long id, started, moving, best1, best5;
        double dist;
        int batt0, batt1;
        String thumb, note;
        int feel;                              // 0 kosong, 1 ringan, 2 sedang, 3 berat
        long shoe;
        int spm;                               // langkah per menit rata-rata, 0 kalau tidak tercatat
        String sig;                            // sidik rute, null kalau belum dihitung
    }

    /** Rute yang dibuat sendiri atau disimpan dari lari. */
    static final class Way { long id; String name; double[] ll; double dist; }

    static final class Shoe { long id; String name; double base, dist; int limit; boolean retired; double total() { return base + dist; } }

    private static Db one;
    static synchronized Db get(Context c) { return one == null ? one = new Db(c.getApplicationContext()) : one; }

    private Db(Context c) { super(c, "jejak.db", null, 4); setWriteAheadLoggingEnabled(true); }

    private static final String SHOES = "CREATE TABLE shoes(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, base REAL DEFAULT 0, lim INTEGER DEFAULT 500, retired INTEGER DEFAULT 0)";

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE runs(id INTEGER PRIMARY KEY AUTOINCREMENT, started INTEGER, dist REAL DEFAULT 0, moving INTEGER DEFAULT 0,"
                + "done INTEGER DEFAULT 0, deleted INTEGER DEFAULT 0, batt0 INTEGER, batt1 INTEGER DEFAULT -1, best1 INTEGER DEFAULT -1,"
                + "best5 INTEGER DEFAULT -1, target REAL DEFAULT 0, thumb TEXT, iv TEXT, feel INTEGER DEFAULT 0, note TEXT, shoe INTEGER DEFAULT 0, spm INTEGER DEFAULT 0, sig TEXT)");
        d.execSQL(SHOES); v4(d);
        d.execSQL("CREATE TABLE points(run INTEGER, seg INTEGER, lat REAL, lon REAL, alt REAL, wall INTEGER, d REAL, m INTEGER)");
        d.execSQL("CREATE INDEX pr ON points(run)");
    }

    private static void v4(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE routes(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, ll TEXT, dist REAL)");
        d.execSQL("CREATE TABLE tempo(song INTEGER PRIMARY KEY, bpm INTEGER)");
        d.execSQL("CREATE TABLE got(k TEXT PRIMARY KEY, song INTEGER)");
    }

    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) {
        if (a < 2) d.execSQL("ALTER TABLE runs ADD COLUMN iv TEXT");
        if (a < 3) {
            d.execSQL("ALTER TABLE runs ADD COLUMN feel INTEGER DEFAULT 0");
            d.execSQL("ALTER TABLE runs ADD COLUMN note TEXT");
            d.execSQL("ALTER TABLE runs ADD COLUMN shoe INTEGER DEFAULT 0");
            d.execSQL(SHOES);
        }
        if (a < 4) { d.execSQL("ALTER TABLE runs ADD COLUMN spm INTEGER DEFAULT 0"); d.execSQL("ALTER TABLE runs ADD COLUMN sig TEXT"); v4(d); }
    }

    long begin(long wall, double target, int batt, String iv) {
        ContentValues v = new ContentValues();
        v.put("started", wall); v.put("target", target); v.put("batt0", batt); v.put("iv", iv);
        return getWritableDatabase().insert("runs", null, v);
    }

    void point(long run, RunEngine.Pt p) {
        ContentValues v = new ContentValues();
        v.put("run", run); v.put("seg", p.seg); v.put("lat", p.lat); v.put("lon", p.lon);
        if (!Double.isNaN(p.alt)) v.put("alt", p.alt);
        v.put("wall", p.wall); v.put("d", p.d); v.put("m", p.m);
        getWritableDatabase().insert("points", null, v);
    }

    void moving(long run, long ms, double dist) {
        getWritableDatabase().execSQL("UPDATE runs SET moving=?, dist=? WHERE id=?", new Object[]{ms, dist, run});
    }

    void finish(long run, List<RunEngine.Pt> pts, double dist, long moving, int batt) {
        getWritableDatabase().execSQL("UPDATE runs SET done=1, dist=?, moving=?, batt1=?, best1=?, best5=?, thumb=?, sig=? WHERE id=?",
                new Object[]{dist, moving, batt, RunEngine.best(pts, 1000), RunEngine.best(pts, 5000), Track.thumb(pts), sigText(pts), run});
    }

    private static String sigText(List<RunEngine.Pt> pts) { double[] s = Route.sig(pts); return s == null ? "" : Route.text(s); }
    void spm(long run, int v) { getWritableDatabase().execSQL("UPDATE runs SET spm=? WHERE id=?", new Object[]{v, run}); }

    /** Sidik rute untuk lari dari versi lama. Panggil di luar thread utama. */
    void fillSigs() {
        for (Run r : runs()) if (r.sig == null) getWritableDatabase().execSQL("UPDATE runs SET sig=? WHERE id=?", new Object[]{sigText(points(r.id)), r.id});
    }

    List<Way> ways() {
        List<Way> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,name,ll,dist FROM routes ORDER BY id DESC", null)) {
            while (c.moveToNext()) {
                Way w = new Way();
                w.id = c.getLong(0); w.name = c.getString(1); w.ll = Route.parse(c.getString(2)); w.dist = c.getDouble(3);
                if (w.ll != null) l.add(w);
            }
        }
        return l;
    }
    Way way(long id) { for (Way w : ways()) if (w.id == id) return w; return null; }
    long saveWay(Way w) {
        ContentValues v = new ContentValues();
        v.put("name", w.name); v.put("ll", Route.text(w.ll)); v.put("dist", w.dist);
        if (w.id > 0) { getWritableDatabase().update("routes", v, "id=?", new String[]{"" + w.id}); return w.id; }
        return w.id = getWritableDatabase().insert("routes", null, v);
    }
    void dropWay(long id) { getWritableDatabase().execSQL("DELETE FROM routes WHERE id=?", new Object[]{id}); }

    java.util.Map<Long, Integer> tempos() {
        java.util.Map<Long, Integer> m = new java.util.HashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT song,bpm FROM tempo", null)) { while (c.moveToNext()) m.put(c.getLong(0), c.getInt(1)); }
        return m;
    }
    void tempo(long song, int bpm) { getWritableDatabase().execSQL("INSERT OR REPLACE INTO tempo VALUES(?,?)", new Object[]{song, bpm}); }

    /** Lagu yang pernah diunduh: kunci katalog dan id lagu di HP. */
    java.util.Map<String, Long> got() {
        java.util.Map<String, Long> m = new java.util.HashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT k,song FROM got", null)) { while (c.moveToNext()) m.put(c.getString(0), c.getLong(1)); }
        return m;
    }
    void got(String k, long song) { getWritableDatabase().execSQL("INSERT OR REPLACE INTO got VALUES(?,?)", new Object[]{k, song}); }
    void lost(String k) { getWritableDatabase().execSQL("DELETE FROM got WHERE k=?", new Object[]{k}); }

    void drop(long run) {
        SQLiteDatabase d = getWritableDatabase();
        d.execSQL("DELETE FROM points WHERE run=?", new Object[]{run});
        d.execSQL("DELETE FROM runs WHERE id=?", new Object[]{run});
    }

    void deleted(long run, boolean on) { getWritableDatabase().execSQL("UPDATE runs SET deleted=? WHERE id=?", new Object[]{on ? 1 : 0, run}); }

    /** Hapus permanen lari yang sudah lewat masa "Urungkan". */
    void purge() {
        SQLiteDatabase d = getWritableDatabase();
        d.execSQL("DELETE FROM points WHERE run IN (SELECT id FROM runs WHERE deleted=1)");
        d.execSQL("DELETE FROM runs WHERE deleted=1");
    }

    private List<Run> query(String where, String... args) {
        List<Run> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,started,dist,moving,batt0,batt1,best1,best5,thumb,feel,note,shoe,spm,sig FROM runs WHERE deleted=0 AND " + where, args)) {
            while (c.moveToNext()) {
                Run r = new Run();
                r.id = c.getLong(0); r.started = c.getLong(1); r.dist = c.getDouble(2); r.moving = c.getLong(3);
                r.batt0 = c.getInt(4); r.batt1 = c.getInt(5); r.best1 = c.getLong(6); r.best5 = c.getLong(7);
                r.thumb = c.isNull(8) ? "" : c.getString(8);
                r.feel = c.getInt(9); r.note = c.isNull(10) ? "" : c.getString(10); r.shoe = c.getLong(11);
                r.spm = c.getInt(12); r.sig = c.isNull(13) ? null : c.getString(13);
                l.add(r);
            }
        }
        return l;
    }

    List<Run> runs() { return query("done=1 ORDER BY started DESC"); }
    Run run(long id) { List<Run> l = query("id=?", "" + id); return l.isEmpty() ? null : l.get(0); }
    /** Lari yang terputus karena aplikasi atau HP mati. */
    Run unfinished() { List<Run> l = query("done=0 ORDER BY id DESC LIMIT 1"); return l.isEmpty() ? null : l.get(0); }

    double target(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT target FROM runs WHERE id=?", new String[]{"" + id})) { return c.moveToFirst() ? c.getDouble(0) : 0; }
    }

    void extra(long run, int feel, String note, long shoe) {
        getWritableDatabase().execSQL("UPDATE runs SET feel=?, note=?, shoe=? WHERE id=?", new Object[]{feel, note, shoe, run});
    }

    List<Shoe> shoes() {
        List<Shoe> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT s.id,s.name,s.base,s.lim,s.retired,COALESCE((SELECT SUM(dist) FROM runs WHERE shoe=s.id AND done=1 AND deleted=0),0) FROM shoes s ORDER BY s.retired, s.id DESC", null)) {
            while (c.moveToNext()) {
                Shoe s = new Shoe();
                s.id = c.getLong(0); s.name = c.getString(1); s.base = c.getDouble(2); s.limit = c.getInt(3); s.retired = c.getInt(4) == 1; s.dist = c.getDouble(5);
                l.add(s);
            }
        }
        return l;
    }

    long saveShoe(Shoe s) {
        ContentValues v = new ContentValues();
        v.put("name", s.name); v.put("base", s.base); v.put("lim", s.limit); v.put("retired", s.retired ? 1 : 0);
        if (s.id > 0) { getWritableDatabase().update("shoes", v, "id=?", new String[]{"" + s.id}); return s.id; }
        return s.id = getWritableDatabase().insert("shoes", null, v);
    }

    String interval(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT iv FROM runs WHERE id=?", new String[]{"" + id})) { return c.moveToFirst() ? c.getString(0) : null; }
    }

    List<RunEngine.Pt> points(long run) {
        List<RunEngine.Pt> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT seg,lat,lon,alt,wall,d,m FROM points WHERE run=? ORDER BY rowid", new String[]{"" + run})) {
            while (c.moveToNext()) {
                RunEngine.Pt p = new RunEngine.Pt();
                p.seg = c.getInt(0); p.lat = c.getDouble(1); p.lon = c.getDouble(2); p.alt = c.isNull(3) ? Double.NaN : c.getDouble(3);
                p.wall = c.getLong(4); p.d = c.getDouble(5); p.m = c.getLong(6);
                l.add(p);
            }
        }
        return l;
    }
}
