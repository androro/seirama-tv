<p align="center">
  <a href="README.md" lang="en">English</a> · <strong>Bahasa Indonesia</strong>
</p>

<p align="center">
  <img src="app/res/drawable-nodpi/icon.png" width="84" height="84" alt="">
</p>
<h1 align="center">Seirama TV</h1>
<p align="center">
  Sesuaikan Beranda Android TV dengan enam tema, widget, dan screensaver yang mengikuti musik.
</p>
<p align="center">
  <strong><a href="https://github.com/androro/seirama-tv/releases/latest/download/SeiramaTV.apk">Unduh APK Android TV</a></strong>
  &nbsp; · &nbsp; <a href="https://github.com/androro/seirama-tv/releases/latest">Rilis dan kode sumber</a>
  &nbsp; · &nbsp; <a href="CHANGELOG.md">Catatan perubahan</a>
</p>

<p align="center">
  <a href="docs/assets/preview.webp"><img src="docs/assets/preview.webp" width="960" alt="Screensaver Ambient menampilkan foto artis dan lirik, lalu beralih ke Beranda dengan pintasan aplikasi dan widget Sedang Diputar"></a>
  <br>
  <sub>Seirama TV v0.6.0 di Android TV · Ambient dan Beranda · 20 detik tanpa suara</sub>
</p>

