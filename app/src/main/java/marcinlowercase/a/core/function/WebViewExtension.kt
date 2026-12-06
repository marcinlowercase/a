// WebViewExtension.kt
package marcinlowercase.a.core.function
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import marcinlowercase.a.CustomApplication
import marcinlowercase.a.core.manager.DriveFileManager
import marcinlowercase.a.core.manager.DriveSyncManager
import marcinlowercase.a.core.server.LocalAppServer
import org.mozilla.geckoview.GeckoSession
import java.io.File

fun webViewLoad(session: GeckoSession?, url: String, context: Context? = null) {
    Log.i("webViewLoad", "url: $url")
    if (session == null) return

    val trimmed = LocalAppServer.toVirtualUrl(url)
    val server = (context?.applicationContext as? CustomApplication)?.localAppServer

    // -------------------------------------------------------------
    // 1. RAW HTML STRING: Store in draft buffer and route to localhost
    // -------------------------------------------------------------
    val isRawHtml = trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true) ||
            (trimmed.startsWith("<") && trimmed.contains("</html>", ignoreCase = true))

    val isContentUri = trimmed.startsWith("content://", ignoreCase = true)
    val contentUri = if (isContentUri) trimmed.toUri() else null
    val isHtmlContent = contentUri != null && context != null && isHtmlContentUri(context, contentUri)

    val isLocalTarget = isRawHtml ||
            isHtmlContent ||
            trimmed.startsWith(LocalAppServer.VIRTUAL_SCHEME, ignoreCase = true)

    if (isLocalTarget) {
        server?.ensureRunning()
    }

    if (isRawHtml && server != null) {
        server.currentDraftHtml = trimmed
        val internalUrl = LocalAppServer.toInternalUrl("local://draft/index.html")
        session.load(
            GeckoSession.Loader()
                .uri(internalUrl)
                .flags(GeckoSession.LOAD_FLAGS_NONE)
        )
        return
    }

    // only route html content uris through draft buffer
    if (isHtmlContent && contentUri != null && context != null && server != null) {
        try {
            val htmlContent = context.contentResolver.openInputStream(contentUri)?.use {
                it.bufferedReader().readText()
            }
            if (!htmlContent.isNullOrBlank()) {
                server.currentDraftHtml = htmlContent
                val internalUrl = LocalAppServer.toInternalUrl("local://draft/index.html")
                session.load(
                    GeckoSession.Loader()
                        .uri(internalUrl)
                        .flags(GeckoSession.LOAD_FLAGS_NONE)
                )
                return
            }
        } catch (e: Exception) {
            Log.e("webViewLoad", "Failed to stream content URI", e)
        }
    }

    // copy non-html content uris such as pdfs to a local file uri so GeckoView can load them
    if (isContentUri && contentUri != null && context != null) {
        MainScope().launch {
            val localFileUri = withContext(Dispatchers.IO) {
                copyContentUriToLocalFile(context, contentUri)
            }
            val targetUri = localFileUri?.toString() ?: trimmed
            session.load(
                GeckoSession.Loader()
                    .uri(targetUri)
                    .flags(GeckoSession.LOAD_FLAGS_NONE)
            )
        }
        return
    }

    // -------------------------------------------------------------
    // 3. VIRTUAL LOCAL SCHEME: local://...
    // -------------------------------------------------------------
    if (trimmed.startsWith(LocalAppServer.VIRTUAL_SCHEME, ignoreCase = true) && context != null && server != null) {
        val virtualUrl = if (trimmed.endsWith("/index.html") || trimmed.endsWith("/index.htm")) {
            trimmed
        } else {
            "${trimmed.trimEnd('/')}/index.html"
        }

        // A. Draft Route
        if (virtualUrl.startsWith("local://draft/", ignoreCase = true)) {
            val internalUrl = LocalAppServer.toInternalUrl(virtualUrl)
            session.load(
                GeckoSession.Loader()
                    .uri(internalUrl)
                    .flags(GeckoSession.LOAD_FLAGS_NONE)
            )
            return
        }

        // B. Installed App Route: local://apps/<app_id>/index.html
        val appId = virtualUrl.removePrefix("local://apps/")
            .removeSuffix("/index.html")
            .removeSuffix("/index.htm")
            .trim('/')
            .replace("/", "_")

        val appsDir = File(context.filesDir, "apps")
        val localFile = File(appsDir, "$appId.html")
        val internalUrl = LocalAppServer.toInternalUrl(virtualUrl)

        // Fast path: cached on disk
        if (localFile.exists()) {
            session.load(
                GeckoSession.Loader()
                    .uri(internalUrl)
                    .flags(GeckoSession.LOAD_FLAGS_NONE)
            )
            return
        }

        // Fallback: fetch from Google Drive if missing (e.g. Device B)
        MainScope().launch {
            val driveSyncManager = DriveSyncManager(context)
            val driveFileManager = DriveFileManager()
            val token = withContext(Dispatchers.IO) { driveSyncManager.getFreshAccessToken() }

            if (!token.isNullOrBlank()) {
                val cloudCode = withContext(Dispatchers.IO) {
                    driveFileManager.readText(token, appId, "index.html")
                }

                if (!cloudCode.isNullOrBlank() && !cloudCode.startsWith("ERROR")) {
                    withContext(Dispatchers.IO) {
                        if (!appsDir.exists()) appsDir.mkdirs()
                        localFile.writeText(cloudCode)
                    }

                    session.load(
                        GeckoSession.Loader()
                            .uri(internalUrl)
                            .flags(GeckoSession.LOAD_FLAGS_NONE)
                    )
                    return@launch
                }
            }

            // Not found locally or in Drive: show 404
            session.load(
                GeckoSession.Loader()
                    .uri(internalUrl)
                    .flags(GeckoSession.LOAD_FLAGS_NONE)
            )
        }
        return
    }

    // standard remote web uris and non-html content uris (http/https/about/content pdf)
    session.load(
        GeckoSession.Loader()
            .uri(trimmed)
            .flags(GeckoSession.LOAD_FLAGS_NONE)
    )
}

