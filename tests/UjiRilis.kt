package com.ploy.musemultiakun

fun cekRilis(nama: String, kondisi: Boolean) {
    if (!kondisi) throw AssertionError("GAGAL: $nama")
    println("OK: $nama")
}

fun main() {
    // Perbandingan versi cek pembaruan
    cekRilis("2.1 lebih baru dari 2.0", RilisLogika.bandingVersi("2.1", "2.0") > 0)
    cekRilis("2.0 lebih lama dari 2.1", RilisLogika.bandingVersi("2.0", "2.1") < 0)
    cekRilis("versi sama", RilisLogika.bandingVersi("2.1", "2.1") == 0)
    cekRilis("tag v2.10 di atas 2.9", RilisLogika.bandingVersi("v2.10", "2.9") > 0)
    cekRilis("2.1 sama dengan 2.1.0", RilisLogika.bandingVersi("2.1", "2.1.0") == 0)
    cekRilis("2.1.1 di atas 2.1", RilisLogika.bandingVersi("2.1.1", "2.1") > 0)
    cekRilis("akhiran beta diabaikan", RilisLogika.bandingVersi("2.2-beta", "2.1") > 0)
    cekRilis("1.9 di bawah 2.0", RilisLogika.bandingVersi("1.9", "2.0") < 0)

    println("SEMUA UJI RILIS LULUS")
}
