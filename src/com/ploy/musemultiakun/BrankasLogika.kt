package com.ploy.musemultiakun

import java.util.Base64

/**
 * Logika murni brankas cookie (tanpa dependensi Android) agar bisa diuji
 * di JVM. Peta cookie: URL domain -> header cookie "nama=nilai; nama2=nilai2".
 */
object BrankasLogika {

    const val PENANDA_FORMAT_V2 = "MMK2"

    private val hostMuse = listOf("muse.ai", "www.muse.ai", "api.muse.ai")

    /** True bila peta mengandung cookie muse.ai yang tidak kosong. */
    fun punyaSesiMuse(cookie: Map<String, String>): Boolean =
        cookie.any { (url, isi) ->
            isi.isNotBlank() && isi.contains("=") &&
                hostMuse.any { host -> url == "https://$host" || url.endsWith(".$host") || url.contains("://$host") }
        }

    /**
     * Gabungkan snapshot baru ke sesi lama dengan pengaman anti-timpa-kosong:
     * - Bila snapshot baru TIDAK punya sesi muse.ai sedangkan sesi lama punya,
     *   snapshot baru ditolak (kembalikan sesi lama). Ini mencegah halaman
     *   login / snapshot kosong menghapus sesi yang masih bagus — penyebab
     *   ter-logout setelah update.
     * - Bila snapshot baru punya sesi muse.ai, entri barunya menang, tetapi
     *   domain lama yang tidak ada di snapshot baru tetap dipertahankan
     *   (cookie auth Google/Facebook/Apple tidak ikut hilang).
     * - Entri kosong di snapshot baru tidak pernah menghapus entri lama.
     */
    fun gabungSnapshot(
        lama: Map<String, String>,
        baru: Map<String, String>
    ): Map<String, String> {
        val baruBersih = baru.filterValues { it.isNotBlank() && it.contains("=") }
        if (!punyaSesiMuse(baruBersih) && punyaSesiMuse(lama)) return lama
        if (lama.isEmpty()) return baruBersih
        val hasil = LinkedHashMap(lama)
        for ((url, isi) in baruBersih) hasil[url] = isi
        return hasil
    }

    /** Serialisasi format v2: baris penanda + base64(url) TAB base64(cookie). */
    fun serialisasiV2(cookie: Map<String, String>): String {
        val enc = Base64.getEncoder()
        val sb = StringBuilder(PENANDA_FORMAT_V2)
        for ((url, isi) in cookie) {
            if (isi.isBlank()) continue
            sb.append('\n')
                .append(enc.encodeToString(url.toByteArray(Charsets.UTF_8)))
                .append('\t')
                .append(enc.encodeToString(isi.toByteArray(Charsets.UTF_8)))
        }
        return sb.toString()
    }

    /** Baca format v2; kembalikan null bila teks bukan format v2 yang valid. */
    fun bacaV2(teks: String): Map<String, String>? {
        val baris = teks.split('\n')
        if (baris.isEmpty() || baris[0].trim() != PENANDA_FORMAT_V2) return null
        val dec = Base64.getDecoder()
        val hasil = LinkedHashMap<String, String>()
        for (i in 1 until baris.size) {
            val b = baris[i].trim()
            if (b.isEmpty()) continue
            val bagian = b.split('\t')
            if (bagian.size != 2) return null
            try {
                val url = String(dec.decode(bagian[0]), Charsets.UTF_8)
                val isi = String(dec.decode(bagian[1]), Charsets.UTF_8)
                if (isi.isNotBlank()) hasil[url] = isi
            } catch (e: Exception) {
                return null
            }
        }
        return hasil
    }

    /** Pecah header cookie menjadi pasangan "nama=nilai" yang valid. */
    fun pasanganCookie(header: String): List<String> =
        header.split(';').map { it.trim() }.filter { it.contains('=') && it.substringBefore('=').isNotBlank() }
}
