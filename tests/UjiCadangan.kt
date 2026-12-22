package com.ploy.musemultiakun

fun cekCadangan(nama: String, kondisi: Boolean) {
    if (!kondisi) throw AssertionError("GAGAL: $nama")
    println("OK: $nama")
}

fun main() {
    val isi = """{"versi":1,"akun":[{"nama":"Utama","cookie":{"https://muse.ai":"session=abc=123; tema=gelap"}}]}"""
    val sandi = "kata-sandi-rahasia"
    val file = CadanganLogika.enkripsi(isi, sandi)
    cekCadangan("penanda format", file.startsWith(CadanganLogika.PENANDA))
    cekCadangan("isi polos tidak bocor di file", !file.contains("session=abc"))
    cekCadangan("round-trip cadangan", CadanganLogika.dekripsi(file, sandi) == isi)
    cekCadangan("kata sandi salah -> null",
        CadanganLogika.dekripsi(file, "salah-total") == null)
    cekCadangan("file rusak -> null",
        CadanganLogika.dekripsi(file.dropLast(8), sandi) == null)
    cekCadangan("bukan file cadangan -> null",
        CadanganLogika.dekripsi("halo dunia", sandi) == null)
    val file2 = CadanganLogika.enkripsi(isi, sandi)
    cekCadangan("salt/iv acak: dua enkripsi berbeda", file != file2)
    cekCadangan("enkripsi kedua tetap bisa dibuka",
        CadanganLogika.dekripsi(file2, sandi) == isi)
    // Format baru menyimpan iterasi PBKDF2 600 ribu
    cekCadangan("iterasi tersimpan 600000",
        file.lines().getOrNull(1) == "600000" && CadanganLogika.ITERASI == 600_000)
    cekCadangan("iterasi di luar rentang ditolak",
        CadanganLogika.dekripsi(file.replaceFirst("600000", "5"), sandi) == null)

    // Cadangan format lama (4 baris, PBKDF2 120 ribu) tetap bisa dibuka
    val fileLama = run {
        val acak = java.security.SecureRandom()
        val salt = ByteArray(16).also { acak.nextBytes(it) }
        val iv = ByteArray(12).also { acak.nextBytes(it) }
        val spec = javax.crypto.spec.PBEKeySpec(sandi.toCharArray(), salt, 120_000, 256)
        val bahan = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(bahan, "AES"),
            javax.crypto.spec.GCMParameterSpec(128, iv))
        val enc = java.util.Base64.getEncoder()
        listOf(CadanganLogika.PENANDA, enc.encodeToString(salt),
            enc.encodeToString(iv),
            enc.encodeToString(cipher.doFinal(isi.toByteArray(Charsets.UTF_8))))
            .joinToString("\n")
    }
    cekCadangan("cadangan lama 120k tetap terbaca",
        CadanganLogika.dekripsi(fileLama, sandi) == isi)
    cekCadangan("cadangan lama sandi salah -> null",
        CadanganLogika.dekripsi(fileLama, "salah-total") == null)

    println("SEMUA UJI CADANGAN LULUS")
}
