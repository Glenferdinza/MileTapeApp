package id.jejak.lari;

import java.util.*;

/** Ketukan lagu per menit dan langkah per menit. Tanpa kelas Android supaya bisa dites. */
public final class Tempo {
    static final int HOP = 256;

    /** @return 80 sampai 179, atau 0 kalau ketukannya tidak jelas. */
    public static int bpm(short[] pcm, int n, int rate) {
        int f = n / HOP;
        if (f < rate * 8 / HOP) return 0;
        // Kenaikan energi antar potongan pendek = awal ketukan.
        double[] on = new double[f]; double prev = 0, lp = 0;
        for (int i = 0; i < f; i++) {
            double lo = 0, all = 0;
            for (int j = i * HOP; j < (i + 1) * HOP; j++) { lp += 0.03 * (pcm[j] - lp); lo += lp * lp; all += (double) pcm[j] * pcm[j]; }
            double e = Math.log(1 + lo / HOP) * 2 + Math.log(1 + all / HOP);
            on[i] = i == 0 ? 0 : Math.max(0, e - prev); prev = e;
        }
        double mean = 0; for (double v : on) mean += v; mean /= f;
        double zero = 0;
        for (int i = 0; i < f; i++) { on[i] -= mean; zero += on[i] * on[i]; }
        if (zero < 1e-6) return 0;
        double fps = rate / (double) HOP, best = 0, top = 0;
        for (double b = 80; b < 180; b += 0.5) {
            double s = corr(on, 60 * fps / b) + 0.5 * corr(on, 120 * fps / b) + 0.33 * corr(on, 240 * fps / b);
            s *= 1 - 0.12 * Math.abs(Math.log(b / 125) / Math.log(2)); // ragu antara ganda dan separuh: pilih yang di tengah
            if (s > best) { best = s; top = b; }
        }
        return best / zero < 0.12 ? 0 : (int) Math.min(179, Math.round(top));
    }

    private static double corr(double[] v, double lag) {
        int a = (int) lag; double w = lag - a, s = 0;
        for (int i = 0; i + a + 1 < v.length; i++) s += v[i] * (v[i + a] * (1 - w) + v[i + a + 1] * w);
        return s;
    }

    /** Jarak tempo lagu ke irama langkah. Lagu 85 bpm juga pas untuk 170 langkah per menit. */
    public static double off(int bpm, double want) {
        double a = Math.abs(bpm - want);
        return want >= 140 ? Math.min(a, Math.abs(bpm * 2 - want)) : a;
    }

    /** Lagu berikutnya: tempo terdekat, hindari yang baru diputar. -1 kalau tidak ada yang temponya diketahui. */
    public static int pick(int[] bpm, double want, Collection<Integer> recent) {
        int best = -1;
        for (int pass = 0; pass < 2 && best < 0; pass++)
            for (int i = 0; i < bpm.length; i++) {
                if (bpm[i] <= 0 || pass == 0 && recent.contains(i)) continue;
                if (best < 0 || off(bpm[i], want) < off(bpm[best], want)) best = i;
            }
        return best;
    }

    /** Langkah per menit dari 20 detik terakhir. */
    public static final class Steps {
        static final long WIN = 20000;
        private final ArrayDeque<Long> t = new ArrayDeque<>();
        public int total;
        public void add(long now) { total++; t.addLast(now); trim(now); }
        private void trim(long now) { while (!t.isEmpty() && now - t.peekFirst() > WIN) t.removeFirst(); }
        /** 0 kalau berhenti atau datanya kurang. */
        public int spm(long now) {
            trim(now);
            if (t.size() < 8 || now - t.peekLast() > 4000) return 0;
            long span = t.peekLast() - t.peekFirst();
            return span < 4000 ? 0 : (int) Math.round((t.size() - 1) * 60000.0 / span);
        }
    }
}