[Instalasi](#instal-apk-resmi-android-tv) · [Bantuan AI](#instal-dengan-bantuan-ai) · [Panduan fitur](docs/android-tv.md) · [Migrasi](#cadangan-dan-migrasi-android) · [Build](#membangun-aplikasi) · [Privasi](PRIVACY.md)

## Dukungan perangkat

Pilih sistem yang menjalankan Seirama TV. Kalau kamu memakai TV stick, ikuti sistem pada stick tersebut.

| Perangkat | Cara memasang | Fitur |
| --- | --- | --- |
| Android TV dan Google TV (Android 8+) | [APK resmi](#instal-apk-resmi-android-tv) | Beranda, Eksplorasi, aplikasi, widget, lirik, CCTV, dan screensaver |
| LG webOS | [Buat paket IPK](#lg-dan-samsung) | Pintasan, rekomendasi, cuaca, dan screensaver |
| Samsung Tizen | [Buat paket WGT](#lg-dan-samsung) | Antarmuka web yang sama dengan LG, dengan integrasi Samsung |

## Instal APK resmi Android TV

1. Unduh [SeiramaTV.apk](https://github.com/androro/seirama-tv/releases/latest/download/SeiramaTV.apk) dan salin ke TV, misalnya lewat USB.
2. Buka APK dengan pengelola berkas di TV. Jika Android meminta izin pemasangan dari aplikasi tersebut, berikan izin dan konfirmasi pemasangan.
3. Buka **Seirama TV** dari daftar aplikasi. Kamu bisa mencoba Beranda sambil mempertahankan fungsi tombol **Home**.

**Sudah pakai APK resmi?** Buka **Setelan → Lanjutan → Pembaruan** untuk memeriksa versi terbaru. Pemeriksaan otomatis berjalan setiap minggu jika diaktifkan. Android tetap meminta konfirmasi sebelum memasang pembaruan.

> [!IMPORTANT]
> **Pindah dari APK debug?** Kunci tanda tangannya berbeda. [Cadangkan dan periksa setelan](#cadangan-dan-migrasi-android) sebelum mencopot aplikasi. Menghapus data juga menghapus setelan lokal.

## Mulai di Android TV

Instalasi baru memakai bahasa Inggris. Pilih **Bahasa Indonesia** di layar pertama atau buka **Settings → System → App language**. Di LG dan Samsung, buka **Home Settings → Language**.

- **Mulai cepat** memandu kamu melalui lima langkah. Pilih **Atur lengkap** untuk meninjau semua fitur, atau **Atur nanti** untuk langsung ke Beranda.
- **Setelan → Sistem → Pusat Konfigurasi** menampilkan izin dan langkah yang belum selesai. Pilih **Ulangi konfigurasi awal** untuk membuka panduan lagi tanpa menghapus setelan.
- Gunakan tombol arah dan **OK** untuk memilih. Tahan **OK** pada ikon aplikasi untuk membuka menu tindakan.

## Panduan fitur Android TV

| Ingin melakukan apa? | Mulai dari sini |
| --- | --- |
| Mengubah tampilan Beranda | [Pilih tema](docs/android-tv.md#beranda-dan-tema) Material You Expressive, Material You, Neobrutalism, Nothing, Gallery, atau Anime. |
| Menampilkan foto dan lirik seperti di pratinjau | [Atur musik dan Ambient](docs/android-tv.md#musik-lirik-dan-screensaver). Pilih sumber lirik dan foto artis secara terpisah. |
| Memakai foto pribadi atau ilustrasi | Atur [Gallery](docs/android-tv.md#gallery-dan-wallpaper) atau [Anime](docs/android-tv.md#anime) secara terpisah dari screensaver. |
| Melihat prakiraan cuaca dan kamera | [Pilih lokasi dan hubungkan CCTV](docs/android-tv.md#cuaca-dan-kamera-cctv). Kartu kamera muncul setelah kamera ditambahkan. |
| Mengecek RAM di TV stick | Buka [Monitor performa](docs/android-tv.md#performa-dan-penyimpanan). Mode bawaan adalah **Seimbang**. |

Ketersediaan fitur bergantung pada perangkat, izin, dan data dari aplikasi lain. Setiap TV menyimpan pengaturannya sendiri. [Baca panduan lengkap Android TV](docs/android-tv.md).

## Instal dengan bantuan AI

Hubungkan komputer dan TV ke jaringan yang sama. [Unduh kode sumber](https://github.com/androro/seirama-tv/archive/refs/heads/main.zip), ekstrak ZIP, lalu buka folder berisi `build.sh` di asisten yang bisa menjalankan perintah, seperti Codex.

<details>
<summary><strong>Salin pesan untuk asisten AI</strong></summary>

```text
Bantu saya memasang Seirama TV dari folder ini. Baca AGENTS.md, README.id.md,
CONTRIBUTING.md dan docs/instal-dengan-ai.md terlebih dahulu.
Tanyakan jenis TV saya dan pandu saya menemukan alamat IP di TV.
Jelaskan langkahnya dengan bahasa sederhana. Minta izin sebelum mengubah
komputer atau TV. Pastikan perangkat tujuan benar sebelum memasang.
Pertahankan data, launcher lama dan fungsi tombol Home.
Biarkan saya memasukkan kode dan kata sandi sendiri di perangkat.
Setelah selesai, cek hasil pemasangan dan jelaskan cara membuka aplikasinya.
```

</details>

Panduan ini membuat APK uji di Android. Untuk pembaruan langsung dari aplikasi, pilih [APK resmi](#instal-apk-resmi-android-tv). Di LG dan Samsung, skrip instalasi membuka aplikasi setelah terpasang. Masukkan kode penyandingan, kata sandi, dan kunci sertifikat sendiri di perangkat.

[Petunjuk per platform dan solusi jika pemasangan gagal](docs/instal-dengan-ai.md)

## Cadangan dan migrasi Android

Ekspor JSON mencakup setelan yang didukung seperti tema, urutan aplikasi, widget, dan lokasi. **Akun CCTV, kata sandi, token, kunci layanan, foto lokal, pemetaan remote, dan izin sistem perlu disiapkan terpisah.**

1. Di aplikasi yang saat ini terpasang, pilih **Setelan → Lanjutan → Cadangkan & pulihkan → Ekspor setelan**.
2. [Salin dan verifikasi cadangan](docs/android-tv.md#memindahkan-setelan) di komputer sebelum mencopot aplikasi. Jika Seirama TV menjadi Beranda utama, pastikan launcher lain berfungsi.
3. Di TV tujuan, pilih **Impor setelan**. Panduan awal juga menerima setelan yang kompatibel dari Free My TV.

<details>
<summary>Salin dan periksa cadangan dengan ADB</summary>

Gunakan komputer yang sudah diizinkan di TV dan memiliki Python 3 serta ADB. Jalankan perintah dari folder proyek. Ganti `IP_ASAL` dan `IP_TUJUAN` dengan alamat TV. Simpan berkas JSON di luar repositori karena bisa memuat lokasi dan daftar aplikasi.

```sh
python3 tools/settings.py IP_ASAL pull ../tv-settings.json
python3 tools/settings.py verify ../tv-settings.json
```

Bandingkan kedua nilai SHA-256 dan periksa apakah semua setelan yang diperlukan sudah tersimpan. Jika verifikasi gagal atau data penting belum tersedia, jangan copot aplikasi.

Setelah memasang aplikasi tujuan, salin cadangan ke TV lalu pilih **Impor setelan**. Perintah berikut mengganti berkas ekspor di TV tujuan.

```sh
python3 tools/settings.py IP_TUJUAN push ../tv-settings.json
```

</details>

## Membangun aplikasi

Jalankan perintah dari folder proyek. Semua platform menggunakan konfigurasi umum. Perintah build tidak memasang aplikasi di TV.

### Android

<details>
<summary>APK uji untuk Android TV dan Google TV</summary>

Siapkan Bash, JDK 17, Android SDK Platform 34, Build Tools 34, dan curl. Atur `JAVA_HOME` dan `ANDROID_HOME`. Di Windows, gunakan Git Bash.

```sh
bash build.sh
```

Build pertama mengunduh LibVLC dari Maven Central dan memeriksa SHA-256. Hasilnya `SeiramaTV-debug.apk` dengan ID `app.seirama.tv` untuk ARMv7, ARM64, x86, dan x86_64. Simpan `out/debug.keystore` secara pribadi untuk memperbarui instalasi uji berikutnya.

Untuk memasang lewat ADB, ganti `SERIAL` dengan perangkat yang sudah diotorisasi. Pertahankan launcher bawaan selama pengujian.

```sh
adb -s SERIAL install -r SeiramaTV-debug.apk
```

</details>

### LG dan Samsung

<details>
<summary>Paket webOS dan Tizen dengan Python 3.10+</summary>

| Platform | Perintah | Hasil |
| --- | --- | --- |
| LG webOS · `app.seirama.tv` | `python3 webos/build.py` | `SeiramaTV-webos.ipk` |
| Samsung Tizen · `SeiramaTV1.SeiramaTV` | `python3 tizen/build.py` | `SeiramaTV-tizen.wgt` tanpa tanda tangan |

Di LG, aktifkan **Developer Mode** sebelum memasang. Di Samsung, siapkan profil sertifikat Tizen lalu jalankan `python3 tizen/build.py --sign NAMA_PROFIL`. Simpan profil dan kunci di komputer masing-masing. Pembaruan aplikasi web dilakukan secara manual.

</details>

Lihat [panduan kontribusi, pengujian, dan rilis](CONTRIBUTING.md) serta [sumber LibVLC](SOURCES.md).

## Dukung pengembang

Semua fitur gratis. Untuk dukungan sukarela, buka **Setelan → Lanjutan → Tentang Seirama TV → androro → Dukung pengembang**.

- **Indonesia** · Pindai QRIS di TV. Periksa nominal dan nama penerima **LuminVer** (di poster tertulis **LuminVer - Art**) sebelum mengonfirmasi.
- **Internasional** · [SociaBuzz](https://sociabuzz.com/androro/tribe)

## Lisensi

Seirama TV dikembangkan secara independen dari [Free My TV](https://github.com/simbasjungles/free-my-tv). Proyek ini beserta perubahan asli Seirama TV didistribusikan dengan [GPL-3.0-only](LICENSE), tanpa jaminan. Kode asli Free My TV tetap tersedia dengan [lisensi MIT](LICENSE-UPSTREAM), © 2026 Free My TV contributors.

Pustaka, data, font, ikon, dan foto mengikuti lisensi masing-masing. Jika membagikan paket, sertakan lisensi, atribusi, catatan perubahan bertanggal, dan sumber lengkap yang sesuai.

[Kredit](NOTICE.md) · [Pemberitahuan pihak ketiga](THIRD_PARTY_NOTICES.md) · [Panduan rilis](CONTRIBUTING.md)
