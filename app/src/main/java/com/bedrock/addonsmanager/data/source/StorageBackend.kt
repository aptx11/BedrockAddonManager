package com.bedrock.addonsmanager.data.source

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Lightweight entry descriptor returned by non-root backends (Shizuku, SAF).
 */
data class RemoteFileEntry(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val lastModified: Long = 0L,
    val size: Long = 0L
)

/**
 * Non-root access via Shizuku:
 * - [useRunAs] = true executes commands inside `run-as <package>` (works on `/data/data/<pkg>`
 *   ONLY when the target app is built with `android:debuggable="true"`).
 * - [useRunAs] = false executes directly as the Shizuku shell UID (works on shared storage and
 *   `/storage/emulated/0/Android/data/<pkg>` on non-rooted Android 11+).
 */
object ShizukuBackend {
    private const val TAG = "ShizukuBackend"
    const val REQUEST_CODE = 10042

    private val newProcessMethod by lazy {
        runCatching {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
        }.getOrNull()
    }

    fun isAvailable(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = try {
        if (!isAvailable()) false
        else if (Shizuku.isPreV11()) false
        else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission(requestCode: Int = REQUEST_CODE): Boolean = try {
        if (!isAvailable() || Shizuku.isPreV11()) {
            false
        } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            true
        } else if (Shizuku.shouldShowRequestPermissionRationale()) {
            false
        } else {
            Shizuku.requestPermission(requestCode)
            true
        }
    } catch (e: Throwable) {
        Log.e(TAG, "Failed requesting Shizuku permission", e)
        false
    }

    /**
     * Extracts the target Android package name from `/data/data/<pkg>/...`,
     * `/data/user/<n>/<pkg>/...`, or `.../Android/data/<pkg>/...`.
     */
    fun extractPackageName(path: String): String? {
        val normalized = path.replace('\\', '/')
        val patterns = listOf(
            Regex("^/data/data/([^/]+)"),
            Regex("^/data/user/\\d+/([^/]+)"),
            Regex("/Android/data/([^/]+)")
        )
        for (regex in patterns) {
            val match = regex.find(normalized)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"

    /**
     * Wraps a POSIX shell snippet with `run-as <pkg> sh -c` when [useRunAs] is enabled.
     */
    private fun wrapCommand(targetPath: String, command: String, useRunAs: Boolean): String {
        if (!useRunAs) return command
        val pkg = extractPackageName(targetPath) ?: return command
        return "run-as ${shellQuote(pkg)} sh -c ${shellQuote(command)}"
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext ShellResult(
                isSuccess = false,
                code = -1,
                output = emptyList(),
                error = "Shizuku permission not granted"
            )
        }
        val method = newProcessMethod ?: return@withContext ShellResult(
            isSuccess = false,
            code = -1,
            output = emptyList(),
            error = "Shizuku newProcess API unavailable"
        )
        try {
            val process = method.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as Process
            val stdout = process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readLines() }
            val stderr = process.errorStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val exitCode = process.waitFor()
            ShellResult(
                isSuccess = exitCode == 0,
                code = exitCode,
                output = stdout,
                error = stderr.takeIf { it.isNotBlank() }
            )
        } catch (e: Throwable) {
            Log.e(TAG, "Shizuku command failed: $command", e)
            ShellResult(
                isSuccess = false,
                code = -1,
                output = emptyList(),
                error = e.localizedMessage ?: e.javaClass.simpleName
            )
        }
    }

    suspend fun exists(path: String, useRunAs: Boolean): Boolean {
        val cmd = wrapCommand(path, "test -e ${shellQuote(path)}", useRunAs)
        return exec(cmd).isSuccess
    }

    suspend fun isDirectory(path: String, useRunAs: Boolean): Boolean {
        val cmd = wrapCommand(path, "test -d ${shellQuote(path)}", useRunAs)
        return exec(cmd).isSuccess
    }

    suspend fun listDirectory(dirPath: String, useRunAs: Boolean): List<RemoteFileEntry> =
        withContext(Dispatchers.IO) {
            val normalized = dirPath.trimEnd('/')
            val script = "for f in ${shellQuote(normalized)}/*; do " +
                "[ -e \"\$f\" ] || continue; " +
                "n=\"\${f##*/}\"; " +
                "if [ -d \"\$f\" ]; then t=D; else t=F; fi; " +
                "echo \"\$t|\$n\"; " +
                "done"
            val result = exec(wrapCommand(normalized, script, useRunAs))
            if (!result.isSuccess) return@withContext emptyList()
            result.output.mapNotNull { line ->
                val sep = line.indexOf('|')
                if (sep <= 0) return@mapNotNull null
                val type = line.substring(0, sep)
                val name = line.substring(sep + 1)
                if (name.isBlank() || name == "." || name == "..") return@mapNotNull null
                RemoteFileEntry(
                    name = name,
                    fullPath = "$normalized/$name",
                    isDirectory = type == "D"
                )
            }
        }

    suspend fun readFileText(filePath: String, useRunAs: Boolean): String? =
        withContext(Dispatchers.IO) {
            val cmd = wrapCommand(filePath, "cat -- ${shellQuote(filePath)}", useRunAs)
            val result = exec(cmd)
            if (!result.isSuccess) null else result.output.joinToString("\n")
        }

    suspend fun writeFileText(
        targetFilePath: String,
        content: String,
        createBackup: Boolean = true,
        useRunAs: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext false
        val method = newProcessMethod ?: return@withContext false
        val parent = targetFilePath.substringBeforeLast('/', "")
        val backupPart = if (createBackup) {
            "if [ -f ${shellQuote(targetFilePath)} ]; then cp -f ${shellQuote(targetFilePath)} ${shellQuote("$targetFilePath.bak")} 2>/dev/null || true; fi; "
        } else ""
        val mkdirPart = if (parent.isNotBlank()) "mkdir -p ${shellQuote(parent)} && " else ""
        val inner = "${mkdirPart}${backupPart}cat > ${shellQuote(targetFilePath)}"
        val cmd = wrapCommand(targetFilePath, inner, useRunAs)

        try {
            val process = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            process.outputStream.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
            val stderr = process.errorStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val code = process.waitFor()
            if (code != 0) {
                Log.e(TAG, "Shizuku write failed ($code) for $targetFilePath: $stderr")
            }
            code == 0
        } catch (e: Throwable) {
            Log.e(TAG, "Shizuku write exception for $targetFilePath", e)
            false
        }
    }

    suspend fun copyFileToLocal(
        sourcePath: String,
        destFile: File,
        useRunAs: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext false
        val method = newProcessMethod ?: return@withContext false
        val cmd = wrapCommand(sourcePath, "cat -- ${shellQuote(sourcePath)}", useRunAs)
        try {
            destFile.parentFile?.mkdirs()
            val process = method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            process.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            val code = process.waitFor()
            if (code != 0 || destFile.length() == 0L) {
                runCatching { destFile.delete() }
                false
            } else {
                destFile.setReadable(true, false)
                true
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Shizuku copy failed for $sourcePath", e)
            runCatching { destFile.delete() }
            false
        }
    }

    suspend fun deletePath(path: String, useRunAs: Boolean): Boolean {
        val cmd = wrapCommand(path, "rm -rf -- ${shellQuote(path)}", useRunAs)
        return exec(cmd).isSuccess
    }
}

/**
 * Non-root access via Storage Access Framework (SAF) / custom DocumentsProvider.
 * Useful when the launcher itself exposes `games/com.mojang` via a DocumentsProvider
 * or when the user grants access to a shared storage folder using `ACTION_OPEN_DOCUMENT_TREE`.
 */
object SafBackend {
    private const val TAG = "SafBackend"

    private fun rootDocumentId(treeUri: Uri): String? = runCatching {
        DocumentsContract.getTreeDocumentId(treeUri)
    }.getOrNull()

    private fun findChild(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        childName: String
    ): RemoteFileEntry? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )
        return try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    if (name == childName) {
                        val docId = cursor.getString(idIdx)
                        val mime = cursor.getString(mimeIdx)
                        val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                        return RemoteFileEntry(
                            name = name,
                            fullPath = docId,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            lastModified = mod,
                            size = size
                        )
                    }
                }
                null
            }
        } catch (e: Throwable) {
            Log.e(TAG, "SAF findChild failed for $childName", e)
            null
        }
    }

    private fun resolveDocumentId(context: Context, treeUri: Uri, relativePath: String): String? {
        var currentId = rootDocumentId(treeUri) ?: return null
        val segments = relativePath.trim('/').split('/').filter { it.isNotEmpty() }
        for (segment in segments) {
            val child = findChild(context, treeUri, currentId, segment) ?: return null
            currentId = child.fullPath
        }
        return currentId
    }

    fun relativePathFromBase(basePath: String, fullPath: String): String? {
        val normBase = basePath.trimEnd('/')
        val normFull = fullPath.trimEnd('/')
        return when {
            normFull == normBase -> ""
            normFull.startsWith("$normBase/") -> normFull.removePrefix("$normBase/")
            else -> null
        }
    }

    fun isTreeAccessible(context: Context, treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(treeUriString)
            val rootId = rootDocumentId(uri) ?: return false
            val docUri = DocumentsContract.buildDocumentUriUsingTree(uri, rootId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { it.moveToFirst() } ?: false
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun listDirectory(
        context: Context,
        treeUri: Uri,
        relativePath: String
    ): List<RemoteFileEntry> = withContext(Dispatchers.IO) {
        val parentDocId = resolveDocumentId(context, treeUri, relativePath) ?: return@withContext emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )
        val result = mutableListOf<RemoteFileEntry>()
        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val docId = cursor.getString(idIdx)
                    val mime = cursor.getString(mimeIdx)
                    val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    result.add(
                        RemoteFileEntry(
                            name = name,
                            fullPath = docId,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            lastModified = mod,
                            size = size
                        )
                    )
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "SAF listDirectory failed for $relativePath", e)
        }
        result
    }

    suspend fun readFileText(
        context: Context,
        treeUri: Uri,
        relativePath: String
    ): String? = withContext(Dispatchers.IO) {
        val docId = resolveDocumentId(context, treeUri, relativePath) ?: return@withContext null
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        try {
            context.contentResolver.openInputStream(docUri)?.bufferedReader(StandardCharsets.UTF_8)?.use {
                it.readText()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "SAF read failed for $relativePath", e)
            null
        }
    }

    suspend fun writeFileText(
        context: Context,
        treeUri: Uri,
        relativePath: String,
        content: String,
        createBackup: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val segments = relativePath.trim('/').split('/').filter { it.isNotEmpty() }
            if (segments.isEmpty()) return@withContext false
            val fileName = segments.last()
            var parentId = rootDocumentId(treeUri) ?: return@withContext false

            for (dirName in segments.dropLast(1)) {
                val existingDir = findChild(context, treeUri, parentId, dirName)
                parentId = if (existingDir != null && existingDir.isDirectory) {
                    existingDir.fullPath
                } else {
                    val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
                    val created = DocumentsContract.createDocument(
                        context.contentResolver,
                        parentUri,
                        DocumentsContract.Document.MIME_TYPE_DIR,
                        dirName
                    ) ?: return@withContext false
                    DocumentsContract.getDocumentId(created)
                }
            }

            val existing = findChild(context, treeUri, parentId, fileName)
            val targetUri = if (existing != null) {
                val existingUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, existing.fullPath)
                if (createBackup) {
                    runCatching {
                        val oldText = context.contentResolver.openInputStream(existingUri)
                            ?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
                        if (oldText != null) {
                            val bakName = "$fileName.bak"
                            val existingBak = findChild(context, treeUri, parentId, bakName)
                            val bakUri = if (existingBak != null) {
                                DocumentsContract.buildDocumentUriUsingTree(treeUri, existingBak.fullPath)
                            } else {
                                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
                                DocumentsContract.createDocument(
                                    context.contentResolver,
                                    parentUri,
                                    "application/octet-stream",
                                    bakName
                                )
                            }
                            bakUri?.let {
                                context.contentResolver.openOutputStream(it, "wt")?.use { out ->
                                    out.write(oldText.toByteArray(StandardCharsets.UTF_8))
                                }
                            }
                        }
                    }
                }
                existingUri
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
                val mime = if (fileName.endsWith(".json", ignoreCase = true)) {
                    "application/json"
                } else {
                    "application/octet-stream"
                }
                DocumentsContract.createDocument(context.contentResolver, parentUri, mime, fileName)
                    ?: return@withContext false
            }

            context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            } ?: return@withContext false
            true
        } catch (e: Throwable) {
            Log.e(TAG, "SAF write failed for $relativePath", e)
            false
        }
    }

    suspend fun copyToLocalFile(
        context: Context,
        treeUri: Uri,
        relativePath: String,
        destFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        val docId = resolveDocumentId(context, treeUri, relativePath) ?: return@withContext false
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        try {
            destFile.parentFile?.mkdirs()
            val copied = context.contentResolver.openInputStream(docUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output) > 0
                }
            } ?: false
            if (copied) destFile.setReadable(true, false)
            copied
        } catch (e: Throwable) {
            Log.e(TAG, "SAF copy failed for $relativePath", e)
            false
        }
    }

    suspend fun deleteEntry(
        context: Context,
        treeUri: Uri,
        relativePath: String
    ): Boolean = withContext(Dispatchers.IO) {
        val docId = resolveDocumentId(context, treeUri, relativePath) ?: return@withContext false
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        try {
            DocumentsContract.deleteDocument(context.contentResolver, docUri)
        } catch (e: Throwable) {
            Log.e(TAG, "SAF delete failed for $relativePath", e)
            false
        }
    }
}
