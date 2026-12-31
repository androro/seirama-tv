# Instal Seirama TV dengan bantuan AI

[Kembali ke README](../README.id.md#instal-dengan-bantuan-ai)

Gunakan komputer yang terhubung ke jaringan rumah yang sama dengan TV. Buka folder Seirama TV di asisten AI, pilih bagian sesuai perangkat, lalu salin pesan dalam kotak pertama. Perintah di bawahnya bisa dipakai jika kamu perlu melanjutkan secara manual. Jalankan dari folder utama proyek. Di Windows, gunakan Git Bash dan ganti `python3` dengan `py -3` jika diperlukan.

## Kenali perangkat tujuan

Jika kamu menggunakan TV stick atau TV box, pilih sistem pada **stick atau box** tempat Seirama TV akan dipasang. Misalnya, untuk Google TV Stick yang terpasang di TV Samsung, ikuti bagian Android TV dan Google TV.

Belum tahu sistemnya? Gunakan [pesan umum di README](../README.id.md#instal-dengan-bantuan-ai). Sebutkan merek, model, dan menu yang terlihat di layar. Alamat IP lokal biasanya ada di rincian jaringan yang sedang tersambung. Kamu bisa mencarinya bersama asisten sebelum melanjutkan.

## Android TV dan Google TV

```text
Pasang Seirama TV di Android TV atau Google TV saya dari folder ini.
Baca AGENTS.md, README.md dan CONTRIBUTING.md. Pandu saya menyiapkan ADB.
Minta izin sebelum mengubah komputer atau TV. Buat APK uji dan pasang
di latar belakang hanya pada perangkat yang saya konfirmasi.
Jangan buka aplikasi, hapus data atau ubah tombol Home. Cek versi terpasang.
```

1. **Di komputer**, minta asisten memeriksa [alat build Android](../README.id.md#android) dan Android SDK Platform-Tools untuk perintah `adb`. Pembuatan APK uji memakai `bash build.sh`. Simpan `out/debug.keystore` secara pribadi untuk pembaruan berikutnya.
2. **Di TV**, buka Setelan dan cari bagian Tentang. Jika Opsi developer belum muncul, pilih nomor build berulang kali sampai TV mengonfirmasi. Buka Opsi developer dan cari pilihan debugging yang tersedia. Nama menu bisa berbeda menurut perangkat.
3. **Hubungkan perangkat.** Jika ada Debugging nirkabel dengan kode penyandingan, jalankan `adb pair IP_TV:PORT_PENYANDINGAN` di terminal lokal dan masukkan sendiri kode dari TV. Lalu jalankan `adb connect IP_TV:PORT_KONEKSI` memakai alamat di halaman utama Debugging nirkabel. Kedua port bisa berbeda. Jika perangkat hanya menyediakan ADB jaringan tanpa penyandingan, gunakan alamat dan port yang ditampilkan perangkat. Setujui permintaan di TV hanya untuk komputer yang kamu kenal.
4. **Periksa tujuan.** Jalankan `adb devices -l`. Cocokkan perangkat dengan TV dan pastikan statusnya `device`. Ganti `SERIAL` di bawah dengan pengenal di kolom pertama. Bila ada beberapa perangkat dan kamu ragu, berhenti sampai tujuannya jelas.

```sh
adb -s SERIAL install -r SeiramaTV-debug.apk
adb -s SERIAL shell "dumpsys package app.seirama.tv | grep versionName"
```

Setelah muncul `Success` dan versi yang sesuai, buka **Seirama TV** dari daftar aplikasi dengan remote. Ikuti [panduan awal](../README.id.md#mulai-di-android-tv). Kamu bisa mencoba aplikasi sambil tetap memakai launcher lama. Matikan debugging setelah selesai jika tidak diperlukan lagi.

## LG webOS

```text
Bantu pasang Seirama TV di LG webOS dari folder ini. Baca AGENTS.md,
README.md dan CONTRIBUTING.md. Pandu saya menyiapkan Developer Mode dan
Key Server. Saya akan mengetik passphrase sendiri di terminal lokal.
Minta izin sebelum mengubah komputer atau TV, termasuk sebelum memasang
dan membuka aplikasi. Pertahankan data dan pengaturan Home saya.
```

1. **Di TV**, buka aplikasi Developer Mode dari LG Content Store. Masuk sendiri dengan akun pengembang LG. Aktifkan **Dev Mode Status**, tunggu TV menyala kembali, lalu aktifkan **Key Server**. Catat alamat IP yang muncul.
2. **Di komputer**, siapkan Python 3.10+ dan OpenSSH (`ssh` dan `ssh-keygen`). Ganti `IP_TV` dengan alamat TV. Jalankan pemasang di terminal interaktif agar kamu bisa memasukkan passphrase langsung saat diminta.

```sh
python3 webos/build.py
python3 webos/install.py IP_TV
```

Pemasang menyimpan kunci koneksi di folder `~/.ssh/` pada komputer untuk pembaruan berikutnya. Simpan kunci itu secara pribadi. Pastikan Seirama TV terbuka dan remote bisa memilih menu. Periksa sisa waktu Developer Mode di TV secara berkala.

## Samsung Tizen

```text
Bantu pasang Seirama TV di Samsung Tizen dari folder ini. Baca AGENTS.md,
README.md dan CONTRIBUTING.md. Pandu saya mengaktifkan Developer Mode dan
menyiapkan profil sertifikat Samsung di komputer. Saya akan mengurus login
dan kunci sendiri. Minta izin sebelum mengubah komputer atau TV, termasuk
sebelum memasang dan membuka aplikasi. Pertahankan data dan pengaturan Home.
```

1. **Di TV**, buka Apps dan masukkan angka `12345` dengan remote untuk membuka Developer Mode pada model yang mendukungnya. Isi **Host PC IP** dengan alamat lokal **komputer**, lalu mulai ulang TV. Catat juga alamat IP **TV** untuk perintah instalasi.
2. **Di komputer**, siapkan Python 3.10+ serta alat Tizen dengan profil sertifikat Samsung untuk TV tersebut. Ganti `NAMA_PROFIL` dengan nama profil lokal dan `IP_TV` dengan alamat TV. Tunggu penandatanganan berhasil sebelum memasang.

```sh
python3 tizen/build.py --sign NAMA_PROFIL
python3 tizen/install.py IP_TV
```

Pastikan aplikasi terbuka dan remote bisa memilih menu. Simpan profil sertifikat serta kunci di komputer untuk pembaruan berikutnya.

## Kalau pemasangan gagal

| Gejala | Langkah berikutnya |
|---|---|
| TV tidak tersambung | Periksa alamat IP terbaru di TV, jaringan rumah, dan mode pengembang. Jaringan tamu bisa membatasi koneksi antarperangkat. |
| ADB menampilkan `unauthorized` | Lihat permintaan izin di TV. Pastikan komputer yang meminta akses memang milikmu. |
| Android menampilkan `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Hentikan pemasangan. Periksa apakah APK lama dan baru memakai kunci yang sama. Hindari mencopot aplikasi karena data bisa hilang. |
| LG meminta passphrase | Ketik di terminal lokal. Jika asisten tidak menyediakan terminal interaktif, buka terminal sendiri di folder proyek. |
| Samsung menolak paket | Periksa profil sertifikat dan hasil penandatanganan. Perintah build tanpa `--sign` menghasilkan paket uji tanpa tanda tangan. |

Jika masih gagal, bagikan tahap terakhir dan pesan kesalahan yang sudah disamarkan. Hapus alamat perangkat, kode, kunci, dan data akun dari laporan. Lihat [panduan privasi](../PRIVACY.md).
