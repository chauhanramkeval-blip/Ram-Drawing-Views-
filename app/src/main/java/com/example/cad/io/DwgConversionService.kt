package com.example.cad.io

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID

/**
 * Streaming HTTP Auto-DXF conversion client for complex or large (>10 MB) `.dwg` files.
 *
 * Works with any self-hosted LibreDWG `dwg2dxf` REST endpoint (POST multipart/form-data
 * with field name `file`, returning ASCII `.dxf` content) without adding external HTTP
 * dependencies or buffering the entire 25 MB drawing in JVM heap.
 */
object DwgConversionService {

    private const val CHUNK_SIZE = 64 * 1024 // 64 KB streaming buffer
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 120_000

    /**
     * Validates that [rawUrl] is a safe HTTP(S) converter endpoint.
     * Allows HTTPS anywhere and plain HTTP only for local/LAN development hosts.
     */
    fun validateEndpointUrl(rawUrl: String): Result<URL> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("No Auto-DXF converter URL is configured."))
        }
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: error("URL must start with https://")
            val host = uri.host?.lowercase() ?: error("URL must include a valid host name.")
            val isLocalHost = host == "localhost" ||
                host == "127.0.0.1" ||
                host == "10.0.2.2" ||
                host.startsWith("192.168.") ||
                host.startsWith("10.")
            if (scheme != "https" && !(scheme == "http" && isLocalHost)) {
                error("Use https:// for remote converter servers (http:// is allowed only for local LAN hosts).")
            }
            uri.toURL()
        }
    }

    /**
     * Uploads [dwgFile] via streaming multipart/form-data POST and writes the returned
     * ASCII DXF directly to [outputDxfFile], reporting progress via [onProgress].
     */
    fun convertDwgToDxfStreaming(
        dwgFile: File,
        outputDxfFile: File,
        endpointUrl: String,
        onProgress: (DwgLoadProgress) -> Unit = {}
    ): Result<File> {
        if (!dwgFile.exists() || dwgFile.length() == 0L) {
            return Result.failure(IllegalArgumentException("Source DWG file is missing or empty."))
        }
        val url = validateEndpointUrl(endpointUrl).getOrElse { return Result.failure(it) }

        val boundary = "----DwgProBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val lineEnd = "\r\n"
        val headerPart = buildString {
            append("--").append(boundary).append(lineEnd)
            append("Content-Disposition: form-data; name=\"file\"; filename=\"")
            append(dwgFile.name.replace("\"", "_"))
            append("\"").append(lineEnd)
            append("Content-Type: application/acad").append(lineEnd)
            append(lineEnd)
        }.toByteArray(Charsets.UTF_8)
        val footerPart = (lineEnd + "--" + boundary + "--" + lineEnd).toByteArray(Charsets.UTF_8)

        val totalSize = dwgFile.length()
        val contentLength = headerPart.size.toLong() + totalSize + footerPart.size.toLong()

        return runCatching {
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doInput = true
                doOutput = true
                useCaches = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setFixedLengthStreamingMode(contentLength)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/dxf, text/plain, */*")
            }

            try {
                // 1. Stream upload in 64 KB chunks
                DataOutputStream(BufferedOutputStream(conn.outputStream, CHUNK_SIZE)).use { out ->
                    out.write(headerPart)
                    BufferedInputStream(FileInputStream(dwgFile), CHUNK_SIZE).use { input ->
                        val buffer = ByteArray(CHUNK_SIZE)
                        var sent = 0L
                        var read = input.read(buffer)
                        while (read >= 0) {
                            if (read > 0) {
                                out.write(buffer, 0, read)
                                sent += read
                                val frac = 0.05f + (sent.toFloat() / totalSize.coerceAtLeast(1L)) * 0.45f
                                onProgress(
                                    DwgLoadProgress(
                                        stage = "Uploading DWG to Auto-DXF",
                                        fraction = frac.coerceIn(0.05f, 0.50f),
                                        detail = "${formatSize(sent)} / ${formatSize(totalSize)}"
                                    )
                                )
                            }
                            read = input.read(buffer)
                        }
                    }
                    out.write(footerPart)
                    out.flush()
                }

                // 2. Check response code
                onProgress(DwgLoadProgress("Converting DWG on server", 0.58f, "Running dwg2dxf"))
                val statusCode = conn.responseCode
                if (statusCode !in 200..299) {
                    val errText = conn.errorStream?.bufferedReader()?.use { it.readText() }
                        ?.take(220)
                        ?.ifBlank { null }
                    error("Converter server returned HTTP $statusCode${if (errText != null) ": $errText" else "."}")
                }

                // 3. Stream DXF download directly to disk
                val respLength = conn.contentLengthLong
                val tempOut = File(outputDxfFile.parentFile, "${outputDxfFile.name}.tmp")
                var received = 0L
                BufferedInputStream(conn.inputStream, CHUNK_SIZE).use { input ->
                    BufferedOutputStream(FileOutputStream(tempOut), CHUNK_SIZE).use { out ->
                        val buffer = ByteArray(CHUNK_SIZE)
                        var read = input.read(buffer)
                        while (read >= 0) {
                            if (read > 0) {
                                out.write(buffer, 0, read)
                                received += read
                                val frac = if (respLength > 0L) {
                                    0.60f + (received.toFloat() / respLength) * 0.30f
                                } else {
                                    (0.60f + (received / (2f * 1024f * 1024f))).coerceAtMost(0.88f)
                                }
                                onProgress(
                                    DwgLoadProgress(
                                        stage = "Downloading converted DXF",
                                        fraction = frac.coerceIn(0.60f, 0.90f),
                                        detail = formatSize(received)
                                    )
                                )
                            }
                            read = input.read(buffer)
                        }
                        out.flush()
                    }
                }

                if (received < 16L || !looksLikeDxf(tempOut)) {
                    tempOut.delete()
                    error("Server response was not a valid DXF file.")
                }
                if (outputDxfFile.exists()) outputDxfFile.delete()
                if (!tempOut.renameTo(outputDxfFile)) {
                    tempOut.copyTo(outputDxfFile, overwrite = true)
                    tempOut.delete()
                }
                outputDxfFile
            } finally {
                conn.disconnect()
            }
        }
    }

    internal fun looksLikeDxf(file: File): Boolean {
        return try {
            val headBytes = ByteArray(minOf(file.length(), 4096L).toInt())
            FileInputStream(file).use { it.read(headBytes) }
            val text = String(headBytes, Charsets.UTF_8)
            val trimmed = text.trimStart()
            trimmed.startsWith("0") && (
                text.contains("SECTION", ignoreCase = true) ||
                    text.contains("HEADER", ignoreCase = true) ||
                    text.contains("ENTITIES", ignoreCase = true)
                )
        } catch (_: Exception) {
            false
        }
    }

    private fun formatSize(bytes: Long): String =
        if (bytes >= 1024L * 1024L) "%.1f MB".format(bytes / (1024.0 * 1024.0))
        else "${bytes / 1024} KB"
}
