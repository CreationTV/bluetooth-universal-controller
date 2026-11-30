package com.buc.app.ui.common

import android.content.Context
import android.net.Uri
import java.io.IOException

/** UTF-8 text read/write for Storage Access Framework documents (spec §13 导入导出). */
object FileIo {

    fun readText(context: Context, uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    fun writeText(context: Context, uri: Uri, text: String): Boolean = try {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

/** Default file name for a config/log export. */
fun exportFileName(prefix: String, extension: String = "json"): String {
    val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())
    return "$prefix-$stamp.$extension"
}
