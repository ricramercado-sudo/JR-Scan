package com.nunay.jrscan

import android.content.*
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.*
import java.text.SimpleDateFormat
import java.util.*

data class Doc(val name: String, val uri: Uri, val date: String, val file: File? = null)

/* Páginas en curso: los originales se guardan intactos y "orden.txt" recuerda el orden. */
private fun dir(c: Context) = File(c.filesDir, "lote").apply { mkdirs() }

fun loadPages(c: Context): List<File> {
    val order = File(dir(c), "orden.txt")
    if (!order.exists()) return emptyList()
    return order.readLines().map { File(dir(c), it) }.filter { it.exists() }
}

fun savePages(c: Context, pages: List<File>) {
    File(dir(c), "orden.txt").writeText(pages.joinToString("\n") { it.name })
    dir(c).listFiles()?.filter { it.name != "orden.txt" && pages.none { p -> it.name.removeSuffix(".edit") == p.name } }?.forEach { it.delete() }
}

/* Pasa una foto recién tomada al lote, sin recortarla ni recomprimirla. */
fun addPhoto(c: Context, tmp: File): File? {
    val out = File(dir(c), UUID.randomUUID().toString())
    return if (tmp.length() > 0 && tmp.renameTo(out)) out else { tmp.delete(); null }
}

fun importImage(c: Context, uri: Uri): File? {
    val out = File(dir(c), UUID.randomUUID().toString())
    return try {
        c.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { i.copyTo(it) } }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out.path, o)
        if (o.outWidth > 0) out else { out.delete(); null }
    } catch (_: Exception) { out.delete(); null }
}

private fun orientation(f: File) = try {
    ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
} catch (_: Exception) { 1 }

fun thumbnail(f: File): Bitmap = render(load(f, 600), readEdit(f))

/* Número de canales de un JPEG (1 gris, 3 color); 0 si no es JPEG. */
private fun channels(d: ByteArray): Int {
    fun u(i: Int) = d[i].toInt() and 255
    if (d.size < 4 || u(0) != 0xFF || u(1) != 0xD8) return 0
    var i = 2
    while (i + 9 < d.size && u(i) == 0xFF) {
        if (u(i + 1) in 0xC0..0xC2) return u(i + 9)
        i += 2 + u(i + 2) * 256 + u(i + 3)
    }
    return 0
}

private class Page(val jpg: ByteArray, val w: Int, val h: Int, val gray: Boolean, val rot: Int)

/* Calidad del PDF: 0 Ligera, 1 Media, 2 Alta (sin reducir). Los originales no se tocan. */
const val HIGH = 2
private val SIDE = intArrayOf(1500, 2000)
private val JPEG_QUALITY = intArrayOf(65, 75, 92)
private val SMALL = longArrayOf(200_000L, 450_000L)

private fun prepare(f: File, quality: Int): Page {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    val rot = orientation(f)
    val edit = readEdit(f)
    // Si la foto ya es pequeña se copia tal cual: recomprimirla solo le quitaría nitidez.
    val asIs = quality == HIGH || (maxOf(o.outWidth, o.outHeight) <= SIDE[quality] && f.length() <= SMALL[quality])
    if (asIs && edit == Edit() && o.outMimeType == "image/jpeg" && rot in listOf(0, 1, 3, 6, 8)) {
        val d = f.readBytes()
        val n = channels(d)
        if (n == 1 || n == 3) return Page(d, o.outWidth, o.outHeight, n == 1, rot)
    }
    var out = render(load(f, 3000), edit)
    if (quality != HIGH) {
        val k = SIDE[quality].toFloat() / maxOf(out.width, out.height)
        if (k < 1f) out = Bitmap.createScaledBitmap(out, (out.width * k).toInt().coerceAtLeast(1), (out.height * k).toInt().coerceAtLeast(1), true)
    }
    val bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY[quality], it) }
    return Page(bytes.toByteArray(), out.width, out.height, false, 1)
}

