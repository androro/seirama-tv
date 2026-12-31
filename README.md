<p align="center"><img src="app/res/drawable-nodpi/banner.png" alt="Seirama TV" width="420"></p>

# Seirama TV

Launcher TV dengan navigasi remote, pintasan aplikasi, cuaca dan screensaver. Seirama TV adalah pengembangan independen dari [Free My TV](https://github.com/simbasjungles/free-my-tv). Untuk Android TV dan Google TV, gunakan [GitHub Releases](https://github.com/androro/seirama-tv/releases) untuk mencari APK resmi. Versi LG dan Samsung tersedia sebagai kode sumber.

**Android TV v0.6.0** · [GitHub](https://github.com/androro/seirama-tv) · [Catatan perubahan](CHANGELOG.md) · [GPL-3.0-only](LICENSE) · [Kredit](NOTICE.md)

### Performa di Android TV

Di **Setelan → Performa & Penyimpanan**, buka **Monitor performa** untuk melihat RAM aplikasi, grafis, dan RAM yang tersedia di TV. Angka PSS menghitung bagian memori yang dipakai bersama secara proporsional dan sudah mencakup grafis. Jika Android membatasi informasi proses, monitor menandai pengukuran yang hanya mencakup proses Beranda.

Mode **Seimbang** tetap tersedia. **Performa adaptif** merespons tekanan memori sementara. **Hemat saat diam** mengurangi pembaruan saat tidak ada pergerakan. Di perangkat dengan RAM kecil, **Transisi ringan** melewati efek pudar layar penuh.

[APK Android TV](#instal-apk-resmi-android-tv) · [Instal dengan bantuan AI](#instal-dengan-bantuan-ai) · [Dukungan perangkat](#dukungan-perangkat) · [Mulai di Android TV](#mulai-di-android-tv) · [Build dari sumber](#membangun-aplikasi) · [Privasi](PRIVACY.md) · [Kontribusi](CONTRIBUTING.md)

## Dukungan perangkat

| Perangkat | Identitas | Fitur |
|---|---|---|
| Android TV dan Google TV, Android 8+ | `app.seirama.tv` | Beranda, Eksplorasi, grid aplikasi, widget, lirik, CCTV dan screensaver |
| LG webOS | `app.seirama.tv` | Aplikasi web untuk pintasan, rekomendasi, cuaca dan screensaver |
| Samsung Tizen | `SeiramaTV1.SeiramaTV` | Aplikasi web dengan antarmuka bersama LG dan integrasi Samsung |

Fitur yang tersedia bergantung pada model TV, izin, dan data dari aplikasi lain. Tema khusus, karaoke, BMKG dan CCTV di bawah ini berlaku untuk Android. Sebagian antarmuka Android masih menggunakan bahasa Indonesia saat bahasa sistem berbeda.

## Instal APK resmi Android TV

Di [GitHub Releases](https://github.com/androro/seirama-tv/releases), pilih berkas `SeiramaTV.apk` pada rilis yang sesuai. Salin ke TV dan buka dengan pengelola berkas. Jika diminta, izinkan pemasangan dari aplikasi tersebut, lalu konfirmasi di TV. Buka Seirama TV dari daftar aplikasi. Kamu bisa mencoba Beranda tanpa mengganti fungsi tombol Home.

**Sudah memakai APK uji?** Kunci debug dan kunci rilis berbeda. Jika Android menolak pembaruan, jangan hapus aplikasi atau datanya. Ekspor setelan terlebih dahulu dan periksa isi cadangan. Kamera, akun, izin, dan kunci layanan perlu diatur kembali bila kamu memilih memasang ulang. Untuk mempertahankan instalasi uji, lanjutkan memakai build dengan kunci lama.

## Instal dengan bantuan AI

Belum terbiasa dengan terminal? Gunakan asisten AI yang bisa membuka folder dan menjalankan perintah di komputer, misalnya Codex. Asisten yang hanya bisa mengobrol dapat memandu kamu menjalankan langkahnya sendiri.

1. Nyalakan TV dan hubungkan ke jaringan rumah yang sama dengan komputer. Siapkan remote.
2. Di halaman [Seirama TV di GitHub](https://github.com/androro/seirama-tv), pilih **Code → Download ZIP**. Ekstrak ZIP lalu buka folder yang berisi `README.md` dan `build.sh` di asisten AI. Kalau sudah punya folder proyek, gunakan folder itu.
3. Salin pesan berikut. Kamu bisa langsung menambahkan merek dan model TV atau TV stick jika tahu.

```text
Bantu saya memasang Seirama TV dari folder ini. Baca AGENTS.md, README.md,
CONTRIBUTING.md dan docs/instal-dengan-ai.md terlebih dahulu.
Tanyakan jenis TV saya dan pandu saya menemukan alamat IP di TV.
Jelaskan langkahnya dengan bahasa sederhana. Minta izin sebelum mengubah
komputer atau TV. Pastikan perangkat tujuan benar sebelum memasang.
Pertahankan data, launcher lama dan fungsi tombol Home.
Biarkan saya memasukkan kode dan kata sandi sendiri di perangkat.
Setelah selesai, cek hasil pemasangan dan jelaskan cara membuka aplikasinya.
```

Untuk Android TV dan Google TV, AI akan membuat APK uji dari kode sumber. Di LG webOS dan Samsung Tizen, skrip pemasangan otomatis membuka aplikasi setelah terpasang. **Jangan kirim kode penyandingan, kata sandi, atau kunci sertifikat ke chat.**

[Lihat contoh pesan per platform, langkah di TV, dan solusi jika gagal](docs/instal-dengan-ai.md)

## Membangun aplikasi

Jalankan dari direktori proyek. Semua perintah build di bawah memakai konfigurasi umum, sekalipun ada `config.properties` di mesin pengembang. Tidak ada instalasi otomatis.

### Android

Siapkan Bash, JDK 17, Android SDK Platform 34 dan Build Tools 34, serta curl. Atur `JAVA_HOME` dan `ANDROID_HOME`. Di Windows gunakan Git Bash. Build pertama mengunduh LibVLC dari Maven Central lalu memeriksa SHA-256.

```sh
bash build.sh
```

Hasilnya `SeiramaTV-debug.apk` untuk pengujian. Paket ini memuat pemutar untuk ARMv7, ARM64, x86 dan x86_64. Kunci debug lokal tersimpan di `out/debug.keystore`. Simpan jika akan menguji pembaruan pada instalasi yang sama. Untuk pemasangan manual dengan ADB pada perangkat yang sudah diotorisasi, pilih perangkat yang benar dengan `adb -s SERIAL install -r SeiramaTV-debug.apk`. Pertahankan launcher bawaan sampai aplikasi berhasil diuji.

### LG dan Samsung

Gunakan Python 3.10 atau lebih baru.

```sh
python3 webos/build.py
python3 tizen/build.py
```

LG menghasilkan `SeiramaTV-webos.ipk`. Aktifkan Developer Mode jika ingin memasangnya. Samsung menghasilkan `SeiramaTV-tizen.wgt` tanpa tanda tangan. Untuk instalasi, siapkan profil sertifikat Tizen lalu jalankan `python3 tizen/build.py --sign NAMA_PROFIL`. Profil dan kunci tetap disimpan di komputer masing-masing.

## Mulai di Android TV

Bahasa antarmuka tersedia dalam English dan Bahasa Indonesia. Instalasi baru menggunakan English. Di Android TV pilih **Settings → System → App language** atau **Setelan → Sistem → Bahasa aplikasi**. Pilihan ini juga tersedia di layar awal panduan. Di webOS dan Tizen pilih **Home Settings → Language**. Bahasa antarmuka tidak mengubah lirik, tujuan terjemahan lagu, berita, nama aplikasi atau data pengguna.

Saat pertama membuka aplikasi, pilih **Mulai cepat** untuk lima langkah, **Atur lengkap** untuk seluruh fitur, atau **Atur nanti** untuk langsung masuk Beranda. Pengaturan lama tetap dipakai. Gunakan arah dan OK untuk memilih, lalu turun ke tombol Lanjut. Langkah yang dipilih disimpan di TV. Jika terputus, panduan dilanjutkan saat aplikasi dibuka lagi.

Buka **Setelan → Sistem → Pusat Konfigurasi** untuk meninjau pilihan, melihat izin atau melanjutkan langkah tersisa. Tanda centang menunjukkan langkah yang telah ditinjau. Tombol **Ulangi konfigurasi awal** di bagian bawah Pusat Konfigurasi membuka panduan dari awal tanpa menghapus pengaturan. Profil TV Stick dapat menyembunyikan TV Langsung dan HDMI. Periksa rekomendasi perangkat sebelum melanjutkan.

**Impor pengaturan** menerima ekspor JSON versi 1 dari Seirama TV atau Free My TV. Tinjau jumlah pengaturan yang kompatibel dan konfirmasi di TV. Hanya nilai yang cocok ditimpa. Kamera, akun, izin, kunci layanan dan pemetaan remote tetap terpisah. Jika perangkat tidak menyediakan pemilih berkas, gunakan `python tools/settings.py ALAMAT_TV push BERKAS.json` dari komputer yang telah disetujui. Tindakan ini mengganti berkas ekspor di TV. Pilih **Impor pengaturan → Ekspor di TV** pada layar awal.

Identitas aplikasi terpisah dari Free My TV. Pengaturan dan akun versi lama tidak ikut berpindah. Simpan ekspor pengaturan pribadi di luar repositori. Menghapus data aplikasi di TV menghapus preferensi lokal.

## Panduan fitur Android TV

<details>
<summary>Beranda, navigasi remote, dan personalisasi</summary>

- **Setelan Android TV** menampilkan pilihan dan rincian di panel kanan. Ikuti petunjuk di bawah layar. Gunakan kiri atau kanan untuk nilai yang bisa disesuaikan, OK untuk memilih atau membuka daftar, dan Kembali untuk naik satu tingkat. Konfirmasi tetap muncul untuk tindakan seperti menghapus data atau mengaktifkan layanan daring.
- **Personalisasi** dimulai dengan Material You Expressive, warna gelap, aksen otomatis dan performa Seimbang. Pilihan lain meliputi Material You, Neobrutalism, Nothing, Gallery dan Anime.
- **Anime** tersedia di **Setelan → Personalisasi → Tema**. Setelah dipilih, buka **Anime** di Personalisasi untuk mengatur palet, karakter, sumber ilustrasi, potongan gambar, Panorama, Cinema dan kelopak sakura. Empat ilustrasi tersedia secara offline dan empat lainnya bisa diunduh. Pilih **Sumber wallpaper → Koleksi online** dan centang Pepper&Carrot, Wallhaven atau keduanya, lalu simpan dan konfirmasi. Untuk mengubah pilihan, buka **Penyedia online**. Pilihan lama tetap berlaku. Kategori Wallhaven meliputi Acak, Sakura, Kota Anime, Malam Anime, Pemandangan Anime, Keseharian dan Karakter Anime. Filter Pepper&Carrot berlaku terpisah. Wallpaper diunduh bertahap. Pilih **Sembunyikan wallpaper ini** untuk melewati gambar aktif atau **Wallpaper tersembunyi** untuk mengatur ulang pilihan. Beranda memakai ilustrasi bawaan jika koleksi kosong. Sumber TV atau USB hanya menggunakan gambar yang dipilih. Tekan arah untuk keluar dari Panorama. Setelan Gallery dan screensaver tetap terpisah. Lihat [kredit ilustrator](NOTICE.md).
- **Koleksi Ambient** di **Setelan → Screensaver → Koleksi gambar** menyediakan Gallery (pemandangan atau foto pribadi) dan Anime. Pilih Anime lalu **Pengaturan Anime** untuk memilih ilustrasi bawaan, koleksi online, cache atau TV/USB. Pilihan sumber, kategori, berkas dan waktu mengikuti pengaturan Ambient sendiri. Cache ilustrasi dan daftar Wallhaven tersembunyi dipakai bersama Beranda.
- **Foto artis saat musik diputar** di **Personalisasi → Gallery** atau **Personalisasi → Anime** bisa diatur terpisah. Pencarian daring dan warna album bersifat opsional. Di Ambient, pilih **Latar saat musik → Foto artis** atau **Tetap gunakan koleksi**. Jika foto tidak ditemukan, koleksi pilihan tetap tersedia. Waktu kembali saat jeda bisa diatur di masing-masing tampilan.
- **Kredit wallpaper** di **Personalisasi → Anime** atau **Personalisasi → Gallery** mengatur teks di kiri bawah untuk masing-masing tema. Pilih Selalu tampil, Tampil 10 detik atau Sembunyikan. Pengaturan juga berlaku saat Panorama dan Cinema. Nama berkas lokal opsional dan dinonaktifkan secara bawaan. Informasi sumber dan lisensi dapat dilihat di Kredit dan sumber foto.
- **Beranda** menampilkan Lanjutkan Menonton jika tersedia. Gunakan tombol arah untuk berpindah kartu. Tahan OK pada aplikasi untuk membuka menu tindakan. Eksplorasi menampilkan feed atau pintasan sesuai dukungan aplikasi.
- **Pengelompokan setelan** menyatukan mode malam di Personalisasi, urutan dan visibilitas kartu di Kelola Widget, serta indikator kamera di Kamera CCTV. Di Musik & Lirik, pilih Tampilan lirik untuk mengatur bacaan Latin dan terjemahan. Screensaver punya pilihan tampilan lirik sendiri. Pengaturan vokal latar, hitung mundur dan penyedia berlaku untuk keduanya.

</details>

<details>
<summary>Gallery, wallpaper, dan foto artis di Beranda</summary>

- **Gallery** menampilkan foto layar penuh dengan jam kecil, widget transparan dan hingga tujuh pintasan. Pilih **Setelan → Personalisasi → Tema → Gallery**. Buka **Gallery** di Personalisasi untuk mengatur wallpaper, teks, gradasi, warna, transparansi dan waktu Panorama. Setelah 15 detik tanpa interaksi di Beranda, kontrol memudar. Tekan tombol arah atau OK sekali untuk menampilkannya lagi. Screensaver tetap diatur terpisah.
- **Semua Aplikasi** di Gallery memakai lima kolom dan dua baris seperti tema lain. Wallpaper, gradasi gelap, jam, cuaca dan navigasi atas tetap mengikuti Gallery.
- **Latar belakang Eksplorasi** di **Setelan → Personalisasi → Gallery** memakai **Wallpaper Gallery** secara bawaan. Navigasi antartayangan tidak mengganti wallpaper. **Poster Dinamis** menampilkan poster yang diburamkan dengan gradasi gelap setelah fokus menetap selama 500 ms. Transisi berlangsung 500 ms saat animasi aktif. Jika poster tidak tersedia, wallpaper kembali tampil.
- **Wallpaper Gallery** berganti setiap 10 menit menggunakan cache pemandangan Ambient. Gaya bawaan **Isi layar** memperbesar foto secara proporsional dan memangkas tepi dari tengah tanpa menambahkan blur samping. Gradasi atas dan bawah tetap tersedia. Pilihan **Menyatu** dan **Blur klasik** yang sudah disimpan tetap berlaku. Sumber pemandangan hanya menampilkan lanskap. Pilihan lain mencakup foto lokal, campuran, satu foto tetap atau Wikimedia Commons daring. Gunakan **Kelola foto lokal** untuk memilih foto dari perangkat atau USB. Jika TV tidak menyediakan pemilih berkas, buka **Foto Saya**, impor foto, lalu pilih di Gallery. Biarkan USB tersambung selama foto digunakan. Foto Selfoss bawaan tampil jika tidak ada foto yang bisa dibaca.
- **Foto Artis di Gallery** tersedia di **Setelan → Personalisasi → Gallery → Sumber wallpaper → Foto Artis**. **Ikuti musik** memakai foto yang cocok dengan lagu aktif dan warna sampul album. Aktifkan **Gunakan warna foto** untuk mengatur **Gunakan warna album**. Secara bawaan, foto bertahan saat musik dijeda dan berganti ke pemandangan saat musik berhenti. Aktifkan **Ganti foto setiap lagu** untuk memakai alternatif terverifikasi jika tersedia. Transisi awal satu detik. **Acak koleksi** dan **Artis favorit** bisa menampilkan foto tanpa musik. **Campuran** mencakup pemandangan, foto artis dan foto lokal pilihan.
- **Pencarian artis daring** tersedia di mode **Ikuti musik** dan perlu persetujuan tersendiri. Saat Gallery terlihat dan musik diputar, Gallery memeriksa Smart Cache Ambient terlebih dahulu. Jika tidak ada foto yang cocok, Gallery memakai penyedia aktif dari Ambient. TheAudioDB dan Wikimedia Commons dapat menerima nama artis. TheAudioDB dapat menerima ID publik artis dan album untuk mencocokkan kredit. Fanart.tv memakai ID artis dan kunci yang dikonfigurasi. Judul lagu, lirik dan ID Spotify tidak dikirim untuk pencarian ini. Pencarian dibatalkan saat lagu berubah atau Gallery tidak aktif. Pemandangan tampil bila pencarian gagal.
- Mode Acak koleksi, Artis favorit dan Campuran hanya memakai foto artis di cache. Kredit foto tampil di kiri bawah. **Sembunyikan foto ini** berlaku di Gallery dan Ambient pada TV yang sama. **Pulihkan foto artis tersembunyi** mempertahankan koreksi per lagu.

</details>

<details>
<summary>Performa, cuaca, dan kamera CCTV</summary>

- **Performa & Penyimpanan** berisi mode performa (bawaan Seimbang), monitor, peringatan ruang kosong, cache musik dan cache foto. Di Pusat Konfigurasi, buka Perangkat & performa untuk mengaksesnya. Pilihan tersembunyi tetap tersimpan. Kunci TMDB dan Watchmode muncul di Screensaver hanya saat memilih Klasik dan Slideshow.
- **Lokasi** ada di panduan awal, Pusat Konfigurasi dan Setelan → Cuaca. Cari nama kota atau daerah, pilih negara untuk membatasi pencarian, atau telusuri **Indonesia → Provinsi → Kabupaten/kota → Kecamatan → Desa/kelurahan** dengan remote. Jika hasil pencarian ada di Indonesia, pilih **Pilih desa** untuk melengkapi wilayah BMKG. Periksa nama dan pratinjau cuaca lalu pilih **Simpan lokasi**. Kembali sebelum menyimpan akan mempertahankan lokasi lama. Lima lokasi sebelumnya bisa dipilih kembali atau dihapus dari riwayat.
- **Cuaca** menggunakan perkiraan kota dari zona waktu TV hingga lokasi dipilih. Mode Otomatis memakai prakiraan BMKG untuk desa yang sudah dipilih dan Open-Meteo sebagai cadangan. Wilayah peringatan BMKG mengikuti desa. Lokasi tanpa desa BMKG memakai Open-Meteo. Lokasi yang sama dipakai untuk kualitas udara, waktu matahari, jadwal salat dan screensaver. Jam dan perkiraan jadwal salat mengikuti zona waktu TV.
- **Kamera CCTV** disembunyikan sampai kamera ditambahkan. Buka Setelan → Kamera CCTV dan pilih **Cara menghubungkan CCTV** di bagian paling bawah. Panduan yang sama tersedia saat konfigurasi awal serta saat menambah atau mengedit kamera. Pilihan awal ONVIF adalah HTTPS dengan sertifikat tepercaya untuk IP privat. Untuk kamera tanpa HTTPS, pilih HTTP lokal dan konfirmasi peringatan. Video RTSP dapat berjalan tanpa enkripsi, gunakan jaringan tepercaya. Akun dimasukkan di TV. Grid dan patroli tersedia mulai dua kamera.

</details>

<details>
<summary>Musik, lirik, dan screensaver Ambient</summary>

- **Sedang Diputar** membutuhkan izin akses notifikasi dari pengguna. Buka Setelan → Musik & Lirik → Akses media. Jika menu izin Android tidak tersedia, aplikasi menawarkan ADB lokal dengan konfirmasi. Pilihan launcher dan screensaver tidak perlu diubah. OK membuka detail, tahan OK untuk putar atau jeda. Pilih penyedia di Setelan → Musik & Lirik. Lirik lokal, sinkronisasi, vokal latar, romanisasi dan terjemahan bergantung pada data lagu. Pencarian daring dan animasi sampul dimulai dalam keadaan mati.
- **Screensaver** mendukung jam, cuaca dan tampilan musik. Beberapa layanan seperti berita ANTARA dan kalender libur berfokus pada Indonesia.
- **Ambient** ada di Setelan → Screensaver → Mode screensaver. Pilih Ambient untuk pemandangan, jam, cuaca dan kredit. Saat musik aktif, sampul serta judul tampil di kiri atas, lirik sinkron di kiri bawah dan kredit berpindah ke kanan atas. Bila tidak ada lirik sinkron atau lirik dimatikan, informasi lagu pindah ke kiri bawah. Selama pencarian dan jeda instrumental, posisinya tetap di atas. Setelah jeda 30 detik, tampilan kembali ke pemandangan. Durasi ini bisa diubah. Mode Klasik menampilkan jam, slideshow atau pemutar layar penuh.
- **Setelan → Screensaver → Chromecast dan Wi-Fi** menampilkan nama perangkat TV dengan ikon Cast dan nama Wi-Fi di bawahnya. Pilih 5, 10 (bawaan), 30 detik, Selalu tampil atau Nonaktif. Pergantian lagu tidak mengulang durasi. Saat musik diputar, kredit foto naik setelah kedua baris memudar. Ikon Cast menandai nama perangkat, tanpa memeriksa status siaran. Untuk nama jaringan, pilih **Nama Wi-Fi** dan izinkan lokasi presisi saat aplikasi digunakan. Saat Android menyembunyikan nama, tampil “Wi-Fi terhubung”.
- **Setelan → Performa & Penyimpanan → Cache Foto Ambient** mengatur penyimpanan foto artis dan pemandangan. Smart Cache mengutamakan artis yang sering diputar saat Ambient aktif. Batas awal 50 MB dan 100 foto, dengan pilihan 25, 50, 100 atau 200 MB. Usia dihitung sejak unduhan. Pilih 7, 14, 30 hari (bawaan) atau tanpa batas waktu. Pembersihan otomatis berjalan saat Ambient dibuka dan cache diperbarui. Statistik menampilkan jumlah artis, foto, dan pemakaian ruang. Pembersihan manual bisa dilakukan per jenis atau sekaligus tanpa menyentuh foto pribadi maupun bawaan.
- **Foto Ambient** menggunakan Wikimedia Commons, foto pribadi yang sudah dipilih atau foto bawaan Selfoss. Interval pemandangan dan foto pribadi tetap berjalan saat lagu berganti atau pencarian artis gagal. Jika foto artis ditemukan, transisi bisa langsung dimulai. Pencarian foto artis memerlukan pilihan terpisah. Mode Foto artis memakai foto yang tersimpan di TV terlebih dahulu. Saat artis berganti, foto sebelumnya tetap tampil hingga foto berikutnya siap. Secara bawaan waktu tunggu maksimal 8 detik dan transisi berlangsung 2 detik. Kredit mengikuti foto yang lebih terlihat. Jika pencarian gagal atau melewati batas waktu, Seirama menampilkan pemandangan atau sampul blur sesuai pilihan. Untuk lagu lain dari artis yang sama, foto saat ini tetap tampil jika belum ada alternatif. Atur waktu tunggu, durasi dan latar cadangan di **Setelan → Screensaver → Foto Artis**. Pilih interval 30 detik, 1 menit, 2 menit atau Setiap lagu. Pencarian ejaan lokal dan persiapan satu foto berikutnya dapat dinonaktifkan. Buka **Setelan → Screensaver → Foto Artis → Status foto artis** untuk melihat hasil terakhir. Sampul blur bisa dipilih terpisah. Foto dan keterangan lokasi tergantung metadata. Buka **Informasi foto** untuk sumber dan lisensi. Versi publik memulai dengan mode Klasik dan pencarian artis nonaktif.

</details>

<details>
<summary>Pencocokan foto artis, koreksi, dan cache</summary>

- **Foto Artis** mencocokkan identitas artis sebelum memakai foto, termasuk dari cache. Mode Otomatis mencoba cache lokal, [TheAudioDB](https://www.theaudiodb.com/), [Fanart.tv](https://fanart.tv/) dengan [kunci pribadi](https://fanart.tv/get-an-api-key/) yang diisi di TV, lalu Wikimedia Commons. Nama lengkap yang cocok dengan satu profil dan ID artis dapat dipakai meski daftar album belum lengkap. Wikimedia mencocokkan nama dan konteks musik serta memeriksa subjek bila tersedia. Jika identitas meragukan, Ambient menampilkan pemandangan atau foto pribadi.
- **Periksa kredit album TheAudioDB** menambah bukti untuk membedakan artis dengan nama yang sama. Seirama mencocokkan judul di TV. Fitur ini nonaktif secara bawaan di versi publik.
- **Koreksi foto artis** berlaku untuk kombinasi nama artis, judul dan album terakhir di Ambient. Pilih artis yang benar, sembunyikan foto, gunakan pemandangan, atau reset koreksi. Koreksi berlaku saat lagu tampil lagi dan tersimpan di TV. Pilihan identitas tidak menjamin sumber memiliki foto yang cocok.
- **Setelan → Screensaver → Foto Artis → Koreksi foto artis → Pilih artis yang benar • MusicBrainz** mencari nama artis di MusicBrainz hanya saat dipilih. Pergantian lagu, pembukaan menu, dan **Cari ulang foto** tidak menghubungi MusicBrainz. Jika layanan sibuk, pilihan lokal yang tersedia tetap bisa dipakai.
- **Cache identitas artis** menyimpan hasil pencocokan dan kredit album selama 30 hari. Lihat jumlah entri, matikan atau hapus cache di sini. Koreksi manual tetap tersimpan.
- **Cache hasil pencarian kosong** mengingat hasil tanpa foto selama 24 jam. Batas ini berlaku per ID artis dan konfigurasi sumber. Tanpa ID, hasil hanya berlaku untuk lagu yang sama. Gangguan jaringan dan penolakan server tidak disimpan sebagai hasil kosong. Pilih **Cari ulang foto** untuk melewati cache ini atau buka pengaturannya untuk melihat jumlah hasil kosong, menghapusnya atau menonaktifkannya.
- **Gaya foto adaptif** menyediakan **Menyatu**, **Blur klasik**, dan **Isi layar**. Menyatu memadukan tepi foto dengan pantulan buram dari sisi yang sama. Foto persegi dan potret tetap utuh. Foto mendekati lanskap dapat diperbesar 5–10% jika detail dekat tepi atas dan bawah rendah. Foto lebar tetap memenuhi layar. Blur klasik mempertahankan batas tegas, sedangkan Isi layar memotong foto untuk memenuhi layar. Efek diproses sekali saat foto dimuat. **Pencocokan artis lokal** memeriksa keterangan musik di Wikimedia dan menerima foto berlabel PD-IDGov dengan kategori pemerintah Indonesia yang sesuai. Lihat sumber serta lisensi di Informasi foto. Kedua opsi ada di **Setelan → Screensaver → Foto Artis**.
- **Distribusi** menggunakan akses pengembangan gratis TheAudioDB. [Ketentuan TheAudioDB](https://www.theaudiodb.com/docs_terms_of_use.php) mengharuskan langganan berbayar sebelum menerbitkan aplikasi dengan layanan ini di toko aplikasi. Periksa juga ketentuan [Fanart.tv](https://api.fanart.tv/) sebelum rilis. Hak atas setiap foto tetap pada pemegang haknya.

</details>

### Setelan lanjutan

Buka **Setelan → Lanjutan** untuk mengakses tiga kelompok menu berikut.

- **Sistem** memuat Informasi perangkat, Privasi & izin, serta Cadangkan & pulihkan. Izin dikelola melalui Pusat Konfigurasi.
- **Pembaruan** memuat pemeriksaan manual, Pembaruan otomatis, dan Yang baru. Pada rilis resmi, pemeriksaan mingguan bisa dimatikan tanpa menghalangi pemeriksaan manual. Android tetap meminta izin sebelum memasang pembaruan.
- **Tentang Seirama TV** menampilkan versi, arsitektur proses dan jenis build. Pilih GitHub, Laporkan bug atau Free My TV untuk membuka kode QR. Pilih **androro** untuk membuka profil pengembang, GitHub pribadi, dan menu **Dukung pengembang**. Tekan arah bawah ke **Sumber terbuka** untuk melihat daftar GPL-3.0-only, Lisensi, Kredit, dan Kode sumber.

Di **Tentang Seirama TV → Lisensi → LibVLC Android**, pilih **Lisensi komponen** untuk membaca teks lisensi di TV. [Sumber LibVLC](SOURCES.md) · [Pemberitahuan pihak ketiga](THIRD_PARTY_NOTICES.md) · [Persiapan rilis](CONTRIBUTING.md)

## Cadangan dan migrasi Android

Buka **Setelan → Lanjutan → Cadangkan & pulihkan → Ekspor setelan** pada instalasi lama. Gunakan komputer yang sudah diizinkan di TV. Ganti `IP_TV` dengan alamat perangkat. Simpan cadangan di luar repositori karena isinya bisa memuat lokasi dan daftar aplikasi.

```sh
python3 tools/settings.py IP_TV pull ../tv-settings.json
python3 tools/settings.py verify ../tv-settings.json
```

Bandingkan SHA-256 dengan hasil penyalinan pertama. Pemeriksaan ini memastikan format dan ukuran berkas. Periksa juga pilihan yang ingin dipindahkan sebelum mencopot aplikasi. Ekspor versi lama mungkin belum mencakup tampilan Gallery atau Ambient. Pembaruan dengan sertifikat yang sama biasanya cukup dipasang di atas versi sebelumnya.

**Batas ekspor JSON** meliputi preferensi tampilan, urutan aplikasi, widget, dan lokasi yang didukung. Ekspor tidak menyertakan akun CCTV, kata sandi, token, kunci layanan, foto lokal, atau izin sistem. Siapkan kembali akses tersebut secara terpisah. Jika Seirama adalah Beranda utama, pastikan launcher lain berfungsi sebelum melepasnya. Jangan mencopot aplikasi jika cadangan gagal atau ada data penting yang belum bisa dipulihkan.

Setelah memasang aplikasi tujuan, jalankan `python3 tools/settings.py IP_TV push ../tv-settings.json`. Pilih **Impor setelan** dalam menu yang sama untuk cadangan Seirama TV. Panduan awal menerima sebagian setelan yang kompatibel dari Seirama TV dan Free My TV. Periksa hasil impor dan izin di Pusat Konfigurasi.

## Setelan setiap TV

Gunakan paket yang sama untuk semua TV pada platform yang sama. Di Android TV, pilih bahasa, lokasi cuaca, kamera, tema dan layanan opsional di panduan awal atau Pusat Konfigurasi. Setiap TV menyimpan pilihannya sendiri. Mengubah tema atau kamera di satu TV tidak mengubah TV lain.

Untuk memperbarui Android tanpa menghapus data, gunakan APK dengan ID aplikasi dan tanda tangan yang sama. Pertahankan kunci yang dipakai saat memasang versi sebelumnya. Menghapus data atau mencopot aplikasi akan menghapus setelan lokal.

Build Android, webOS dan Tizen mengabaikan konfigurasi pribadi di komputer serta ekspor aplikasi LG. Opsi lama `--local` dan `--config` ditolak. `--generic` tetap diterima untuk kompatibilitas. Nilai yang dulu hanya ada dalam paket kustom perlu diatur di TV jika opsinya tersedia.

Masukkan alamat dan port ONVIF di TV. HTTP lokal hanya untuk IPv4 privat yang dipilih pengguna pada subnet Wi-Fi atau Ethernet yang terhubung langsung ke TV, tanpa VPN, pengalihan atau pemindaian jaringan. HTTP tidak mengenkripsi lalu lintas. Gunakan hanya jaringan tepercaya.

Baca [privasi](PRIVACY.md), [panduan kontribusi dan rilis](CONTRIBUTING.md) dan [kredit](NOTICE.md). Pemeriksaan pembaruan di **Setelan → Lanjutan → Pembaruan** tersedia pada APK resmi Android. Build debug melewati pemeriksaan tersebut. Aplikasi web diperbarui secara manual.

## Dukung pengembang

Buka **Setelan → Lanjutan → Tentang Seirama TV → androro → Dukung pengembang**. Pilih QRIS untuk Indonesia atau [SociaBuzz](https://sociabuzz.com/androro/tribe) untuk dukungan internasional. Pindai kode dengan ponsel dan cek nama penerima serta nominal sebelum mengonfirmasi. Pada QRIS, nama di kode adalah **LuminVer** dan nama di poster adalah **LuminVer - Art**. Dukungan bersifat sukarela. Semua fitur tetap gratis.

## Lisensi

Seirama TV sebagai satu kesatuan dan perubahan asli Seirama TV didistribusikan dengan [GNU General Public License versi 3 saja](LICENSE) (SPDX `GPL-3.0-only`), tanpa jaminan. Kontributor Seirama TV mengembangkan proyek ini dari Free My TV. Kode asli tetap tersedia dengan [lisensi MIT Free My TV](LICENSE-UPSTREAM), © 2026 Free My TV contributors. Pustaka, data, font, ikon dan foto mengikuti [lisensi masing-masing](NOTICE.md).

Sertakan lisensi, atribusi, catatan perubahan bertanggal, dan sumber lengkap yang sesuai saat membagikan paket. Lihat [panduan rilis](CONTRIBUTING.md).
