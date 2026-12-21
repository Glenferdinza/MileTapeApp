package id.jejak.lari;

/** Latihan interval: lari, jalan, diulang. Jalan setelah ulangan terakhir tidak ada. Tanpa kelas Android. */
public final class Interval {
    public final int run, walk, reps; // detik, detik, kali

    public Interval(int run, int walk, int reps) { this.run = run; this.walk = walk; this.reps = reps; }

    /** @return null kalau teks kosong atau tidak sah. */
    public static Interval parse(String s) {
        if (s == null || !s.matches("\\d{1,4},\\d{1,4},\\d{1,3}")) return null;
        String[] a = s.split(",");
        Interval i = new Interval(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
        return i.run > 0 && i.walk > 0 && i.reps > 0 ? i : null;
    }

    @Override public String toString() { return run + "," + walk + "," + reps; }

    public long total() { return (reps * (long) (run + walk) - walk) * 1000; }

    /** Fase ke berapa: genap = lari, ganjil = jalan, -1 = selesai. */
    public int phase(long ms) {
        if (ms >= total()) return -1;
        long c = (run + walk) * 1000L;
        return (int) (ms / c * 2 + (ms % c >= run * 1000L ? 1 : 0));
    }

    /** Sisa waktu fase sekarang (ms). */
    public long left(long ms) {
        int p = phase(ms);
        if (p < 0) return 0;
        long c = (run + walk) * 1000L, in = ms % c;
        return p % 2 == 0 ? run * 1000L - in : c - in;
    }

    public static boolean isRun(int phase) { return phase % 2 == 0; }

    public static int rep(int phase) { return phase / 2 + 1; }
}
