package id.jejak.lari;

import java.util.*;

/** Perkiraan waktu lomba dari lari yang sudah ada, rumus Riegel: T2 = T1 x (D2 / D1)^1,06. */
public final class Predict {
    static final long WINDOW = 42L * 86400000;
    static final double MIN = 1500;

    public static long time(double dist, long ms, double goal) { return Math.round(ms * Math.pow(goal / dist, 1.06)); }

    /** Perkiraan terbaik dari lari dalam 6 minggu sebelum `at`. -1 kalau belum ada lari yang cukup jauh. */
    public static long at(long[] started, double[] dist, long[] moving, double goal, long at) {
        long best = -1;
        for (int i = 0; i < started.length; i++) {
            if (started[i] > at || at - started[i] > WINDOW || dist[i] < MIN) continue;
            long t = time(dist[i], moving[i], goal);
            if (best < 0 || t < best) best = t;
        }
        return best;
    }

    /** Perkiraan setelah tiap lari, urut dari yang lama, paling banyak n titik terakhir. Dalam detik. */
    public static List<Double> trend(long[] started, double[] dist, long[] moving, double goal, int n) {
        Integer[] o = new Integer[started.length];
        for (int i = 0; i < o.length; i++) o[i] = i;
        Arrays.sort(o, Comparator.comparingLong(i -> started[i]));
        List<Double> l = new ArrayList<>();
        for (int i : o) if (dist[i] >= MIN) l.add(at(started, dist, moving, goal, started[i]) / 1000.0);
        return l.size() > n ? new ArrayList<>(l.subList(l.size() - n, l.size())) : l;
    }
}
