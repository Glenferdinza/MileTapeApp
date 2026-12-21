package id.jejak.lari;

import java.util.*;

/** Misi mingguan dan tingkat jangka panjang. Semua dihitung dari riwayat lari, jadi tidak bisa salah catat. Tanpa kelas Android. */
public final class Mission {
    public String title, note, key;
    public double part;                        // kemajuan 0 sampai 1
    public boolean done;
    public int runKm = -1;                     // target saat misi dijalankan, 0 = target yang sedang dipilih, -1 = tidak bisa dijalankan langsung
    public int level, levels;                  // hanya untuk tingkat

    private static final double[][] L = {{5, 10, 25, 50, 100, 250, 500, 1000, 2000}, {1, 3, 5, 10, 15, 21, 42}, {1, 5, 10, 25, 50, 100, 200, 365}, {480, 420, 390, 360, 330, 300, 270}};

    private static Mission of(String key, String title, double now, double goal, String unit, int runKm) {
        Mission m = new Mission();
        m.key = key; m.title = title; m.part = Math.min(1, now / goal); m.done = now >= goal - 1e-6; m.runKm = m.done ? -1 : runKm;
        m.note = m.done ? "Selesai" : unit.equals("km") ? Fmt.km1(now * 1000) + " dari " + Math.round(goal) + " km" : Math.round(now) + " dari " + Math.round(goal) + " " + unit;
        return m;
    }

    /** Tiga misi minggu ini. Misi ketiga berganti tiap Senin. Lari di bawah 1 km tidak dihitung sebagai satu lari. */
    public static List<Mission> week(long[] st, double[] di, double goalKm, long now) {
        long mon = Recap.startOf(now, 0).getTimeInMillis(), old = mon - 28 * 86400000L;
        double sum = 0, best = 0, past = 0; int n = 0, early = 0;
        Calendar c = Calendar.getInstance();
        for (int i = 0; i < st.length; i++) {
            if (st[i] < mon) { if (st[i] >= old) past = Math.max(past, di[i]); continue; }
            sum += di[i]; best = Math.max(best, di[i]);
            if (di[i] < 1000) continue;
            n++; c.setTimeInMillis(st[i]); if (c.get(Calendar.HOUR_OF_DAY) < 7) early++;
        }
        List<Mission> l = new ArrayList<>();
        int times = goalKm <= 10 ? 2 : 3;
        l.add(of("kali", "Lari " + times + " kali", n, times, "lari", 0));
        l.add(of("jarak", "Kumpulkan " + Math.round(goalKm) + " km", sum / 1000, goalKm, "km", 0));
        // Sejauh lari terjauh 4 minggu terakhir, dibulatkan ke atas: menantang sedikit, tanpa lonjakan jarak.
        int far = (int) Math.max(2, Math.min(21, Math.ceil(past / 1000 - 0.05)));
        if (((mon + 43200000L) / 604800000L & 1) == 0) l.add(of("jauh", "Sekali lari " + far + " km", best / 1000, far, "km", far));
        else l.add(of("pagi", "Lari sebelum jam 7 pagi", early, 1, "lari", 0));
        return l;
    }

    /** Tingkat berikutnya untuk jarak total, sekali lari, jumlah lari, dan 1 km tercepat. best1 dalam milidetik, 0 atau kurang = belum ada. */
    public static List<Mission> levels(double[] di, long[] best1) {
        double sum = 0, far = 0; int n = 0; long fast = Long.MAX_VALUE;
        for (int i = 0; i < di.length; i++) { sum += di[i]; far = Math.max(far, di[i]); if (di[i] >= 1000) n++; if (best1[i] > 0) fast = Math.min(fast, best1[i]); }
        List<Mission> l = new ArrayList<>();
        double[] v = {sum / 1000, far / 1000, n, fast == Long.MAX_VALUE ? 0 : fast / 1000.0};
        String[] k = {"total", "sekali", "banyak", "cepat"};
        for (int i = 0; i < 4; i++) {
            int at = 0; while (at < L[i].length && reached(i, v[i], L[i][at])) at++;
            double g = L[i][Math.min(at, L[i].length - 1)];
            Mission m = of(k[i], name(i, g), i == 3 ? v[3] <= 0 ? 0 : g / v[3] : v[i], i == 3 ? 1 : g, i < 2 ? "km" : "lari", i == 1 ? (int) g : 0);
            if (i == 3 && !m.done) m.note = v[3] <= 0 ? "Belum ada lari 1 km" : "Terbaikmu " + Fmt.time(fast);
            m.level = at; m.levels = L[i].length; l.add(m);
        }
        return l;
    }

    private static boolean reached(int i, double v, double g) { return i == 3 ? v > 0 && v <= g : v >= g - 1e-6; }

    private static String name(int i, double g) {
        return i == 0 ? "Total " + Math.round(g) + " km" : i == 1 ? "Sekali lari " + Math.round(g) + " km"
                : i == 2 ? (g == 1 ? "Lari pertama 1 km" : Math.round(g) + " kali lari") : "1 km di bawah " + Fmt.time(Math.round(g) * 1000);
    }

    /** Misi yang selesai karena lari ke-at. */
    public static List<String> earned(long[] st, double[] di, long[] best1, int at, double goalKm, long now) {
        int n = st.length - 1; long[] s = new long[n], b = new long[n]; double[] d = new double[n];
        for (int i = 0, j = 0; i <= n; i++) if (i != at) { s[j] = st[i]; d[j] = di[i]; b[j++] = best1[i]; }
        List<String> l = new ArrayList<>();
        List<Mission> x = week(s, d, goalKm, now), y = week(st, di, goalKm, now);
        for (int i = 0; i < y.size(); i++) if (y.get(i).done && !x.get(i).done) l.add(y.get(i).title);
        x = levels(d, b); y = levels(di, best1);
        for (int i = 0; i < 4; i++) if (y.get(i).level > x.get(i).level) { String t = name(i, L[i][y.get(i).level - 1]); if (!l.contains(t)) l.add(t); }
        return l;
    }
}
