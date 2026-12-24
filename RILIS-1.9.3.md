Tag: v1.9.3
Judul rilis: Jejak 1.9.3: pembaruan langsung dari aplikasi
File lampiran: Jejak-1.9.3.apk

---- tempel mulai baris di bawah ini ke kolom deskripsi ----

Jejak adalah aplikasi pencatat lari untuk Android: jarak, pace, garis rute di peta, pemandu suara, dan musik, dengan semua data lari tersimpan di HP sendiri tanpa akun.

## Yang baru sejak 1.9.2

**Pembaruan langsung dari aplikasi**
- Jejak memberi tahu kalau ada versi baru, dicek sekali sehari dan tidak pernah saat lari.
- Ketuk **Perbarui sekarang**: file diunduh dari GitHub, dicocokkan dengan SHA-256 rilis, lalu dipasang. Riwayat lari tetap ada.
- Pertama kali, Android meminta izin supaya Jejak boleh memasang aplikasi.
- Cek manual atau matikan pemberitahuannya di Setelan, Versi aplikasi.

**Perbaikan**
- Pintasan Siapkan GPS (tekan lama ikon) sekarang jalan walau aplikasi sedang tertutup.

Versi 1.9.2 dan sebelumnya belum punya fitur ini, jadi 1.9.3 perlu dipasang manual sekali.

## Fitur utama
- Jarak, waktu, pace kini, rata-rata, dan split per km, dengan jeda otomatis saat berhenti.
- Peta dasar Indonesia sudah ada di dalam APK. Detail peta diunduh di tempat lari.
- Jarak tetap dihitung dari langkah kaki selama GPS belum dapat.
- Target jarak, latihan interval, rencana latihan, misi mingguan, dan lawan rekor sendiri.
- Pemandu suara tiap km dan tombol SOS.
- Musik dari YouTube Music dan katalog terbuka (Audius, Internet Archive, Jamendo), unduhan untuk diputar offline, dan lirik.
- Widget layar utama, cadangan data, dan bagikan hasil lari.

## Pemasangan
- Butuh Android 13 atau lebih baru dan HP dengan GPS.
- Unduh `Jejak-1.9.3.apk`, buka, lalu izinkan pemasangan dari sumber ini.
- Kalau sudah memasang versi Jejak sebelumnya dari halaman ini, versi baru langsung menimpa tanpa menghapus data.
- Pertama kali dipakai, GPS bisa butuh beberapa menit di langit terbuka. Pakai Siapkan GPS atau nyalakan internet sebentar supaya lebih cepat.

## Izin yang diminta
- Lokasi: mencatat rute. Dipakai hanya selama lari atau saat menyiapkan GPS, tidak di latar belakang.
- Aktivitas fisik: menghitung langkah.
- Notifikasi: menampilkan lari yang sedang berjalan.
- Internet: musik (YouTube Music dan katalog terbuka), lirik (LRCLIB), penanda bagian bukan musik (SponsorBlock), detail peta, data orbit satelit, dan cek versi baru. Data lari tidak dikirim ke server mana pun. Data hanya keluar dari HP kalau kamu sendiri menekan Bagikan atau SOS.
- Memasang aplikasi: dipakai hanya untuk memperbarui Jejak, dan baru aktif kalau kamu izinkan.
- Tampil di atas aplikasi lain: panel kecil lari saat membuka aplikasi lain.

## Verifikasi file
SHA-256 `Jejak-1.9.3.apk`:
```
8a47063c958e6afe3f2f64f8a6502f28f7b9860861e0878f5d276c9205106c7d
```
Sidik jari sertifikat penanda tangan (SHA-256):
```
57c8e321a440932720ea9cc17b50d39d20a53d9fdc6dd2e8eb57eeed55970505
```
Cek checksum di Windows: `certutil -hashfile Jejak-1.9.3.apk SHA256`. Di Linux atau macOS: `sha256sum Jejak-1.9.3.apk`.

Kode sumber: https://github.com/Glenferdinza/JejakApp (GPL-3.0-only).

Bagian YouTube Music diturunkan dari [ytm-rs](https://github.com/grapedjuice/ytm-rs) (GPL-3.0).

Peta © OpenStreetMap contributors, OpenMapTiles, OpenFreeMap. Huruf IBM Plex (SIL Open Font License).