/* PDF mínimo: cada JPEG entra tal cual, sin recomprimir. */
private fun writePdf(pages: List<File>, quality: Int, out: OutputStream, progress: (Int) -> Unit) {
    var pos = 0L
    val offsets = TreeMap<Int, Long>()
    fun put(b: ByteArray) { out.write(b); pos += b.size }
    fun text(s: String) = put(s.toByteArray(Charsets.US_ASCII))
    fun obj(n: Int, dict: String, stream: ByteArray? = null) {
        offsets[n] = pos
        text("$n 0 obj\n$dict\n")
        if (stream != null) { text("stream\n"); put(stream); text("\nendstream\n") }
        text("endobj\n")
    }
    text("%PDF-1.4\n")
    obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
    obj(2, "<< /Type /Pages /Count ${pages.size} /Kids [${pages.indices.joinToString(" ") { "${3 + it * 3} 0 R" }}] >>")
    pages.forEachIndexed { i, f ->
        val p = prepare(f, quality)
        val turned = p.rot == 6 || p.rot == 8
        val w = 595
        val h = if (turned) 595L * p.w / p.h else 595L * p.h / p.w
        val cm = when (p.rot) {
            3 -> "-$w 0 0 -$h $w $h"
            6 -> "0 -$h $w 0 0 $h"
            8 -> "0 $h -$w 0 $w 0"
            else -> "$w 0 0 $h 0 0"
        }
        val n = 3 + i * 3
        val draw = "q $cm cm /I Do Q".toByteArray()
        obj(n, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Contents ${n + 1} 0 R /Resources << /XObject << /I ${n + 2} 0 R >> >> >>")
        obj(n + 1, "<< /Length ${draw.size} >>", draw)
        obj(n + 2, "<< /Type /XObject /Subtype /Image /Width ${p.w} /Height ${p.h} /ColorSpace /${if (p.gray) "DeviceGray" else "DeviceRGB"} /BitsPerComponent 8 /Filter /DCTDecode /Length ${p.jpg.size} >>", p.jpg)
        progress(i + 1)
    }
    val xref = pos
    text("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
    offsets.values.forEach { text(String.format(Locale.US, "%010d 00000 n \n", it)) }
    text("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF")
}

private fun legacyDir() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "JRScan")

class Saved(val uri: Uri, val file: File?, val bytes: Long)

/* Con "old" reemplaza ese PDF en vez de crear otro. Devuelve null si falla. */
fun savePdf(c: Context, pages: List<File>, name: String, quality: Int, old: Saved?, progress: (Int) -> Unit): Saved? {
    val tmp = File(c.cacheDir, "tmp.pdf")
    var created: Uri? = null
    return try {
        tmp.outputStream().buffered().use { writePdf(pages, quality, it, progress) }
        val size = tmp.length()
        if (Build.VERSION.SDK_INT >= 29) {
            val dest = old?.uri ?: c.contentResolver.insert(MediaStore.Files.getContentUri("external"), ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.pdf")
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/JRScan")
            })!!.also { created = it }
            c.contentResolver.openOutputStream(dest, "wt")!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }
            Saved(dest, null, size)
        } else {
            var f = old?.file
            if (f == null) {
                val d = legacyDir().apply { mkdirs() }
                f = File(d, "$name.pdf")
                var i = 1
                while (f!!.exists()) f = File(d, "$name (${i++}).pdf")
            }
            val dest: File = f!!
            tmp.copyTo(dest, overwrite = true)
            Saved(FileProvider.getUriForFile(c, "${c.packageName}.files", dest), dest, size)
        }
    } catch (_: Throwable) {
        created?.let { c.contentResolver.delete(it, null, null) }
        null
    } finally { tmp.delete() }
}

private fun prefs(c: Context) = c.getSharedPreferences("historial", Context.MODE_PRIVATE)
private fun key(d: Doc) = "${d.uri}|${d.date}"
private fun hidden(c: Context): Set<String> = prefs(c).getStringSet("ocultos", emptySet()) ?: emptySet()

fun clearHistory(c: Context, docs: List<Doc>) {
    prefs(c).edit().putStringSet("ocultos", hidden(c) + docs.map { key(it) }).apply()
}

fun loadDocs(c: Context): List<Doc> {
    val out = hidden(c)
    return allDocs(c).filter { key(it) !in out }
}

/* Cambia el nombre del PDF; false si ya existe o el sistema no lo permite. */
fun renameDoc(c: Context, d: Doc, name: String): Boolean = try {
    if (d.file != null) {
        val to = File(d.file.parentFile, "$name.pdf")
        !to.exists() && d.file.renameTo(to)
    } else {
        val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.pdf") }
        c.contentResolver.update(d.uri, v, null, null) > 0
    }
} catch (_: Exception) { false }

private fun allDocs(c: Context): List<Doc> = try {
    val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    if (Build.VERSION.SDK_INT >= 29) {
        val col = MediaStore.Files.getContentUri("external")
        val list = mutableListOf<Doc>()
        c.contentResolver.query(
            col, arrayOf("_id", "_display_name", "date_added"),
            "relative_path LIKE ? AND mime_type = ?", arrayOf("Documents/JRScan%", "application/pdf"),
            "date_added DESC"
        )?.use {
            while (it.moveToNext()) list.add(Doc(it.getString(1), ContentUris.withAppendedId(col, it.getLong(0)), fmt.format(Date(it.getLong(2) * 1000))))
        }
        list
    } else {
        legacyDir().listFiles()?.filter { it.extension == "pdf" }?.sortedByDescending { it.lastModified() }
            ?.map { Doc(it.name, FileProvider.getUriForFile(c, "${c.packageName}.files", it), fmt.format(Date(it.lastModified())), it) }
            ?: emptyList()
    }
} catch (_: Exception) { emptyList() }

fun deleteDoc(c: Context, d: Doc) {
    try { if (d.file != null) d.file.delete() else c.contentResolver.delete(d.uri, null, null) } catch (_: Exception) {}
}
