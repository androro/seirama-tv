# Kontribusi dan rilis

## Pemeriksaan lokal

Jalankan dari direktori yang berisi `build.sh`. Gunakan JDK 17, Android SDK 34, Bash, Python 3.10+ dan Node.js dengan npm. Pemeriksaan web memakai Acorn untuk memeriksa kompatibilitas ES5. Tes launcher memakai JSON dan ICU4J yang diperiksa dengan SHA-256.

```sh
bash tools/check.sh android
bash tools/check.sh web
git diff --cached --stat
python3 tools/audit.py
```

Pemeriksaan memakai proses lokal dan simulasi ADB. `tools/test-playback.sh` adalah tes perangkat terpisah dan memerlukan izin. CI hanya memeriksa kode dan build. CI tidak memasang atau memublikasikan paket.

Periksa berkas yang akan masuk commit. Audit indeks Git menyaring jenis berkas pribadi dan pola kredensial umum. Tetap tinjau perubahan manual. Gunakan data sintetis untuk tes. Simpan ekspor TV, tangkapan layar, rekaman, kunci dan paket lokal di luar repositori.

## Rilis Android

1. Tentukan pemilik dan nama repo GitHub. Masukkan `pemilik/nama-repo` pada `repository` di [release.properties](release.properties).
2. Buat kunci produksi di luar proyek dan simpan salinan aman. Masukkan hanya sidik jari publik SHA-256 sertifikat pada `certificate_sha256` dalam bentuk 64 digit heksadesimal kecil tanpa pemisah. Alamat repo saja mengaktifkan QR di Tentang. Kosongkan sidik jari untuk menonaktifkan pembaruan.
3. Naikkan `versionCode` dan `versionName` di manifest Android. Selaraskan versi webOS dan Tizen bila turut dirilis.
4. Gunakan checkout bersih. Sediakan lokasi kunci melalui `SEIRAMATV_KEYSTORE` dan kata sandi melalui `SEIRAMATV_KEYSTORE_PASS` di lingkungan privat. Skrip mengharapkan kata sandi kunci dan penyimpanan yang sama. Jalankan `bash build.sh --generic`. Skrip memverifikasi tanda tangan dan kecocokan sidik jari sebelum menghasilkan `SeiramaTV.apk`.
5. Periksa APK dan pemberitahuan lisensi komponen yang dibundel. Uji instalasi baru serta pembaruan dari versi sebelumnya dengan kunci yang sama. Jika sudah siap, gunakan tag berbentuk `v0.1.0` sesuai versi dan aset bernama persis `SeiramaTV.apk` di GitHub Releases. Pemeriksa menerima tiga angka versi, memerlukan digest SHA-256 dari metadata rilis dan menolak paket jika sertifikatnya tidak terbaca.

Gunakan kunci debug hanya untuk pengujian. APK uji memakai setelan awal yang sama dengan APK rilis. Pemeriksaan pembaruan memerlukan tanda tangan rilis yang cocok. Uji pembaruan dengan kunci yang sama pada setiap versi. Untuk LG dan Samsung, bangun ulang dari checkout bersih dan periksa isinya. Sertifikat Tizen dikelola terpisah.

## Distribusi dan kontribusi

Kontribusi kode asli ke Seirama TV mengikuti GPL-3.0-only. Pertahankan lisensi serta hak cipta asal. Catat versi, tanggal dan perubahan penting di CHANGELOG.md. Perbarui riwayat di Tentang untuk kedua bahasa.

Untuk setiap APK, IPK atau WGT yang dibagikan melalui GitHub Releases, sertakan sumber lengkap yang sesuai dengan paket tersebut di halaman unduhan yang sama, tanpa biaya tambahan. Sertakan perubahan lokal yang dipakai, skrip build, konfigurasi yang dapat direproduksi tanpa rahasia, sumber dependensi yang wajib disertakan dan petunjuk membangun. Cocokkan sumber dengan tag dan periksa arsipnya. Arsip otomatis GitHub saja dapat melewatkan dependensi yang diunduh saat build.

