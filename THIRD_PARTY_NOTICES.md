# LibVLC Android 3.7.8

Seirama TV memakai LibVLC untuk CCTV dan sampul bergerak. Hak cipta masing-masing komponen tetap di pemiliknya. Teks asli tersedia di Tentang → Lisensi sumber terbuka → LibVLC Android → Lisensi komponen, serta di direktori licenses/libvlc.

## VideoLAN dan kontributor VLC

VLC authors, VideoLAN, VideoLabs dan para penulis yang tercantum di setiap berkas. Seirama TV mengemas kelas Java lewat D8 dan menyalin pustaka native dari org.videolan.android:libvlc-all:3.7.8 tanpa memodifikasi berkas .so. Proyek ini independen dari VideoLAN.

Metadata Maven mencantumkan LGPL 2.1. Paket Android juga memuat kode GPL. LibVLC.java dan libvlcjni.c memakai LGPL-2.1-or-later. RendererDiscoverer.java (© 2017 VLC authors and VideoLAN), modul x264, sebagian RTSP dan Lua memakai GPL-2.0-or-later. Seirama TV memakai GPL-3.0-only untuk karya gabungan. Pilihan versi itu tidak menghapus hak atas komponen asal.

Lihat [daftar atribusi](licenses/libvlc/modules.tsv) untuk nama berkas, lisensi yang teridentifikasi pada header dan ABI. Daftar ini mencatat 557 jalur modul VLC dari biner dan data debug penerbit, beserta sumber JNI dan Java. Satu modul dapat memakai beberapa berkas. Berkas sumber dan pemberitahuan asli berlaku jika ringkasan berbeda.

## Pustaka tambahan

- VideoLAN, proyek x264, pengembang libdvdnav dan libdvdread. Teks GPL dan pemberitahuan terkait ada pada entri masing-masing.
- FFmpeg developers. FFmpeg dapat memakai GPL atau LGPL sesuai fitur kompilasi. Entri FFmpeg menyertakan LICENSE.md dan pilihan lisensi dari distribusi sumber. Libpostproc memiliki ketentuannya sendiri.
- LLVM, Android Open Source Project dan Free Software Foundation. Lihat entri libc++, libc++abi, libunwind, compiler-rt, GCC libgcc serta konfigurasi GCC dalam katalog. Pustaka 32-bit menyertakan runtime NDK r21e. Pustaka 64-bit menggunakan LLVM r563880c. Lihat SOURCES.md untuk rincian per arsitektur.
- This software is based in part on the work of the Independent JPEG Group.
- Portions of this software are copyright © 2026 The FreeType Project (www.freetype.org). All rights reserved.
- Xiph.Org Foundation, Alliance for Open Media, The WebM Project, VideoLAN, dan pemegang hak cipta yang disebut dalam lisensi masing-masing. Baca juga ketentuan paten AOM dan libvpx.

[Katalog](licenses/libvlc/catalog.tsv) mencakup sumber pendukung proses kompilasi. Keberadaan suatu dokumen tidak berarti seluruh fitur komponen tersebut aktif di aplikasi. Lisensi lengkap, pengarang dan patch tersedia di arsip sumber yang dirinci dalam [panduan sumber](SOURCES.md). Perangkat lunak diberikan tanpa jaminan sesuai ketentuan masing-masing lisensi.

Lihat [NOTICE.md](NOTICE.md) untuk Free My TV, foto, data, ikon, font dan komponen Seirama TV lainnya.
