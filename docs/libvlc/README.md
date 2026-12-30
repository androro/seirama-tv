# Verifikasi sumber LibVLC 3.7.8

Pemeriksaan lokal untuk Seirama TV 0.5.2, 30 Desember 2026. Hasil ini menjelaskan paket uji dari Maven. Persetujuan rilis produksi memerlukan pemeriksaan APK final.

## Asal dan cakupan

- [Metadata Maven 3.7.8](https://repo.maven.apache.org/maven2/org/videolan/android/libvlc-all/3.7.8/libvlc-all-3.7.8.module) mematok AAR dan JAR sumber Java. Dari 40 berkas Java, 39 cocok byte demi byte dengan revisi JNI yang dipilih skrip. Satu berkas lainnya adalah BuildConfig yang dibuat saat build.
- [Tag Android](https://code.videolan.org/videolan/vlc-android/-/blob/libvlc-3.7.8/buildsystem/compile.sh) memilih cabang libvlcjni-3.x dan [skrip get-vlc.sh](https://code.videolan.org/videolan/libvlcjni/-/blob/0c32e70aff29b01a67f5c734f9f7fd72070bbe7b/buildsystem/get-vlc.sh) menetapkan basis VLC beserta patch. Periksa arsip yang dicatat di [sources.json](../../licenses/libvlc/sources.json). Termasuk 20 patch Android.
- [Inventaris modul](../../licenses/libvlc/modules.tsv) menghubungkan jalur sumber yang tertanam di libvlc.so dengan header pada basis VLC. Ada 393 jalur unik di empat ABI. Klasifikasi awal menemukan 360 LGPL-2.1-or-later, 32 GPL-2.0-or-later dan satu LGPL versi 2 dengan opsi versi berikutnya. Untuk cycle.c hak khusus penulis untuk melisensikan ulang tidak dianggap sebagai pemberian LGPL kepada pengguna. Berkas tanpa keterangan eksplisit tetap ditandai untuk ditinjau. Jumlah ini bukan jumlah plugin atau daftar simbol yang ditautkan.
- Periksa juga pengecualian dan syarat asli komponen seperti FreeType, JPEG, libpng, LLVM, AOM dan libvpx. Teks di katalog mempertahankan ketentuan alternatif yang tersedia di sumber. Opsi build dan file yang digunakan menentukan lisensi yang berlaku.

## Pembanding contrib

[contrib.json](contrib.json) berisi URL publik dan SHA-256 empat arsip pembanding dari artifacts.videolan.org. Revisi 58f19304cbc30a42bc0a954b10d122a0155c1f2d dihitung dari riwayat basis VLC untuk contrib, extras/tools dan extras/ci sesuai [get-contrib-sha.sh](https://code.videolan.org/videolan/vlc/-/blob/84177b2273abc5c4300234e6e18b55a4d2dd5a03/extras/ci/get-contrib-sha.sh). Nama mirror saat pemeriksaan berakhiran .tar.zst. Skrip Android mencoba .tar.bz2 dan dapat membangun sendiri bila file tidak tersedia. Log lengkap job [pipeline 754008](https://code.videolan.org/videolan/vlc-android/-/pipelines/754008) tidak dapat dibaca tanpa autentikasi.

Keempat arsip memiliki 84 nama pustaka statis dan 76 entri nama/versi pkg-config yang sama. Pemetaan sources menghubungkan 84 nama ke 64 paket sumber. Tujuh proyek pendukung lain mencakup tiga repositori VideoLAN, tiga runtime LLVM dan satu dependensi header utfcpp. Tiga berkas terpisah dari Maven melengkapi arsip. Pustaka .a dari server pembanding tidak didistribusikan di dalam paket sumber.

Beberapa label versi pkg-config berbeda dari nomor arsip. CMakeLists.txt libmysofa 1.2.1 menetapkan PROJECT_VERSION 1.1. libnfs 6.0.2 menetapkan 16.2.0 pada configure.ac. FreeType 2.14.3 memakai version_info 26:6:20. Untuk versi sumber, gunakan nama dan checksum dari resep VLC. Jangan mengganti versi hanya karena perbedaan label.

## Hasil pemeriksaan APK 0.5.8

Pada 31 Desember 2026, perbandingan dengan [simbol resmi 3.7.8](https://artifacts.videolan.org/vlc-android/publish_libs/libvlc-3.7.8.dbg.zip) menemukan kecocokan Build ID dan isi setiap bagian ELF teralokasi yang menyimpan data pada 12 pustaka. Unit kompilasi DWARF memperluas inventaris modul dengan 164 jalur tambahan. Empat berkas spatializer memiliki pemberitahuan domain publik. Pemberitahuan untuk opus_header.c dan json.c disertakan di vlc.txt. Kode access/cache.c berasal dari patch Android 0016. Lihat SOURCES.md dan NATIVE-REVIEW.md pada rilis untuk versi runtime dan batas pemeriksaan.

## Pemeriksaan ulang

1. Unduh tiap URL dari architectures dan periksa SHA-256 sebelum membuka. Gunakan tar dengan dukungan zstd. Daftar nama berkas .a dengan tar -tf dan baca pasangan Name dan Version pada lib/pkgconfig/*.pc. Tidak perlu menjalankan pustaka.
2. Cocokkan setiap nama .a dengan sumber di sources dan ID arsip pada sources.json. Cocokkan SHA-512 ke contrib/src/<id>/SHA512SUMS dalam arsip VLC bila tersedia. Arsip Git, Android NDK dan Maven memiliki asal terpisah.
3. Bandingkan log tautan per ABI atau hasil rebuild native dengan pustaka yang didistribusikan. Pemetaan nama dan checksum tidak membuktikan bahwa penerbit menggunakan arsip pembanding ini. Catat perbedaan dan penuhi kewajiban lisensi masing-masing sebelum menandatangani bukti pemeriksaan.
4. Jalankan alat di [panduan rilis](../../CONTRIBUTING.md). Pemeriksaan otomatis memvalidasi isi paket dan identitas berkas. Pemeriksaan tersebut tidak mengesahkan kelengkapan hukum atau kesetaraan rebuild.