Sebelum menerbitkan biner Android, identifikasi modul yang dibundel dalam libvlc-all 3.7.8, lisensi tiap modul, revisi sumber yang sesuai, konfigurasi kompilasi, patch dan pemberitahuan wajibnya. Simpan bersama sumber rilis. Periksa juga lisensi aset di NOTICE.md. Metadata Maven dan tautan ke cabang utama saja belum memverifikasi semua modul. Tunda distribusi biner sampai pemeriksaan selesai.

## Menyiapkan paket GitHub Releases tanpa mengunggah

Gunakan indeks Git yang sudah ditinjau, tanpa perubahan lain. Pakai Python 3.10+, JDK 17 dan ANDROID_HOME. [Panduan sumber](SOURCES.md) menjelaskan asal komponen dan cara membangun ulang. [Katalog](licenses/libvlc/catalog.tsv) mencakup dokumen lisensi. Telusuri [berkas sumber dan penulis](licenses/libvlc/modules.tsv) serta [daftar arsip terkunci](licenses/libvlc/sources.json) saat memperbarui LibVLC.

### Paket uji

```sh
bash build.sh --generic
python3 tools/prepare_android.py --apk SeiramaTV-debug.apk --sources ../vlc-sources-378 --fetch --output ../seirama-draft
```

Gunakan folder keluaran baru. Hilangkan `--fetch` bila arsip sudah ada. Opsi ini hanya mengambil berkas yang tercatat di manifest dan memeriksa hash tanpa menjalankan isinya. Jika arsip berubah di server, selidiki sebelum memperbarui hash. Arsip sumber dan hasil build besar disimpan di luar Git. Hanya berkas dari indeks yang lolos audit dan arsip sumber yang disebut dalam manifest yang dikemas. Jangan membagikan APK bertanda TEST-ONLY sebagai rilis. Untuk mengecek isi dan tanda tangan APK saja, berikan `--apk` tanpa opsi lain.

### Pemeriksaan asli per ABI

1. Bandingkan revisi dasar VLC, patch Android, versi toolchain dan opsi kontribusi dengan log penerbit atau hasil build native yang diverifikasi. Pipeline referensi [754008](https://code.videolan.org/videolan/vlc-android/-/pipelines/754008) memakai tag libvlc-3.7.8. Opsi `-t` mencoba mengambil contrib sebelum beralih ke kompilasi lokal bila tidak tersedia. Simpan keluaran make list serta bukti komponen yang benar-benar dipakai.
2. Periksa masing-masing arsitektur, daftar pustaka statis, sumber yang sesuai, pilihan lisensi, atribusi, kewajiban pemberitahuan atau relink dan patch. Lengkapi sumber yang belum ada. Jangan mengandalkan nama modul atau ringkasan otomatis sebagai keputusan hukum.
3. Buat laporan publik NATIVE-REVIEW.md di luar repositori. Sertakan hash SHA-256 APK dan AAR dengan huruf kecil, hasil untuk armeabi-v7a, arm64-v8a, x86 dan x86_64, penanggung jawab, tanggal, bukti dan penyelesaian temuan. Jangan sertakan log mentah, akun, sandi atau kunci. Perintah rilis memeriksa identitas ini dan menyalin laporan. Pemeriksaan isinya tetap tanggung jawab penerbit.

### Paket produksi

Setelah pemeriksaan tuntas, gunakan commit bersih, tag versi yang cocok dan APK generik yang baru dibangun dari commit itu dengan sertifikat produksi. Uji pemasangan baru dan pembaruan dari rilis yang ditandatangani sertifikat sama.

```sh
python3 tools/prepare_android.py --release --apk SeiramaTV.apk --sources ../vlc-sources-378 --native-review ../NATIVE-REVIEW.md --output ../seirama-release
(cd ../seirama-release && sha256sum --check SHA256SUMS)
```

Periksa nama, hash, pemberitahuan, arsip sumber serta hasil ekstraksinya. Letakkan berkas keluaran bersama di GitHub Releases dan cantumkan tautan langsung ke sumber yang sesuai di sebelah tautan APK. Alat lokal ini tidak membuat commit, tag, atau rilis jarak jauh.

## Aset merek

Sumber ikon dan banner ada di `brand/`. Untuk merender ulang PNG, gunakan `node brand/render.cjs` dengan pustaka Sharp tersedia. Periksa hasil render dan ukuran ikon pada tiap platform.
