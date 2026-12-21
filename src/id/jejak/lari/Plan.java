package id.jejak.lari;

import java.util.Calendar;

/** Rencana 8 minggu, 3 latihan per minggu, dari lari 1 menit sampai 30 menit tanpa henti. Tanpa kelas Android. */
public final class Plan {
    public static final int WEEKS = 8, PER_WEEK = 3, TOTAL = WEEKS * PER_WEEK;
    private static final Interval[] W = {
            new Interval(60, 120, 8), new Interval(90, 120, 7), new Interval(120, 90, 7), new Interval(180, 90, 5),
            new Interval(300, 120, 4), new Interval(480, 120, 3), new Interval(840, 60, 2), new Interval(1800, 60, 1)};

    /** Selasa, Kamis, Minggu. Bit 0 = Senin. */
    public static final int DAYS = 1 << 1 | 1 << 3 | 1 << 6;

    /** @param done jumlah latihan yang sudah selesai */
    public static Interval session(int done) { return W[Math.min(WEEKS - 1, done / PER_WEEK)]; }

    public static int week(int done) { return Math.min(WEEKS, done / PER_WEEK + 1); }

    public static String text(Interval i) {
        return i.reps == 1 ? "Lari " + Fmt.spokenTime(i.run * 1000L) + " tanpa henti"
                : "Lari " + Fmt.spokenTime(i.run * 1000L) + ", jalan " + Fmt.spokenTime(i.walk * 1000L) + ", " + i.reps + " kali";
    }

    /** Waktu pengingat berikutnya setelah now, -1 kalau tidak ada hari yang dipilih. */
    public static long next(long now, int days, int hour) {
        if ((days & 127) == 0) return -1;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, hour); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        while (c.getTimeInMillis() <= now || (days >> ((c.get(Calendar.DAY_OF_WEEK) + 5) % 7) & 1) == 0) c.add(Calendar.DATE, 1);
        return c.getTimeInMillis();
    }

    /** Berapa minggu berturut-turut target tercapai. Minggu berjalan dihitung hanya kalau sudah tercapai. */
    public static int streak(long[] started, double[] dist, double goal, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DATE, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        long end = Long.MAX_VALUE;
        for (int n = 0, w = 0; ; w++) {
            long from = c.getTimeInMillis();
            double sum = 0;
            for (int i = 0; i < started.length; i++) if (started[i] >= from && started[i] < end) sum += dist[i];
            if (sum >= goal && goal > 0) n++; else if (w > 0) return n;
            end = from;
            c.add(Calendar.DATE, -7);
        }
    }
}
