package com.ploy.musemultiakun

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.text.Editable
import android.text.TextWatcher
import android.webkit.PermissionRequest
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.MediaStore
import android.webkit.JavascriptInterface
import android.os.BatteryManager
import android.os.PowerManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.text.InputType
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.RippleDrawable
import android.view.ViewOutlineProvider
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.VpnService
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair
import android.os.Bundle
import android.os.Environment
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebStorage
import android.animation.ObjectAnimator
import android.graphics.Bitmap
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.widget.ImageView
import android.app.DownloadManager.Query
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.Executors
import android.os.Handler
import android.os.Looper
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AkunDeck — banyak akun Muse dalam satu aplikasi.
 *
 * Isolasi akun: CookieManager Android itu global satu proses, jadi cookie
 * tiap akun disimpan terpisah (terenkripsi AES-GCM, kunci di AndroidKeyStore).
 * Saat pindah akun: cookie akun lama disimpan, CookieManager dibersihkan,
 * cookie akun tujuan dipasang kembali. Jumlah akun tidak terbatas.
 * Catatan: localStorage/IndexedDB WebView tidak bisa dipisah per akun dalam
 * satu proses — sesi login Muse bertumpu pada cookie, jadi login tetap
 * terpisah; data lokal situs bisa terbawa antar akun.
 */
class MainActivity : Activity() {

    data class Akun(
        val id: String, var nama: String, val warna: Int,
        var pin: Boolean = false,
        var terakhirDibuka: Long = 0L,
        var adaBaru: Boolean = false,
        var butuhPerhatian: Boolean = false,
        var grup: String = "",
        var tidur: Boolean = false,
        var statusKerja: String = "", // "" | kerja | selesai | nunggu
        var statusWaktu: Long = 0L,
        var jumlahDibuka: Int = 0
    )

