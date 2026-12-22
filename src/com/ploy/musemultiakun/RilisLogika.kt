package com.ploy.musemultiakun

/**
 * Logika murni fitur rilis AkunDeck: perbandingan versi untuk cek
 * pembaruan GitHub.
 * Dipisah dari UI agar bisa diuji di JVM (tests/UjiRilis.kt).
 */
object RilisLogika {

    /**
     * Bandingkan versi "2.1" vs "2.10" (tag GitHub boleh berawalan "v",
     * boleh ada akhiran seperti "-beta"): positif bila [a] lebih baru
     * dari [b], negatif bila lebih lama, 0 bila sama.
     */
    fun bandingVersi(a: String, b: String): Int {
        fun bagian(v: String): List<Int> = v.trim().removePrefix("v")
            .removePrefix("V")
            .substringBefore("-").substringBefore("+")
            .split(".")
            .map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val pa = bagian(a)
        val pb = bagian(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val selisih = (pa.getOrNull(i) ?: 0) - (pb.getOrNull(i) ?: 0)
            if (selisih != 0) return selisih
        }
        return 0
    }

}
