package id.jejak.lari;

import java.util.*;
import java.util.function.Function;

/**
 * Selera musik dari kebiasaan memutar. Tiap lagu punya angka "hangat": naik saat didengar, turun saat dilewati, dan luntur separuh tiap 30 hari.
 * Tanpa Android, supaya bisa dites. Datanya hanya ada di HP ini.
 */
public final class Taste {
    static final long HALF = 30 * 24 * 3600000L;
    public static final double PLAY = 1, SKIP = -0.7;

    /** Angka hangat hari ini, dari nilai yang disimpan pada waktu at. */
    public static double fade(double heat, long at, long now) { return at <= 0 ? 0 : heat * Math.pow(0.5, Math.max(0, now - at) / (double) HALF); }
    public static double add(double heat, long at, long now, double w) { return Math.max(-3, Math.min(20, fade(heat, at, now) + w)); }

    /** Sudah cukup lama didengar untuk dihitung suka: separuh lagu, paling lama 2 menit. */
    public static boolean liked(long heard, long dur) { return heard >= Math.min(120000, dur > 0 ? dur / 2 : 120000); }

    /** Bibit rekomendasi: sebanyak n dari daftar terurut, artisnya beda-beda. */
    public static <T> List<T> seeds(List<T> top, Function<T, String> artist, int n) {
        List<T> l = new ArrayList<>(); Set<String> seen = new HashSet<>();
        for (T t : top) if (l.size() < n && seen.add(artist.apply(t))) l.add(t);
        return l;
    }

    /**
     * Gabungkan beberapa daftar lagu serupa. Urutan asli tetap paling menentukan, lalu artis dan lagu yang sering didengar dinaikkan.
     * Lagu yang berulang kali dilewati dibuang, dan artis yang sama diberi jarak dua lagu selama masih ada pilihan lain.
     */
    public static <T> List<T> blend(List<List<T>> src, Function<T, String> key, Function<T, String> artist, Map<String, Double> songs, Map<String, Double> artists, Set<String> skip, int n) {
        Map<String, T> pool = new LinkedHashMap<>(); Map<String, Double> score = new HashMap<>();
        for (int s = 0; s < src.size(); s++) {
            List<T> l = src.get(s);
            for (int i = 0; i < l.size(); i++) {
                String k = key.apply(l.get(i)); double h = songs.getOrDefault(k, 0.0);
                if (skip.contains(k) || h <= -1) continue;
                double v = 1 - 0.8 * i / l.size() - (s > 0 ? 0.1 : 0) + 0.4 * Math.tanh(artists.getOrDefault(artist.apply(l.get(i)), 0.0) / 4) + 0.2 * Math.tanh(h / 2);
                pool.putIfAbsent(k, l.get(i)); score.merge(k, v, (a, b) -> Math.max(a, b) + 0.2); // muncul di dua daftar: lebih cocok
            }
        }
        List<String> left = new ArrayList<>(pool.keySet()); left.sort((a, b) -> Double.compare(score.get(b), score.get(a)));
        List<T> out = new ArrayList<>(); List<String> last = new ArrayList<>();
        while (out.size() < n && !left.isEmpty()) {
            int at = 0;
            for (int i = 0; i < left.size(); i++) if (!last.contains(artist.apply(pool.get(left.get(i))))) { at = i; break; }
            T t = pool.get(left.remove(at)); out.add(t);
            last.add(artist.apply(t)); if (last.size() > 2) last.remove(0);
        }
        return out;
    }
}
