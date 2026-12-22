package com.ploy.musemultiakun

fun cek(nama: String, kondisi: Boolean) {
    if (!kondisi) throw AssertionError("GAGAL: $nama")
    println("OK: $nama")
}

fun main() {
    val sesiBagus = mapOf(
        "https://muse.ai" to "session=abc123; tema=gelap",
        "https://accounts.google.com" to "SID=xyz"
    )
    // Anti-timpa-kosong: snapshot halaman login / kosong tidak menghapus sesi
    cek("snapshot kosong ditolak",
        BrankasLogika.gabungSnapshot(sesiBagus, emptyMap()) == sesiBagus)
    cek("snapshot tanpa muse ditolak",
        BrankasLogika.gabungSnapshot(sesiBagus,
            mapOf("https://accounts.google.com" to "SID=baru")) == sesiBagus)
    cek("snapshot muse kosong ditolak",
        BrankasLogika.gabungSnapshot(sesiBagus,
            mapOf("https://muse.ai" to "")) == sesiBagus)
    // Snapshot baru yang valid menang, domain lama yang absen dipertahankan
    val gabung = BrankasLogika.gabungSnapshot(sesiBagus,
        mapOf("https://muse.ai" to "session=def456"))
    cek("sesi baru menang", gabung["https://muse.ai"] == "session=def456")
    cek("domain auth lama dipertahankan", gabung["https://accounts.google.com"] == "SID=xyz")
    // Akun baru tanpa sesi lama: snapshot apa adanya
    cek("akun baru", BrankasLogika.gabungSnapshot(emptyMap(), sesiBagus) == sesiBagus)
    // Round-trip format v2 (termasuk nilai berisi = dan ;)
    val teks = BrankasLogika.serialisasiV2(sesiBagus)
    cek("round-trip v2", BrankasLogika.bacaV2(teks) == sesiBagus)
    cek("bukan v2 -> null", BrankasLogika.bacaV2("{\"https://muse.ai\":\"a=b\"}") == null)
    cek("v2 rusak -> null", BrankasLogika.bacaV2("MMK2\nbukan-base64!!\tx") == null)
    // Deteksi sesi + pecah pasangan
    cek("punyaSesiMuse true", BrankasLogika.punyaSesiMuse(sesiBagus))
    cek("punyaSesiMuse false",
        !BrankasLogika.punyaSesiMuse(mapOf("https://www.google.com" to "a=b")))
    cek("pasanganCookie",
        BrankasLogika.pasanganCookie("a=1; b=2; rusak; =x") == listOf("a=1", "b=2"))
    println("SEMUA UJI LULUS")
}
