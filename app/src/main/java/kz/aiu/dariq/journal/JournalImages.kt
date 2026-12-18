package kz.aiu.dariq.journal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object JournalImages {
    private const val MAX_BYTES = 4 * 1024 * 1024
    private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).followRedirects(false).build()
    private fun file(context: Context, url: String): File {
        val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "journal-covers").apply { mkdirs() }, key)
    }

    /** Called on an IO dispatcher. Only the official Kazakhstan government host is accepted. */
    fun cache(context: Context, url: String) {
        if (trustedLink(url) != url || URI(url).host != "www.gov.kz") return
        val target = file(context, url)
        if (target.exists()) return
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful || response.body?.contentType()?.type != "image") return
                val body = response.body ?: return
                if (body.contentLength() > MAX_BYTES) return
                val bytes = body.byteStream().use { stream ->
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (buffer.size() <= MAX_BYTES) {
                        val n = stream.read(chunk)
                        if (n < 0) break
                        buffer.write(chunk, 0, n)
                    }
                    buffer.toByteArray()
                }
                if (bytes.size > MAX_BYTES || bytes.isEmpty()) return
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
                val temporary = File.createTempFile("cover-", ".tmp", target.parentFile)
                try {
                    temporary.writeBytes(bytes)
                    temporary.renameTo(target)
                } finally { temporary.delete() }
            }
        } catch (_: Exception) { /* Illustration remains available if a cover fails. */ }
    }

    fun read(context: Context, url: String): Bitmap? {
        val target = file(context, url)
        if (!target.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(target.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) sample *= 2
        return BitmapFactory.decodeFile(target.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
