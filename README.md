# AkunDeck

**Bukan aplikasi resmi Meta.** AkunDeck adalah aplikasi Android buatan
sendiri untuk membuka banyak akun Muse dalam satu aplikasi. Tiap akun
login sendiri-sendiri dan tetap login saat pindah akun.

![Banner AkunDeck](banner-repo.png)

## Cara pasang di HP

1. Download file `muse-multi-akun.apk` ke HP Android kamu.
2. Ketuk file-nya untuk memasang. Kalau muncul peringatan "aplikasi tidak
   dikenal / Play Protect", itu normal untuk aplikasi di luar Play Store —
   pilih **Tetap pasang**.
3. Buka aplikasinya, ketuk **+ Tambah Akun**, beri nama (contoh: "Akun Utama"),
   lalu login Muse seperti biasa di dalamnya.
4. Untuk akun lain: buka tab **Akun** di bilah bawah, ketuk
   **+ Tambah Akun** lagi.
5. Pindah akun bisa dari tab **Akun**, atau tombol **Ganti akun** di bar atas
   tab **Chat**.

## Navigasi bawah

- **Chat** — halaman Muse akun yang terakhir dibuka. Aplikasi membuka
  kembali akun terakhirmu di sini.
- **Akun** — daftar akun; ketuk akun untuk membukanya di tab Chat. Akun yang
  sedang aktif ditandai label **Aktif**. Ada kolom **Cari akun**, menu ⋮ tiap
  akun bisa **Pin di atas** (akun favorit selalu di urutan atas), dan tiap
  kartu menunjukkan kapan terakhir dibuka.
- **File** — unduhan dari aplikasi ini (tersimpan di folder Downloads HP);
  ketuk file untuk membuka/membagikannya. File `.apk` hasil unduhan bisa
  diketuk untuk memasangnya.
- **Privasi** — sakelar VPN, IP keluar saat ini, dan catatan isolasi akun.
- **Setelan** — bahasa, tentang aplikasi, izin, dan hapus semua data akun.

Pindah tab tidak memuat ulang halaman Muse — chat yang sedang terbuka
tetap hidup.

Butuh Android 8.0 atau lebih baru.

Semua halaman yang dibuka dari aplikasi ini — login Muse (Google, Facebook,
Apple, email) maupun link apa pun yang diklik di chat — tetap dibuka di dalam
aplikasi, tidak pernah terlempar ke Chrome. Tombol Back HP mundur selangkah
demi selangkah di dalam aplikasi; kalau sudah di halaman pertama, Back
kembali ke tab Akun.

## Cara kerja login terpisah

Cookie login tiap akun disimpan terpisah dan terenkripsi di HP (kuncinya di
AndroidKeyStore). Saat pindah akun, cookie akun lama disimpan, lalu cookie
akun tujuan dipasang kembali — jadi kamu tidak perlu login ulang tiap pindah.

Catatan jujur:
- Data lokal situs (localStorage/IndexedDB) tidak bisa dipisah sempurna antar
  akun di aplikasi ini. Sesi login Muse bertumpu pada cookie, jadi login
  tetap terpisah; sebagian data lokal situs bisa terbawa antar akun.