    private val akunList = mutableListOf<Akun>()
    private var akunAktif: Akun? = null
    private var webView: WebView? = null
    private var progressBar: ProgressBar? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private enum class Tab { CHAT, AKUN, FILE, PRIVASI, SETELAN }
    private var tabAktif = Tab.AKUN
    private val wadahTab = mutableMapOf<Tab, FrameLayout>()
    private val tombolTab = mutableMapOf<Tab, LinearLayout>()
    private var ipKeluarTerakhir: String? = null
    private val diLayarWeb: Boolean get() = tabAktif == Tab.CHAT
    private var webViewAkunId: String? = null
    private val bgExecutor = Executors.newSingleThreadExecutor()
    private val handlerUtama = Handler(Looper.getMainLooper())
    private var kunciCache: SecretKey? = null
    private val hashCookieTerakhir = mutableMapOf<String, Int>()
    private val statusLoginCache = mutableMapOf<String, Boolean>()
    private var simpanCookieTertunda: Runnable? = null
    // Fitur v1.8: pin, cari, lencana perhatian, mikrofon
    private var pencarianAkun = ""
    private var kolomDaftarAkun: LinearLayout? = null
    private var lencanaTabAkun: TextView? = null
    private val judulTerakhir = mutableMapOf<String, String>()
    private var diForeground = false
    private var permintaanIzinWeb: PermissionRequest? = null
    private var kerangkaLuar: FrameLayout? = null
    // Fitur v1.9: grup, cadangan, tema, urutan, cek update
    private val grupList = mutableListOf<String>()
    private val grupTerlipat = mutableSetOf<String>()
    private var modeUrutan = "pin" // pin | terakhir | nama
    private var modeTema = "gelap" // gelap | terang | ikut
    private var terangAktif = false
    private var kataSandiCadanganTertunda: String? = null
    private var isiCadanganTertunda: String? = null
    private var halamanSementaraUrl: String? = null
    // Fitur v2.0: tidur, status kerja, bahasa, tour
    private var bahasa = "id" // id | en
    // Fitur rilis AkunDeck: statistik lokal, hemat baterai
    private var modeHematBaterai = "otomatis" // otomatis | selalu | mati
    // Perbaikan unduhan: jembatan blob/data + penerima selesai DownloadManager
    private var namaUnduhanTertunda: String? = null
    // Penanda generasi pindah akun: callback lama (pasang cookie, halaman
    // selesai, simpan tertunda) tidak boleh menyentuh akun yang baru.
    private var generasiAkun = 0
    private var generasiMuatHalaman = -1
    private var akunMuatHalamanId: String? = null
    @Volatile private var urlHalamanTerakhir: String? = null
    private var tugasPemantau: Runnable? = null
    private val animatorDenyut = mutableListOf<ObjectAnimator>()
    private var bersihkanRiwayatSetelahBlank = false
    // Kunci unduhan blob: hanya satu yang berjalan (kosong|menunggu|berjalan)
    private var keadaanUnduhanBlob = "kosong"
    private var aliranUnduhan: OutputStream? = null
    private var berkasSementaraUnduhan: File? = null
    private var namaUnduhanBerjalan: String = ""
    private var mimeUnduhanBerjalan: String = ""
    private var bitaUnduhanBerjalan: Long = 0L
    private val penerimaUnduhanSelesai = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (id < 0) return
            val catatan = daftarUnduhan().firstOrNull { it.optLong("id") == id } ?: return
            val nama = catatan.optString("nama", "File")
            try {
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.query(Query().setFilterById(id)).use { kursor ->
                    if (!kursor.moveToFirst()) return
                    val status = kursor.getInt(kursor.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_STATUS))
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        Toast.makeText(this@MainActivity,
                            s("Unduhan selesai: $nama (tab File)",
                                "Download finished: $nama (File tab)"),
                            Toast.LENGTH_LONG).show()
                    } else if (status == DownloadManager.STATUS_FAILED) {
                        val alasan = kursor.getInt(kursor.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_REASON))
                        Toast.makeText(this@MainActivity,
                            s("Unduhan gagal: $nama (kode $alasan). Coba lagi dari halamannya.",
                                "Download failed: $nama (code $alasan). Try again from the page."),
                            Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) { /* umpan balik saja */ }
            if (tabAktif == Tab.FILE) segarkanTabFile()
        }
    }
    private fun s(id: String, en: String): String = if (bahasa == "en") en else id
    private var lapisanTour: FrameLayout? = null

    // ---------- VPN (Cloudflare WARP, otomatis) ----------
    private var backendVpn: GoBackend? = null
    private var vpnStatus = "mati" // kode status, teks via teksStatusVpn()
    private var vpnIpKeluar: String? = null
    private var vpnSibuk = false
    private var vpnDimintaNyala = false
    private var vpnSakelarProgramatik = false
    private val tunnelVpn = object : Tunnel {
        override fun getName(): String = "akundeckvpn"
        override fun onStateChange(state: Tunnel.State) {
            handlerUtama.post {
                when (state) {
                    Tunnel.State.UP -> {
                        vpnStatus = "tersambung"; vpnSibuk = false
                        segarkanKartuVpn(); cekIpKeluar()
                    }
                    Tunnel.State.DOWN -> {
                        if (vpnDimintaNyala) {
                            vpnStatus = "terputus"
                            Toast.makeText(this@MainActivity,
                                s("VPN terputus. Koneksi aplikasi kembali biasa.",
                                    "VPN disconnected. The app is back on your normal connection."),
                                Toast.LENGTH_LONG).show()
                        } else vpnStatus = "mati"
                        vpnIpKeluar = null; vpnSibuk = false
                        segarkanKartuVpn()
                    }
                    Tunnel.State.TOGGLE -> { }
                }
            }
        }
    }

    // Palet avatar per akun (warna beda-beda agar akun mudah dikenali)
    private val palet = intArrayOf(
        0xFF8B7CF6.toInt(), 0xFF2FBFA5.toInt(), 0xFFF2A65A.toInt(),
        0xFF5B9BD5.toInt(), 0xFFE07A9A.toInt(), 0xFF8FC93D.toInt(),
        0xFFC77DBB.toInt(), 0xFF38B6D3.toInt()
    )
    // Pasangan gradasi avatar per akun (awal -> akhir)
    private val paletGradasi = arrayOf(
        intArrayOf(0xFFA78BFA.toInt(), 0xFF6D4BD8.toInt()),
        intArrayOf(0xFF2DD4BF.toInt(), 0xFF0E8C7F.toInt()),
        intArrayOf(0xFFFFC46B.toInt(), 0xFFE07B39.toInt()),
        intArrayOf(0xFF7CC4FF.toInt(), 0xFF3E6FD9.toInt()),
        intArrayOf(0xFFFF9EBB.toInt(), 0xFFD94F7E.toInt()),
        intArrayOf(0xFFB7E26B.toInt(), 0xFF5E9C2E.toInt()),
        intArrayOf(0xFFE39BD8.toInt(), 0xFF9B4D9E.toInt()),
        intArrayOf(0xFF6FE3F7.toInt(), 0xFF1E88B5.toInt())
    )
    // Palet aktif Desain B (Hitam Biru Elegan); diisi terapkanPalet()
    private var warnaBgAtas = 0xFF05070A.toInt()
    private var warnaBgBawah = 0xFF000000.toInt()
    private var warnaKartu = 0xFF111318.toInt()
    private var warnaGarisKartu = 0xFF22262F.toInt()
    private var warnaTeks = 0xFFFFFFFF.toInt()
    private var warnaTeksRedup = 0xFF9AA3B2.toInt()
    private var warnaAksen = 0xFF2E9BFF.toInt()
    private var warnaAksenGelap = 0xFF1E7BFF.toInt()
    private var warnaTeal = 0xFF22B8F0.toInt()
    private var warnaHijau = 0xFF34D399.toInt()
    private var warnaAbuStatus = 0xFF7C8594.toInt()
    private var warnaInput = 0xFF0D0F13.toInt()
    private var warnaBarAtas1 = 0xFF0A0D12.toInt()
    private var warnaBarAtas2 = 0xFF05070A.toInt()
    private var warnaBilahBawah = 0xFF0A0B0E.toInt()
    private var warnaPillAktif = 0xFF0B1E3A.toInt()
    private var warnaPeringatan = 0xFFF59E0B.toInt()
    private var warnaBahaya = 0xFFF28B82.toInt()
    private var warnaProgressBg = 0xFF1C2733.toInt()
    private var warnaRipple = 0x33FFFFFF

    companion object {
        /**
         * SATU-SATUNYA tempat mengaktifkan cek pembaruan GitHub.
         *
         * Repo publik AkunDeck belum dibuat, jadi konstanta ini sengaja
         * kosong dan tombol "Cek pembaruan" menampilkan pesan jujur.
         * Setelah repo dibuat dan rilis pertama diterbitkan, isi dengan
         * format "pemilik/nama-repo" (contoh bentuknya saja:
         * "nama-pengguna/akundeck"), naikkan versionName, lalu build
         * ulang. Logika perbandingan versi (RilisLogika.bandingVersi,
         * teruji di tests/UjiRilis.kt) dan pembukaan halaman rilis di
         * dalam aplikasi sudah siap; tidak ada URL yang dikarang di sini.
         */
        const val REPO_GITHUB = ""
    }

    private fun terapkanPalet() {
        val malamHp = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        terangAktif = when (modeTema) {
            "terang" -> true
            "ikut" -> !malamHp
            else -> false
        }
        if (terangAktif) {
            // Desain B terang: putih kebiruan muda, kartu putih, aksen biru elektrik
            warnaBgAtas = 0xFFF2F6FC.toInt(); warnaBgBawah = 0xFFE7EEF8.toInt()
            warnaKartu = 0xFFFFFFFF.toInt(); warnaGarisKartu = 0xFFD7E2F0.toInt()
            warnaTeks = 0xFF101828.toInt(); warnaTeksRedup = 0xFF667085.toInt()
            warnaAksen = 0xFF1E7BFF.toInt(); warnaAksenGelap = 0xFF1668D9.toInt()
            warnaTeal = 0xFF0EA5D8.toInt(); warnaHijau = 0xFF0E9F6E.toInt()
            warnaAbuStatus = 0xFF98A2B3.toInt(); warnaInput = 0xFFFFFFFF.toInt()
            warnaBarAtas1 = 0xFFEAF2FD.toInt(); warnaBarAtas2 = 0xFFF2F6FC.toInt()
            warnaBilahBawah = 0xFFFFFFFF.toInt(); warnaPillAktif = 0xFFE3EDFD.toInt()
            warnaPeringatan = 0xFFB26A00.toInt(); warnaBahaya = 0xFFC62828.toInt()
            warnaProgressBg = 0xFFD7E2F0.toInt(); warnaRipple = 0x221E7BFF
        } else {
            // Desain B gelap: hitam pekat, kartu abu sangat gelap, biru elektrik
            warnaBgAtas = 0xFF05070A.toInt(); warnaBgBawah = 0xFF000000.toInt()
            warnaKartu = 0xFF111318.toInt(); warnaGarisKartu = 0xFF22262F.toInt()
            warnaTeks = 0xFFFFFFFF.toInt(); warnaTeksRedup = 0xFF9AA3B2.toInt()
            warnaAksen = 0xFF2E9BFF.toInt(); warnaAksenGelap = 0xFF1E7BFF.toInt()
            warnaTeal = 0xFF22B8F0.toInt(); warnaHijau = 0xFF34D399.toInt()
            warnaAbuStatus = 0xFF7C8594.toInt(); warnaInput = 0xFF0D0F13.toInt()
            warnaBarAtas1 = 0xFF0A0D12.toInt(); warnaBarAtas2 = 0xFF05070A.toInt()
            warnaBilahBawah = 0xFF0A0B0E.toInt(); warnaPillAktif = 0xFF0B1E3A.toInt()
            warnaPeringatan = 0xFFF59E0B.toInt(); warnaBahaya = 0xFFF28B82.toInt()
            warnaProgressBg = 0xFF1C2733.toInt(); warnaRipple = 0x332E9BFF
        }
    }

    private fun temaDialog(): Int = resources.getIdentifier(
        if (terangAktif) "DialogTemaTerang" else "DialogTema", "style", packageName)

    /** Terapkan tema pilihan lalu bangun ulang kerangka (WebView tetap hidup). */
    private fun terapkanTemaBaru() {
        terapkanPalet()
        setTheme(resources.getIdentifier(
            if (terangAktif) "AppThemeTerang" else "AppTheme", "style", packageName))
        window.statusBarColor = warnaBgAtas
        window.navigationBarColor = warnaBilahBawah
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (terangAktif)
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        else 0
        val tab = tabAktif
        bangunKerangka()
        pindahTab(tab)
        segarkanLencana()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (modeTema == "ikut") terapkanTemaBaru()
    }

    // Domain yang cookie-nya disimpan per akun
    private val urlCookie = listOf(
        "https://muse.ai", "https://www.muse.ai", "https://api.muse.ai",
        "https://accounts.google.com", "https://www.google.com",
        "https://www.facebook.com", "https://m.facebook.com",
        "https://www.meta.com", "https://auth.meta.com",
        "https://appleid.apple.com"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        muatAkun()
        terapkanPalet()
        setTheme(resources.getIdentifier(
            if (terangAktif) "AppThemeTerang" else "AppTheme", "style", packageName))
        window.statusBarColor = warnaBgAtas
        window.navigationBarColor = warnaBilahBawah
        bangunKerangka()
        // Umpan balik unduhan http/https dari DownloadManager
        try {
            val filterUnduhan = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= 33)
                registerReceiver(penerimaUnduhanSelesai, filterUnduhan, RECEIVER_NOT_EXPORTED)
            else registerReceiver(penerimaUnduhanSelesai, filterUnduhan)
        } catch (e: Exception) { /* unduhan tetap jalan tanpa toast selesai */ }
        segarkanStatusLogin()
        // Buka kembali akun terakhir di tab Chat; kalau belum ada, tab Akun.
        val idTerakhir = getSharedPreferences("akun", MODE_PRIVATE)
            .getString("terakhir", null)
        val terakhir = akunList.firstOrNull { it.id == idTerakhir }
        if (terakhir != null) bukaAkun(terakhir) else pindahTab(Tab.AKUN)
        segarkanLencana()
        mulaiPemantauPerhatian()
        // Tour awal: hanya instalasi baru (belum ada akun & belum pernah tour).
        // Pengguna lama yang sudah punya akun tidak dipaksa melihat tour.
        val prefsTour = getSharedPreferences("akun", MODE_PRIVATE)
        if (!prefsTour.getBoolean("tourSelesai", false)) {
            if (akunList.isNotEmpty()) prefsTour.edit().putBoolean("tourSelesai", true).apply()
            else handlerUtama.post { tampilkanTour() }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun latarBulat(warna: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(warna)
        }

    private fun latarLingkaran(warna: Int): GradientDrawable =
        GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(warna) }

    /** Latar layar: gradasi halus ungu gelap (atas) ke hitam kebiruan (bawah). */
    private fun latarLayar(): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(warnaBgAtas, warnaBgBawah)
        )

    /** Permukaan kartu: sedikit terangkat, garis tepi tipis, sudut membulat. */
    private fun latarKartu(radiusDp: Int = 20): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(warnaKartu)
            setStroke(dp(1), warnaGarisKartu)
        }

    /** Gradasi diagonal dua warna untuk avatar / tombol utama. */
    private fun latarGradasi(warnaAwal: Int, warnaAkhir: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(warnaAwal, warnaAkhir)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun latarAvatarGradasi(indeks: Int): GradientDrawable {
        val pasangan = paletGradasi[indeks % paletGradasi.size]
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR, pasangan
        ).apply { shape = GradientDrawable.OVAL }
    }

    /** Efek tekan (ripple) jelas di atas latar membulat. */
    private fun denganRipple(latar: GradientDrawable, radiusDp: Int): RippleDrawable {
        val masker = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.WHITE)
        }
        return RippleDrawable(
            ColorStateList.valueOf(warnaRipple), latar, masker
        )
    }

    /** Bayangan lembut mengikuti sudut membulat. */
    private fun beriBayangan(v: View, radiusDp: Int, tinggiDp: Int) {
        v.elevation = dp(tinggiDp).toFloat()
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(radiusDp).toFloat())
            }
        }
        v.clipToOutline = false
    }

    private fun teks(isi: String, ukuran: Float, warna: Int, tebal: Boolean = false): TextView =
        TextView(this).apply {
            text = isi; textSize = ukuran; setTextColor(warna)
            if (tebal) setTypeface(typeface, Typeface.BOLD)
        }

    // ---------- Penyimpanan daftar akun ----------
    private fun muatAkun() {
        // Prefs rusak/tipe salah tidak boleh membuat aplikasi crash berulang:
        // pulih ke daftar kosong + setelan aman, entri rusak dilewati.
        akunList.clear(); grupList.clear(); grupTerlipat.clear()
        modeUrutan = "pin"; modeTema = "gelap"; bahasa = "id"
        modeHematBaterai = "otomatis"
        try {
            val prefs = getSharedPreferences("akun", MODE_PRIVATE)
            val arr = try { JSONArray(prefs.getString("daftar", "[]") ?: "[]") }
                catch (e: Exception) { JSONArray() }
            for (i in 0 until arr.length()) {
                try {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val nama = o.optString("nama").trim()
                    if (id.isBlank() || nama.isBlank()) continue
                    if (akunList.any { it.id == id }) continue
                    akunList.add(Akun(
                        id, nama, o.optInt("warna", i),
                        pin = o.optBoolean("pin", false),
                        terakhirDibuka = o.optLong("terakhirDibuka", 0L),
                        adaBaru = o.optBoolean("adaBaru", false),
                        butuhPerhatian = o.optBoolean("butuhPerhatian", false),
                        grup = o.optString("grup", ""),
                        tidur = o.optBoolean("tidur", false),
                        statusKerja = o.optString("statusKerja", "")
                            .takeIf { it in setOf("", "kerja", "selesai", "nunggu") } ?: "",
                        statusWaktu = o.optLong("statusWaktu", 0L),
                        jumlahDibuka = o.optInt("jumlahDibuka", 0).coerceAtLeast(0)
                    ))
                } catch (e: Exception) { /* lewati entri rusak */ }
            }
            val arrGrup = try { JSONArray(prefs.getString("grup", "[]")) }
                catch (e: Exception) { JSONArray() }
            for (i in 0 until arrGrup.length()) {
                val nama = arrGrup.optString(i).trim()
                if (nama.isNotBlank() && nama !in grupList) grupList.add(nama)
            }
            for (a in akunList)
                if (a.grup.isNotBlank() && a.grup !in grupList) grupList.add(a.grup)
            val arrLipat = try { JSONArray(prefs.getString("grupTerlipat", "[]")) }
                catch (e: Exception) { JSONArray() }
            for (i in 0 until arrLipat.length()) grupTerlipat.add(arrLipat.optString(i))
            modeUrutan = (prefs.getString("urutan", "pin") ?: "pin")
                .takeIf { it in setOf("pin", "terakhir", "nama", "sering") } ?: "pin"
            modeTema = (prefs.getString("tema", "gelap") ?: "gelap")
                .takeIf { it in setOf("gelap", "terang", "ikut") } ?: "gelap"
            bahasa = (prefs.getString("bahasa", "id") ?: "id")
                .takeIf { it in setOf("id", "en") } ?: "id"
            modeHematBaterai = (prefs.getString("hematBaterai", "otomatis") ?: "otomatis")
                .takeIf { it in setOf("otomatis", "selalu", "mati") } ?: "otomatis"
        } catch (e: Exception) {
            // Keadaan aman: daftar kosong, setelan bawaan (sudah diset di atas
            // bila kegagalan terjadi sebelum nilai terbaca).
            akunList.clear()
        }
    }

    private fun simpanGrup() {
        getSharedPreferences("akun", MODE_PRIVATE).edit()
            .putString("grup", JSONArray(grupList).toString())
            .putString("grupTerlipat", JSONArray(grupTerlipat.toList()).toString())
            .apply()
    }

    private fun simpanDaftarAkun() {
        val arr = JSONArray()
        for (a in akunList) arr.put(JSONObject().put("id", a.id).put("nama", a.nama)
            .put("warna", a.warna).put("pin", a.pin)
            .put("terakhirDibuka", a.terakhirDibuka)
            .put("adaBaru", a.adaBaru).put("butuhPerhatian", a.butuhPerhatian)
            .put("grup", a.grup).put("tidur", a.tidur)
            .put("statusKerja", a.statusKerja).put("statusWaktu", a.statusWaktu)
            .put("jumlahDibuka", a.jumlahDibuka))
        getSharedPreferences("akun", MODE_PRIVATE).edit().putString("daftar", arr.toString()).apply()
    }

    /**
     * Urutan akun sesuai pilihan: pin selalu di atas (di dalam grupnya),
     * lalu mode terpilih — urutan semula / terakhir dibuka / nama A–Z.
     */
    private fun urutanAkun(daftar: List<Akun> = akunList): List<Akun> =
        daftar.withIndex().sortedWith(
            compareBy<IndexedValue<Akun>>({ if (it.value.pin) 0 else 1 })
                .thenComparator { a, b ->
                    when (modeUrutan) {
                        "terakhir" -> b.value.terakhirDibuka
                            .compareTo(a.value.terakhirDibuka)
                        "nama" -> a.value.nama.lowercase()
                            .compareTo(b.value.nama.lowercase())
                        "sering" -> b.value.jumlahDibuka
                            .compareTo(a.value.jumlahDibuka)
                        else -> 0
                    }
                }
                .thenBy { it.index }
        ).map { it.value }

    private fun labelUrutan(): String = when (modeUrutan) {
        "terakhir" -> s("Terakhir dibuka", "Last opened")
        "nama" -> s("Nama A–Z", "Name A–Z")
        "sering" -> s("Paling sering dibuka", "Most opened")
        else -> s("Pin dulu", "Pinned first")
    }

    private fun teksTerakhirDibuka(waktu: Long): String {
        if (waktu <= 0L) return s("belum pernah dibuka", "never opened")
        val selisih = System.currentTimeMillis() - waktu
        return when {
            selisih < 60_000 -> s("baru saja dibuka", "just opened")
            selisih < 3_600_000 -> s("dibuka ${selisih / 60_000} mnt lalu",
                "opened ${selisih / 60_000} min ago")
            selisih < 86_400_000 -> s("dibuka ${selisih / 3_600_000} jam lalu",
                "opened ${selisih / 3_600_000} h ago")
            else -> s("dibuka ", "opened ") + SimpleDateFormat("d MMM, HH:mm",
                if (bahasa == "en") Locale.US else Locale("id", "ID")).format(Date(waktu))
        }
    }

    /** Statistik pemakaian lokal, ringkas untuk kartu akun. */
    private fun teksStatistikAkun(akun: Akun): String {
        val terakhir = teksTerakhirDibuka(akun.terakhirDibuka)
        if (akun.jumlahDibuka <= 0) return terakhir
        return terakhir + s("  •  dibuka ${akun.jumlahDibuka}x",
            "  •  opened ${akun.jumlahDibuka}x")
    }

    // ---------- Mode hemat baterai ----------
    // Aktif bila sakelar "Selalu hemat", atau mode Otomatis dan (mode
    // hemat baterai sistem menyala / baterai <=20% dan tidak mengisi).
    // Saat aktif: pemantauan status 15 -> 60 detik, denyut titik mati.
    private fun bateraiRendah(): Boolean = try {
        val status = registerReceiver(null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val skala = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val isi = status?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val mengisi = isi == BatteryManager.BATTERY_STATUS_CHARGING ||
            isi == BatteryManager.BATTERY_STATUS_FULL
        level >= 0 && skala > 0 && level * 100 / skala <= 20 && !mengisi
    } catch (e: Exception) { false }

    private fun hematBateraiAktif(): Boolean = when (modeHematBaterai) {
        "selalu" -> true
        "mati" -> false
        else -> try {
            (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .isPowerSaveMode || bateraiRendah()
        } catch (e: Exception) { bateraiRendah() }
    }

    private fun labelHematBaterai(): String {
        val mode = when (modeHematBaterai) {
            "selalu" -> s("Selalu hemat", "Always save")
            "mati" -> s("Mati", "Off")
            else -> s("Otomatis", "Automatic")
        }
        return if (hematBateraiAktif())
            mode + s("  •  sedang hemat", "  •  saving now") else mode
    }

    private fun dialogPilihHematBaterai() {
        val opsi = listOf(
            "otomatis" to s("Otomatis (baterai ≤20% / hemat sistem)",
                "Automatic (battery ≤20% / system saver)"),
            "selalu" to s("Selalu hemat", "Always save"),
            "mati" to s("Mati", "Off"))
        val terpilih = opsi.indexOfFirst { it.first == modeHematBaterai }
            .coerceAtLeast(0)
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Mode hemat baterai", "Battery saver"))
            .setMessage(s("Saat hemat aktif, pemantauan status akun dicek " +
                "tiap 60 detik (biasanya 15) dan animasi titik status mati.",
                "While saving is active, account status is checked every " +
                "60 seconds (usually 15) and the status dot animation is off."))
            .setSingleChoiceItems(opsi.map { it.second }.toTypedArray(), terpilih) { d, i ->
                modeHematBaterai = opsi[i].first
                getSharedPreferences("akun", MODE_PRIVATE).edit()
                    .putString("hematBaterai", modeHematBaterai).apply()
                d.dismiss()
                segarkanTabSetelan()
                if (tabAktif == Tab.AKUN) segarkanDaftarKartu()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    // ---------- Brankas cookie terenkripsi ----------
    private fun kunciBrankas(): SecretKey {
        kunciCache?.let { return it }
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry("brankas_cookie", null) as? KeyStore.SecretKeyEntry)?.let {
            kunciCache = it.secretKey; return it.secretKey
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                "brankas_cookie",
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return gen.generateKey().also { kunciCache = it }
    }

    private fun fileCookie(akun: Akun) = File(filesDir, "cookie_${akun.id}.bin")

    /**
     * Ambil snapshot cookie SEKARANG di main thread (agar tidak balapan dengan
     * pembersihan cookie saat pindah akun), lalu enkripsi + tulis di background.
     * Pengaman: snapshot tanpa sesi muse.ai tidak pernah menimpa sesi lama
     * yang masih bagus (lihat BrankasLogika.gabungSnapshot) — ini yang dulu
     * membuat ploy ter-logout setiap aplikasi di-update.
     */
    private fun simpanCookieAkun(akun: Akun, paksa: Boolean = false) {
        if (paksa) {
            simpanCookieTertunda?.let { handlerUtama.removeCallbacks(it) }
            simpanCookieTertunda = null
            snapshotDanSimpanCookie(akun)
            return
        }
        simpanCookieTertunda?.let { handlerUtama.removeCallbacks(it) }
        val generasi = generasiAkun
        val tugas = Runnable {
            // Sudah pindah akun: snapshot sekarang milik akun lain, jangan
            // disimpan atas nama akun lama (cookie akun lama sudah disimpan
            // paksa saat pindah di bukaAkun).
            if (generasi == generasiAkun && akunAktif?.id == akun.id)
                snapshotDanSimpanCookie(akun)
        }
        simpanCookieTertunda = tugas
        handlerUtama.postDelayed(tugas, 600)
    }

    private fun snapshotDanSimpanCookie(akun: Akun) {
        try {
            val cm = CookieManager.getInstance()
            cm.flush()
            val snapshot = LinkedHashMap<String, String>()
            for (url in urlCookie) {
                val c = cm.getCookie(url)
                if (!c.isNullOrBlank()) snapshot[url] = c
            }
            val hash = snapshot.toString().hashCode()
            if (hashCookieTerakhir[akun.id] == hash) return
            hashCookieTerakhir[akun.id] = hash
            bgExecutor.execute {
                try {
                    val lama = bacaCookieAkun(akun) ?: emptyMap()
                    val gabung = BrankasLogika.gabungSnapshot(lama, snapshot)
                    if (gabung.isEmpty()) return@execute
                    statusLoginCache[akun.id] = BrankasLogika.punyaSesiMuse(gabung)
                    if (gabung == lama) return@execute // snapshot ditolak / tidak berubah
                    tulisCookieTerenkripsi(akun, BrankasLogika.serialisasiV2(gabung))
                } catch (e: Exception) { /* file lama dipertahankan apa adanya */ }
            }
        } catch (e: Exception) { /* abaikan */ }
    }

    /** Tulis atomik: file sementara lalu rename; salinan .bak dari versi bagus sebelumnya. */
    private fun tulisCookieTerenkripsi(akun: Akun, teksPolos: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kunciBrankas())
        val gabung = cipher.iv + cipher.doFinal(teksPolos.toByteArray(Charsets.UTF_8))
        val tujuan = fileCookie(akun)
        val sementara = File(filesDir, "cookie_${akun.id}.tmp")
        sementara.writeText(Base64.encodeToString(gabung, Base64.NO_WRAP))
        if (tujuan.exists()) {
            try { tujuan.copyTo(File(filesDir, "cookie_${akun.id}.bak"), overwrite = true) }
            catch (e: Exception) { /* .bak hanya cadangan */ }
        }
        if (!sementara.renameTo(tujuan)) {
            sementara.copyTo(tujuan, overwrite = true)
            sementara.delete()
        }
    }

    /**
     * Baca cookie akun. Format lama (JSON polos versi 1.0-1.2) tetap dibaca
     * sebagai migrasi; format baru MMK2. Kegagalan dekripsi TIDAK menghapus
     * file — coba cadangan .bak, dan file asli dipertahankan untuk pemulihan.
     */
    private fun bacaCookieAkun(akun: Akun): Map<String, String>? {
        bacaFileCookie(fileCookie(akun))?.let { return it }
        return bacaFileCookie(File(filesDir, "cookie_${akun.id}.bak"))
    }

    private fun bacaFileCookie(f: File): Map<String, String>? {
        return try {
            if (!f.exists() || f.length() == 0L) return null
            val gabung = Base64.decode(f.readText().trim(), Base64.NO_WRAP)
            if (gabung.size <= 12) return null
            val iv = gabung.copyOfRange(0, 12)
            val data = gabung.copyOfRange(12, gabung.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, kunciBrankas(), GCMParameterSpec(128, iv))
            val teks = String(cipher.doFinal(data), Charsets.UTF_8)
            BrankasLogika.bacaV2(teks)?.let { return it }
            // Migrasi format lama: JSON {url: "cookie; ..."}
            val obj = JSONObject(teks)
            val hasil = LinkedHashMap<String, String>()
            val kunci = obj.keys()
            while (kunci.hasNext()) {
                val url = kunci.next()
                val isi = obj.optString(url)
                if (isi.isNotBlank()) hasil[url] = isi
            }
            hasil
        } catch (e: Exception) { null }
    }

    private fun sudahLogin(akun: Akun): Boolean = statusLoginCache[akun.id] ?: false

    /** Hitung status login semua akun di background, lalu segarkan daftar sekali. */
    private fun segarkanStatusLogin() {
        val belum = akunList.filter { it.id !in statusLoginCache }
        if (belum.isEmpty()) return
        bgExecutor.execute {
            for (akun in belum) {
                val obj = bacaCookieAkun(akun)
                statusLoginCache[akun.id] =
                    obj != null && BrankasLogika.punyaSesiMuse(obj)
            }
            handlerUtama.post { if (tabAktif == Tab.AKUN) segarkanTabAkun() }
        }
    }

    /** Pasang cookie akun tujuan setelah membersihkan cookie yang sedang aktif. */
    private fun pasangCookieAkun(akun: Akun, generasi: Int, selesai: () -> Unit) {
        bgExecutor.execute {
            val cookie = bacaCookieAkun(akun)
            handlerUtama.post {
                // Pindah akun cepat: callback generasi lama tidak boleh
                // menghapus/memasang cookie akun yang sekarang aktif.
                if (generasi != generasiAkun || akunAktif?.id != akun.id)
                    return@post
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.removeAllCookies {
                    if (generasi != generasiAkun || akunAktif?.id != akun.id)
                        return@removeAllCookies
                    if (cookie != null) {
                        for ((url, header) in cookie) {
                            for (pasangan in BrankasLogika.pasanganCookie(header)) {
                                // Max-Age panjang: cookie jadi persisten, tidak
                                // hilang saat proses aplikasi mati (mis. update).
                                cm.setCookie(url, "$pasangan; Path=/; Secure; Max-Age=31536000")
                                // Cookie muse.ai juga dipasang sebagai domain
                                // .muse.ai agar terkirim ke semua subdomain.
                                if (url.contains("muse.ai")) {
                                    cm.setCookie(
                                        "https://muse.ai",
                                        "$pasangan; Path=/; Secure; Max-Age=31536000; Domain=.muse.ai"
                                    )
                                }
                            }
                        }
                    }
                    cm.flush()
                    selesai()
                }
            }
        }
    }

    /** Hentikan semua animator denyut titik status (kartu dibangun ulang). */
    private fun hentikanAnimatorDenyut() {
        for (a in animatorDenyut) try { a.cancel() } catch (e: Exception) { }
        animatorDenyut.clear()
    }

    // ---------- Tab Akun: daftar akun ----------
    private fun segarkanTabAkun() {
        val wadah = wadahTab[Tab.AKUN] ?: return
        hentikanAnimatorDenyut()
        wadah.removeAllViews()
        wadah.addView(bangunIsiTabAkun(), FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun bangunIsiTabAkun(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = latarLayar()
            setPadding(dp(16), dp(20), dp(16), dp(14))
        }
        // Header: logo kecil + nama aplikasi + subjudul
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = android.widget.ImageView(this).apply {
            setImageResource(resources.getIdentifier("ic_launcher_foreground", "drawable", packageName))
            background = latarGradasi(warnaAksen, warnaTeal, 13)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            contentDescription = s("Logo AkunDeck", "AkunDeck logo")
        }
        beriBayangan(logo, 13, 3)
        header.addView(logo, LinearLayout.LayoutParams(dp(44), dp(44)))
        val judulKolom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        judulKolom.addView(teks("AkunDeck", 21f, warnaTeks, tebal = true))
        val sub = when {
            akunList.isEmpty() -> s("Semua akun Muse-mu, satu aplikasi", "All your Muse accounts, one app")
            akunList.size == 1 -> s("1 akun tersimpan", "1 account saved")
            else -> s("${akunList.size} akun tersimpan", "${akunList.size} accounts saved")
        }
        judulKolom.addView(teks(sub, 13.5f, warnaTeksRedup).apply {
            setPadding(0, dp(1), 0, 0)
        })
        header.addView(judulKolom, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(header)
        // Garis aksen tipis di bawah header
        root.addView(View(this).apply {
            background = latarGradasi(warnaAksen, warnaTeal, 2)
        }, LinearLayout.LayoutParams(dp(52), dp(3)).apply {
            topMargin = dp(12); bottomMargin = dp(14)
        })

        if (akunList.isNotEmpty()) {
            val cari = inputDialog().apply {
                hint = s("🔍  Cari akun…", "🔍  Search accounts…")
                setText(pencarianAkun)
                setSelection(text.length)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
                    override fun onTextChanged(c: CharSequence?, a: Int, b: Int, d: Int) {}
                    override fun afterTextChanged(e: Editable?) {
                        pencarianAkun = e?.toString() ?: ""
                        segarkanDaftarKartu()
                    }
                })
            }
            root.addView(cari, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
            val barisUrut = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            barisUrut.addView(teks(s("Urutkan:", "Sort:"), 13f, warnaTeksRedup))
            barisUrut.addView(teks("  ${labelUrutan()}  ▾", 13.5f, warnaAksen, tebal = true).apply {
                background = denganRipple(latarKartu(12), 12)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                isClickable = true; isFocusable = true
                contentDescription = s("Pilih urutan akun", "Choose account order")
                setOnClickListener { dialogPilihUrutan() }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(8) })
            root.addView(barisUrut, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
            if (akunList.any { !it.tidur && it.id != akunAktif?.id }) {
                root.addView(teks(s("💤  Tidurkan semua yang idle",
                    "💤  Sleep all idle accounts"), 13.5f, warnaAksen, tebal = true).apply {
                    background = denganRipple(latarKartu(12), 12)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    gravity = Gravity.CENTER
                    isClickable = true; isFocusable = true
                    setOnClickListener { tidurkanSemuaIdle() }
                }, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) })
            }
        }
        if (akunList.isEmpty()) {
            val kosong = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(12), dp(24), dp(12), dp(8))
            }
            val lingkaran = teks("👋", 34f, warnaTeks).apply {
                gravity = Gravity.CENTER
                background = latarAvatarGradasi(0)
            }
            beriBayangan(lingkaran, 36, 4)
            kosong.addView(lingkaran, LinearLayout.LayoutParams(dp(72), dp(72)))
            kosong.addView(teks(s("Halo! Belum ada akun nih.", "Hi! No accounts yet."), 17f, warnaTeks, tebal = true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(6))
            })
            kosong.addView(teks(
                s("Tambahkan akun Muse pertamamu,\nlalu login sekali saja di dalamnya.",
                    "Add your first Muse account,\nthen sign in once inside it."),
                14f, warnaTeksRedup).apply {
                gravity = Gravity.CENTER; setLineSpacing(0f, 1.25f)
            })
            root.addView(kosong, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        } else {
            val scroll = ScrollView(this).apply { isFillViewport = true }
            val kolom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            kolomDaftarAkun = kolom
            scroll.addView(kolom)
            segarkanDaftarKartu()
            root.addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }

        val tombolTambah = teks(s("+  Tambah Akun", "+  Add Account"), 16f, Color.WHITE, tebal = true).apply {
            gravity = Gravity.CENTER
            background = denganRipple(latarGradasi(warnaAksen, warnaAksenGelap, 24), 24)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            minHeight = dp(48)
            isClickable = true
            isFocusable = true
            setOnClickListener { dialogTambahAkun() }
        }
        beriBayangan(tombolTambah, 24, 5)
        root.addView(tombolTambah, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        return root
    }

    /** Isi ulang daftar kartu sesuai pencarian + urutan pin, tanpa membangun
     *  ulang seluruh tab (fokus kolom pencarian tidak hilang). */
    private fun segarkanDaftarKartu() {
        val kolom = kolomDaftarAkun ?: return
        hentikanAnimatorDenyut()
        kolom.removeAllViews()
        val kata = pencarianAkun.trim().lowercase()
        fun cocok(a: Akun) = kata.isEmpty() || a.nama.lowercase().contains(kata)
        if (akunList.none { cocok(it) }) {
            kolom.addView(teks(
                s("Tidak ada akun bernama \"${pencarianAkun.trim()}\"",
                    "No account named \"${pencarianAkun.trim()}\""),
                14f, warnaTeksRedup).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(24), dp(12), dp(12))
            })
            return
        }
        if (grupList.isEmpty()) {
            // Belum ada grup: tampilan lama tetap bersih, tanpa judul bagian
            for (akun in urutanAkun(akunList.filter { cocok(it) }))
                kolom.addView(kartuAkun(akun))
            return
        }
        for (grup in grupList) {
            val isi = urutanAkun(akunList.filter { it.grup == grup && cocok(it) })
            if (kata.isNotEmpty() && isi.isEmpty()) continue
            kolom.addView(kepalaGrup(grup, isi.size))
            if (grup !in grupTerlipat || kata.isNotEmpty())
                for (akun in isi) kolom.addView(kartuAkun(akun))
        }
        val tanpaGrup = urutanAkun(akunList.filter { it.grup.isBlank() && cocok(it) })
        if (tanpaGrup.isNotEmpty()) {
            kolom.addView(kepalaGrup(s("Lainnya", "Others"), tanpaGrup.size, bisaKelola = false))
            if (s("Lainnya", "Others") !in grupTerlipat || kata.isNotEmpty())
                for (akun in tanpaGrup) kolom.addView(kartuAkun(akun))
        }
    }

    /** Judul bagian grup: ketuk untuk lipat/buka, ⋮ untuk ganti nama/hapus. */
    private fun kepalaGrup(nama: String, jumlah: Int, bisaKelola: Boolean = true): View {
        val terlipat = nama in grupTerlipat && pencarianAkun.isBlank()
        val baris = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(10), dp(0), dp(6))
            isClickable = true; isFocusable = true
            contentDescription = s("Grup $nama, $jumlah akun", "Group $nama, $jumlah accounts")
            setOnClickListener {
                if (nama in grupTerlipat) grupTerlipat.remove(nama)
                else grupTerlipat.add(nama)
                simpanGrup()
                segarkanDaftarKartu()
            }
            if (bisaKelola) setOnLongClickListener { menuGrup(nama); true }
        }
        baris.addView(teks(if (terlipat) "▸" else "▾", 15f, warnaAksen, tebal = true).apply {
            setPadding(0, 0, dp(7), 0)
        })
        baris.addView(teks(nama, 14.5f, warnaTeks, tebal = true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        baris.addView(teks(s("$jumlah akun", "$jumlah accounts"), 12f, warnaTeksRedup))
        if (bisaKelola) baris.addView(teks("⋮", 19f, warnaTeksRedup).apply {
            gravity = Gravity.CENTER
            minWidth = dp(40); minHeight = dp(40)
            isClickable = true; isFocusable = true
            contentDescription = s("Menu grup $nama", "Group $nama menu")
            setOnClickListener { menuGrup(nama) }
        })
        return baris
    }

    private fun menuGrup(nama: String) {
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Grup \"$nama\"", "Group \"$nama\""))
            .setItems(arrayOf(s("Ganti nama grup", "Rename group"), s("Hapus grup", "Delete group"))) { _, i ->
                if (i == 0) dialogGantiNamaGrup(nama) else dialogHapusGrup(nama)
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun dialogGantiNamaGrup(lama: String) {
        val input = inputDialog().apply {
            setText(lama); setSelection(text.length)
        }
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Ganti nama grup", "Rename group"))
            .setView(bungkusInput(input))
            .setPositiveButton(s("Simpan", "Save")) { _, _ ->
                val baru = input.text.toString().trim()
                if (baru.isNotBlank() && baru != lama) {
                    val idx = grupList.indexOf(lama)
                    if (baru in grupList) grupList.remove(lama)
                    else if (idx >= 0) grupList[idx] = baru
                    for (a in akunList) if (a.grup == lama) a.grup = baru
                    if (grupTerlipat.remove(lama)) grupTerlipat.add(baru)
                    simpanGrup(); simpanDaftarAkun()
                }
                segarkanDaftarKartu()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun dialogHapusGrup(nama: String) {
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Hapus grup \"$nama\"?" , "Delete group \"$nama\"?"))
            .setMessage(s("Akun di dalamnya tidak terhapus, hanya jadi tanpa grup.",
                "Accounts inside are not deleted, they just become ungrouped."))
            .setPositiveButton(s("Hapus grup", "Delete group")) { _, _ ->
                grupList.remove(nama)
                grupTerlipat.remove(nama)
                for (a in akunList) if (a.grup == nama) a.grup = ""
                simpanGrup(); simpanDaftarAkun()
                segarkanDaftarKartu()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun dialogPindahGrup(akun: Akun) {
        val pilihan = mutableListOf<String>()
        pilihan.add((if (akun.grup.isBlank()) "✓  " else "") + s("Tanpa grup", "No group"))
        for (g in grupList) pilihan.add((if (akun.grup == g) "✓  " else "") + g)
        pilihan.add(s("+  Buat grup baru…", "+  Create new group…"))
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Pindah \"${akun.nama}\" ke grup", "Move \"${akun.nama}\" to group"))
            .setItems(pilihan.toTypedArray()) { _, i ->
                when {
                    i == 0 -> { akun.grup = ""; simpanDaftarAkun(); segarkanDaftarKartu() }
                    i == pilihan.size - 1 -> dialogBuatGrup(akun)
                    else -> {
                        akun.grup = grupList[i - 1]
                        simpanDaftarAkun(); segarkanDaftarKartu()
                    }
                }
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun dialogBuatGrup(akun: Akun) {
        val input = inputDialog().apply { hint = s("Contoh: Kerja, Pribadi, Cadangan", "Example: Work, Personal, Backup") }
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Buat grup baru", "Create new group"))
            .setView(bungkusInput(input))
            .setPositiveButton(s("Buat", "Create")) { _, _ ->
                val nama = input.text.toString().trim()
                if (nama.isNotBlank()) {
                    if (nama !in grupList) grupList.add(nama)
                    akun.grup = nama
                    simpanGrup(); simpanDaftarAkun()
                    segarkanDaftarKartu()
                }
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun dialogPilihUrutan() {
        val opsi = listOf("pin" to s("Pin dulu", "Pinned first"),
            "terakhir" to s("Terakhir dibuka", "Last opened"),
            "nama" to s("Nama A–Z", "Name A–Z"),
            "sering" to s("Paling sering dibuka", "Most opened"))
        val terpilih = opsi.indexOfFirst { it.first == modeUrutan }.coerceAtLeast(0)
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Urutkan akun", "Sort accounts"))
            .setSingleChoiceItems(opsi.map { it.second }.toTypedArray(), terpilih) { d, i ->
                modeUrutan = opsi[i].first
                getSharedPreferences("akun", MODE_PRIVATE).edit()
                    .putString("urutan", modeUrutan).apply()
                d.dismiss()
                segarkanTabAkun()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun kartuAkun(akun: Akun): View {
        val baris = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = denganRipple(latarKartu(16), 16)
            setPadding(dp(13), dp(10), dp(4), dp(10))
            minimumHeight = dp(64)
            isClickable = true
            isFocusable = true
            if (akun.tidur) alpha = 0.55f
            setOnClickListener { bukaAkun(akun) }
        }
        beriBayangan(baris, 16, 2)
        val avatar = teks(
            akun.nama.trim().firstOrNull()?.uppercase() ?: "?",
            18f, Color.WHITE, tebal = true).apply {
            gravity = Gravity.CENTER
            background = latarAvatarGradasi(akun.warna)
        }
        baris.addView(avatar, LinearLayout.LayoutParams(dp(44), dp(44)))

        val tengah = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(4), 0)
        }
        val namaBaris = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (akun.pin) namaBaris.addView(teks("📌", 12f, warnaTeks).apply {
            setPadding(0, 0, dp(5), 0)
        })
        namaBaris.addView(teks(akun.nama, 16f, warnaTeks, tebal = true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (akun.tidur) {
            namaBaris.addView(teks(s("💤 Tidur", "💤 Sleeping"), 11f, Color.WHITE, tebal = true).apply {
                gravity = Gravity.CENTER
                background = latarBulat(warnaAbuStatus, 9)
                setPadding(dp(8), dp(2), dp(8), dp(3))
            })
        } else if (akun.id == akunAktif?.id) {
            namaBaris.addView(teks(s("Aktif", "Active"), 11f, Color.WHITE, tebal = true).apply {
                gravity = Gravity.CENTER
                background = latarGradasi(warnaAksenGelap, warnaTeal, 9)
                setPadding(dp(8), dp(2), dp(8), dp(3))
            })
        }
        tengah.addView(namaBaris)
        val login = sudahLogin(akun)
        // Titik status: hijau berdenyut = lagi kerja, oranye = nunggu kamu,
        // biru = selesai/ada yang baru, abu = tidur/belum login.
        val (warnaTitik, teksStatus) = when {
            akun.tidur -> warnaAbuStatus to s("Tidur — login tetap tersimpan",
                "Sleeping — login stays saved")
            !login -> warnaAbuStatus to s("Belum login", "Not signed in")
            akun.statusKerja == "nunggu" || akun.butuhPerhatian ->
                0xFFF59E0B.toInt() to s("Nunggu kamu — perlu persetujuan",
                    "Waiting for you — approval needed")
            akun.statusKerja == "kerja" -> warnaHijau to
                s("Lagi kerja…", "Working…")
            akun.statusKerja == "selesai" || akun.adaBaru ->
                0xFF38BDF8.toInt() to s("Selesai — ada yang baru", "Done — something new")
            else -> warnaHijau to s("Sudah login", "Signed in")
        }
        val statusBaris = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, 0)
        }
        val titik = View(this).apply { background = latarLingkaran(warnaTitik) }
        statusBaris.addView(titik,
            LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(6) })
        if (!akun.tidur && akun.statusKerja == "kerja" && !hematBateraiAktif()) {
            val denyut = ObjectAnimator.ofFloat(titik, "alpha", 1f, 0.25f).apply {
                duration = 700
                repeatMode = android.animation.ValueAnimator.REVERSE
                repeatCount = android.animation.ValueAnimator.INFINITE
                start()
            }
            animatorDenyut.add(denyut)
        }
        statusBaris.addView(teks(teksStatus, 12.5f, warnaTitik,
            tebal = akun.statusKerja.isNotBlank() && !akun.tidur))
        tengah.addView(statusBaris)
        tengah.addView(teks(teksStatistikAkun(akun),
            11.5f, warnaAbuStatus).apply { setPadding(0, dp(1), 0, 0) })
        baris.addView(tengah, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        baris.addView(Switch(this).apply {
            isChecked = !akun.tidur
            scaleX = 0.8f; scaleY = 0.8f
            contentDescription = if (akun.tidur)
                s("Bangunkan akun ${akun.nama}", "Wake account ${akun.nama}")
            else s("Tidurkan akun ${akun.nama}", "Sleep account ${akun.nama}")
            setOnCheckedChangeListener { _, bangun ->
                if (bangun) bangunkanAkun(akun) else tidurkanAkun(akun)
            }
        })
        baris.addView(teks("›", 22f, warnaTeksRedup).apply {
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(2), dp(3))
        })
        val menu = teks("⋮", 21f, warnaTeksRedup).apply {
            gravity = Gravity.CENTER
            minWidth = dp(44); minHeight = dp(44)
            isClickable = true
            isFocusable = true
            contentDescription = s("Menu akun ${akun.nama}", "Account ${akun.nama} menu")
            background = denganRipple(
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0x00000000) }, 22)
            setOnClickListener { v ->
                val pop = PopupMenu(this@MainActivity, v)
                pop.menu.add(0, 1, 0, if (akun.pin) s("Lepas pin", "Unpin")
                    else s("Pin di atas", "Pin to top"))
                pop.menu.add(0, 2, 0, if (akun.tidur)
                    s("Bangunkan akun", "Wake account")
                    else s("Tidurkan akun", "Sleep account"))
                pop.menu.add(0, 3, 0, s("Pindah ke grup…", "Move to group…"))
                pop.menu.add(0, 4, 0, s("Ganti nama", "Rename"))
                pop.menu.add(0, 5, 0, s("Hapus akun", "Delete account"))
                pop.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        1 -> {
                            akun.pin = !akun.pin
                            simpanDaftarAkun()
                            segarkanDaftarKartu()
                        }
                        2 -> if (akun.tidur) bangunkanAkun(akun)
                            else tidurkanAkun(akun)
                        3 -> dialogPindahGrup(akun)
                        4 -> dialogGantiNama(akun)
                        5 -> dialogHapusAkun(akun)
                    }
                    true
                }
                pop.show()
            }
        }
        baris.addView(menu)
        return FrameLayout(this).apply {
            setPadding(dp(2), dp(2), dp(2), dp(8))
            addView(baris)
        }
    }

    /**
     * Tidurkan akun: login/cookie tetap tersimpan, akun tidak dipantau dan
     * halamannya tidak dimuat (WebView tunggal — akun tidur tidak memakai
     * halaman hidup). Menidurkan akun aktif mengosongkan WebView ke halaman
     * kosong ringan. Ketuk kartu akun tidur = bangun + masuk.
     */
    /**
     * Kosongkan WebView ke about:blank DAN bersihkan riwayatnya, agar
     * tombol Back tidak membuka lagi halaman akun yang tidur/dihapus.
     * clearHistory diulang saat about:blank selesai dimuat.
     */
    private fun kosongkanWebView() {
        generasiAkun++
        generasiMuatHalaman = -1
        akunMuatHalamanId = null
        urlHalamanTerakhir = "about:blank"
        bersihkanRiwayatSetelahBlank = true
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
        }
    }

    private fun tidurkanAkun(akun: Akun) {
        akun.tidur = true
        akun.adaBaru = false
        akun.butuhPerhatian = false
        if (akun.statusKerja != "kerja") akun.statusKerja = ""
        simpanDaftarAkun()
        segarkanLencana()
        if (akunAktif?.id == akun.id) {
            simpanCookieAkun(akun, paksa = true)
            akunAktif = null
            webViewAkunId = null
            getSharedPreferences("akun", MODE_PRIVATE).edit().remove("terakhir").apply()
            kosongkanWebView()
            webView?.onPause()
            segarkanTabChat()
        }
        if (tabAktif == Tab.AKUN) segarkanTabAkun()
        Toast.makeText(this, s("Akun \"${akun.nama}\" ditidurkan",
            "Account \"${akun.nama}\" is sleeping"), Toast.LENGTH_SHORT).show()
    }

    private fun bangunkanAkun(akun: Akun) {
        akun.tidur = false
        simpanDaftarAkun()
        if (tabAktif == Tab.AKUN) segarkanTabAkun()
    }

    private fun tidurkanSemuaIdle() {
        var jumlah = 0
        for (a in akunList) if (!a.tidur && a.id != akunAktif?.id) {
            a.tidur = true; a.adaBaru = false; a.butuhPerhatian = false
            if (a.statusKerja != "kerja") a.statusKerja = ""
            jumlah++
        }
        simpanDaftarAkun()
        segarkanLencana()
        segarkanTabAkun()
        Toast.makeText(this, s("$jumlah akun idle ditidurkan",
            "$jumlah idle accounts put to sleep"), Toast.LENGTH_SHORT).show()
    }

    /** Kotak isian dialog mengikuti tema gelap aplikasi. */
    private fun inputDialog(): EditText = EditText(this).apply {
        textSize = 15f
        setTextColor(warnaTeks)
        setHintTextColor(warnaTeksRedup)
        isSingleLine = true
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(11).toFloat()
            setColor(warnaInput)
            setStroke(dp(1), warnaGarisKartu)
        }
        setPadding(dp(13), dp(10), dp(13), dp(10))
    }

    private fun bungkusInput(input: EditText): FrameLayout =
        FrameLayout(this).apply {
            setPadding(dp(16), dp(6), dp(16), dp(2))
            addView(input, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }


    // ---------- VPN Cloudflare WARP ----------
    // VPN sudah tersedia di dalam aplikasi: pertama kali dinyalakan, aplikasi
    // mendaftarkan akun WARP gratis sendiri (kunci privat dibuat di HP dan
    // tidak pernah dikirim keluar; hanya kunci publik yang dikirim ke API
    // registrasi Cloudflare). Konfigurasi disimpan terenkripsi seperti cookie.
    // Hanya trafik aplikasi ini yang masuk tunnel. Negara/IP keluar mengikuti
    // jaringan Cloudflare, tidak bisa dipilih.

    private fun fileVpn() = File(filesDir, "vpn_warp.bin")

    private fun enkripsiTeks(teksPolos: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kunciBrankas())
        val gabung = cipher.iv + cipher.doFinal(teksPolos.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(gabung, Base64.NO_WRAP)
    }

    private fun dekripsiTeks(sandi: String): String? = try {
        val gabung = Base64.decode(sandi.trim(), Base64.NO_WRAP)
        if (gabung.size <= 12) null else {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, kunciBrankas(),
                GCMParameterSpec(128, gabung.copyOfRange(0, 12)))
            String(cipher.doFinal(gabung.copyOfRange(12, gabung.size)), Charsets.UTF_8)
        }
    } catch (e: Exception) { null }

    private fun bacaKonfigVpn(): JSONObject? = try {
        val f = fileVpn()
        if (!f.exists()) null else dekripsiTeks(f.readText())?.let { JSONObject(it) }
    } catch (e: Exception) { null }

    private fun teksStatusVpn(): String = when (vpnStatus) {
        "tersambung" -> s("Tersambung", "Connected")
        "menyambung" -> s("Menyambung…", "Connecting…")
        "menyiapkan" -> s("Menyiapkan VPN…", "Setting up VPN…")
        "menungguIzin" -> s("Menunggu izin VPN…", "Waiting for VPN permission…")
        "mematikan" -> s("Mematikan…", "Turning off…")
        "terputus" -> s("Terputus — ketuk sakelar untuk menyambung lagi",
            "Disconnected — tap the switch to reconnect")
        "gagalSiap" -> s("Gagal menyiapkan — ketuk sakelar untuk coba lagi",
            "Setup failed — tap the switch to try again")
        "gagalSambung" -> s("Gagal menyambung — ketuk sakelar untuk coba lagi",
            "Connection failed — tap the switch to try again")
        "izinDitolak" -> s("Mati (izin VPN ditolak)", "Off (VPN permission denied)")
        else -> s("Mati", "Off")
    }

    private fun kartuVpn(): View {
        val kartu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = latarKartu(16)
            setPadding(dp(13), dp(10), dp(13), dp(10))
        }
        beriBayangan(kartu, 16, 2)
        val baris = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val nyala = vpnStatus in setOf("tersambung", "menyambung", "menyiapkan")
        baris.addView(View(this).apply {
            background = latarLingkaran(if (nyala) warnaHijau else warnaAbuStatus)
        }, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(8) })
        val kolom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kolom.addView(teks("VPN", 16f, warnaTeks, tebal = true))
        val statusTeks = if (vpnStatus == "tersambung" && vpnIpKeluar != null)
            s("Tersambung • IP $vpnIpKeluar", "Connected • IP $vpnIpKeluar")
            else teksStatusVpn()
        kolom.addView(teks(statusTeks, 12.5f,
            if (nyala) warnaHijau else warnaTeksRedup).apply {
            setPadding(0, dp(2), 0, 0)
        })
        baris.addView(kolom, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sakelar = Switch(this).apply {
            vpnSakelarProgramatik = true
            isChecked = nyala || vpnDimintaNyala
            vpnSakelarProgramatik = false
            contentDescription = s("Sakelar VPN", "VPN switch")
            setOnCheckedChangeListener { _, checked ->
                if (vpnSakelarProgramatik) return@setOnCheckedChangeListener
                if (checked) mulaiNyalakanVpn() else matikanVpn()
            }
        }
        baris.addView(sakelar)
        kartu.addView(baris)
        kartu.addView(teks(s("Cloudflare WARP gratis • hanya aplikasi ini • ketuk untuk buat ulang",
            "Free Cloudflare WARP • this app only • tap to recreate"),
            11f, warnaTeksRedup).apply {
            setPadding(dp(16), dp(6), 0, 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { dialogBuatUlangVpn() }
        })
        return kartu
    }

    private fun segarkanKartuVpn() {
        if (tabAktif == Tab.PRIVASI) segarkanTabPrivasi()
    }

    private fun dialogBuatUlangVpn() {
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Buat ulang VPN?", "Recreate VPN?"))
            .setMessage(s("Konfigurasi WARP lama dihapus dan aplikasi mendaftar ulang " +
                "otomatis. Pakai ini hanya kalau VPN gagal menyambung terus.",
                "The old WARP configuration is deleted and the app registers again " +
                "automatically. Only use this if the VPN keeps failing to connect."))
            .setPositiveButton(s("Buat ulang", "Recreate")) { _, _ ->
                val lanjut = {
                    fileVpn().delete()
                    vpnIpKeluar = null
                    mulaiNyalakanVpn()
                }
                if (vpnDimintaNyala) matikanVpn { lanjut() } else lanjut()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun mulaiNyalakanVpn() {
        if (vpnSibuk) return
        vpnDimintaNyala = true
        vpnSibuk = true
        if (bacaKonfigVpn() == null) {
            vpnStatus = "menyiapkan"
            segarkanKartuVpn()
            Thread {
                try {
                    daftarWarp()
                    handlerUtama.post { mintaIzinVpnLaluNyalakan() }
                } catch (e: Exception) {
                    handlerUtama.post {
                        vpnDimintaNyala = false; vpnSibuk = false
                        vpnStatus = "gagalSiap"
                        Toast.makeText(this,
                            s("Gagal menyiapkan VPN. Cek koneksi internet, lalu coba lagi.",
                                "Failed to set up the VPN. Check your internet connection, then try again."),
                            Toast.LENGTH_LONG).show()
                        segarkanKartuVpn()
                    }
                }
            }.start()
        } else {
            mintaIzinVpnLaluNyalakan()
        }
    }

    /** Registrasi akun WARP gratis (pola wgcf). Kunci privat tetap di HP. */
    private fun daftarWarp() {
        val pasanganKunci = KeyPair()
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        val badan = JSONObject()
            .put("key", pasanganKunci.publicKey.toBase64())
            .put("install_id", "")
            .put("fcm_token", "")
            .put("tos", format.format(Date()))
            .put("model", "Android")
            .put("serial_number", "")
            .put("locale", "en_US")
            .toString()
        val koneksi = URL("https://api.cloudflareclient.com/v0a2158/reg")
            .openConnection() as HttpURLConnection
        koneksi.requestMethod = "POST"
        koneksi.connectTimeout = 15000
        koneksi.readTimeout = 15000
        koneksi.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        koneksi.setRequestProperty("User-Agent", "okhttp/3.12.1")
        koneksi.setRequestProperty("CF-Client-Version", "a-6.30-3596")
        koneksi.doOutput = true
        koneksi.outputStream.use { it.write(badan.toByteArray(Charsets.UTF_8)) }
        val kode = koneksi.responseCode
        val aliran = if (kode in 200..299) koneksi.inputStream else koneksi.errorStream
        val respons = aliran?.bufferedReader()?.readText() ?: ""
        if (kode !in 200..299) throw Exception("registrasi WARP ditolak ($kode)")
        val cfg = JSONObject(respons).getJSONObject("config")
        val alamat = cfg.getJSONObject("interface").getJSONObject("addresses")
        val peer = cfg.getJSONArray("peers").getJSONObject(0)
        val simpan = JSONObject()
            .put("private_key", pasanganKunci.privateKey.toBase64())
            .put("peer_public_key", peer.getString("public_key"))
            .put("endpoint", peer.getJSONObject("endpoint").getString("host"))
            .put("address_v4", alamat.optString("v4"))
            .put("address_v6", alamat.optString("v6"))
            .put("client_id", cfg.optString("client_id"))
        fileVpn().writeText(enkripsiTeks(simpan.toString()))
    }

    private fun bangunKonfigVpn(): Config {
        val k = bacaKonfigVpn() ?: throw Exception("konfigurasi VPN belum ada")
        val alamat = mutableListOf<String>()
        if (k.optString("address_v4").isNotBlank()) alamat.add(k.getString("address_v4") + "/32")
        if (k.optString("address_v6").isNotBlank()) alamat.add(k.getString("address_v6") + "/128")
        val antarmuka = com.wireguard.config.Interface.Builder()
            .parseAddresses(alamat.joinToString(", "))
            .parseDnsServers("1.1.1.1, 2606:4700:4700::1111")
            .setKeyPair(KeyPair(Key.fromBase64(k.getString("private_key"))))
            .setMtu(1280)
            .includeApplication(packageName)
            .build()
        val peer = com.wireguard.config.Peer.Builder()
            .parsePublicKey(k.getString("peer_public_key"))
            .parseEndpoint(k.getString("endpoint"))
            .parseAllowedIPs("0.0.0.0/0, ::/0")
            .parsePersistentKeepalive("25")
            .build()
        return Config.Builder().setInterface(antarmuka).addPeer(peer).build()
    }

    private fun mintaIzinVpnLaluNyalakan() {
        val izin = VpnService.prepare(this)
        if (izin != null) {
            vpnStatus = "menungguIzin"
            segarkanKartuVpn()
            startActivityForResult(izin, 2002)
        } else nyalakanTunnel()
    }

    private fun nyalakanTunnel() {
        vpnStatus = "menyambung"
        segarkanKartuVpn()
        Thread {
            try {
                val backend = backendVpn ?: GoBackend(applicationContext).also { backendVpn = it }
                backend.setState(tunnelVpn, Tunnel.State.UP, bangunKonfigVpn())
                handlerUtama.post {
                    if (vpnStatus == "menyambung") {
                        vpnStatus = "tersambung"; vpnSibuk = false
                        segarkanKartuVpn(); cekIpKeluar()
                    }
                }
            } catch (e: Exception) {
                handlerUtama.post {
                    vpnDimintaNyala = false; vpnSibuk = false
                    vpnStatus = "gagalSambung"
                    Toast.makeText(this,
                        s("VPN gagal menyambung. Coba lagi, atau ketuk tulisan kecil " +
                            "di kartu VPN untuk buat ulang.",
                            "The VPN failed to connect. Try again, or tap the small text " +
                            "on the VPN card to recreate it."),
                        Toast.LENGTH_LONG).show()
                    segarkanKartuVpn()
                }
            }
        }.start()
    }

    private fun matikanVpn(selesai: (() -> Unit)? = null) {
        vpnDimintaNyala = false
        vpnSibuk = true
        vpnStatus = "mematikan"
        segarkanKartuVpn()
        Thread {
            try {
                backendVpn?.setState(tunnelVpn, Tunnel.State.DOWN, null)
            } catch (e: Exception) { /* tetap anggap mati */ }
            handlerUtama.post {
                vpnStatus = "mati"; vpnIpKeluar = null; vpnSibuk = false
                segarkanKartuVpn()
                selesai?.invoke()
            }
        }.start()
    }

    private fun cekIpKeluar() {
        Thread {
            try {
                val koneksi = URL("https://api.ipify.org").openConnection() as HttpURLConnection
                koneksi.connectTimeout = 6000
                koneksi.readTimeout = 6000
                val ip = koneksi.inputStream.bufferedReader().readText().trim()
                if (ip.isNotBlank()) handlerUtama.post {
                    ipKeluarTerakhir = ip
                    if (vpnStatus == "tersambung") vpnIpKeluar = ip
                    segarkanKartuVpn()
                }
            } catch (e: Exception) { /* IP hanya info tambahan */ }
        }.start()
    }

    private fun dialogTambahAkun() {
        val input = inputDialog().apply { hint = s("Contoh: Akun Utama", "Example: Main Account") }
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Tambah akun", "Add account"))
            .setMessage(s("Beri nama untuk akun ini, biar gampang dikenali.",
                "Give this account a name so it is easy to recognize."))
            .setView(bungkusInput(input))
            .setPositiveButton(s("Tambah", "Add")) { _, _ ->
                val nama = input.text.toString().trim()
                    .ifBlank { s("Akun ${akunList.size + 1}", "Account ${akunList.size + 1}") }
                val akun = Akun(UUID.randomUUID().toString(), nama, akunList.size)
                akunList.add(akun)
                simpanDaftarAkun()
                bukaAkun(akun)
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun dialogGantiNama(akun: Akun) {
        val input = inputDialog().apply {
            setText(akun.nama)
            setSelection(text.length)
        }
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Ganti nama", "Rename"))
            .setView(bungkusInput(input))
            .setPositiveButton(s("Simpan", "Save")) { _, _ ->
                val nama = input.text.toString().trim()
                if (nama.isNotBlank()) { akun.nama = nama; simpanDaftarAkun() }
                segarkanTabAkun()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun dialogHapusAkun(akun: Akun) {
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Hapus akun \"${akun.nama}\"?", "Delete account \"${akun.nama}\"?"))
            .setMessage(s("Akun ini akan keluar dari aplikasi dan login-nya dihapus dari HP. Akun Muse-nya sendiri tidak terhapus.",
                "This account will be signed out of the app and its login removed from this phone. The Muse account itself is not deleted."))
            .setPositiveButton(s("Hapus", "Delete")) { _, _ ->
                fileCookie(akun).delete()
                File(filesDir, "cookie_${akun.id}.bak").delete()
                File(filesDir, "cookie_${akun.id}.tmp").delete()
                statusLoginCache.remove(akun.id)
                hashCookieTerakhir.remove(akun.id)
                val hapusAktif = akunAktif?.id == akun.id
                if (webViewAkunId == akun.id) webViewAkunId = null
                if (hapusAktif) akunAktif = null
                judulTerakhir.remove(akun.id)
                akunList.remove(akun)
                if (hapusAktif) kosongkanWebView()
                simpanDaftarAkun()
                segarkanTabAkun()
                segarkanTabChat()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    // ---------- Layar akun: WebView ----------
    private fun bukaAkun(akun: Akun) {
        akun.tidur = false // ketuk akun tidur = bangun + masuk
        akun.terakhirDibuka = System.currentTimeMillis()
        akun.jumlahDibuka++ // statistik lokal saja, tidak dikirim ke mana pun
        akun.adaBaru = false
        akun.butuhPerhatian = false
        if (akun.statusKerja == "selesai" || akun.statusKerja == "nunggu")
            akun.statusKerja = ""
        simpanDaftarAkun()
        segarkanLencana()
        // Akun yang sama dan halamannya masih hidup di WebView: tampilkan
        // langsung, tanpa tukar cookie dan tanpa muat ulang.
        if (akunAktif?.id == akun.id && webViewAkunId == akun.id && webView != null) {
            tampilWeb(akun, muatUlang = false)
            return
        }
        // Simpan cookie akun yang sedang aktif sebelum pindah (snapshot
        // diambil sekarang, enkripsi+tulis menyusul di background)
        akunAktif?.let { if (it.id != akun.id) simpanCookieAkun(it, paksa = true) }
        akunAktif = akun
        generasiAkun++
        val generasi = generasiAkun
        getSharedPreferences("akun", MODE_PRIVATE).edit()
            .putString("terakhir", akun.id).apply()
        pasangCookieAkun(akun, generasi) {
            if (generasi == generasiAkun && akunAktif?.id == akun.id)
                tampilWeb(akun, muatUlang = true)
        }
    }

    /**
     * Tab Chat: bar atas akun aktif + WebView tunggal yang tetap hidup.
     * Berpindah tab hanya menyembunyikan wadahnya — WebView tidak dihancurkan
     * dan muse.ai tidak dimuat ulang dari nol.
     */
    private fun tampilWeb(akun: Akun, muatUlang: Boolean) {
        pindahTab(Tab.CHAT)
        segarkanTabChat()
        val wv = webView ?: return
        wv.onResume()
        if (muatUlang || wv.url == null) {
            webViewAkunId = akun.id
            generasiMuatHalaman = generasiAkun
            akunMuatHalamanId = akun.id
            urlHalamanTerakhir = "https://muse.ai"
            wv.loadUrl("https://muse.ai")
        }
    }

    /** Bangun ulang isi tab Chat (bar atas + WebView yang sama / ajakan akun). */
    private fun segarkanTabChat() {
        val wadah = wadahTab[Tab.CHAT] ?: return
        val akun = akunAktif
        wadah.removeAllViews()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = latarLayar()
        }
        if (akun == null && halamanSementaraUrl != null) {
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(warnaBarAtas1, warnaBarAtas2))
                setPadding(dp(12), dp(6), dp(10), dp(6))
            }
            bar.addView(teks(s("Pembaruan", "Update"), 16f, warnaTeks, tebal = true),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            bar.addView(teks(s("Tutup", "Close"), 14f, Color.WHITE, tebal = true).apply {
                gravity = Gravity.CENTER
                background = denganRipple(
                    latarGradasi(warnaAksen, warnaAksenGelap, 20), 20)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                minHeight = dp(40)
                isClickable = true; isFocusable = true
                setOnClickListener {
                    halamanSementaraUrl = null
                    pindahTab(Tab.SETELAN)
                }
            })
            root.addView(bar)
            val wv = webView ?: buatWebView().also { webView = it }
            (wv.parent as? ViewGroup)?.removeView(wv)
            root.addView(wv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        } else if (akun == null) {
            val kosong = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(24), dp(24), dp(24))
            }
            kosong.addView(teks("💬", 34f, warnaTeks).apply { gravity = Gravity.CENTER })
            kosong.addView(teks(s("Belum ada akun yang dibuka", "No account open yet"), 17f, warnaTeks, tebal = true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(6))
            })
            kosong.addView(teks(
                if (akunList.isEmpty()) s("Tambahkan akun Muse pertamamu di tab Akun.",
                    "Add your first Muse account in the Accounts tab.")
                else s("Pilih akun di tab Akun untuk mulai chat.",
                    "Pick an account in the Accounts tab to start chatting."),
                14f, warnaTeksRedup).apply { gravity = Gravity.CENTER })
            kosong.addView(teks(s("Ke tab Akun", "Go to Accounts"), 15f, Color.WHITE, tebal = true).apply {
                gravity = Gravity.CENTER
                background = denganRipple(latarGradasi(warnaAksen, warnaAksenGelap, 22), 22)
                setPadding(dp(20), dp(10), dp(20), dp(10))
                minHeight = dp(44)
                isClickable = true; isFocusable = true
                setOnClickListener { pindahTab(Tab.AKUN) }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(18); gravity = Gravity.CENTER_HORIZONTAL })
            root.addView(kosong, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        } else {
            val bar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(warnaBarAtas1, warnaBarAtas2)
                )
                setPadding(dp(12), dp(6), dp(10), dp(6))
            }
            bar.addView(teks(
                akun.nama.trim().firstOrNull()?.uppercase() ?: "?",
                13f, Color.WHITE, tebal = true).apply {
                gravity = Gravity.CENTER
                background = latarAvatarGradasi(akun.warna)
            }, LinearLayout.LayoutParams(dp(30), dp(30)))
            bar.addView(teks(akun.nama, 16f, warnaTeks, tebal = true).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dp(8), 0, dp(6), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val tombolGanti = teks(s("Ganti akun", "Switch account"), 14f, Color.WHITE, tebal = true).apply {
                gravity = Gravity.CENTER
                background = denganRipple(latarGradasi(warnaAksen, warnaAksenGelap, 20), 20)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                minHeight = dp(40)
                isClickable = true; isFocusable = true
                setOnClickListener { dialogGantiAkun() }
            }
            beriBayangan(tombolGanti, 20, 2)
            bar.addView(tombolGanti)
            root.addView(bar)
            progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; visibility = View.GONE
                progressTintList = ColorStateList.valueOf(warnaTeal)
                progressBackgroundTintList = ColorStateList.valueOf(warnaProgressBg)
            }
            root.addView(progressBar, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)))
            val wv = webView ?: buatWebView().also { webView = it }
            (wv.parent as? ViewGroup)?.removeView(wv)
            root.addView(wv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        wadah.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun buatWebView(): WebView {
        val wv = WebView(this)
        wv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        with(wv.settings) {
            cacheMode = WebSettings.LOAD_DEFAULT
            // Render area di luar layar lebih dulu: scroll jauh lebih mulus
            offscreenPreRaster = true
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            // Popup login OAuth (window.open / target=_blank) ditangani di dalam aplikasi
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            // User agent menyerupai Chrome Android asli (buang tanda WebView)
            userAgentString = userAgentString
                .replace("; wv", "")
                .replace(Regex("Version/[0-9.]+ "), "")
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
        // Jembatan unduhan blob/data: isi file dibaca di halaman (fetch
        // terautentikasi) lalu dikirim berpotongan ke sini untuk disimpan.
        wv.addJavascriptInterface(JembatanUnduh(), "AkunDeckUnduh")
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val url = req.url.toString()
                val skema = req.url.scheme ?: ""
                // intent:// (sering dipakai alur auth untuk lompat ke aplikasi lain):
                // jangan lempar keluar — pakai URL fallback-nya di WebView ini.
                if (skema == "intent") {
                    try {
                        val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                        val fallback = intent.getStringExtra("browser_fallback_url")
                        if (!fallback.isNullOrBlank()) view.loadUrl(fallback)
                    } catch (e: Exception) { /* abaikan, tetap di aplikasi */ }
                    return true
                }
                // Skema non-web (mailto:, tel:, dll) serahkan ke aplikasi HP
                if (skema != "http" && skema != "https") {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) {}
                    return true
                }
                // SEMUA halaman http/https tetap di dalam aplikasi, tanpa kecuali
                // (arahan ploy: tidak ada yang terlempar ke Chrome).
                return false
            }
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                urlHalamanTerakhir = url
                // Halaman ini milik generasi+akun yang aktif saat mulai dimuat.
                if (akunAktif != null && webViewAkunId == akunAktif?.id) {
                    generasiMuatHalaman = generasiAkun
                    akunMuatHalamanId = akunAktif?.id
                }
            }
            override fun onPageFinished(view: WebView, url: String) {
                urlHalamanTerakhir = url
                if (url == "about:blank" && bersihkanRiwayatSetelahBlank) {
                    bersihkanRiwayatSetelahBlank = false
                    view.clearHistory()
                }
                // Simpan cookie tiap halaman selesai dimuat (terutama setelah
                // login) — hanya bila halaman ini masih milik generasi+akun
                // yang aktif; selesai-muat akun lama tidak menyentuh akun baru.
                val akun = akunAktif
                if (akun != null && generasiMuatHalaman == generasiAkun &&
                    akunMuatHalamanId == akun.id && webViewAkunId == akun.id)
                    simpanCookieAkun(akun)
                // Tangkap klik tautan unduhan blob/data (tombol Unduh pada
                // pratinjau lampiran muse.ai) sebelum jadi navigasi gagal.
                // Hanya di origin muse.ai: jembatan unduhan tidak dipasang
                // (dan ditolak di sisi native) untuk situs lain.
                if (UnduhanLogika.originMuseSah(url)) pasangPenangkapUnduhan(view)
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            // Popup OAuth: muat URL popup di WebView utama (cookie sama),
            // jangan sampai terlempar ke Chrome.
            override fun onCreateWindow(
                view: WebView, isDialog: Boolean, isUserGesture: Boolean,
                resultMsg: android.os.Message
            ): Boolean {
                val anak = WebView(this@MainActivity)
                anak.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        v: WebView, req: WebResourceRequest
                    ): Boolean {
                        view.loadUrl(req.url.toString())
                        anak.destroy()
                        return true
                    }
                }
                val transport = resultMsg.obj as WebView.WebViewTransport
                transport.webView = anak
                resultMsg.sendToTarget()
                return true
            }
            override fun onProgressChanged(view: WebView, progress: Int) {
                val pb = progressBar ?: return
                pb.progress = progress
                val tampil = progress in 1..99
                if (tampil != (pb.visibility == View.VISIBLE))
                    pb.visibility = if (tampil) View.VISIBLE else View.GONE
            }
            // Mikrofon/kamera untuk voice note: teruskan permintaan muse.ai
            // ke izin Android, diminta hanya saat benar-benar dibutuhkan.
            override fun onPermissionRequest(request: PermissionRequest) {
                val sumber = request.resources.toList()
                val izinAndroid = mutableListOf<String>()
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in sumber)
                    izinAndroid.add(Manifest.permission.RECORD_AUDIO)
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in sumber)
                    izinAndroid.add(Manifest.permission.CAMERA)
                // Hanya resource yang dipetakan ke izin Android (audio/video)
                // yang boleh diberikan; resource lain (mis. MIDI) ditolak.
                val resourceDiberikan = sumber.filter {
                    it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                        it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                }
                if (resourceDiberikan.isEmpty()) {
                    request.deny()
                    return
                }
                val belum = izinAndroid.filter {
                    checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
                }
                if (belum.isEmpty()) {
                    request.grant(resourceDiberikan.toTypedArray())
                } else {
                    permintaanIzinWeb?.deny()
                    permintaanIzinWeb = request
                    requestPermissions(belum.toTypedArray(), 3003)
                }
            }
            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                if (permintaanIzinWeb == request) permintaanIzinWeb = null
            }
            override fun onShowFileChooser(
                view: WebView, callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    startActivityForResult(params.createIntent(), 1001)
                    true
                } catch (e: Exception) {
                    fileCallback = null
                    false
                }
            }
        }
        wv.setDownloadListener(DownloadListener { url, ua, disposition, mime, _ ->
            // Penyebab bug lama: URL blob:/data: diteruskan apa adanya ke
            // DownloadManager yang hanya menerima http/https, sehingga
            // langsung gagal dimulai (tombol Unduh pratinjau lampiran).
            val nama = UnduhanLogika.tebakNama(url, disposition, mime)
            when {
                url.startsWith("blob:", true) || url.startsWith("data:", true) ->
                    unduhBlobData(wv, url, nama)
                url.startsWith("http://", true) || url.startsWith("https://", true) ->
                    unduhHttp(url, ua, nama, mime)
                else -> Toast.makeText(this,
                    s("Unduhan tidak didukung untuk tautan ini.",
                        "Downloads are not supported for this link."),
                    Toast.LENGTH_LONG).show()
            }
        })
        return wv
    }

    /** Unduhan http/https lewat DownloadManager, cookie sesi akun ikut. */
    private fun unduhHttp(url: String, ua: String?, nama: String, mime: String?) {
        try {
            val mimeAkhir = UnduhanLogika.mimeAkhir(nama, mime)
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeAkhir)
                if (!ua.isNullOrBlank()) addRequestHeader("User-Agent", ua)
                CookieManager.getInstance().getCookie(url)?.let {
                    addRequestHeader("Cookie", it)
                }
                webView?.url?.let { addRequestHeader("Referer", it) }
                setTitle(nama)
                setDescription(s("Unduhan AkunDeck", "AkunDeck download"))
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, nama)
                allowScanningByMediaScanner()
            }
            val idUnduhan = (getSystemService(Context.DOWNLOAD_SERVICE)
                as DownloadManager).enqueue(req)
            catatUnduhan(idUnduhan, nama, mimeAkhir)
            Toast.makeText(this, s("Mengunduh $nama…", "Downloading $nama…"),
                Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this,
                s("Unduhan gagal dimulai: ${e.message ?: "kesalahan tidak dikenal"}. " +
                    "Coba ketuk tombol Unduh sekali lagi.",
                    "Download failed to start: ${e.message ?: "unknown error"}. " +
                    "Tap the Download button once more."),
                Toast.LENGTH_LONG).show()
        }
    }

    /** Unduhan blob:/data: dibaca di dalam halaman lewat jembatan JS. */
    private fun unduhBlobData(wv: WebView, url: String, nama: String) {
        synchronized(this) {
            if (!UnduhanLogika.originMuseSah(urlHalamanTerakhir)) {
                Toast.makeText(this, s(
                    "Unduhan blob hanya diizinkan dari halaman muse.ai.",
                    "Blob downloads are only allowed from muse.ai pages."),
                    Toast.LENGTH_LONG).show()
                return
            }
            if (keadaanUnduhanBlob != "kosong") {
                Toast.makeText(this, s(
                    "Tunggu unduhan sebelumnya selesai dulu, lalu coba lagi.",
                    "Wait for the previous download to finish, then try again."),
                    Toast.LENGTH_LONG).show()
                return
            }
            keadaanUnduhanBlob = "menunggu"
        }
        namaUnduhanTertunda = nama
        Toast.makeText(this, s("Mengunduh $nama…", "Downloading $nama…"),
            Toast.LENGTH_SHORT).show()
        pasangPenangkapUnduhan(wv)
        // Kegagalan dilaporkan jembatan JS lewat gagal() dengan pesan jelas.
        val js = "window.__akundeckUnduh && window.__akundeckUnduh(" +
            JSONObject.quote(url) + "," + JSONObject.quote(nama) + ");"
        wv.evaluateJavascript(js, null)
    }

    /**
     * Pasang penangkap klik tautan blob/data + fungsi pembaca blob.
     * Isi file diambil dengan fetch di konteks halaman (cookie sesi akun
     * aktif ikut otomatis), lalu dikirim base64 berpotongan ke jembatan.
     */
    private fun pasangPenangkapUnduhan(view: WebView) {
        val js = """
            (function(){
              if(window.__akundeckSiap) return; window.__akundeckSiap=true;
              window.__akundeckAntre=Promise.resolve();
              window.__akundeckUnduh=function(url,nama){
                // Antre: unduhan blob berjalan satu-satu, tidak saling timpa.
                window.__akundeckAntre=window.__akundeckAntre.then(function(){
                return new Promise(function(beres){
                try{
                  fetch(url).then(function(r){return r.blob();}).then(function(b){
                    if(b.size>67108864){AkunDeckUnduh.gagal('terlaluBesar');beres();return null;}
                    AkunDeckUnduh.mulai(nama||'', b.type||'', b.size);
                    return b.arrayBuffer();
                  }).then(function(buf){
                    if(!buf) return;
                    var bytes=new Uint8Array(buf); var CH=393216;
                    for(var i=0;i<bytes.length;i+=CH){
                      var s=''; var sub=bytes.subarray(i,Math.min(i+CH,bytes.length));
                      for(var j=0;j<sub.length;j+=32768){
                        s+=String.fromCharCode.apply(null,
                          sub.subarray(j,Math.min(j+32768,sub.length)));
                      }
                      AkunDeckUnduh.potongan(btoa(s));
                    }
                    AkunDeckUnduh.selesai(); beres();
                  }).catch(function(e){
                    try{AkunDeckUnduh.gagal('fetch');}catch(_){}
                    beres();
                  });
                }catch(e){ try{AkunDeckUnduh.gagal('fetch');}catch(_){} beres(); }
                });
                });
              };
              document.addEventListener('click',function(e){
                var a=(e.target&&e.target.closest)?e.target.closest('a'):null;
                if(!a||!a.href) return;
                if(/^(blob|data):/i.test(a.href)){
                  e.preventDefault(); e.stopPropagation();
                  window.__akundeckUnduh(a.href, a.getAttribute('download')||'');
                }
              },true);
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    /** Jembatan dari halaman: menerima isi file blob/data berpotongan.
     *  Hanya origin muse.ai yang boleh memakainya — setiap metode
     *  memvalidasi URL halaman saat ini; origin lain ditolak. Hanya satu
     *  unduhan blob yang berjalan; yang kedua ditolak dengan pesan jelas
     *  (halaman sendiri juga mengantre lewat __akundeckAntre). */
    inner class JembatanUnduh {
        private fun originSah(): Boolean =
            UnduhanLogika.originMuseSah(urlHalamanTerakhir)

        private fun tolakOrigin() {
            handlerUtama.post {
                Toast.makeText(this@MainActivity, s(
                    "Unduhan blob hanya diizinkan dari halaman muse.ai.",
                    "Blob downloads are only allowed from muse.ai pages."),
                    Toast.LENGTH_LONG).show()
            }
        }

        @JavascriptInterface
        fun mulai(nama: String, mime: String, ukuran: Long) {
            synchronized(this@MainActivity) {
                if (!originSah()) { tolakOrigin(); return }
                if (keadaanUnduhanBlob == "berjalan") {
                    handlerUtama.post {
                        Toast.makeText(this@MainActivity, s(
                            "Tunggu unduhan sebelumnya selesai dulu, lalu coba lagi.",
                            "Wait for the previous download to finish, then try again."),
                            Toast.LENGTH_LONG).show()
                    }
                    return
                }
                try {
                    aliranUnduhan?.close()
                    val namaDasar = nama.ifBlank { namaUnduhanTertunda ?: "" }
                    namaUnduhanBerjalan = UnduhanLogika.lengkapiEkstensi(
                        namaDasar.ifBlank { "unduhan" }, mime)
                    mimeUnduhanBerjalan =
                        UnduhanLogika.mimeAkhir(namaUnduhanBerjalan, mime)
                    bitaUnduhanBerjalan = 0L
                    val sementara = File(cacheDir,
                        "unduhan-" + System.currentTimeMillis() + ".tmp")
                    berkasSementaraUnduhan = sementara
                    aliranUnduhan = FileOutputStream(sementara)
                    keadaanUnduhanBlob = "berjalan"
                    val namaTampil = namaUnduhanBerjalan
                    handlerUtama.post {
                        Toast.makeText(this@MainActivity,
                            s("Mengunduh $namaTampil…", "Downloading $namaTampil…"),
                            Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    gagalUnduhanBlob("simpan")
                }
            }
        }

        @JavascriptInterface
        fun potongan(base64: String) {
            synchronized(this@MainActivity) {
                if (keadaanUnduhanBlob != "berjalan") return
                if (!originSah()) { gagalUnduhanBlob("origin"); return }
                try {
                    val bita = Base64.decode(base64, Base64.DEFAULT)
                    bitaUnduhanBerjalan += bita.size
                    if (bitaUnduhanBerjalan > UnduhanLogika.BATAS_BLOB) {
                        gagalUnduhanBlob("terlaluBesar")
                        return
                    }
                    aliranUnduhan?.write(bita)
                } catch (e: Exception) {
                    gagalUnduhanBlob("simpan")
                }
            }
        }

        @JavascriptInterface
        fun selesai() {
            synchronized(this@MainActivity) {
                if (keadaanUnduhanBlob != "berjalan") return
                if (!originSah()) { gagalUnduhanBlob("origin"); return }
                try {
                    aliranUnduhan?.flush()
                    aliranUnduhan?.close()
                    aliranUnduhan = null
                    val sementara = berkasSementaraUnduhan
                    berkasSementaraUnduhan = null
                    namaUnduhanTertunda = null
                    keadaanUnduhanBlob = "kosong"
                    // File 0 byte sah (memang kosong dari sumbernya) tetap
                    // disimpan; yang gagal hanya bila berkasnya tidak ada.
                    if (sementara == null || !sementara.exists()) {
                        gagalUnduhanBlob("simpan")
                        return
                    }
                    val nama = namaUnduhanBerjalan
                    val mime = mimeUnduhanBerjalan
                    val ukuranAkhir = sementara.length()
                    bgExecutor.execute {
                        val uri = simpanKeDownloads(sementara, nama, mime)
                        handlerUtama.post {
                            if (uri != null) {
                                catatUnduhanLokal(nama, mime, uri, ukuranAkhir)
                                Toast.makeText(this@MainActivity,
                                    s("Unduhan selesai: $nama (tab File)",
                                        "Download finished: $nama (File tab)"),
                                    Toast.LENGTH_LONG).show()
                                if (tabAktif == Tab.FILE) segarkanTabFile()
                            } else {
                                Toast.makeText(this@MainActivity,
                                    s("Unduhan gagal disimpan ke folder Downloads.",
                                        "The download could not be saved to Downloads."),
                                    Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                } catch (e: Exception) {
                    gagalUnduhanBlob("simpan")
                }
            }
        }

        @JavascriptInterface
        fun gagal(kode: String) {
            synchronized(this@MainActivity) {
                if (keadaanUnduhanBlob == "kosong") return
                if (!originSah()) {
                    // Laporan gagal dari origin lain: bersihkan tanpa toast.
                    bersihkanUnduhanBlob()
                    return
                }
                gagalUnduhanBlob(kode)
            }
        }
    }

    /** Bersihkan keadaan unduhan blob dan lepas kuncinya. */
    private fun bersihkanUnduhanBlob() {
        try { aliranUnduhan?.close() } catch (e: Exception) { }
        aliranUnduhan = null
        berkasSementaraUnduhan?.delete()
        berkasSementaraUnduhan = null
        namaUnduhanTertunda = null
        keadaanUnduhanBlob = "kosong"
    }

    private fun gagalUnduhanBlob(kode: String) {
        bersihkanUnduhanBlob()
        val pesan = when (kode) {
            "terlaluBesar" -> s(
                "File terlalu besar untuk diunduh dari aplikasi ini (maks 64 MB).",
                "This file is too large to download in this app (max 64 MB).")
            "origin" -> s(
                "Unduhan dibatalkan: halaman berpindah dari muse.ai.",
                "Download cancelled: the page moved away from muse.ai.")
            "simpan" -> s(
                "Unduhan gagal disimpan ke HP. Coba lagi.",
                "The download could not be saved to your phone. Try again.")
            else -> s(
                "Unduhan gagal dibaca dari halaman. Muat ulang halaman lalu coba lagi.",
                "The download could not be read from the page. Reload and try again.")
        }
        handlerUtama.post {
            Toast.makeText(this, pesan, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Simpan file hasil unduhan blob/data ke folder Downloads publik
     * (MediaStore di Android 10+, tanpa izin penyimpanan luas).
     * Android lama: folder Downloads khusus aplikasi + PenyediaFile.
     */
    private fun simpanKeDownloads(sementara: File, nama: String, mime: String): Uri? {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val nilai = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, nama)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, nilai)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { keluar ->
                        sementara.inputStream().use { masuk -> masuk.copyTo(keluar) }
                    } ?: throw Exception("openOutputStream kosong")
                    nilai.clear()
                    nilai.put(MediaStore.Downloads.IS_PENDING, 0)
                    contentResolver.update(uri, nilai, null, null)
                    sementara.delete()
                    return uri
                }
            }
        } catch (e: Exception) { /* jatuh ke folder aplikasi di bawah */ }
        return try {
            val folder = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(filesDir, "Downloads")
            folder.mkdirs()
            var tujuan = File(folder, nama)
            var n = 1
            while (tujuan.exists()) {
                val titik = nama.lastIndexOf('.')
                val dasar = if (titik > 0) nama.substring(0, titik) else nama
                val ext = if (titik > 0) nama.substring(titik) else ""
                tujuan = File(folder, "$dasar ($n)$ext")
                n++
            }
            sementara.inputStream().use { masuk ->
                FileOutputStream(tujuan).use { keluar -> masuk.copyTo(keluar) }
            }
            sementara.delete()
            Uri.parse("content://com.ploy.musemultiakun.file/" +
                Uri.encode(tujuan.name))
        } catch (e: Exception) {
            null
        }
    }

    private fun dialogGantiAkun() {
        val urut = urutanAkun()
        val nama = urut.map {
            (if (it.id == akunAktif?.id) "✓  " else "") +
                (if (it.pin) "📌 " else "") + it.nama +
                (if (it.grup.isNotBlank()) "  ·  ${it.grup}" else "") +
                (if (it.tidur) "  💤" else if (it.butuhPerhatian || it.adaBaru) "  ●" else "")
        }.toTypedArray()
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Ganti akun", "Switch account"))
            .setItems(nama) { _, i ->
                val tujuan = urut[i]
                if (tujuan.id != akunAktif?.id) bukaAkun(tujuan)
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun kembaliKeDaftar() {
        akunAktif?.let { simpanCookieAkun(it, paksa = true) }
        webView?.onPause()
        pindahTab(Tab.AKUN)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001) {
            val hasil = if (resultCode == RESULT_OK && data != null)
                WebChromeClient.FileChooserParams.parseResult(resultCode, data) else null
            fileCallback?.onReceiveValue(hasil)
            fileCallback = null
        }
        if (requestCode == 4001) {
            val sandi = kataSandiCadanganTertunda
            kataSandiCadanganTertunda = null
            if (resultCode == RESULT_OK && data?.data != null && sandi != null)
                tulisCadangan(data.data!!, sandi)
        }
        if (requestCode == 4002) {
            if (resultCode == RESULT_OK && data?.data != null)
                bacaFileCadangan(data.data!!)
        }
        if (requestCode == 2002) {
            if (resultCode == RESULT_OK) nyalakanTunnel()
            else {
                vpnDimintaNyala = false; vpnSibuk = false
                vpnStatus = "izinDitolak"
                segarkanKartuVpn()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 3003) {
            val req = permintaanIzinWeb
            permintaanIzinWeb = null
            if (req != null) {
                val diberikan = mutableListOf<String>()
                for (res in req.resources) {
                    val izin = when (res) {
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                            Manifest.permission.RECORD_AUDIO
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                            Manifest.permission.CAMERA
                        else -> null
                    }
                    if (izin != null &&
                        checkSelfPermission(izin) == PackageManager.PERMISSION_GRANTED)
                        diberikan.add(res)
                }
                if (diberikan.isEmpty()) req.deny()
                else req.grant(diberikan.toTypedArray())
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val wv = webView
        when {
            tabAktif == Tab.CHAT && wv != null && wv.canGoBack() -> wv.goBack()
            tabAktif == Tab.CHAT -> kembaliKeDaftar()
            tabAktif != Tab.AKUN ->
                pindahTab(if (akunAktif != null) Tab.CHAT else Tab.AKUN)
            else -> super.onBackPressed()
        }
    }


    // ---------- Kerangka navigasi bawah 5 tab ----------
    // Tata letak terinspirasi referensi yang ploy kirim (Chat/Akun/File/
    // Privasi/Setelan); ikon dan kode digambar/ditulis sendiri.
    private fun bangunKerangka() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = latarLayar()
        }
        val isi = FrameLayout(this)
        for (tab in Tab.values()) {
            val wadah = FrameLayout(this).apply { visibility = View.GONE }
            wadahTab[tab] = wadah
            isi.addView(wadah, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        root.addView(isi, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(View(this).apply { setBackgroundColor(warnaGarisKartu) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        val bilah = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false; clipToPadding = false
            setBackgroundColor(warnaBilahBawah)
            setPadding(dp(6), dp(6), dp(6), dp(8))
        }
        val definisi = listOf(
            Tab.CHAT to ("Chat" to "ic_tab_chat"),
            Tab.AKUN to (s("Akun", "Accounts") to "ic_tab_akun"),
            Tab.FILE to ("File" to "ic_tab_file"),
            Tab.PRIVASI to (s("Privasi", "Privacy") to "ic_tab_privasi"),
            Tab.SETELAN to (s("Setelan", "Settings") to "ic_tab_setelan")
        )
        for ((tab, labelIkon) in definisi) {
            val (label, ikon) = labelIkon
            val tombol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                clipChildren = false; clipToPadding = false
                setPadding(dp(2), dp(6), dp(2), dp(4))
                isClickable = true; isFocusable = true
                contentDescription = s("Tab $label", "$label tab")
                setOnClickListener { pindahTab(tab) }
            }
            // Wadah ikon diberi ruang ekstra di kanan-atas agar lencana
            // merah tab Akun tampil utuh (lingkaran penuh, angka terbaca)
            // dan tidak terpotong batas ikon/tab.
            val ikonWadah = FrameLayout(this).apply {
                clipChildren = false; clipToPadding = false
            }
            ikonWadah.addView(ImageView(this).apply {
                setImageResource(resources.getIdentifier(ikon, "drawable", packageName))
            }, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            if (tab == Tab.AKUN) {
                val lencana = teks("", 11f, Color.WHITE, tebal = true).apply {
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(0xFFE5484D.toInt())
                        setStroke(dp(2), warnaBilahBawah)
                    }
                    visibility = View.GONE
                    minWidth = dp(19); minHeight = dp(19)
                    setPadding(dp(4), 0, dp(4), 0)
                    includeFontPadding = false
                }
                lencanaTabAkun = lencana
                ikonWadah.addView(lencana, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(19),
                    Gravity.TOP or Gravity.END))
            }
            tombol.addView(ikonWadah, LinearLayout.LayoutParams(dp(42), dp(32)))
            tombol.addView(teks(label, 11f, warnaTeksRedup).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, 0)
            })
            tombolTab[tab] = tombol
            bilah.addView(tombol, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(bilah)
        val luar = FrameLayout(this)
        luar.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        kerangkaLuar = luar
        setContentView(luar)
        segarkanTabChat()
        segarkanTabAkun()
    }

    private fun pindahTab(tab: Tab) {
        if (tabAktif == Tab.CHAT && tab != Tab.CHAT) {
            akunAktif?.let { simpanCookieAkun(it, paksa = true) }
            webView?.onPause()
        }
        tabAktif = tab
        for ((t, wadah) in wadahTab)
            wadah.visibility = if (t == tab) View.VISIBLE else View.GONE
        for ((t, tombol) in tombolTab) {
            val aktif = t == tab
            tombol.background = if (aktif) latarBulat(warnaPillAktif, 14) else null
            val ikon = (tombol.getChildAt(0) as FrameLayout).getChildAt(0) as ImageView
            ikon.setColorFilter(if (aktif) warnaAksen else warnaAbuStatus)
            val label = tombol.getChildAt(1) as TextView
            label.setTextColor(if (aktif) warnaTeks else warnaTeksRedup)
            label.setTypeface(label.typeface, if (aktif) Typeface.BOLD else Typeface.NORMAL)
        }
        if (tab == Tab.CHAT) akunAktif?.let {
            if (it.adaBaru || it.butuhPerhatian ||
                it.statusKerja == "selesai" || it.statusKerja == "nunggu") {
                it.adaBaru = false; it.butuhPerhatian = false
                if (it.statusKerja == "selesai" || it.statusKerja == "nunggu")
                    it.statusKerja = ""
                simpanDaftarAkun(); segarkanLencana()
            }
        }
        when (tab) {
            Tab.CHAT -> { segarkanTabChat(); webView?.onResume() }
            Tab.AKUN -> segarkanTabAkun()
            Tab.FILE -> segarkanTabFile()
            Tab.PRIVASI -> { segarkanTabPrivasi(); cekIpKeluar() }
            Tab.SETELAN -> segarkanTabSetelan()
        }
    }

    private fun judulTab(judul: String, sub: String): LinearLayout {
        val kolom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kolom.addView(teks(judul, 21f, warnaTeks, tebal = true))
        kolom.addView(teks(sub, 13.5f, warnaTeksRedup).apply {
            setPadding(0, dp(1), 0, 0)
        })
        kolom.addView(View(this).apply {
            background = latarGradasi(warnaAksen, warnaTeal, 2)
        }, LinearLayout.LayoutParams(dp(52), dp(3)).apply {
            topMargin = dp(12); bottomMargin = dp(14)
        })
        return kolom
    }

    private fun wadahGulirTab(judul: String, sub: String): Pair<LinearLayout, LinearLayout> {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = latarLayar()
            setPadding(dp(16), dp(20), dp(16), dp(14))
        }
        root.addView(judulTab(judul, sub))
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val kolom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(kolom)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return root to kolom
    }

    private fun kartuInfo(judul: String, isi: String): View {
        val kartu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = latarKartu(16)
            setPadding(dp(13), dp(11), dp(13), dp(11))
        }
        beriBayangan(kartu, 16, 2)
        kartu.addView(teks(judul, 15f, warnaTeks, tebal = true))
        kartu.addView(teks(isi, 13f, warnaTeksRedup).apply {
            setPadding(0, dp(4), 0, 0)
            setLineSpacing(0f, 1.3f)
        })
        return FrameLayout(this).apply {
            setPadding(dp(2), dp(2), dp(2), dp(8))
            addView(kartu)
        }
    }

    // ---------- Tab File: unduhan aplikasi ----------
    private fun catatUnduhan(id: Long, nama: String, mime: String?) {
        val prefs = getSharedPreferences("unduhan", MODE_PRIVATE)
        val arr = try { JSONArray(prefs.getString("daftar", "[]")) } catch (e: Exception) { JSONArray() }
        val baru = JSONArray()
        baru.put(JSONObject().put("id", id).put("nama", nama)
            .put("mime", mime ?: "").put("waktu", System.currentTimeMillis()))
        for (i in 0 until arr.length()) baru.put(arr.getJSONObject(i))
        prefs.edit().putString("daftar", baru.toString()).apply()
    }

    /** Catat unduhan blob/data yang sudah tersimpan (URI MediaStore/penyedia). */
    private fun catatUnduhanLokal(nama: String, mime: String, uri: Uri, ukuran: Long) {
        val prefs = getSharedPreferences("unduhan", MODE_PRIVATE)
        val arr = try { JSONArray(prefs.getString("daftar", "[]")) } catch (e: Exception) { JSONArray() }
        val baru = JSONArray()
        baru.put(JSONObject()
            .put("id", -System.currentTimeMillis())
            .put("nama", nama)
            .put("mime", mime)
            .put("uri", uri.toString())
            .put("ukuran", ukuran)
            .put("waktu", System.currentTimeMillis()))
        for (i in 0 until arr.length()) baru.put(arr.getJSONObject(i))
        prefs.edit().putString("daftar", baru.toString()).apply()
    }

    private fun daftarUnduhan(): List<JSONObject> {
        val raw = getSharedPreferences("unduhan", MODE_PRIVATE).getString("daftar", "[]")
        val arr = try { JSONArray(raw) } catch (e: Exception) { JSONArray() }
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    private fun formatUkuran(bita: Long): String = when {
        bita < 0 -> "—"
        bita < 1024 -> "$bita B"
        bita < 1024 * 1024 -> "${bita / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bita / 1048576.0)
    }

    private fun segarkanTabFile() {
        val wadah = wadahTab[Tab.FILE] ?: return
        wadah.removeAllViews()
        val (root, kolom) = wadahGulirTab("File", s("Unduhan dari aplikasi ini", "Downloads from this app"))
        val unduhan = daftarUnduhan()
        if (unduhan.isEmpty()) {
            kolom.addView(kartuInfo(s("Belum ada unduhan", "No downloads yet"),
                s("File yang kamu unduh dari Muse di aplikasi ini akan muncul " +
                "di sini dan tersimpan di folder Downloads HP.",
                "Files you download from Muse in this app will appear " +
                "here and are saved in your phone's Downloads folder.")))
        } else {
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val formatTanggal = SimpleDateFormat("d MMM yyyy, HH:mm",
                if (bahasa == "en") Locale.US else Locale("id", "ID"))
            for (u in unduhan) {
                val id = u.optLong("id")
                var status = "—"; var ukuran = -1L
                if (u.optString("uri").isNotBlank()) {
                    // Unduhan blob/data: sudah tersimpan saat dicatat.
                    status = s("Selesai", "Done")
                    ukuran = u.optLong("ukuran", -1L)
                } else try {
                    dm.query(Query().setFilterById(id)).use { kursor ->
                        if (kursor.moveToFirst()) {
                            val st = kursor.getInt(kursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_STATUS))
                            status = when (st) {
                                DownloadManager.STATUS_SUCCESSFUL -> s("Selesai", "Done")
                                DownloadManager.STATUS_RUNNING -> s("Mengunduh…", "Downloading…")
                                DownloadManager.STATUS_PENDING -> s("Menunggu…", "Waiting…")
                                DownloadManager.STATUS_PAUSED -> s("Jeda", "Paused")
                                else -> s("Gagal", "Failed")
                            }
                            ukuran = kursor.getLong(kursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        } else status = s("Tidak ditemukan", "Not found")
                    }
                } catch (e: Exception) { /* status tetap — */ }
                val tanggal = formatTanggal.format(Date(u.optLong("waktu")))
                kolom.addView(kartuInfo(u.optString("nama", "File"),
                    "$status • ${formatUkuran(ukuran)} • $tanggal").apply {
                    isClickable = true; isFocusable = true
                    setOnClickListener { menuFile(u) }
                })
            }
        }
        wadah.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun menuFile(u: JSONObject) {
        val id = u.optLong("id")
        val nama = u.optString("nama", "File")
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        // Unduhan blob/data memakai URI tersimpan; http memakai DownloadManager.
        val uri = u.optString("uri").takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            ?: try { dm.getUriForDownloadedFile(id) } catch (e: Exception) { null }
        val pilihan = if (uri != null)
            arrayOf(s("Buka", "Open"), s("Bagikan", "Share"), s("Hapus dari daftar", "Remove from list"))
        else arrayOf(s("Hapus dari daftar", "Remove from list"))
        AlertDialog.Builder(this, temaDialog())
            .setTitle(nama)
            .setItems(pilihan) { _, i ->
                when {
                    uri != null && i == 0 -> try {
                        startActivity(Intent(Intent.ACTION_VIEW).apply {
                            // MIME APK dipastikan agar file .apk bisa diinstall.
                            setDataAndType(uri, UnduhanLogika.mimeAkhir(
                                nama, u.optString("mime")))
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                    } catch (e: Exception) {
                        Toast.makeText(this, s("Tidak ada aplikasi untuk membuka file ini", "No app can open this file"),
                            Toast.LENGTH_SHORT).show()
                    }
                    uri != null && i == 1 -> try {
                        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = UnduhanLogika.mimeAkhir(nama, u.optString("mime"))
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }, s("Bagikan file", "Share file")))
                    } catch (e: Exception) {
                        Toast.makeText(this, s("Gagal membagikan file", "Failed to share the file"), Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        val prefs = getSharedPreferences("unduhan", MODE_PRIVATE)
                        val sisa = JSONArray()
                        for (lain in daftarUnduhan())
                            if (lain.optLong("id") != id) sisa.put(lain)
                        prefs.edit().putString("daftar", sisa.toString()).apply()
                        segarkanTabFile()
                    }
                }
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    // ---------- Tab Privasi ----------
    private fun segarkanTabPrivasi() {
        val wadah = wadahTab[Tab.PRIVASI] ?: return
        wadah.removeAllViews()
        val (root, kolom) = wadahGulirTab(s("Privasi", "Privacy"), s("VPN dan isolasi akun", "VPN and account isolation"))
        kolom.addView(FrameLayout(this).apply {
            setPadding(dp(2), dp(2), dp(2), dp(8))
            addView(kartuVpn())
        })
        kolom.addView(kartuInfo(s("IP keluar saat ini", "Current exit IP"),
            (ipKeluarTerakhir ?: "—") + (if (vpnStatus == "tersambung")
                s("\nIP ini yang dilihat situs dari aplikasi ini (lewat WARP).",
                    "\nThis is the IP sites see from this app (via WARP).")
            else s("\nVPN mati, jadi ini IP asli koneksimu.",
                "\nThe VPN is off, so this is your real connection IP.")) +
            s("\nIP ini dicek dengan menghubungi api.ipify.org; " +
                "hanya alamat IP keluar yang terlihat oleh layanan itu.",
                "\nThis IP is checked by contacting api.ipify.org; " +
                "only your exit IP address is visible to that service.")))
        kolom.addView(kartuInfo(s("Hanya aplikasi ini", "This app only"),
            s("Saat VPN menyala, hanya trafik AkunDeck yang masuk " +
            "tunnel. Aplikasi lain di HP tidak ikut. Negara/IP keluar " +
            "mengikuti jaringan Cloudflare dan tidak bisa dipilih.",
            "When the VPN is on, only AkunDeck traffic goes through " +
            "the tunnel. Other apps on your phone are not included. The exit " +
            "country/IP follows Cloudflare's network and cannot be chosen.")))
        kolom.addView(kartuInfo(s("Isolasi akun", "Account isolation"),
            s("Cookie login tiap akun disimpan terpisah dan terenkripsi di HP " +
            "(kuncinya di AndroidKeyStore, tidak ikut backup). Pindah akun " +
            "menukar cookie-nya, jadi login tiap akun tidak tercampur.",
            "Each account's login cookies are stored separately and encrypted " +
            "on this phone (key in AndroidKeyStore, not backed up). Switching " +
            "accounts swaps the cookies, so logins never mix.")))
        kolom.addView(kartuInfo(s("Statistik lokal", "Local statistics"),
            s("Berapa kali tiap akun dibuka dan kapan terakhir aktif hanya " +
            "dicatat di HP ini untuk urutan \"Paling sering dibuka\". " +
            "Statistik ini tidak dikirim ke mana pun.",
            "How often each account is opened and when it was last active " +
            "is recorded only on this phone for the \"Most opened\" order. " +
            "These statistics are not sent anywhere.")))
        kolom.addView(kartuInfo(s("Mode hemat baterai", "Battery saver"),
            labelHematBaterai() + s(
            "\nSaat aktif, pemantauan status dicek tiap 60 detik dan " +
            "animasi titik status mati. Atur di Setelan.",
            "\nWhile active, status checks run every 60 seconds and the " +
            "status dot animation is off. Adjust it in Settings.")))
        kolom.addView(kartuInfo(s("Tentang AkunDeck", "About AkunDeck"),
            s("Bukan aplikasi resmi Meta. AkunDeck adalah aplikasi buatan " +
            "sendiri untuk membuka banyak akun Muse; login tetap terjadi " +
            "di halaman muse.ai.",
            "Not an official Meta app. AkunDeck is a homemade app for " +
            "opening many Muse accounts; sign-in still happens on muse.ai.")))
        wadah.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    // ---------- Tab Setelan ----------
    private fun segarkanTabSetelan() {
        val wadah = wadahTab[Tab.SETELAN] ?: return
        wadah.removeAllViews()
        val (root, kolom) = wadahGulirTab(s("Setelan", "Settings"), s("Pengaturan aplikasi", "App settings"))
        kolom.addView(barisSetelan(s("Bahasa", "Language"),
            if (bahasa == "en") "English" else "Bahasa Indonesia") {
            dialogPilihBahasa()
        })
        kolom.addView(barisSetelan(s("Ulangi tour", "Replay tour"),
            s("Panduan singkat memakai aplikasi", "A short guide to using the app")) {
            tampilkanTour()
        })
        kolom.addView(barisSetelan(s("Tentang aplikasi", "About"),
            s("AkunDeck versi ${versiAplikasi()}  •  Bukan aplikasi resmi Meta",
                "AkunDeck version ${versiAplikasi()}  •  Not an official Meta app")) {
            AlertDialog.Builder(this, temaDialog())
                .setTitle(s("Tentang aplikasi", "About"))
                .setMessage(s("AkunDeck versi ${versiAplikasi()}\n\nBanyak akun Muse dalam satu " +
                    "aplikasi, tiap akun login terpisah. Aplikasi buatan sendiri. " +
                    "Bukan aplikasi resmi Meta.",
                    "AkunDeck version ${versiAplikasi()}\n\nMany Muse accounts in one " +
                    "app, each signed in separately. A homemade app, " +
                    "Not an official Meta app."))
                .setPositiveButton(s("Tutup", "Close"), null).show()
        })
        kolom.addView(barisSetelan(s("Izin aplikasi", "App permissions"),
            s("Internet, jaringan, VPN, mikrofon/kamera bila dipakai",
                "Internet, network, VPN, mic/camera when used")) {
            AlertDialog.Builder(this, temaDialog())
                .setTitle(s("Izin aplikasi", "App permissions"))
                .setMessage(s("Internet dan status jaringan untuk membuka muse.ai, " +
                    "izin VPN Android yang diminta sistem saat pertama kali VPN " +
                    "dinyalakan, dan mikrofon/kamera yang hanya diminta saat " +
                    "kamu memakai voice note/kamera di Muse. Tidak ada izin " +
                    "kontak, SMS, atau membaca file HP.",
                    "Internet and network state to open muse.ai, the Android " +
                    "VPN permission the system asks for the first time the VPN " +
                    "is turned on, and mic/camera only when you use voice " +
                    "notes/camera in Muse. No contacts, SMS, or file-reading " +
                    "permissions."))
                .setPositiveButton(s("Tutup", "Close"), null).show()
        })
        kolom.addView(barisSetelan(s("Tema tampilan", "Theme"), labelTema()) {
            dialogPilihTema()
        })
        kolom.addView(barisSetelan(s("Cadangkan akun", "Back up accounts"),
            s("Simpan akun + login ke satu file terenkripsi",
                "Save accounts + logins to one encrypted file")) {
            dialogCadangkan()
        })
        kolom.addView(barisSetelan(s("Pulihkan cadangan", "Restore backup"),
            s("Masukkan akun dari file cadangan", "Import accounts from a backup file")) {
            mulaiPulihkan()
        })
        kolom.addView(barisSetelan(s("Cek pembaruan", "Check for updates"),
            s("Versi aplikasi ${versiAplikasi()}", "App version ${versiAplikasi()}")) {
            cekPembaruan()
        })
        kolom.addView(barisSetelan(s("Mode hemat baterai", "Battery saver"),
            labelHematBaterai()) {
            dialogPilihHematBaterai()
        })
        kolom.addView(barisSetelan(s("Hapus semua data akun", "Delete all account data"),
            s("Keluar dari semua akun di aplikasi ini", "Sign out of every account in this app"),
            bahaya = true) {
            dialogHapusSemuaData()
        })
        wadah.addView(root, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun barisSetelan(
        judul: String, sub: String, bahaya: Boolean = false, aksi: () -> Unit
    ): View {
        val baris = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = denganRipple(latarKartu(16), 16)
            setPadding(dp(13), dp(11), dp(10), dp(11))
            minimumHeight = dp(56)
            isClickable = true; isFocusable = true
            setOnClickListener { aksi() }
        }
        beriBayangan(baris, 16, 2)
        val kolom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kolom.addView(teks(judul, 15f,
            if (bahaya) warnaBahaya else warnaTeks, tebal = true))
        kolom.addView(teks(sub, 12.5f, warnaTeksRedup).apply {
            setPadding(0, dp(2), 0, 0)
        })
        baris.addView(kolom, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        baris.addView(teks("›", 22f, warnaTeksRedup).apply {
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(2), dp(3))
        })
        return FrameLayout(this).apply {
            setPadding(dp(2), dp(2), dp(2), dp(8))
            addView(baris)
        }
    }


    private fun dialogPilihBahasa() {
        val opsi = listOf("id" to "Bahasa Indonesia", "en" to "English")
        val terpilih = opsi.indexOfFirst { it.first == bahasa }.coerceAtLeast(0)
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Bahasa", "Language"))
            .setSingleChoiceItems(opsi.map { it.second }.toTypedArray(), terpilih) { d, i ->
                bahasa = opsi[i].first
                getSharedPreferences("akun", MODE_PRIVATE).edit()
                    .putString("bahasa", bahasa).apply()
                d.dismiss()
                val tab = tabAktif
                bangunKerangka()
                pindahTab(tab)
                segarkanLencana()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    // ---------- Tour awal ----------
    // Panduan 5 langkah menunjuk tab-tab utama. Muncul sekali untuk
    // instalasi baru; bisa diulang dari Setelan. Bahasa mengikuti pilihan.
    private fun tampilkanTour() {
        lapisanTour?.let { (it.parent as? ViewGroup)?.removeView(it) }
        val langkah = listOf(
            Triple(Tab.AKUN, "👋",
                s("Selamat datang di AkunDeck",
                    "Welcome to AkunDeck") to
                s("Di tab Akun, ketuk + Tambah Akun lalu login Muse sekali. " +
                    "Akun lain ditambah dengan cara yang sama — semua tetap login.",
                    "In the Accounts tab, tap + Add Account and sign in to Muse once. " +
                    "Add more accounts the same way — they all stay signed in.")),
            Triple(Tab.CHAT, "💬",
                s("Chat & pindah akun", "Chat & switch accounts") to
                s("Tab Chat membuka akun terakhirmu. Pindah akun dari tab Akun " +
                    "atau tombol Ganti akun di bar atas — tanpa login ulang.",
                    "The Chat tab opens your last account. Switch accounts from " +
                    "the Accounts tab or the Switch account button — no re-login.")),
            Triple(Tab.PRIVASI, "🛡️",
                s("VPN tinggal sakelar", "VPN is just a switch") to
                s("Di tab Privasi ada VPN Cloudflare WARP gratis yang sudah " +
                    "tersedia. Tinggal nyalakan atau matikan.",
                    "The Privacy tab has a free Cloudflare WARP VPN built in. " +
                    "Just turn it on or off.")),
            Triple(Tab.FILE, "📁",
                s("File unduhan", "Downloaded files") to
                s("File yang kamu unduh dari Muse muncul di tab File dan " +
                    "tersimpan di folder Downloads HP.",
                    "Files you download from Muse appear in the File tab and " +
                    "are saved in your phone's Downloads folder.")),
            Triple(Tab.SETELAN, "⚙️",
                s("Setelan & cadangan", "Settings & backup") to
                s("Di Setelan ada bahasa, tema, dan cadangan terenkripsi buat " +
                    "pindah HP. Tour ini bisa diulang dari sana. Selamat memakai!",
                    "Settings has language, theme, and an encrypted backup for " +
                    "moving phones. You can replay this tour there. Enjoy!"))
        )
        var indeks = 0
        val lapisan = FrameLayout(this).apply {
            setBackgroundColor(0xB3000000.toInt())
            isClickable = true
        }
        lapisanTour = lapisan
        fun gambar() {
            lapisan.removeAllViews()
            val (tab, emoji, judulIsi) = langkah[indeks]
            pindahTab(tab)
            val kartu = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = latarKartu(20)
                setPadding(dp(20), dp(18), dp(20), dp(16))
            }
            beriBayangan(kartu, 20, 6)
            kartu.addView(teks(emoji, 30f, warnaTeks).apply { gravity = Gravity.CENTER })
            kartu.addView(teks(judulIsi.first, 18f, warnaTeks, tebal = true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(6))
            })
            kartu.addView(teks(judulIsi.second, 14f, warnaTeksRedup).apply {
                gravity = Gravity.CENTER; setLineSpacing(0f, 1.3f)
            })
            // Titik indikator langkah
            val titikBaris = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(14))
            }
            for (i in langkah.indices) titikBaris.addView(View(this).apply {
                background = latarLingkaran(
                    if (i == indeks) warnaAksen else warnaAbuStatus)
            }, LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                leftMargin = dp(4); rightMargin = dp(4)
            })
            kartu.addView(titikBaris)
            val tombolBaris = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            tombolBaris.addView(teks(s("Lewati", "Skip"), 15f, warnaTeksRedup,
                tebal = true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(12), dp(16), dp(12))
                minHeight = dp(48)
                isClickable = true; isFocusable = true
                setOnClickListener { tutupTour() }
            })
            tombolBaris.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            val terakhir = indeks == langkah.size - 1
            tombolBaris.addView(teks(
                if (terakhir) s("Selesai", "Done") else s("Lanjut", "Next"),
                16f, Color.WHITE, tebal = true).apply {
                gravity = Gravity.CENTER
                background = denganRipple(
                    latarGradasi(warnaAksen, warnaAksenGelap, 22), 22)
                setPadding(dp(26), dp(12), dp(26), dp(12))
                minHeight = dp(48)
                isClickable = true; isFocusable = true
                setOnClickListener {
                    if (terakhir) tutupTour() else { indeks++; gambar() }
                }
            })
            kartu.addView(tombolBaris)
            lapisan.addView(kartu, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM).apply {
                leftMargin = dp(16); rightMargin = dp(16); bottomMargin = dp(96)
            })
        }
        kerangkaLuar?.addView(lapisan, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        gambar()
    }

    private fun tutupTour() {
        lapisanTour?.let { (it.parent as? ViewGroup)?.removeView(it) }
        lapisanTour = null
        getSharedPreferences("akun", MODE_PRIVATE).edit()
            .putBoolean("tourSelesai", true).apply()
        pindahTab(if (akunAktif != null) Tab.CHAT else Tab.AKUN)
    }

    private fun versiAplikasi(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Exception) { "?" }

    private fun labelTema(): String = when (modeTema) {
        "terang" -> s("Terang", "Light")
        "ikut" -> s("Ikut HP", "Follow phone")
        else -> s("Gelap", "Dark")
    }

    private fun dialogPilihTema() {
        val opsi = listOf("gelap" to s("Gelap", "Dark"), "terang" to s("Terang", "Light"),
            "ikut" to s("Ikut HP", "Follow phone"))
        val terpilih = opsi.indexOfFirst { it.first == modeTema }.coerceAtLeast(0)
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Tema tampilan", "Theme"))
            .setSingleChoiceItems(opsi.map { it.second }.toTypedArray(), terpilih) { d, i ->
                modeTema = opsi[i].first
                getSharedPreferences("akun", MODE_PRIVATE).edit()
                    .putString("tema", modeTema).apply()
                d.dismiss()
                terapkanTemaBaru()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    // ---------- Cadangan terenkripsi ----------
    // File cadangan berisi daftar akun + cookie sesi, dienkripsi AES-GCM
    // dengan kunci turunan kata sandi pengguna (PBKDF2, salt acak).
    // Kata sandi tidak disimpan. File ini setara kata sandi: siapa pun yang
    // memegang file + kata sandinya bisa masuk ke akun-akun di dalamnya.

    private fun inputKataSandi(petunjuk: String): EditText = inputDialog().apply {
        hint = petunjuk
        inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_PASSWORD
    }

    private fun dialogCadangkan() {
        if (akunList.isEmpty()) {
            Toast.makeText(this, s("Belum ada akun untuk dicadangkan", "No accounts to back up yet"),
                Toast.LENGTH_SHORT).show()
            return
        }
        val input1 = inputKataSandi(s("Kata sandi cadangan (min. 6 karakter)", "Backup password (min. 6 characters)"))
        val input2 = inputKataSandi(s("Ulangi kata sandi", "Repeat the password"))
        val kolom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(2))
        }
        kolom.addView(input1, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        kolom.addView(input2, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Cadangkan akun", "Back up accounts"))
            .setMessage(s("File cadangan berisi sesi login akunmu. Jaga file ini " +
                "seperti kata sandi. Kata sandi cadangan tidak disimpan — " +
                "kalau lupa, cadangan tidak bisa dibuka.",
                "The backup file contains your accounts' login sessions. Guard it " +
                "like a password. The backup password is not stored — " +
                "if you forget it, the backup cannot be opened."))
            .setView(kolom)
            .setPositiveButton(s("Pilih tempat simpan", "Choose where to save")) { _, _ ->
                val sandi = input1.text.toString()
                when {
                    sandi.length < 6 -> Toast.makeText(this,
                        s("Kata sandi minimal 6 karakter", "Password must be at least 6 characters"),
                        Toast.LENGTH_LONG).show()
                    sandi != input2.text.toString() -> Toast.makeText(this,
                        s("Kata sandi tidak sama, coba lagi", "Passwords do not match, try again"),
                        Toast.LENGTH_LONG).show()
                    else -> {
                        kataSandiCadanganTertunda = sandi
                        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/octet-stream"
                            putExtra(Intent.EXTRA_TITLE,
                                "akundeck-cadangan.mmak")
                        }
                        try { startActivityForResult(intent, 4001) }
                        catch (e: Exception) {
                            kataSandiCadanganTertunda = null
                            Toast.makeText(this, s("Tidak bisa membuka pemilih file", "Cannot open the file picker"),
                                Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    /** Snapshot cookie akun aktif saat ini (main thread), untuk cadangan. */
    private fun snapshotCookieSekarang(): Map<String, String> {
        val cm = CookieManager.getInstance()
        cm.flush()
        val hasil = LinkedHashMap<String, String>()
        for (url in urlCookie) {
            val c = cm.getCookie(url)
            if (!c.isNullOrBlank()) hasil[url] = c
        }
        return hasil
    }

    private fun tulisCadangan(uri: Uri, kataSandi: String) {
        val snapshotAktif = akunAktif?.let { it.id to snapshotCookieSekarang() }
        val akunSalin = akunList.map {
            Akun(it.id, it.nama, it.warna, it.pin, it.terakhirDibuka,
                it.adaBaru, it.butuhPerhatian, it.grup, tidur = it.tidur,
                jumlahDibuka = it.jumlahDibuka)
        }
        val grupSalin = grupList.toList()
        bgExecutor.execute {
            try {
                val arrAkun = JSONArray()
                for (a in akunSalin) {
                    var cookie = bacaCookieAkun(a) ?: emptyMap()
                    if (snapshotAktif != null && snapshotAktif.first == a.id)
                        cookie = BrankasLogika.gabungSnapshot(cookie, snapshotAktif.second)
                    val objCookie = JSONObject()
                    for ((url, isi) in cookie) objCookie.put(url, isi)
                    arrAkun.put(JSONObject()
                        .put("id", a.id).put("nama", a.nama).put("warna", a.warna)
                        .put("pin", a.pin).put("grup", a.grup).put("tidur", a.tidur)
                        .put("terakhirDibuka", a.terakhirDibuka)
                        .put("jumlahDibuka", a.jumlahDibuka)
                        .put("cookie", objCookie))
                }
                val muatan = JSONObject()
                    .put("versi", 1)
                    .put("dibuat", System.currentTimeMillis())
                    .put("grup", JSONArray(grupSalin))
                    .put("akun", arrAkun)
                    .toString()
                val isiFile = CadanganLogika.enkripsi(muatan, kataSandi)
                contentResolver.openOutputStream(uri, "wt")?.use {
                    it.write(isiFile.toByteArray(Charsets.UTF_8))
                } ?: throw Exception("tidak bisa menulis file")
                handlerUtama.post {
                    Toast.makeText(this,
                        s("Cadangan tersimpan (${akunSalin.size} akun)",
                            "Backup saved (${akunSalin.size} accounts)"),
                        Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                handlerUtama.post {
                    Toast.makeText(this, s("Gagal membuat cadangan, coba lagi", "Failed to create the backup, try again"),
                        Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun mulaiPulihkan() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try { startActivityForResult(intent, 4002) }
        catch (e: Exception) {
            Toast.makeText(this, s("Tidak bisa membuka pemilih file", "Cannot open the file picker"),
                Toast.LENGTH_LONG).show()
        }
    }

    private fun bacaFileCadangan(uri: Uri) {
        bgExecutor.execute {
            val isi = try {
                contentResolver.openInputStream(uri)?.use {
                    String(it.readBytes(), Charsets.UTF_8)
                }
            } catch (e: Exception) { null }
            handlerUtama.post {
                if (isi.isNullOrBlank() ||
                    !isi.trimStart().startsWith(CadanganLogika.PENANDA)) {
                    Toast.makeText(this,
                        s("File itu bukan cadangan AkunDeck",
                            "That file is not an AkunDeck backup"),
                        Toast.LENGTH_LONG).show()
                } else {
                    isiCadanganTertunda = isi
                    dialogKataSandiPulihkan()
                }
            }
        }
    }

    private fun dialogKataSandiPulihkan() {
        val input = inputKataSandi(s("Kata sandi cadangan", "Backup password"))
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Pulihkan cadangan", "Restore backup"))
            .setMessage(s("Masukkan kata sandi yang dipakai saat cadangan dibuat.",
                "Enter the password used when the backup was created."))
            .setView(bungkusInput(input))
            .setPositiveButton(s("Buka cadangan", "Open backup")) { _, _ ->
                val isi = isiCadanganTertunda ?: return@setPositiveButton
                val sandi = input.text.toString()
                bgExecutor.execute {
                    val muatan = CadanganLogika.dekripsi(isi, sandi)
                    handlerUtama.post {
                        if (muatan == null) {
                            Toast.makeText(this,
                                s("Kata sandi salah atau file cadangan rusak",
                                    "Wrong password or the backup file is damaged"),
                                Toast.LENGTH_LONG).show()
                        } else {
                            isiCadanganTertunda = null
                            konfirmasiPulihkan(muatan)
                        }
                    }
                }
            }
            .setNegativeButton(s("Batal", "Cancel")) { _, _ -> isiCadanganTertunda = null }
            .show()
    }

    private fun konfirmasiPulihkan(muatan: String) {
        val akar = try { JSONObject(muatan) } catch (e: Exception) { null }
        val arrAkun = akar?.optJSONArray("akun")
        if (akar == null || arrAkun == null || arrAkun.length() == 0) {
            Toast.makeText(this, s("Isi cadangan tidak terbaca", "Backup contents cannot be read"),
                Toast.LENGTH_LONG).show()
            return
        }
        var baru = 0; var menimpa = 0
        for (i in 0 until arrAkun.length()) {
            val id = arrAkun.getJSONObject(i).optString("id")
            if (akunList.any { it.id == id }) menimpa++ else baru++
        }
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Pulihkan ${arrAkun.length()} akun?", "Restore ${arrAkun.length()} accounts?"))
            .setMessage(s("$baru akun baru ditambahkan" +
                (if (menimpa > 0) " dan $menimpa akun yang sudah ada akan " +
                    "ditimpa (nama, grup, dan login-nya diganti dari cadangan)"
                else "") +
                ". Akun lain di aplikasi ini tidak dihapus.",
                "$baru new accounts will be added" +
                (if (menimpa > 0) " and $menimpa existing accounts will be " +
                    "overwritten (name, group, and login replaced from the backup)"
                else "") +
                ". Other accounts in this app are not deleted."))
            .setPositiveButton(s("Pulihkan", "Restore")) { _, _ -> terapkanPulihkan(akar) }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    private fun terapkanPulihkan(akar: JSONObject) {
        val arrGrup = akar.optJSONArray("grup")
        if (arrGrup != null) for (i in 0 until arrGrup.length()) {
            val nama = arrGrup.optString(i).trim()
            if (nama.isNotBlank() && nama !in grupList) grupList.add(nama)
        }
        val arrAkun = akar.getJSONArray("akun")
        val dipulihkan = mutableListOf<Pair<Akun, Map<String, String>>>()
        for (i in 0 until arrAkun.length()) {
            val o = arrAkun.getJSONObject(i)
            val id = o.optString("id").ifBlank { UUID.randomUUID().toString() }
            val grup = o.optString("grup", "")
            if (grup.isNotBlank() && grup !in grupList) grupList.add(grup)
            val ada = akunList.firstOrNull { it.id == id }
            val akun = if (ada != null) {
                ada.nama = o.optString("nama", ada.nama)
                ada.pin = o.optBoolean("pin", ada.pin)
                ada.tidur = o.optBoolean("tidur", ada.tidur)
                ada.grup = grup
                ada.terakhirDibuka = o.optLong("terakhirDibuka", ada.terakhirDibuka)
                ada.jumlahDibuka = maxOf(ada.jumlahDibuka,
                    o.optInt("jumlahDibuka", ada.jumlahDibuka))
                ada
            } else Akun(id, o.optString("nama", "Akun"), o.optInt("warna", akunList.size),
                pin = o.optBoolean("pin", false),
                terakhirDibuka = o.optLong("terakhirDibuka", 0L),
                grup = grup, tidur = o.optBoolean("tidur", false),
                jumlahDibuka = o.optInt("jumlahDibuka", 0))
                .also { akunList.add(it) }
            val objCookie = o.optJSONObject("cookie") ?: JSONObject()
            val cookie = LinkedHashMap<String, String>()
            val kunci = objCookie.keys()
            while (kunci.hasNext()) {
                val url = kunci.next()
                val isi = objCookie.optString(url)
                if (isi.isNotBlank()) cookie[url] = isi
            }
            dipulihkan.add(akun to cookie)
        }
        simpanGrup(); simpanDaftarAkun()
        val aktifDipulihkan = dipulihkan.any { it.first.id == akunAktif?.id }
        bgExecutor.execute {
            for ((akun, cookie) in dipulihkan) {
                if (cookie.isNotEmpty()) {
                    try {
                        tulisCookieTerenkripsi(akun, BrankasLogika.serialisasiV2(cookie))
                    } catch (e: Exception) { /* akun tetap masuk, login mungkin kosong */ }
                } else {
                    // Cadangan tanpa cookie: login lama harus ikut terhapus,
                    // sesuai teks konfirmasi "login diganti dari cadangan".
                    fileCookie(akun).delete()
                    File(filesDir, "cookie_${akun.id}.bak").delete()
                    File(filesDir, "cookie_${akun.id}.tmp").delete()
                }
                statusLoginCache[akun.id] = BrankasLogika.punyaSesiMuse(cookie)
                hashCookieTerakhir.remove(akun.id)
            }
            handlerUtama.post {
                Toast.makeText(this,
                    s("Cadangan dipulihkan (${dipulihkan.size} akun)",
                        "Backup restored (${dipulihkan.size} accounts)"),
                    Toast.LENGTH_LONG).show()
                if (aktifDipulihkan) {
                    // Muat ulang akun aktif dengan cookie hasil pulihan, tanpa
                    // menyimpan cookie lama di atasnya.
                    val aktif = akunAktif
                    akunAktif = null
                    webViewAkunId = null
                    if (aktif != null) bukaAkun(aktif)
                } else {
                    segarkanTabAkun()
                }
            }
        }
    }

    // ---------- Cek pembaruan ----------
    private fun cekPembaruan() {
        if (REPO_GITHUB.isBlank()) {
            AlertDialog.Builder(this, temaDialog())
                .setTitle(s("Cek pembaruan", "Check for updates"))
                .setMessage(s("Versi aplikasi kamu ${versiAplikasi()}.\n\n" +
                    "Rilis publik belum tersedia, jadi belum ada tempat " +
                    "memeriksa versi baru. Nanti setelah dirilis di GitHub, " +
                    "tombol ini akan memeriksa versi terbaru dari sana.",
                    "Your app version is ${versiAplikasi()}.\n\n" +
                    "No public release is available yet, so there is nowhere " +
                    "to check for a new version. Once it is released on GitHub, " +
                    "this button will check the latest version there."))
                .setPositiveButton(s("Tutup", "Close"), null)
                .show()
            return
        }
        Toast.makeText(this, s("Memeriksa pembaruan…", "Checking for updates…"), Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val koneksi = URL(
                    "https://api.github.com/repos/$REPO_GITHUB/releases/latest")
                    .openConnection() as HttpURLConnection
                koneksi.connectTimeout = 10000
                koneksi.readTimeout = 10000
                koneksi.setRequestProperty("Accept", "application/vnd.github+json")
                koneksi.setRequestProperty("User-Agent", "AkunDeck")
                val respons = koneksi.inputStream.bufferedReader().readText()
                val obj = JSONObject(respons)
                val tag = obj.optString("tag_name").removePrefix("v")
                val urlRilis = obj.optString("html_url")
                handlerUtama.post {
                    val adaBaru = bandingVersi(tag, versiAplikasi()) > 0
                    AlertDialog.Builder(this, temaDialog())
                        .setTitle(if (adaBaru) s("Ada versi baru: $tag", "New version available: $tag")
                            else s("Sudah versi terbaru", "Already up to date"))
                        .setMessage(s("Versi kamu ${versiAplikasi()}, " +
                            "versi rilis terbaru $tag.",
                            "Your version is ${versiAplikasi()}, " +
                            "the latest release is $tag."))
                        .setPositiveButton(
                            if (adaBaru) s("Buka halaman rilis", "Open release page")
                            else s("Tutup", "Close")) { _, _ ->
                            if (adaBaru && urlRilis.isNotBlank())
                                bukaHalamanDalamAplikasi(urlRilis)
                        }
                        .setNegativeButton(if (adaBaru) s("Nanti saja", "Later") else null, null)
                        .show()
                }
            } catch (e: Exception) {
                handlerUtama.post {
                    Toast.makeText(this,
                        s("Gagal memeriksa pembaruan. Cek koneksi internet.",
                            "Failed to check for updates. Check your internet connection."),
                        Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    /** Bandingkan versi; logika murninya di RilisLogika (teruji unit). */
    private fun bandingVersi(a: String, b: String): Int =
        RilisLogika.bandingVersi(a, b)

    /** Buka halaman (mis. rilis GitHub) tetap di dalam aplikasi. */
    private fun bukaHalamanDalamAplikasi(url: String) {
        halamanSementaraUrl = url
        pindahTab(Tab.CHAT)
        segarkanTabChat()
        val wv = webView ?: buatWebView().also { webView = it }
        segarkanTabChat()
        urlHalamanTerakhir = url
        wv.loadUrl(url)
    }

    private fun dialogHapusSemuaData() {
        AlertDialog.Builder(this, temaDialog())
            .setTitle(s("Hapus semua data akun?", "Delete all account data?"))
            .setMessage(s("Semua akun keluar dari aplikasi ini dan login-nya dihapus " +
                "dari HP. Kamu harus login ulang untuk tiap akun. Akun Muse-nya " +
                "sendiri tidak terhapus. Daftar unduhan di tab File ikut " +
                "dikosongkan; file unduhannya sendiri dan konfigurasi VPN tetap ada.",
                "Every account is signed out of this app and its login is removed " +
                "from this phone. You will have to sign in again for each account. " +
                "The Muse accounts themselves are not deleted. The download " +
                "list in the File tab is cleared too; the downloaded files " +
                "themselves and the VPN configuration stay."))
            .setPositiveButton(s("Hapus semua", "Delete all")) { _, _ ->
                for (akun in akunList) {
                    fileCookie(akun).delete()
                    File(filesDir, "cookie_${akun.id}.bak").delete()
                    File(filesDir, "cookie_${akun.id}.tmp").delete()
                }
                akunList.clear()
                grupList.clear()
                grupTerlipat.clear()
                simpanGrup()
                akunAktif = null
                webViewAkunId = null
                halamanSementaraUrl = null
                statusLoginCache.clear()
                hashCookieTerakhir.clear()
                judulTerakhir.clear()
                pencarianAkun = ""
                simpanDaftarAkun()
                getSharedPreferences("akun", MODE_PRIVATE).edit()
                    .remove("terakhir").apply()
                getSharedPreferences("unduhan", MODE_PRIVATE).edit().clear().apply()
                CookieManager.getInstance().removeAllCookies(null)
                // localStorage/IndexedDB situs ikut dibersihkan, bukan cuma cookie.
                try { WebStorage.getInstance().deleteAllData() }
                catch (e: Exception) { }
                webView?.clearCache(true)
                webView?.clearFormData()
                kosongkanWebView()
                segarkanTabChat()
                segarkanTabAkun()
                pindahTab(Tab.AKUN)
                Toast.makeText(this, s("Semua data akun dihapus", "All account data deleted"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(s("Batal", "Cancel"), null)
            .show()
    }

    override fun onPause() {
        super.onPause()
        diForeground = false
        if (diLayarWeb) {
            akunAktif?.let { simpanCookieAkun(it, paksa = true) }
            webView?.onPause()
        }
    }

    override fun onResume() {
        super.onResume()
        diForeground = true
        if (diLayarWeb) webView?.onResume()
    }

    // ---------- Lencana perhatian akun ----------
    // Sinyal yang dipakai (jujur, terbatas WebView tunggal): judul halaman
    // muse.ai akun aktif dipantau ringan tiap 15 detik saat aplikasi di
    // foreground, plus keberadaan tombol persetujuan (Approve/Setujui/
    // Izinkan) di halaman. Bila judul berubah atau tombol persetujuan
    // muncul selagi kamu TIDAK sedang melihat tab Chat, akun ditandai
    // "ada yang baru"/"butuh perhatian" dan lencana merah muncul di tab
    // Akun. Akun yang tidak aktif tidak bisa dipantau (halamannya tidak
    // dimuat), jadi tanda hanya untuk akun yang terakhir dibuka.
    private fun segarkanLencana() {
        val jumlah = akunList.count { !it.tidur && (it.adaBaru || it.butuhPerhatian) }
        lencanaTabAkun?.apply {
            visibility = if (jumlah > 0) View.VISIBLE else View.GONE
            text = jumlah.toString()
        }
    }

    private fun mulaiPemantauPerhatian() {
        tugasPemantau?.let { handlerUtama.removeCallbacks(it) }
        val tugas = object : Runnable {
            override fun run() {
                pantauPerhatian()
                handlerUtama.postDelayed(this,
                    if (hematBateraiAktif()) 60_000 else 15_000)
            }
        }
        tugasPemantau = tugas
        handlerUtama.postDelayed(tugas, 15_000)
    }

    private fun pantauPerhatian() {
        val wv = webView ?: return
        val akun = akunAktif ?: return
        if (!diForeground || akun.tidur) return
        if (wv.url?.contains("muse.ai") != true) return
        // Sinyal ringan yang sama: tombol persetujuan, tombol Stop/Berhenti,
        // dan indikator mengetik = agen lagi kerja.
        val js = "(function(){try{var b=document.querySelectorAll('button');" +
            "var a=false,k=false;for(var i=0;i<b.length&&i<300;i++){" +
            "var t=(b[i].textContent||'').trim().toLowerCase();" +
            "var l=(b[i].getAttribute('aria-label')||'').toLowerCase();" +
            "if(t==='approve'||t==='setujui'||t==='izinkan'||" +
            "t.indexOf('perlu persetujuan')>=0)a=true;" +
            "if(t==='stop'||t==='berhenti'||l.indexOf('stop')>=0||" +
            "l.indexOf('berhenti')>=0)k=true}" +
            "if(!k&&document.querySelector('[class*=typing i],[data-testid*=stop i]'))k=true;" +
            "return document.title+'\u0001'+(a?'1':'0')+'\u0001'+(k?'1':'0')" +
            "}catch(e){return document.title+'\u00010\u00010'}})()"
        wv.evaluateJavascript(js) { hasil ->
            try {
                if (hasil == null || hasil == "null") return@evaluateJavascript
                val teksHasil = JSONArray("[$hasil]").getString(0)
                val bagian = teksHasil.split("\u0001")
                val judul = bagian.getOrNull(0) ?: return@evaluateJavascript
                val adaTombolSetuju = bagian.getOrNull(1) == "1"
                val lagiKerja = bagian.getOrNull(2) == "1"
                val judulLama = judulTerakhir[akun.id]
                judulTerakhir[akun.id] = judul
                val statusLama = akun.statusKerja
                val statusBaru = when {
                    adaTombolSetuju -> "nunggu"
                    lagiKerja -> "kerja"
                    statusLama == "kerja" -> "selesai"
                    else -> statusLama
                }
                var berubah = false
                if (statusBaru != statusLama) {
                    akun.statusKerja = statusBaru
                    akun.statusWaktu = System.currentTimeMillis()
                    berubah = true
                    if (statusBaru == "selesai" && tabAktif != Tab.CHAT)
                        akun.adaBaru = true
                }
                if (tabAktif != Tab.CHAT) {
                    if (adaTombolSetuju && !akun.butuhPerhatian) {
                        akun.butuhPerhatian = true; berubah = true
                    }
                    if (judulLama != null && judulLama != judul && judul.isNotBlank()
                        && !akun.adaBaru) {
                        akun.adaBaru = true; berubah = true
                    }
                }
                if (berubah) {
                    simpanDaftarAkun()
                    segarkanLencana()
                    if (tabAktif == Tab.AKUN) segarkanDaftarKartu()
                }
            } catch (e: Exception) { /* pemantauan hanya bantuan */ }
        }
    }

    override fun onDestroy() {
        tugasPemantau?.let { handlerUtama.removeCallbacks(it) }
        tugasPemantau = null
        simpanCookieTertunda?.let { handlerUtama.removeCallbacks(it) }
        simpanCookieTertunda = null
        hentikanAnimatorDenyut()
        try { unregisterReceiver(penerimaUnduhanSelesai) } catch (e: Exception) { }
        webView?.destroy()
        webView = null
        bgExecutor.shutdown()
        super.onDestroy()
    }
}
