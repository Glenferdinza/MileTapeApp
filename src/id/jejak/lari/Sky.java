package id.jejak.lari;

/**
 * Keadaan pencarian satelit dan teks yang ditampilkan. Tanpa kelas Android supaya bisa dites di komputer.
 * Posisi baru keluar kalau minimal 4 satelit dipakai, dan satelit baru bisa dipakai setelah data orbitnya
 * terbaca. Data orbit dari satelit butuh sinyal kuat tanpa putus, jadi yang dihitung sinyal kuat, bukan
 * sekadar satelit yang terdengar.
 */
public final class Sky {
    public static final float STRONG = 25f;  // dB-Hz, di bawah ini data orbit sulit terbaca dari satelit
    public static final int NEED = 4;

    public int heard = -1;                   // satelit yang sinyalnya tertangkap, -1 = belum ada laporan
    public int strong, used;

    /** Isi dari laporan satelit: kekuatan sinyal dan tanda dipakai, per satelit. */
    public boolean read(float[] cn0, boolean[] inFix, int n) {
        int h = 0, s = 0, u = 0;
        for (int i = 0; i < n; i++) {
            if (cn0[i] > 0) h++;
            if (cn0[i] >= STRONG) s++;
            if (inFix[i]) u++;
        }
        boolean changed = h != heard || s != strong || u != used;
        heard = h; strong = s; used = u;
        return changed;
    }

    public void reset() { heard = -1; strong = 0; used = 0; }

    /** Status pendek, tanpa titik di akhir. */
    public String word() {
        if (heard < 0) return "Mencari GPS";
        if (heard == 0) return "Belum ada sinyal satelit";
        if (used >= NEED) return "Hampir dapat posisi, " + used + " satelit dipakai";
        if (strong < NEED) return "Sinyal satelit lemah";
        return "Mencari GPS, " + used + " dari " + NEED + " satelit siap";
    }

    /**
     * Saran yang bisa dilakukan pelari, atau kosong.
     * cold: HP belum dapat posisi GPS beberapa jam terakhir, jadi data orbit harus dibaca ulang.
     * online: HP sedang tersambung internet, jadi data orbit bisa diunduh.
     */
    public String tip(boolean cold, boolean online) {
        if (heard < 0 || used >= NEED) return "";
        if (heard == 0) return "Cari tempat tanpa atap, sinyal satelit hampir tidak tembus ke dalam rumah.";
        if (strong < NEED) return "Pindah ke tempat lebih terbuka, jauh dari gedung dan pohon rimbun.";
        if (cold && !online) return "HP sedang membaca data orbit langsung dari satelit, bisa beberapa menit. Nyalakan internet sebentar supaya jauh lebih cepat.";
        if (cold) return "Data orbit satelit sedang diunduh, biasanya kurang dari semenit.";
        return "";
    }
}
