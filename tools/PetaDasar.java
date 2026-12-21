import id.jejak.lari.MapTile;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.zip.*;

/** Paketkan peta dasar Indonesia ke assets/peta.bin. Sumber: OpenFreeMap (data OpenStreetMap).
 *  Batas mereka: 3.000 petak, 50 MB, 4 koneksi per unduhan. Petak mentah disimpan di build/peta-raw. */
public class PetaDasar {
    static final double W = 94.9, E = 141.1, N = 6.2, S = -11.1;
    static final int[] ZS = {5, 7, 9};
    static final long CAP = 48L << 20;

    public static void main(String[] a) throws Exception {
        String tpl = a[0]; Path raw = Paths.get("build/peta-raw");
        List<int[]> list = new ArrayList<>();
        for (int z : ZS) {
            int n = 1 << z;
            for (int x = (int) (MapTile.wx(W) * n); x <= (int) (MapTile.wx(E) * n); x++)
                for (int y = (int) (MapTile.wy(N) * n); y <= (int) (MapTile.wy(S) * n); y++) list.add(new int[]{z, x, y});
        }
        if (list.size() > 3000) throw new IllegalStateException("terlalu banyak petak");
        AtomicLong bytes = new AtomicLong(); AtomicInteger bad = new AtomicInteger(), got = new AtomicInteger();
        ExecutorService ex = Executors.newFixedThreadPool(4);
        for (int[] t : list) ex.submit(() -> {
            Path f = raw.resolve(t[0] + "_" + t[1] + "_" + t[2]);
            if (Files.exists(f)) { bytes.addAndGet(Files.size(f)); return null; }
            for (int k = 0; k < 3; k++) {
                if (bytes.get() > CAP) { bad.incrementAndGet(); return null; }
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(tpl.replace("{z}", "" + t[0]).replace("{x}", "" + t[1]).replace("{y}", "" + t[2])).openConnection();
                    c.setConnectTimeout(15000); c.setReadTimeout(30000);
                    c.setRequestProperty("User-Agent", "JejakLari/1.4"); c.setRequestProperty("Accept-Encoding", "gzip");
                    int code = c.getResponseCode();
                    byte[] b = code == 204 || code == 404 ? new byte[0] : c.getInputStream().readAllBytes();
                    Files.write(f, b); bytes.addAndGet(b.length); got.incrementAndGet(); return null;
                } catch (IOException e) { Thread.sleep(1500); }
            }
            bad.incrementAndGet(); return null;
        });
        ex.shutdown(); ex.awaitTermination(1, TimeUnit.HOURS);
        System.out.printf("%d petak, %d baru, %d gagal, %.1f MB mentah%n", list.size(), got.get(), bad.get(), bytes.get() / 1048576.0);
        if (bad.get() > 0) System.exit(1);

        // peta.bin: jumlah, lalu (kunci long, posisi int, panjang int) urut kunci, lalu isi.
        TreeMap<Long, byte[]> out = new TreeMap<>(); long[] per = new long[15];
        for (int[] t : list) {
            byte[] b = Files.readAllBytes(raw.resolve(t[0] + "_" + t[1] + "_" + t[2]));
            if (b.length > 1 && b[0] == 31 && b[1] == (byte) 139) b = new GZIPInputStream(new ByteArrayInputStream(b)).readAllBytes();
            MapTile m = MapTile.fromMvt(b, t[0], 2);
            if (m.feats.isEmpty()) continue;
            byte[] p = m.pack(2); out.put((long) t[0] << 40 | (long) t[1] << 20 | t[2], p); per[t[0]] += p.length;
        }
        try (DataOutputStream d = new DataOutputStream(new BufferedOutputStream(new FileOutputStream("assets/peta.bin")))) {
            d.writeInt(out.size()); int pos = 4 + out.size() * 16;
            for (Map.Entry<Long, byte[]> e : out.entrySet()) { d.writeLong(e.getKey()); d.writeInt(pos); d.writeInt(e.getValue().length); pos += e.getValue().length; }
            for (byte[] b : out.values()) d.write(b);
        }
        System.out.printf("peta.bin %.1f MB, %d petak. z5 %d KB, z7 %d KB, z9 %d KB%n", new File("assets/peta.bin").length() / 1048576.0, out.size(), per[5] >> 10, per[7] >> 10, per[9] >> 10);
    }
}
