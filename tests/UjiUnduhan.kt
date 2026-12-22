package com.ploy.musemultiakun

fun cekUnduh(nama: String, kondisi: Boolean) {
    if (!kondisi) throw AssertionError("GAGAL: $nama")
    println("OK: $nama")
}

fun main() {
    // Nama dari Content-Disposition (jalur tombol Unduh pratinjau lampiran)
    cekUnduh("disposition filename berkutip",
        UnduhanLogika.tebakNama("blob:https://muse.ai/abc",
            "attachment; filename=\"muse-multi-akun.apk\"",
            "application/vnd.android.package-archive") == "muse-multi-akun.apk")
    cekUnduh("disposition filename* UTF-8",
        UnduhanLogika.namaDariDisposition(
            "attachment; filename*=UTF-8''laporan%20akhir.pdf") == "laporan akhir.pdf")
    cekUnduh("disposition tanpa kutip",
        UnduhanLogika.namaDariDisposition("attachment; filename=catatan.txt") == "catatan.txt")

    // Nama dari URL http/https
    cekUnduh("nama dari jalur URL",
        UnduhanLogika.tebakNama(
            "https://contoh.id/files/muse-multi-akun.apk?token=rahasia", null, null)
            == "muse-multi-akun.apk")
    cekUnduh("URL tanpa nama file memakai MIME",
        UnduhanLogika.tebakNama("https://contoh.id/unduh?id=7", null, "application/pdf")
            == "unduhan.pdf")
    cekUnduh("blob tanpa disposition memakai MIME, bukan download.bin",
        UnduhanLogika.tebakNama("blob:https://muse.ai/550e8400", null,
            "application/vnd.android.package-archive") == "unduhan.apk")
    cekUnduh("data URL tanpa MIME jadi unduhan polos",
        UnduhanLogika.tebakNama("data:text/plain;base64,SGVsbG8=", null, null) == "unduhan")

    // Keamanan nama
    cekUnduh("jalur dibuang dari nama",
        UnduhanLogika.namaAman("../../etc/passwd") == "passwd")
    cekUnduh("karakter terlarang diganti",
        UnduhanLogika.namaAman("a/b:c*d?.txt") == "b_c_d_.txt")
    cekUnduh("nama kosong jadi unduhan", UnduhanLogika.namaAman("  ") == "unduhan")
    cekUnduh("nama sangat panjang dipotong, ekstensi utuh",
        UnduhanLogika.namaAman("x".repeat(300) + ".apk").endsWith(".apk") &&
            UnduhanLogika.namaAman("x".repeat(300) + ".apk").length <= 180)

    // MIME akhir
    cekUnduh("apk selalu MIME paket Android walau server generik",
        UnduhanLogika.mimeAkhir("muse-multi-akun.apk", "application/octet-stream")
            == "application/vnd.android.package-archive")
    cekUnduh("mime generik diganti dari nama",
        UnduhanLogika.mimeAkhir("foto.png", "binary/octet-stream") == "image/png")
    cekUnduh("mime server spesifik dipertahankan",
        UnduhanLogika.mimeAkhir("data.bin", "application/pdf") == "application/pdf")
    cekUnduh("nama tanpa ekstensi dilengkapi dari MIME",
        UnduhanLogika.lengkapiEkstensi("lampiran", "image/jpeg") == "lampiran.jpg")

    // Origin jembatan blob: hanya muse.ai + subdomain, https saja
    cekUnduh("origin muse.ai sah", UnduhanLogika.originMuseSah("https://muse.ai/chat/1"))
    cekUnduh("origin subdomain muse sah", UnduhanLogika.originMuseSah("https://api.muse.ai/x"))
    cekUnduh("origin situs lain ditolak", !UnduhanLogika.originMuseSah("https://github.com/rilis"))
    cekUnduh("origin muse.ai.evil ditolak", !UnduhanLogika.originMuseSah("https://muse.ai.evil.com/"))
    cekUnduh("origin http ditolak", !UnduhanLogika.originMuseSah("http://muse.ai/"))
    cekUnduh("origin about:blank ditolak", !UnduhanLogika.originMuseSah("about:blank"))
    cekUnduh("origin null ditolak", !UnduhanLogika.originMuseSah(null))

    // '+' pada nama file bukan spasi
    cekUnduh("plus di disposition tetap plus",
        UnduhanLogika.namaDariDisposition(
            "attachment; filename*=UTF-8''a+b%20c.txt") == "a+b c.txt")
    cekUnduh("plus di jalur URL tetap plus",
        UnduhanLogika.tebakNama("https://contoh.id/files/a+b.pdf", null, null) == "a+b.pdf")

    println("SEMUA UJI UNDUHAN LULUS")
}
