# TV Browser — browser Android TV tanpa iklan

Browser sederhana untuk Android TV (juga jalan di HP/tablet, Android 5.0 ke atas).

## Fitur
- **Beranda berisi website pilihan Anda** — tambah, ubah, hapus, dan atur urutannya langsung dari TV.
- **Pemblokir iklan** — permintaan ke ±140 domain iklan/pelacak dibalas kosong, pop-up otomatis diblokir,
  kotak iklan yang tersisa disembunyikan, dan pengalihan ke Play Store/aplikasi lain dicegah.
- **Tunjuk & Blokir (pemblokir custom)** — iklan yang masih lolos bisa Anda tunjuk sendiri dengan kursor,
  lalu disembunyikan atau diblokir domainnya. Aturan tersimpan permanen.
- **Kursor untuk remote** — tombol arah menggerakkan penunjuk, OK = klik. Di tepi layar, halaman ikut bergulir.
- Video layar penuh, mode desktop, zoom, tambah halaman ke beranda.
- Tanpa library pihak ketiga, tanpa izin selain internet.

## Tombol remote
| Tombol | Fungsi |
|---|---|
| Arah | Gerakkan kursor (makin lama ditahan makin cepat) |
| OK | Klik |
| Tahan OK, atau klik tombol **☰ Menu** di pojok kanan atas | Buka menu (beranda, muat ulang, blokir iklan, dll.) |
| Back | Halaman sebelumnya; di halaman pertama kembali ke beranda |
| Channel +/- | Gulir satu layar |

### Memblokir iklan yang masih muncul
1. Buka Menu (tahan OK) → **Tunjuk & blokir iklan di layar**.
2. Gerakkan kursor ke iklan — kotak merah menandai bagian yang akan diblokir.
3. Tekan OK, lalu pilih:
   - **Sembunyikan kotak ini** — iklan itu tidak tampil lagi di situs tersebut.
   - **Blokir domain …** — semua iklan dari domain itu diblokir di semua situs (paling ampuh).
   - **Area lebih besar / lebih kecil** — jika kotak merah belum pas menutupi iklannya.
4. Ulangi untuk iklan lain, tekan **Back** jika selesai.

Untuk membatalkan: Menu → **Daftar blokir saya**, pilih aturan lalu Hapus.

Di beranda: tekan OK untuk membuka situs, **tahan OK** untuk ubah/hapus/pindah.

## TV Live
Kotak **📺 TV Live** di beranda membuka daftar channel TV dari playlist M3U.
- Bawaan: playlist Free-TV (channel gratis resmi), grup **Indonesia** dipilih otomatis.
- Aplikasi mengecek setiap channel dulu; hanya channel yang aktif yang ditampilkan
  (hasil cek disimpan 6 jam, tekan ⟳ Cek ulang untuk memeriksa lagi).
- ⚙ Kelola playlist: tambah/hapus playlist sendiri (URL .m3u/.m3u8, link gist juga bisa).
- Di pemutar: ▲/▼ atau Channel +/- = ganti channel, OK = tampilkan kontrol, Back = kembali.

## Pembaruan otomatis
Setiap kali isi repository diubah, GitHub membuat rilis baru. Aplikasi memeriksa rilis terbaru
setiap kali dibuka, dan menawarkan **Perbarui** jika ada versi baru. Bisa juga lewat kotak
**Periksa pembaruan** di beranda. Pertama kali, Android meminta izin "pasang aplikasi tak dikenal"
untuk TV Browser — izinkan sekali saja.

Rilis ditandatangani dengan kunci tetap `app/tvbrowser.jks` supaya versi baru bisa menimpa versi lama.
Jangan hapus atau ganti file itu.

## Pengalihan iklan saat klik play
Banyak situs video mengalihkan ke halaman iklan saat tombol play diklik. TV Browser menahan
pengalihan ke situs lain yang bukan berasal dari link yang Anda klik, lalu bertanya:
Tetap di halaman ini / Buka / Selalu izinkan / Blokir.

## Cara membuat file APK

### Pilihan A — GitHub (tanpa install apa pun)
1. Buat repository baru di github.com, lalu unggah seluruh isi folder ini (termasuk folder `.github`).
2. Buka tab **Actions** → workflow **Build APK** berjalan otomatis (±5 menit).
3. Setelah selesai, buka hasil build dan unduh **BrowserTV-apk** (file zip berisi APK).

### Pilihan B — Android Studio
1. Buka folder ini di Android Studio, tunggu proses sync selesai.
2. Menu **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
3. APK ada di `app/build/outputs/apk/`.

## Memasang di TV
- Kirim APK ke TV dengan aplikasi **Send Files to TV**, flashdisk, atau aplikasi **Downloader**.
- Di TV: **Setelan → Privasi/Keamanan → Sumber tidak dikenal**, izinkan aplikasi pengelola file yang dipakai.
- Buka file APK, pilih Pasang. Aplikasi muncul di daftar aplikasi TV dengan nama **Browser TV**.

## Catatan
- Iklan video YouTube dilayani dari server YouTube sendiri, jadi tidak bisa diblokir lewat daftar domain.
  Aplikasi mencoba melewatinya otomatis, tapi hasilnya tidak selalu berhasil.
- Jika sebuah situs jadi rusak, buka Menu → **Matikan pemblokir iklan di situs ini**.
- Untuk menambah domain yang diblokir, edit `app/src/main/assets/adhosts.txt` lalu build ulang.
