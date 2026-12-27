package cc.samlab.ticket.web

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import okio.ByteString.Companion.encodeUtf8

internal data class MapResource(
    val mime: String,
    val headers: Map<String, String>,
    val bytes: ByteArray,
)

internal object MapDiskCache {
    const val MAX_BYTES = 8 * 1024 * 1024
    private val locks = Array(32) { Any() }
    @Volatile private var generation = 0L

    fun directory(cacheDir: File) = File(cacheDir, "map-resources")

    @Synchronized
    fun clear(cacheDir: File) {
        generation++
        directory(cacheDir).deleteRecursively()
    }

    fun load(cacheDir: File, url: String, fetch: () -> MapResource): MapResource {
        val key = url.encodeUtf8().sha256().hex()
        val file = File(directory(cacheDir), "${key.take(2)}/$key")
        val start = generation
        return synchronized(locks[key.hashCode() and locks.lastIndex]) {
            if (file.isFile) {
                runCatching { read(file) }.getOrNull()?.let { return@synchronized it }
            }
            val resource = fetch()
            // A full or unavailable cache must not prevent rendering.
            runCatching { write(file, resource, start) }
            resource
        }
    }

    private fun read(file: File): MapResource =
        DataInputStream(file.inputStream().buffered()).use { input ->
            val mime = input.readUTF()
            val headers = buildMap {
                repeat(input.readUnsignedByte()) { put(input.readUTF(), input.readUTF()) }
            }
            val size = input.readInt()
            require(size in 1..MAX_BYTES)
            MapResource(mime, headers, ByteArray(size).also { input.readFully(it) })
        }

    @Synchronized
    private fun write(file: File, resource: MapResource, start: Long) {
        if (start != generation || resource.bytes.size !in 1..MAX_BYTES) return
        val parent = checkNotNull(file.parentFile)
        parent.mkdirs()
        val temp = File.createTempFile("map", ".tmp", parent)
        try {
            DataOutputStream(temp.outputStream().buffered()).use { output ->
                output.writeUTF(resource.mime)
                output.writeByte(resource.headers.size)
                resource.headers.forEach { (key, value) ->
                    output.writeUTF(key)
                    output.writeUTF(value)
                }
                output.writeInt(resource.bytes.size)
                output.write(resource.bytes)
            }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            temp.delete()
        }
    }
}
