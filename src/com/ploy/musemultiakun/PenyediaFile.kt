package com.ploy.musemultiakun

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Penyedia file unduhan untuk Android lama (sebelum MediaStore Downloads):
 * file blob/data tersimpan di folder Downloads khusus aplikasi dan dibuka
 * aplikasi lain (mis. installer APK) lewat content:// dengan izin baca
 * sementara. Hanya nama file polos di folder itu yang dilayani.
 */
class PenyediaFile : ContentProvider() {

    private fun berkasUntuk(uri: Uri): File {
        val ctx = context ?: throw FileNotFoundException("tanpa konteks")
        val folder = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(ctx.filesDir, "Downloads")
        val nama = UnduhanLogika.namaAman(uri.lastPathSegment ?: "")
        val berkas = File(folder, nama)
        val jalurFolder = folder.canonicalPath
        if (!berkas.canonicalPath.startsWith(jalurFolder + File.separator))
            throw FileNotFoundException("di luar folder unduhan")
        return berkas
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val berkas = berkasUntuk(uri)
        if (!berkas.exists()) throw FileNotFoundException(berkas.name)
        return ParcelFileDescriptor.open(berkas, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String =
        UnduhanLogika.mimeDariNama(uri.lastPathSegment ?: "")
            ?: "application/octet-stream"

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
