# Sumber LibVLC dan Seirama TV

Alamat proyek https://github.com/androro/seirama-tv

Untuk rilis publik, buka Releases dan pilih tag yang sesuai dengan versi di Tentang. Unduh arsip SeiramaTV-<versi>-sources.zip di samping APK. Periksa SHA256SUMS. Paket uji lokal belum diterbitkan.

## Isi sumber

- `SeiramaTV/` memuat kode launcher, konfigurasi publik, skrip build, lisensi, dan dokumen teknis.
- `upstream/` memuat arsip VideoLAN, metadata Maven, sumber Java, sumber runtime NDK serta arsip pustaka pendukung. Arsip VLC mencakup resep dan patch contrib. Arsip JNI memuat 20 patch Android di libvlc/patches.
- `licenses/libvlc/sources.json` pada proyek mencatat URL, nama berkas, SHA-256 arsip, nilai SHA-512 dari resep yang tersedia dan hash setiap pustaka native di empat ABI. `modules.tsv` mencatat jalur sumber yang ditemukan pada biner dan header yang diperiksa. Rincian per arsitektur tercantum di laporan rilis.

## Revisi acuan

- [Android libvlc-3.7.8](https://code.videolan.org/videolan/vlc-android/-/tree/2ddfc41b3fbb07c29a79d08db0f14f73f663e18e) mencakup buildsystem/compile.sh dan buildsystem/gitlab/.gitlab-ci.yml.
- [LibVLC JNI 3.x](https://code.videolan.org/videolan/libvlcjni/-/tree/0c32e70aff29b01a67f5c734f9f7fd72070bbe7b) mencakup buildsystem/get-vlc.sh dan compile-libvlc.sh.
- [VLC 3.0.x sebelum patch](https://code.videolan.org/videolan/vlc/-/tree/84177b2273abc5c4300234e6e18b55a4d2dd5a03). Biner melaporkan 3.0.25 Vetinari. Hash revisi setelah penerapan patch berbeda menurut ABI dan tercantum di sources.json.
- [Maven Central](https://repo.maven.apache.org/maven2/org/videolan/android/libvlc-all/3.7.8/) memuat AAR, metadata .module, POM dan JAR sumber Java. AAR yang digunakan harus memiliki SHA-256 ee3392ee90b8dc36bee683191aed1c77a250e8329b8688630d05f8f9486ed726.
- Catatan ELF pada ARMv7 dan x86 menyebut NDK r21e (7075529). Arsip runtime memuat sumber Android ndk-r21e, GCC 4.9 dan compiler-rt revisi 888a58ee8d6fb1670e1728abe3c37806249dfbcf. Teks GCC Runtime Library Exception ada pada katalog libgcc.
- Pada ARM64 dan x86_64, libvlc dan libvlcjni memakai NDK r29 (14206865). Catatan ELF libc++ menyebut r28 (13004108). Data kompilasi menunjuk revisi LLVM 5e96669f06077099aa41290cdb4c5e6fa0f59349 untuk pustaka 64-bit. Sumber libc++, libc++abi, libunwind dan compiler-rt disertakan untuk revisi itu.
- [Simbol penerbit](https://artifacts.videolan.org/vlc-android/publish_libs/libvlc-3.7.8.dbg.zip) dipakai untuk membandingkan Build ID, bagian ELF dan unit kompilasi. SHA-256 arsip adalah 726289a510616b305b71d03be49e6b175dd08af6a95bd5eb34aa55c5b7bd000c. Arsip pembanding ini terpisah dari sumber rilis.

## Membangun launcher

Dari direktori SeiramaTV gunakan Bash, JDK 17, Android SDK 34, build-tools 34.0.0 dan Python 3.10+. Atur ANDROID_HOME. Jalankan `bash build.sh --generic`. Build mengunduh AAR yang dipatok dan memeriksa hashnya. Untuk memakai salinan lokal, letakkan AAR resmi di app/teras/libvlc-3.7.8.aar terlebih dahulu. Tanpa kredensial produksi, hasilnya SeiramaTV-debug.apk. Lihat CONTRIBUTING.md untuk pengecekan paket dan pembuatan arsip.

## Membangun LibVLC dari sumber

Gunakan Linux dalam direktori kerja baru. Lihat prasyarat proyek VLC Android dan konfigurasi CI dari revisi di atas. CI VLC 3 merujuk ke registry.videolan.org/vlc-debian-android-3.0:20260701183656. Siapkan ANDROID_SDK dan ANDROID_NDK. Skrip upstream memakai metadata Git untuk mengatur revisi dan menerapkan patch. Untuk membangun dengan cara upstream, gunakan checkout Git bersih dan terpisah dari pekerjaan pribadi.

```sh
git clone --branch libvlc-3.7.8 --depth 1 https://code.videolan.org/videolan/vlc-android.git
cd vlc-android
test "$(git rev-parse HEAD)" = 2ddfc41b3fbb07c29a79d08db0f14f73f663e18e || exit 1
export VLC_TARBALLS=/absolute/path/to/upstream
for abi in arm arm64 x86 x86_64
do
  ./buildsystem/compile.sh -l -a "$abi" --license g --release || exit 1
done
```

Sesuaikan VLC_TARBALLS dengan lokasi salinan arsip sumber. Skrip di atas memakai jalur kompilasi lokal. Skrip CI penerbit AAR memakai opsi -t untuk mencoba contrib prabangun dan dapat beralih ke kompilasi lokal. Tanpa -t, make memakai resep contrib untuk membangun pustaka dari sumber. Skrip dapat mengambil SDK, Gradle, alat kompilasi dan sumber Git yang dibutuhkan, termasuk apabila bentuk arsip Git berbeda. Periksa hasil make list dan log per ABI terhadap manifest. Jangan mengganti AAR resmi secara diam-diam. Untuk memakai hasil build sendiri, ubah pin dan regenerasi inventaris serta pemeriksaan rilis.

## Arsip pembanding

Revisi acuan contrib adalah 58f19304cbc30a42bc0a954b10d122a0155c1f2d. Inventaris pembanding disertakan bersama arsip sumber di SeiramaTV/docs/libvlc. Keberadaan pustaka di distribusi contrib tidak membuktikan pustaka itu ditautkan ke APK. Pustaka runtime C++ berasal dari Android NDK dan diperiksa terpisah.

## Batas verifikasi

Arsip ini mengikuti versi dan resep sumber yang dipatok. Untuk APK resmi, lihat laporan per ABI dalam berkas NATIVE-REVIEW.md di GitHub Releases. Laporan mencatat pemeriksaan terhadap biner, sumber, dan simbol dari penerbit, beserta batasannya. Pemeriksaan hash dan simbol tidak berarti seluruh build native telah direproduksi dari awal.
