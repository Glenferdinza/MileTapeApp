// GET /api/unduhan: jumlah unduhan APK dari semua rilis, untuk semua perangkat.
// Angkanya dihitung GitHub, jadi tidak ada database dan tidak ada data pengunjung yang disimpan di sini.
// CDN Vercel menyimpan jawaban 10 menit, supaya pengunjung ramai tidak menghabiskan jatah API GitHub (60 kali per jam).
const API = "https://api.github.com/repos/Glenferdinza/MileTapeApp/releases?per_page=100";
const TAMPIL_MULAI = 100; // situs menyembunyikan angkanya sebelum sebanyak ini
let terakhir = null;      // jawaban terakhir yang berhasil, dipakai kalau GitHub sedang menolak

async function hitung() {
  const perVersi = {};
  let total = 0;
  for (let hal = 1; hal <= 10; hal++) {
    const r = await fetch(API + "&page=" + hal, {
      headers: { Accept: "application/vnd.github+json", "User-Agent": "miletape-web" },
      signal: AbortSignal.timeout(6000),
    });
    if (!r.ok) throw new Error("GitHub " + r.status);
    const rilis = await r.json();
    for (const x of rilis) {
      const n = x.assets.filter((a) => a.name.toLowerCase().endsWith(".apk")).reduce((s, a) => s + a.download_count, 0);
      perVersi[x.tag_name] = n;
      total += n;
    }
    if (rilis.length < 100) break;
  }
  return { total, tampil: total >= TAMPIL_MULAI, perVersi, diambil: new Date().toISOString() };
}

module.exports = async (req, res) => {
  try {
    terakhir = await hitung();
    res.setHeader("Cache-Control", "public, max-age=0, s-maxage=600, stale-while-revalidate=86400");
  } catch (e) {
    console.error("unduhan:", e.message);
    if (!terakhir) {
      res.setHeader("Cache-Control", "no-store");
      return res.status(502).json({ galat: "Jumlah unduhan belum bisa diambil" });
    }
    res.setHeader("Cache-Control", "public, max-age=0, s-maxage=60");
  }
  res.status(200).json(terakhir);
};