private fun isHtmlContentUri(context: Context, uri: Uri): Boolean {
    val mimeType = try {
        context.contentResolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase()
    } catch (_: Exception) {
        null
    }
    if (mimeType == "text/html" || mimeType == "application/xhtml+xml") return true
    if (mimeType != null && mimeType != "application/octet-stream" && mimeType != "text/plain") {
        return false
    }

    val pathLower = uri.lastPathSegment?.lowercase().orEmpty()
    if (pathLower.endsWith(".pdf")) return false
    if (pathLower.endsWith(".html") || pathLower.endsWith(".htm") || pathLower.endsWith(".xhtml")) {
        return true
    }

    val displayName = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1) cursor.getString(idx)?.lowercase() else null
            } else null
        }
    } catch (_: Exception) {
        null
    }
    if (displayName != null) {
        if (displayName.endsWith(".pdf")) return false
        if (displayName.endsWith(".html") || displayName.endsWith(".htm") || displayName.endsWith(".xhtml")) {
            return true
        }
    }

    // peek first bytes to detect html markup without reading large binary files
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buffer = ByteArray(512)
            val bytesRead = stream.read(buffer)
            if (bytesRead <= 0) return false
            val header = String(buffer, 0, bytesRead, Charsets.UTF_8)
                .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                .lowercase()
            if (header.startsWith("%pdf-")) return false
            header.startsWith("<!doctype html") ||
                header.startsWith("<html") ||
                header.contains("<html")
        } ?: false
    } catch (_: Exception) {
        false
    }
}

private fun getContentFileName(context: Context, uri: Uri): String {
    var name: String? = null
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx != -1) {
                name = cursor.getString(idx)
            }
        }
    } catch (_: Exception) {
    }
    if (name.isNullOrBlank()) {
        name = uri.lastPathSegment
    }
    val sanitized = (name ?: "file_${System.currentTimeMillis()}")
        .replace('/', '_')
        .replace('\\', '_')
        .trim('.', ' ')
    return sanitized.ifBlank { "file_${System.currentTimeMillis()}" }
}

private fun copyContentUriToLocalFile(context: Context, uri: Uri): Uri? {
    return try {
        val mimeType = context.contentResolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase()
        var fileName = getContentFileName(context, uri)
        if (mimeType == "application/pdf" && !fileName.endsWith(".pdf", ignoreCase = true)) {
            fileName = "$fileName.pdf"
        }

        val openedDir = File(context.cacheDir, "opened_files")
        val sessionDir = File(openedDir, System.currentTimeMillis().toString()).apply {
            if (!exists()) mkdirs()
        }
        var destFile = File(sessionDir, fileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null

        // ensure pdf extension if provider omitted both mime type and filename extension
        if (!fileName.contains('.')) {
            val isPdfHeader = try {
                destFile.inputStream().use { stream ->
                    val magic = ByteArray(5)
                    stream.read(magic) == 5 && String(magic, Charsets.US_ASCII) == "%PDF-"
                }
            } catch (_: Exception) {
                false
            }
            if (isPdfHeader) {
                val pdfFile = File(sessionDir, "$fileName.pdf")
                if (destFile.renameTo(pdfFile)) {
                    destFile = pdfFile
                }
            }
        }

        Uri.fromFile(destFile)
    } catch (e: Exception) {
        Log.e("webViewLoad", "Failed to copy content URI to local file", e)
        null
    }
}