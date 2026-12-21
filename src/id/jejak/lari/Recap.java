package id.jejak.lari;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Rekap satu minggu (0), bulan (1), atau tahun (2). Tanpa kelas Android. */
public final class Recap {
    public double dist, prev;                  // meter, periode ini dan periode sebelumnya
    public long moving;
    public int runs;
    public double[] bars;                      // km per tanggal, atau per bulan
    public String[] labels;
    /** Pace (detik per km) berurutan: per lari untuk bulan, per bulan untuk tahun. */
    public final List<Double> pace = new ArrayList<>();
    public String title, prevTitle;

    public static Calendar startOf(long t, int unit) {
        if (unit > 0) return startOf(t, unit == 2);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.add(Calendar.DATE, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    public static void shift(Calendar c, int unit, int by) { c.add(unit == 2 ? Calendar.YEAR : unit == 1 ? Calendar.MONTH : Calendar.DATE, unit == 0 ? by * 7 : by); }

    public static Recap of(long[] started, double[] dist, long[] moving, Calendar from, int unit) {
        if (unit > 0) return of(started, dist, moving, from, unit == 2);
        Calendar next = (Calendar) from.clone(), before = (Calendar) from.clone(), last = (Calendar) from.clone();
        shift(next, 0, 1); shift(before, 0, -1); last.add(Calendar.DATE, 6);
        Recap r = new Recap();
        long a = from.getTimeInMillis(), b = next.getTimeInMillis(), p = before.getTimeInMillis();
        boolean one = from.get(Calendar.MONTH) == last.get(Calendar.MONTH);
        r.title = Fmt.date(a, one ? "d" : "d MMM") + " sampai " + Fmt.date(last.getTimeInMillis(), "d MMM yyyy"); r.prevTitle = "minggu sebelumnya";
        r.bars = new double[7]; r.labels = new String[]{"Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min"};
        Calendar c = Calendar.getInstance();
        for (int i = 0; i < started.length; i++) {
            if (started[i] >= p && started[i] < a) r.prev += dist[i];
            if (started[i] < a || started[i] >= b) continue;
            c.setTimeInMillis(started[i]);
            r.bars[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7] += dist[i];
            r.dist += dist[i]; r.moving += moving[i]; r.runs++;
        }
        return r;
    }

    public static Calendar startOf(long t, boolean year) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        if (year) c.set(Calendar.MONTH, 0);
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    /** Data masukan boleh dalam urutan apa pun, hasil pace selalu dari lama ke baru. */
    public static Recap of(long[] started, double[] dist, long[] moving, Calendar from, boolean year) {
        int unit = year ? Calendar.YEAR : Calendar.MONTH;
        Calendar next = (Calendar) from.clone(); next.add(unit, 1);
        Calendar before = (Calendar) from.clone(); before.add(unit, -1);
        long a = from.getTimeInMillis(), b = next.getTimeInMillis(), p = before.getTimeInMillis();
        String f = year ? "yyyy" : "MMMM yyyy";
        Recap r = new Recap();
        r.title = Fmt.date(a, f); r.prevTitle = Fmt.date(p, f);
        int n = year ? 12 : from.getActualMaximum(Calendar.DAY_OF_MONTH);
        r.bars = new double[n]; r.labels = new String[n];
        long[] ms = new long[n];
        for (int i = 0; i < n; i++) {
            if (year) { Calendar c = (Calendar) from.clone(); c.set(Calendar.MONTH, i); r.labels[i] = Fmt.date(c.getTimeInMillis(), "MMM"); }
            else r.labels[i] = i % 7 == 0 ? "" + (i + 1) : "";
        }
        List<Integer> in = new ArrayList<>();
        Calendar c = Calendar.getInstance();
        for (int i = 0; i < started.length; i++) {
            if (started[i] >= p && started[i] < a) r.prev += dist[i];
            if (started[i] < a || started[i] >= b) continue;
            c.setTimeInMillis(started[i]);
            int k = year ? c.get(Calendar.MONTH) : c.get(Calendar.DAY_OF_MONTH) - 1;
            r.bars[k] += dist[i]; ms[k] += moving[i];
            r.dist += dist[i]; r.moving += moving[i]; r.runs++;
            in.add(i);
        }
        if (year) { for (int i = 0; i < n; i++) if (r.bars[i] >= 500) r.pace.add(ms[i] / r.bars[i]); }
        else {
            in.sort((x, y) -> Long.compare(started[x], started[y]));
            // Lari di bawah 500 m pace-nya tidak mewakili.
            for (int i : in) if (dist[i] >= 500) r.pace.add(moving[i] / dist[i]);
        }
        return r;
    }
}
