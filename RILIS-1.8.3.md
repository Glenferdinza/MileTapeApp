Tag: v1.8.3
Judul rilis: Jejak 1.8.3: GPS lebih cepat siap, pace lebih responsif
File lampiran: Jejak-1.8.3.apk

---- tempel mulai baris di bawah ini ke kolom deskripsi ----

Jejak adalah aplikasi pencatat lari untuk Android: jarak, pace, garis rute di peta, pemandu suara, dan musik, dengan semua data lari tersimpan di HP sendiri tanpa akun.

## Yang baru sejak 1.8

**GPS lebih cepat siap**
- Status GPS menghitung satelit yang benar-benar dipakai untuk posisi, misalnya "Mencari GPS, 2 dari 4 satelit siap", bukan lagi jumlah satelit yang sekadar terdengar.
- Saran muncul sesuai keadaan: cari tempat tanpa atap, pindah ke tempat lebih terbuka, atau nyalakan internet sebentar.
- Fitur baru **Siapkan GPS**: ketuk pil GPS di tab Lari, atau tekan lama ikon Jejak. Pencarian satelit tetap jalan walau layar mati, HP bergetar begitu siap, lalu berhenti sendiri (paling lama 10 menit).
- Kalau HP tersambung internet dan data orbit satelit sudah basi, Jejak meminta sistem mengunduhnya. Posisi pertama jadi keluar dalam detik, bukan menit.
- Pencarian satelit tidak lagi terputus saat pindah tab.

**Pace lebih responsif**
- Pace kini dihitung dari kecepatan GPS dan menyusul perubahan dalam sekitar 8 detik. Sebelumnya sekitar 26 detik.
- Setelah jeda otomatis, pace langsung pas begitu lari dilanjutkan.
- Pemandu suara "terlalu cepat / terlalu lambat" tetap memakai rata-rata 30 detik supaya tidak cerewet.

## Fitur utama
- Jarak, waktu, pace kini, rata-rata, dan split per km, dengan jeda otomatis saat berhenti.
- Peta dasar Indonesia sudah ada di dalam APK. Detail peta diunduh di tempat lari.
- Jarak tetap dihitung dari langkah kaki selama GPS belum dapat.
- Target jarak, latihan interval, rencana latihan, misi mingguan, dan lawan rekor sendiri.
- Pemandu suara tiap km dan tombol SOS.
- Musik dari katalog terbuka (Audius, Internet Archive, Jamendo), unduhan untuk diputar offline, dan lirik dari LRCLIB.
- Widget layar utama, cadangan data, dan bagikan hasil lari.

## Pemasangan
- Butuh Android 13 atau lebih baru dan HP dengan GPS.
- Unduh `Jejak-1.8.3.apk`, buka, lalu izinkan pemasangan dari sumber ini.
- Kalau sudah memasang versi Jejak sebelumnya dari halaman ini, versi baru langsung menimpa tanpa menghapus data.
- Pertama kali dipakai, GPS bisa butuh beberapa menit di langit terbuka. Pakai Siapkan GPS atau nyalakan internet sebentar supaya lebih cepat.

## Izin yang diminta
- Lokasi: mencatat rute. Dipakai hanya selama lari atau saat menyiapkan GPS, tidak di latar belakang.
- Aktivitas fisik: menghitung langkah.
- Notifikasi: menampilkan lari yang sedang berjalan.
- Internet: katalog musik, lirik, detail peta, dan data orbit satelit. Data lari tidak dikirim ke server mana pun. Data hanya keluar dari HP kalau kamu sendiri menekan Bagikan atau SOS.
- Tampil di atas aplikasi lain: panel kecil lari saat membuka aplikasi lain.

## Verifikasi file
SHA-256 `Jejak-1.8.3.apk`:
```
cbd99874629dba43c959615ba7ffffdef9678d4bf0d04a2979912fb5d6975af4
```
Sidik jari sertifikat penanda tangan (SHA-256):
```
57c8e321a440932720ea9cc17b50d39d20a53d9fdc6dd2e8eb57eeed55970505
```
Cek checksum di Windows: `certutil -hashfile Jejak-1.8.3.apk SHA256`. Di Linux atau macOS: `sha256sum Jejak-1.8.3.apk`.

Kode sumber: https://github.com/Glenferdinza/JejakApp (GPL-3.0-or-later).

Peta © OpenStreetMap contributors, OpenMapTiles, OpenFreeMap. Huruf IBM Plex (SIL Open Font License).
