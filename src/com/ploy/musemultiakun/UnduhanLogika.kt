package com.ploy.musemultiakun

import java.io.ByteArrayOutputStream
import java.net.URI

/**
 * Logika murni penamaan unduhan (tanpa Android) agar bisa diuji di JVM.
 *
 * Latar: lampiran muse.ai diunduh lewat URL blob:/data: hasil fetch
 * terautentikasi di halaman. DownloadManager Android hanya menerima
 * http/https, jadi URL seperti itu harus dibaca di dalam WebView
 * (lihat jembatan JS di MainActivity), bukan diteruskan apa adanya.
 */
object UnduhanLogika {

    /** Batas ukuran unduhan blob/data yang dibaca lewat WebView (64 MB). */
    const val BATAS_BLOB: Long = 64L * 1024 * 1024

    private val mimeDariEkstensi = mapOf(
        "apk" to "application/vnd.android.package-archive",
        "pdf" to "application/pdf",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "svg" to "image/svg+xml",
        "mp4" to "video/mp4",
        "mov" to "video/quicktime",
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "zip" to "application/zip",
        "txt" to "text/plain",
        "md" to "text/markdown",
        "json" to "application/json",
        "csv" to "text/csv",
        "html" to "text/html",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    )

    private val ekstensiDariMime = mapOf(
        "application/vnd.android.package-archive" to "apk",
        "application/pdf" to "pdf",
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "image/gif" to "gif",
        "image/webp" to "webp",
        "image/svg+xml" to "svg",
        "video/mp4" to "mp4",
        "video/quicktime" to "mov",
        "audio/mpeg" to "mp3",
        "audio/wav" to "wav",
        "audio/x-wav" to "wav",
        "audio/ogg" to "ogg",
        "application/zip" to "zip",
        "text/plain" to "txt",
        "text/markdown" to "md",
        "application/json" to "json",
        "text/csv" to "csv",
        "text/html" to "html"
    )

    /** Bersihkan nama file: buang jalur, karakter terlarang, titik/spasi tepi. */
    fun namaAman(nama: String?): String {
        var n = (nama ?: "").trim()
        n = n.substringAfterLast('/').substringAfterLast('\\')
        n = n.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
        n = n.trim().trim('.').trim()
        if (n.isBlank() || n == "." || n == "..") return "unduhan"
        if (n.length > 180) {
            val titik = n.lastIndexOf('.')
            n = if (titik > 0 && n.length - titik <= 12)
                n.substring(0, 180 - (n.length - titik)) + n.substring(titik)
            else n.substring(0, 180)
        }
        return n
    }

    fun ekstensi(nama: String): String =
        nama.substringAfterLast('.', "").lowercase()

    fun mimeDariNama(nama: String): String? = mimeDariEkstensi[ekstensi(nama)]

    /**
     * MIME akhir: nama .apk selalu MIME paket Android (agar bisa diinstall
     * dari tab File); MIME generik dari server diganti tebakan dari nama.
     */
    fun mimeAkhir(nama: String, mimeServer: String?): String {
        val dariNama = mimeDariNama(nama)
        if (ekstensi(nama) == "apk") return mimeDariEkstensi.getValue("apk")
        val m = (mimeServer ?: "").substringBefore(';').trim().lowercase()
        if (m.isBlank() || m == "application/octet-stream" || m == "binary/octet-stream")
            return dariNama ?: "application/octet-stream"
        return m
    }

    /** Nama dari header Content-Disposition, termasuk filename*=UTF-8''. */
    fun namaDariDisposition(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        Regex("filename\\*\\s*=\\s*UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
            .find(disposition)?.groupValues?.get(1)?.let {
                return namaAman(decode(it.trim().trim('"')))
            }
        Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .find(disposition)?.groupValues?.get(1)?.let { return namaAman(it) }
        Regex("filename\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE)
            .find(disposition)?.groupValues?.get(1)?.let {
                return namaAman(decode(it.trim().trim('"')))
            }
        return null
    }

    /**
     * Tebak nama file unduhan. Urutan: Content-Disposition, segmen jalur URL
     * terakhir yang ber-ekstensi, lalu "unduhan" + ekstensi dari MIME.
     * Tidak pernah menghasilkan download.bin.
     */
    fun tebakNama(url: String?, disposition: String?, mime: String?): String {
        namaDariDisposition(disposition)?.let {
            if (it != "unduhan") return lengkapiEkstensi(it, mime)
        }
        val jalur = (url ?: "").substringBefore('?').substringBefore('#')
        val segmen = decode(jalur.substringAfterLast('/'))
        if (segmen.isNotBlank() && ekstensi(segmen).isNotBlank() &&
            !segmen.startsWith("blob:") && !segmen.startsWith("data:"))
            return namaAman(segmen)
        val ext = ekstensiDariMime[(mime ?: "").substringBefore(';').trim().lowercase()]
        return if (ext != null) "unduhan.$ext" else "unduhan"
    }

    /** Nama tanpa ekstensi dilengkapi dari MIME bila dikenal. */
    fun lengkapiEkstensi(nama: String, mime: String?): String {
        val n = namaAman(nama)
        if (ekstensi(n).isNotBlank()) return n
        val ext = ekstensiDariMime[(mime ?: "").substringBefore(';').trim().lowercase()]
        return if (ext != null) "$n.$ext" else n
    }

    /**
     * Origin halaman yang boleh memakai jembatan unduhan blob:
     * hanya https://muse.ai dan subdomain-nya. Situs lain yang
     * dibuka di dalam aplikasi (mis. halaman rilis) ditolak.
     */
    fun originMuseSah(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return try {
            val uri = URI(url.trim())
            val host = uri.host?.lowercase() ?: return false
            uri.scheme?.lowercase() == "https" &&
                (host == "muse.ai" || host.endsWith(".muse.ai"))
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Dekode persen (%20 dst.) TANPA mengubah '+' menjadi spasi —
     * '+' pada nama file/jalur URL adalah plus sungguhan, bukan
     * spasi ala formulir (URLDecoder salah untuk konteks ini).
     */
    private fun decode(s: String): String {
        if (!s.contains('%')) return s
        return try {
            val keluar = ByteArrayOutputStream()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '%' && i + 2 < s.length) {
                    val hex = s.substring(i + 1, i + 3)
                    val nilai = hex.toIntOrNull(16)
                    if (nilai != null) {
                        keluar.write(nilai)
                        i += 3
                        continue
                    }
                }
                keluar.write(c.toString().toByteArray(Charsets.UTF_8))
                i++
            }
            String(keluar.toByteArray(), Charsets.UTF_8)
        } catch (e: Exception) {
            s
        }
    }
}
