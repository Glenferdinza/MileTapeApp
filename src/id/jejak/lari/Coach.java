package id.jejak.lari;

import java.util.List;

/** Penjaga pace dan lawan rekor. Tanpa kelas Android. */
public final class Coach {
    static final int TOLERANCE = 15;           // detik per km
    static final long HOLD = 30000, GAP = 60000;

    public final int target;                   // detik per km
    private long offSince = -1, lastSaid = -GAP, last = -1;
    private int side;

    public Coach(int target) { this.target = target; }

    /** @param pace detik per km, -1 kalau belum diketahui
     *  @return -1 terlalu lambat, 1 terlalu cepat, 0 diam */
    public int step(long moving, double pace) {
        if (moving < last) { offSince = -1; lastSaid = Math.min(lastSaid, moving); } // jeda otomatis memundurkan waktu
        last = moving;
        int s = pace <= 0 ? 0 : pace > target + TOLERANCE ? -1 : pace < target - TOLERANCE ? 1 : 0;
        if (s == 0 || s != side) { side = s; offSince = s == 0 ? -1 : moving; return 0; }
        if (offSince < 0) offSince = moving;
        if (moving - offSince < HOLD || moving - lastSaid < GAP) return 0;
        lastSaid = moving;
        return s;
    }

    /** Waktu lari lama (ms) saat mencapai jarak d, -1 kalau di luar jangkauannya. */
    public static long timeAt(List<RunEngine.Pt> pts, double d) {
        if (pts.isEmpty() || d < 0 || d > pts.get(pts.size() - 1).d) return -1;
        int lo = 0, hi = pts.size() - 1;
        while (lo < hi) { int mid = (lo + hi) / 2; if (pts.get(mid).d >= d) hi = mid; else lo = mid + 1; }
        RunEngine.Pt b = pts.get(lo);
        if (lo == 0) return b.m;
        RunEngine.Pt a = pts.get(lo - 1);
        return b.d <= a.d ? b.m : a.m + Math.round((d - a.d) / (b.d - a.d) * (b.m - a.m));
    }

    /** Selisih dalam detik di jarak yang sama. Positif = kamu di depan. null kalau tidak bisa dibandingkan. */
    public static Integer lead(List<RunEngine.Pt> ghost, List<RunEngine.Pt> me) {
        if (ghost == null || me.isEmpty()) return null;
        RunEngine.Pt p = me.get(me.size() - 1);
        long t = p.d < 50 ? -1 : timeAt(ghost, p.d);
        return t < 0 ? null : (int) Math.round((t - p.m) / 1000.0);
    }

    public static String leadText(int s) {
        return s == 0 ? "sama persis" : Fmt.spokenTime(Math.abs(s) * 1000L) + (s > 0 ? " lebih cepat" : " lebih lambat");
    }
}
