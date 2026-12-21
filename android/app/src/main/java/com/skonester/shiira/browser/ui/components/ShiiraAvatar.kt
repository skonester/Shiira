package com.skonester.shiira.browser.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Account avatar: the real picture when the account has one, the coloured initial otherwise.
 *
 * Deliberately dependency-free. Coil was tried and removed: it dragged okhttp 4.12 into a
 * minified release build with no keep rules and stopped the app from starting. A profile
 * picture does not justify a networking stack, so this fetches once, writes the bytes to
 * filesDir and reads them back from there on every later launch.
 *
 * The initial is drawn underneath, so there is never an empty frame: a cached picture appears
 * immediately, and a first-time fetch shows the letter until it lands.
 */
@Composable
fun ShiiraAvatar(
    avatarUrl: String,
    avatarUpdatedAt: String,
    initial: String,
    background: Color,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(
        initialValue = AvatarCache.cached(avatarUrl, avatarUpdatedAt),
        avatarUrl,
        avatarUpdatedAt
    ) {
        value = AvatarCache.load(context, avatarUrl, avatarUpdatedAt)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold
        )
        picture?.let { image ->
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }
    }
}

/**
 * One small file per picture version in filesDir/avatars, plus a tiny in-memory map so the
 * toolbar and the account screen do not decode the same image twice.
 */
internal object AvatarCache {

    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_MEMORY_ENTRIES = 8

    private val memory = object : LinkedHashMap<String, ImageBitmap>(MAX_MEMORY_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_MEMORY_ENTRIES
    }

    /** Whatever is already on disk, without touching the network. */
    fun cached(url: String, version: String): ImageBitmap? {
        if (url.isBlank()) return null
        val key = keyOf(url, version)
        synchronized(memory) { memory[key] }?.let { return it }
        return null
    }

    suspend fun load(context: Context, url: String, version: String): ImageBitmap? {
        if (url.isBlank()) return null
        val key = keyOf(url, version)

        synchronized(memory) { memory[key] }?.let { return it }

        val file = File(avatarDirectory(context), key)
        if (file.exists() && file.length() > 0) {
            decode(file)?.let { bitmap ->
                synchronized(memory) { memory[key] = bitmap }
                return bitmap
            }
            // A half-written file from a killed download: drop it and fetch again.
            runCatching { file.delete() }
        }

        val bitmap = withContext(Dispatchers.IO) { download(url, version) } ?: return null
        withContext(Dispatchers.IO) {
            runCatching {
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        val image = bitmap.asImageBitmap()
        synchronized(memory) { memory[key] = image }
        return image
    }

    private fun download(url: String, version: String): Bitmap? = runCatching {
        com.skonester.shiira.browser.data.UpstreamServices.requireAllowed(withVersion(url, version))
        val connection = (URL(withVersion(url, version)).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "image/*")
        }
        try {
            if (connection.responseCode !in 200..299) return null
            if (connection.contentLengthLong > MAX_BYTES) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private fun decode(file: File): ImageBitmap? = runCatching {
        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
    }.getOrNull()

    private fun avatarDirectory(context: Context): File =
        File(context.filesDir, "avatars").apply { if (!exists()) mkdirs() }

    private fun keyOf(url: String, version: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$url|$version".toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)

    /** Same picture, same URL; changed picture, different URL, so no CDN or cache goes stale. */
    private fun withVersion(url: String, version: String): String {
        if (version.isBlank()) return url
        val separator = if (url.contains('?')) '&' else '?'
        return "$url${separator}v=$version"
    }
}
