# Miletape

Tempat unduhan Miletape (dulu bernama Jejak), aplikasi pencatat lari untuk Android: jarak, pace, garis rute di peta, pemandu suara, dan musik.

- APK terbaru: halaman [Releases](https://github.com/Glenferdinza/MileTapeApp/releases)
- Situs: https://miletapeapp-web.vercel.app
- Kode sumber: [miletape-source](https://github.com/Glenferdinza/miletape-source), GPL-3.0

Butuh Android 13 atau lebih baru dan HP dengan GPS.

## Isi repo ini

| Lokasi | Isi |
|---|---|
| `web/` | Situs unduhan statis untuk Vercel (Root Directory `web`, Framework Preset Other) |
| `tools/web_rilis.py` | Mencetak versi, ukuran, link APK, SHA-256, dan QR ke `web/` |
| `.github/workflows/web-rilis.yml` | Menjalankan skrip itu setiap rilis diterbitkan atau diedit |

Kode untuk tiap rilis ditandai dengan tag yang sama di `miletape-source`.

Repo ini dulu bernama `JejakApp`. Jangan membuat repo baru dengan nama itu: aplikasi 1.9.3 masih mengambil pembaruan lewat alamat lamanya, yang dialihkan GitHub ke sini.
