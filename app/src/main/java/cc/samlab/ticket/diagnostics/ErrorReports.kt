package cc.samlab.ticket.diagnostics

import android.content.Context
import android.os.Build
import cc.samlab.ticket.BuildConfig
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.time.Instant
import java.util.UUID

internal data class ErrorReportEntry(val id: String, val timeMillis: Long)

internal object ErrorReports {
    const val LEGACY_ID = "latest"
    private val archiveName = Regex("([0-9]{1,19})-[0-9a-f-]{36}")

    fun directory(context: Context) = File(context.filesDir, "error-reports")

    fun file(context: Context) = File(directory(context), "$LEGACY_ID.txt")

    fun history(context: Context): List<ErrorReportEntry> = directory(context).listFiles().orEmpty()
        .mapNotNull { file ->
            if (file.extension != "txt" || !file.isFile) return@mapNotNull null
            val id = file.nameWithoutExtension
            val time = if (id == LEGACY_ID) file.lastModified() else archiveTime(id)
            time?.let { ErrorReportEntry(id, it) }
        }.sortedWith(compareByDescending<ErrorReportEntry> { it.timeMillis }.thenBy { it.id })

    fun read(context: Context, id: String): String? {
        if (id != LEGACY_ID && archiveTime(id) == null) return null
        return runCatching { File(directory(context), "$id.txt").readText() }.getOrNull()
    }

    private fun archiveTime(id: String): Long? = archiveName.matchEntire(id)?.groupValues?.get(1)?.toLongOrNull()

    @Synchronized
    fun save(context: Context, kind: String, thread: Thread, error: Throwable?): String {
        val timestamp = Instant.now()
        val report = buildString {
            appendLine("${context.getString(cc.samlab.ticket.R.string.home_title)} " +
                "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Time: $timestamp")
            appendLine("Type: $kind")
            appendLine("Thread: ${thread.name}")
            appendLine()
            appendLine(error?.stackTraceToString() ?: thread.stackTrace.joinToString("\n"))
        }
        val id = "${timestamp.toEpochMilli()}-${UUID.randomUUID()}"
        val directory = directory(context).apply { mkdirs() }
        val pending = File.createTempFile("report-", ".tmp", directory)
        try {
            pending.writeText(report.take(512_000))
            Files.move(pending.toPath(), File(directory, "$id.txt").toPath(), ATOMIC_MOVE)
        } finally {
            pending.delete()
        }
        return id
    }
}
