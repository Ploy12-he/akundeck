package com.ploy.musemultiakun

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Logika murni cadangan terenkripsi (tanpa dependensi Android) agar bisa
 * diuji di JVM. Isi cadangan (daftar akun + cookie sesi) dienkripsi
 * AES-GCM dengan kunci turunan kata sandi pengguna (PBKDF2-HMAC-SHA256,
 * salt acak). Kata sandi tidak pernah disimpan di mana pun.
 *
 * Format file teks (baru):
 *   MMAK-CADANGAN-1
 *   <iterasi PBKDF2>
 *   <salt base64>
 *   <iv base64>
 *   <ciphertext base64>
 * Format lama (4 baris, tanpa iterasi) tetap bisa dibaca dengan
 * iterasi lama 120.000 agar cadangan lama tidak terkunci.
 */
object CadanganLogika {

    const val PENANDA = "MMAK-CADANGAN-1"
    const val ITERASI = 600_000
    private const val ITERASI_LAMA = 120_000
    private const val PANJANG_KUNCI_BIT = 256

    private fun kunciDariKataSandi(
        kataSandi: String, salt: ByteArray, iterasi: Int = ITERASI
    ): SecretKeySpec {
        val spec = PBEKeySpec(kataSandi.toCharArray(), salt, iterasi, PANJANG_KUNCI_BIT)
        val bahan = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        return SecretKeySpec(bahan, "AES")
    }

    /** Enkripsi teks polos menjadi isi file cadangan. */
    fun enkripsi(teksPolos: String, kataSandi: String): String {
        val acak = SecureRandom()
        val salt = ByteArray(16).also { acak.nextBytes(it) }
        val iv = ByteArray(12).also { acak.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kunciDariKataSandi(kataSandi, salt),
            GCMParameterSpec(128, iv))
        val sandi = cipher.doFinal(teksPolos.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return listOf(
            PENANDA,
            ITERASI.toString(),
            enc.encodeToString(salt),
            enc.encodeToString(iv),
            enc.encodeToString(sandi)
        ).joinToString("\n")
    }

    /**
     * Dekripsi isi file cadangan. Mengembalikan null bila format salah,
     * file rusak, atau kata sandi salah (tag GCM tidak cocok).
     */
    fun dekripsi(isiFile: String, kataSandi: String): String? {
        return try {
            val baris = isiFile.trim().lines().map { it.trim() }
            if (baris.isEmpty() || baris[0] != PENANDA) return null
            // Baru: 5 baris (iterasi tersimpan). Lama: 4 baris (120 ribu).
            val iterasi: Int
            val geser: Int
            when (baris.size) {
                5 -> {
                    iterasi = baris[1].toIntOrNull() ?: return null
                    if (iterasi !in 10_000..2_000_000) return null
                    geser = 1
                }
                4 -> { iterasi = ITERASI_LAMA; geser = 0 }
                else -> return null
            }
            val dec = Base64.getDecoder()
            val salt = dec.decode(baris[1 + geser])
            val iv = dec.decode(baris[2 + geser])
            val sandi = dec.decode(baris[3 + geser])
            if (salt.isEmpty() || iv.isEmpty() || sandi.isEmpty()) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,
                kunciDariKataSandi(kataSandi, salt, iterasi),
                GCMParameterSpec(128, iv))
            String(cipher.doFinal(sandi), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }
}
