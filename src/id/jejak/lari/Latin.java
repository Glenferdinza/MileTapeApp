package id.jejak.lari;

import java.text.Normalizer;

/** Huruf Korea ke Latin menurut Revised Romanization, termasuk bunyi yang berubah di antara suku kata. Tanpa Android supaya bisa dites. */
public final class Latin {
    private static final String[] FIRST = {"g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"};
    private static final String[] MID = {"a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"};
    // Bunyi akhir kalau disusul konsonan, dan sisa yang pindah ke depan kalau disusul vokal.
    private static final String[] LAST = {"", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"};
    private static final String[] LINK = {"", "g", "kk", "ks", "n", "nj", "n", "d", "r", "lg", "lm", "lb", "ls", "lt", "lp", "r", "m", "b", "ps", "s", "ss", "ng", "j", "ch", "k", "t", "p", ""};

    /** @return "ja", "ko", "zh", atau null kalau tidak ada huruf Asia Timur */
    public static String lang(String s) {
        int ko = 0, ja = 0, zh = 0;
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c >= 0xAC00 && c <= 0xD7A3) ko++; else if (c >= 0x3041 && c <= 0x30FF && c != 0x30FB) ja++; else if (c >= 0x3400 && c <= 0x9FFF) zh++; }
        return ko + ja + zh == 0 ? null : ko > ja + zh ? "ko" : ja > 0 ? "ja" : ko > 0 ? "ko" : "zh";
    }

    public static String korean(String s) {
        StringBuilder b = new StringBuilder(); int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i); if (c < 0xAC00 || c > 0xD7A3) { b.append(c); continue; }
            int k = c - 0xAC00, f = k / 588, v = k % 588 / 28, l = k % 28, pl = i > 0 ? last(s.charAt(i - 1)) : -1, q = i + 1 < n ? first(s.charAt(i + 1)) : -1;
            // Awal suku kata: mengikuti akhir suku kata sebelumnya.
            String a = FIRST[f];
            if (pl == 27 || pl == 6 || pl == 15) { if (f == 0) a = "k"; else if (f == 3) a = "t"; else if (f == 12) a = "ch"; }
            if (f == 5 && pl > 0) a = pl == 8 || pl == 4 ? "l" : pl == 21 || pl == 16 || LAST[pl].equals("k") || LAST[pl].equals("p") || LAST[pl].equals("t") ? "n" : "l";
            if (f == 2 && pl == 8) a = "l";
            b.append(a).append(MID[v]);
            if (l == 0) continue;
            if (q == 11) {
                int nv = (s.charAt(i + 1) - 0xAC00) % 588 / 28;
                b.append(nv == 20 && l == 7 ? "j" : nv == 20 && l == 25 ? "ch" : LINK[l]);
            } else {
                String e = LAST[l];
                if (q == 2 || q == 6 || q == 5 && l != 8 && l != 4) e = e.equals("k") ? "ng" : e.equals("t") ? "n" : e.equals("p") ? "m" : e;
                if (l == 27 && (q == 0 || q == 3 || q == 12)) e = "";
                if (q == 5 && l == 4) e = "l";
                b.append(e);
            }
        }
        return b.toString();
    }
    private static int last(char c) { return c < 0xAC00 || c > 0xD7A3 ? -1 : (c - 0xAC00) % 28; }
    private static int first(char c) { return c < 0xAC00 || c > 0xD7A3 ? -1 : (c - 0xAC00) / 588; }

    /** Tanpa tanda nada, spasi rapi, huruf pertama besar. */
    public static String tidy(String s) {
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replace('’', '\'').replace('`', '\'').replace('，', ',').replace('。', '.').replace('？', '?').replace('！', '!').replace('　', ' ').replaceAll("\\s+", " ").replaceFirst("^[-\\s]+", "").trim();
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) return s.substring(0, i) + Character.toUpperCase(s.charAt(i)) + s.substring(i + 1);
        return s;
    }

    /** Pisahkan balasan yang digabung dengan angka pemisah. @return null kalau jumlah barisnya tidak cocok */
    public static String[] split(String s, String sep, int n) { String[] a = s.split(sep, -1); return a.length == n ? a : null; }
}