- Login Google di dalam WebView kadang diblokir Google ("browser tidak
  aman"). Aplikasi ini sudah menyamar sebagai Chrome Android untuk
  menguranginya, tapi ini perlu dites langsung di HP. Kalau login Google
  ditolak, coba login pakai email + kode/tautan dari Muse.
- Status "Sudah login" dideteksi dari keberadaan cookie muse.ai tersimpan —
  kalau sesi kedaluwarsa di server, status bisa tetap tertulis "Sudah login"
  sampai kamu membuka akunnya dan diminta login lagi.
- Mikrofon/kamera untuk voice note didukung: izin Android hanya diminta
  saat kamu benar-benar memakai voice note/kamera di Muse.
- Upload file dan download file dari Muse didukung, termasuk tombol
  **Unduh** pada pratinjau lampiran: lampiran muse.ai diunduh lewat
  URL blob/data hasil fetch terautentikasi di halaman, jadi isinya dibaca
  di dalam aplikasi (maks 64 MB) lalu disimpan ke folder Downloads;
  tautan unduhan http/https biasa lewat DownloadManager Android dengan
  cookie sesi akun aktif. Hasilnya tercatat di tab **File**.

## Lencana akun butuh perhatian

Kalau akun yang terakhir dibuka berubah judul halamannya atau menampilkan
tombol persetujuan (Approve/Setujui/Izinkan) selagi kamu tidak sedang
melihat tab Chat, akun itu ditandai **Butuh perhatian** / **Ada yang baru**
di tab Akun dan muncul lencana merah di ikon tab Akun. Tandanya hilang
setelah akun dibuka. Catatan jujur: yang bisa dipantau hanya akun yang
terakhir dibuka (halaman akun lain tidak dimuat), dan deteksinya
berdasarkan judul halaman + tombol persetujuan, jadi bisa saja ada
aktivitas yang tidak tertangkap.

## Izin aplikasi

**Internet** dan **status jaringan**, izin VPN Android yang diminta sistem
saat pertama kali VPN dinyalakan, dan **mikrofon/kamera** yang hanya diminta
saat kamu memakai voice note/kamera di Muse. Tidak ada izin kontak, SMS,
atau membaca file HP.

## Keamanan

- AkunDeck buatan sendiri. **Bukan aplikasi resmi Meta**.
- Login Muse hanya terjadi di halaman muse.ai di dalam aplikasi; aplikasi
  tidak membaca password kamu.
- Cookie tersimpan terenkripsi dan tidak ikut backup Android.
- Jangan bagikan file APK dari sumber lain yang mengaku aplikasi ini.

## Catatan performa
Versi terbaru dioptimasi agar tidak lag: penyimpanan cookie berjalan di latar belakang (tidak mengganggu layar), halaman akun yang sama tidak dimuat ulang saat dibuka lagi, dan rendering memakai akselerasi hardware. Install menimpa versi lama seperti biasa — akun dan login tetap ada.

## Catatan update (sesi login)
Sejak versi internal 1.3, sesi login dilindungi agar tidak hilang saat
aplikasi di-update menimpa: snapshot cookie kosong/halaman login tidak
pernah menimpa sesi yang masih bagus, cookie dipasang sebagai cookie
persisten, dan ada file cadangan (.bak) bila file utama rusak. Kalau sesi
sebelumnya sudah terlanjur hilang, login ulang sekali saja — setelah itu
sesi seharusnya bertahan melewati update berikutnya.

## Desain baru
Tampilan disegarkan: latar gradasi ungu gelap, kartu akun terangkat dengan avatar gradasi dan titik status login, tombol Tambah Akun membulat penuh, bar atas layar akun menyatu dengan tema. Cara pakai tetap sama persis.

## VPN bawaan (Cloudflare WARP gratis)

Di tab **Privasi** ada kartu **VPN** dengan sakelar. Tinggal nyalakan — tidak
perlu daftar apa pun dan tidak perlu impor file. Pertama kali dinyalakan,
aplikasi menyiapkan VPN-nya sendiri otomatis (status "Menyiapkan VPN…"),
Android akan meminta izin VPN sekali, setelah itu status jadi "Tersambung"
beserta IP keluarnya. Matikan lewat sakelar yang sama.

Jujur soal batasnya:
- Ini Cloudflare WARP gratis. Negara/IP keluar mengikuti jaringan
  Cloudflare dan **tidak bisa dipilih**.
- Hanya trafik aplikasi ini yang masuk VPN; aplikasi lain di HP tidak ikut.
- Kunci VPN dibuat di HP kamu dan tidak pernah dikirim keluar; yang dikirim
  ke Cloudflare hanya kunci publik untuk pendaftaran WARP gratis.
  Konfigurasinya disimpan terenkripsi di HP dan tidak ikut backup.
- Kalau VPN gagal menyambung terus, ketuk tulisan kecil di kartu VPN untuk
  "buat ulang" (daftar ulang otomatis).
- Kalau tunnel putus di tengah jalan, status di kartu VPN berubah dan ada
  pemberitahuan — aplikasi tidak diam-diam berpura-pura masih terhubung.

Ukuran tampilan juga dibuat lebih ringkas: teks, kartu akun, dan tombol
lebih kecil dari sebelumnya, jadi lebih banyak akun muat dalam satu layar.

## Grup, urutan, tema, cadangan, pembaruan (versi 1.9)

- **Grup akun** — menu ⋮ tiap akun ada **Pindah ke grup…**: pilih grup yang
  ada, buat grup baru (contoh: Kerja, Pribadi, Cadangan), atau tanpa grup.
  Tab Akun menampilkan bagian per grup yang bisa dilipat/dibuka (ketuk
  judul grupnya); akun tanpa grup masuk bagian **Lainnya**. Menu ⋮ di
  judul grup untuk ganti nama/hapus grup (akun di dalamnya tidak terhapus).
  Kalau belum ada grup sama sekali, daftar tampil seperti biasa.
- **Urutkan akun** — pilihan **Pin dulu / Terakhir dibuka / Nama A–Z** di
  atas daftar akun. Akun terpin selalu di atas di dalam grupnya. Pilihan
  tersimpan dan berlaku juga di dialog Ganti akun.
- **Tema tampilan** — di Setelan: **Gelap / Terang / Ikut HP**. Tema hanya
  mengubah tampilan aplikasi ini, halaman muse.ai tidak berubah.
- **Cadangkan akun** — di Setelan, simpan semua akun + sesi login ke satu
  file terenkripsi dengan kata sandi buatanmu. **File cadangan berisi sesi
  login — jaga seperti kata sandi.** Kata sandi tidak disimpan; kalau
  lupa, cadangan tidak bisa dibuka. Berguna untuk pindah HP tanpa login
  ulang semua akun.
- **Pulihkan cadangan** — pilih file cadangan, masukkan kata sandinya,
  lalu konfirmasi: akun baru ditambahkan, akun yang sudah ada ditimpa
  dari cadangan, akun lain tidak dihapus. Kata sandi salah atau file
  rusak akan ditolak dengan pesan jelas.
- **Cek pembaruan** — di Setelan, menampilkan versi aplikasi. Rilis
  publik belum tersedia, jadi tombol ini saat ini hanya memberi tahu itu;
  setelah dirilis di GitHub, tombol yang sama akan memeriksa versi
  terbaru dari sana.

## Akun tidur, status kerja, bahasa, tour, Desain B (versi 2.0)

- **Desain B — Hitam Biru Elegan** jadi desain resmi: mode **Gelap** hitam
  pekat dengan aksen biru elektrik, mode **Terang** putih kebiruan muda
  dengan aksen biru yang sama, **Ikut HP** memilih pasangan itu sesuai
  tema sistem.
- **Akun tidur** — menu ⋮ tiap akun ada **Tidurkan akun / Bangunkan akun**,
  plus sakelar kecil di kartu dan tombol **Tidurkan semua yang idle** di
  tab Akun. Akun tidur ditandai redup + label **Tidur**, login-nya tetap
  tersimpan, tidak dipantau, dan halamannya tidak dimuat. Menidurkan akun
  yang sedang aktif mengosongkan halaman ke halaman kosong ringan. Ketuk
  kartu akun tidur untuk bangun + masuk. Jujur soal hemat RAM: aplikasi
  ini memakai satu WebView, jadi yang dihemat adalah halaman akun tidur
  tidak dimuat/dipantau — bukan proses terpisah per akun.
- **Status kerja** — titik warna di kartu akun: **hijau berdenyut** lagi
  kerja, **oranye** nunggu kamu (perlu persetujuan), **biru** selesai/ada
  yang baru, **abu** tidur/belum login. Sinyalnya dari pemantauan ringan
  yang sama (judul halaman, tombol persetujuan, tombol Stop/Berhenti,
  indikator mengetik) tiap 15 detik saat aplikasi di depan. Batas jujur:
  hanya akun yang terakhir dibuka yang terpantau langsung; akun lain
  menunjukkan status terakhir yang diketahui, dan deteksinya bisa saja
  melewatkan aktivitas.
- **Bahasa** — di Setelan: **Bahasa Indonesia / English**, tersimpan dan
  berlaku ke seluruh tampilan aplikasi (halaman muse.ai tidak berubah).
  Bawaan tetap Bahasa Indonesia.
- **Tour awal** — panduan 5 langkah saat pertama kali dibuka (instalasi
  baru), bisa dilewati, dan bisa diulang dari Setelan → **Ulangi tour**.
  Pengguna lama yang sudah punya akun tidak dipaksa melihatnya.

## Nama AkunDeck, statistik, hemat baterai (versi 2.1)

- **Nama publik AkunDeck** — nama tampil aplikasi kini **AkunDeck**
  (sebelumnya Muse Multi Akun) agar tidak terkesan resmi Meta, dengan
  disclaimer **Bukan aplikasi resmi Meta** di Setelan/Tentang, tab
  Privasi, dan README ini. Package name dan tanda tangan tidak berubah,
  jadi update menimpa tetap aman dan data/login tidak hilang. Nama file
  APK juga tetap `muse-multi-akun.apk` agar update menimpa seperti biasa.
- **Statistik pemakaian lokal** — tiap kartu akun menunjukkan kapan
  terakhir dibuka dan berapa kali dibuka (contoh: "dibuka 2 jam lalu •
  dibuka 12x"), dan pilihan urutan bertambah **Paling sering dibuka**.
  Statistik ini hanya dicatat di HP ini dan ikut file cadangan
  terenkripsi; **tidak ada data yang dikirim ke mana pun**.
- **Mode hemat baterai** — di Setelan: **Otomatis / Selalu hemat /
  Mati**. Otomatis aktif saat mode hemat baterai sistem menyala atau
  baterai ≤20% dan tidak mengisi daya. Saat aktif, pemantauan status
  akun dicek tiap 60 detik (biasanya 15) dan animasi denyut titik
  status dimatikan. Penanda "sedang hemat" tampil di Setelan dan tab
  Privasi.
- **Cek pembaruan GitHub** — repo publik belum dibuat, jadi tombol
  **Cek pembaruan** masih menampilkan pesan jujur bahwa rilis publik
  belum tersedia. Logika perbandingan versi dan pembukaan halaman
  rilis di dalam aplikasi sudah siap dan teruji.

### Mengaktifkan cek pembaruan setelah repo GitHub dibuat

1. Buat repo publik (misalnya bernama `akundeck`) dan terbitkan rilis
   pertama dengan tag versi (misalnya `v2.1`) + file APK-nya.
2. Di kode, isi satu-satunya konstanta `REPO_GITHUB` di
   `MainActivity.kt` dengan format `"pemilik/nama-repo"`.
3. Naikkan `versionName`/`versionCode` di `AndroidManifest.xml`, build
   ulang, dan unggah APK baru sebagai rilis berikutnya. Tombol
   **Cek pembaruan** akan membandingkan tag rilis terbaru dengan versi
   terpasang dan membuka halaman rilis tetap di dalam aplikasi.

### Build dari sumber

Prasyarat: JDK 17, Android SDK 35 (build-tools 35.0.0), kotlinc 1.9.24,
dan library tunnel WireGuard resmi `tunnel-1.0.20250531.aar` dari
proyek wireguard-android (https://git.zx2c4.com/wireguard-android).
File biner .aar tidak disertakan di repo ini — unduh sendiri, ekstrak
isinya ke `libs/tunnel-aar/` (berisi `classes.jar` dan folder `jni/`),
lalu sesuaikan path tool di `build.sh` dengan mesinmu dan jalankan
`chmod +x build.sh` bila perlu.

Kata sandi keystore tidak ada di repo ini. Sebelum menjalankan
`build.sh`, set env `AKUNDECK_KS_PASS` atau buat file lokal
`.keystore-pass` (satu baris); file itu, `keystore.jks`, folder
`build/`, dan file APK semuanya diabaikan git lewat `.gitignore`
agar tidak ikut terunggah. Keystore rilis resmi tidak dibagikan —
build sendiri akan memakai kunci tanda tanganmu sendiri.

## English summary

AkunDeck keeps many Muse accounts signed in side by side in one
Android app. Each account's login cookies are stored separately and
encrypted on the phone; switching accounts swaps the cookies, so you
never sign in again. Everything stays inside the app — login flows and
links never bounce out to Chrome. It includes account groups, pinning,
search, sorting, sleeping accounts, a working-status dot per account, a
free built-in Cloudflare WARP VPN switch (this app only, exit country
cannot be chosen), an encrypted backup/restore for moving phones, dark/
light/follow-phone themes in the black-and-blue "Design B" style,
Indonesian/English UI language, a first-run tour, local-only usage
statistics (open count and last active,
never sent anywhere), and a battery-saver mode (automatic at ≤20%
battery or system saver, always, or off) that slows status checks to
60 seconds and stops the status-dot pulse. The GitHub update check is
ready but inactive until the public repository exists. **Not an
official Meta app.**
