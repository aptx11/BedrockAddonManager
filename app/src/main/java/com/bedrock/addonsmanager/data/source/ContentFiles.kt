package com.bedrock.addonsmanager.data.source

import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ContentFiles {
    const val BUFFER_SIZE = 256 * 1024
    const val STAGING_PREFIX = ".import-"

    fun visible(file: File): Boolean {
        return !file.name.startsWith(STAGING_PREFIX)
    }

    fun ensureDirectory(file: File) {
        if (!file.isDirectory && !file.mkdirs() && !file.isDirectory) {
            throw IOException("Cannot create directory: $file")
        }
    }

    fun copy(input: InputStream, output: OutputStream, buffer: ByteArray): Long {
        var total = 0L
        var count: Int
        while (input.read(buffer).also { count = it } != -1) {
            if (Thread.currentThread().isInterrupted) throw IOException("Operation interrupted")
            output.write(buffer, 0, count)
            total += count
        }
        return total
    }

    fun deleteTree(file: File?) {
        if (file == null) return
        val root = file.toPath()
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.delete(path)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(path: Path, error: IOException?): FileVisitResult {
                if (error != null) throw error
                Files.delete(path)
                return FileVisitResult.CONTINUE
            }
        })
    }

    fun cleanup(file: File) {
        try {
            deleteTree(file)
        } catch (error: IOException) {
            Log.w("ContentFiles", "Failed to clean temporary content", error)
        }
    }

    /**
     * Computes total size of a file or directory.
     * Supports both regular [File]s and libsu `SuFile`s without throwing on restricted paths.
     */
    fun directorySize(file: File?): Long {
        if (file == null) return 0L
        // Fast NIO walk for regular accessible paths
        if (file.javaClass == File::class.java) {
            return try {
                val path = file.toPath()
                if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return 0L
                if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return Files.size(path)
                var size = 0L
                Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
                    override fun visitFile(p: Path, attrs: BasicFileAttributes): FileVisitResult {
                        if (attrs.isRegularFile) size += attrs.size()
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(p: Path, exc: IOException?): FileVisitResult {
                        return FileVisitResult.CONTINUE
                    }
                })
                size
            } catch (_: Throwable) {
                0L
            }
        }
        // Fallback recursive walk using File/SuFile API
        return try {
            if (!file.exists()) return 0L
            if (file.isFile) return file.length()
            var total = 0L
            val stack = ArrayDeque<File>()
            stack.add(file)
            while (stack.isNotEmpty()) {
                val current = stack.removeLast()
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (child.isDirectory) {
                        stack.add(child)
                    } else if (child.isFile) {
                        total += child.length()
                    }
                }
            }
            total
        } catch (_: Throwable) {
            0L
        }
    }

    fun copyTree(source: File, destination: File) {
        val root = source.toPath()
        val target = destination.toPath()
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.createDirectories(target.resolve(root.relativize(path)))
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (!attrs.isRegularFile) throw IOException("Unsupported content file: $path")
                Files.copy(path, target.resolve(root.relativize(path)))
                return FileVisitResult.CONTINUE
            }
        })
    }

    fun transfer(source: File, target: File) {
        target.parentFile?.let { ensureDirectory(it) } ?: throw IOException("Target parent directory is null for ${target.path}")
        try {
            Files.move(source.toPath(), target.toPath())
            return
        } catch (moveError: IOException) {
            if (!source.isDirectory || target.exists()) throw moveError
        }
        val staged = File(target.parentFile, STAGING_PREFIX + java.util.UUID.randomUUID())
        try {
            copyTree(source, staged)
            Files.move(staged.toPath(), target.toPath())
        } finally {
            cleanup(staged)
        }
        deleteTree(source)
    }

    fun zip(directory: File, output: OutputStream) {
        val root = directory.toPath()
        val buffer = ByteArray(BUFFER_SIZE)
        ZipOutputStream(BufferedOutputStream(output, BUFFER_SIZE)).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (root != path) {
                        zip.putNextEntry(ZipEntry(root.relativize(path).toString().replace(File.separatorChar, '/') + '/'))
                        zip.closeEntry()
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (!attrs.isRegularFile) throw IOException("Unsupported content file: $path")
                    val entry = ZipEntry(root.relativize(path).toString().replace(File.separatorChar, '/'))
                    entry.time = attrs.lastModifiedTime().toMillis()
                    zip.putNextEntry(entry)
                    FileInputStream(path.toFile()).use { input ->
                        copy(input, zip, buffer)
                    }
                    zip.closeEntry()
                    return FileVisitResult.CONTINUE
                }
            })
        }
    }

    /**
     * Strips C-style line (`//`) and block (`/* ... */`) comments from JSONC text
     * while preserving string literals.
     */
    fun withoutComments(text: String): String {
        val output = StringBuilder(text.length)
        var quoted = false
        var escaped = false
        var i = 0
        while (i < text.length) {
            val value = text[i]
            if (quoted) {
                output.append(value)
                if (escaped) {
                    escaped = false
                } else if (value == '\\') {
                    escaped = true
                } else if (value == '"') {
                    quoted = false
                }
                i++
            } else if (value == '"') {
                quoted = true
                output.append(value)
                i++
            } else if (value == '/' && i + 1 < text.length && text[i + 1] == '/') {
                var j = i + 2
                while (j < text.length && text[j] != '\n') j++
                i = j
            } else if (value == '/' && i + 1 < text.length && text[i + 1] == '*') {
                var j = i + 2
                while (j + 1 < text.length && !(text[j] == '*' && text[j + 1] == '/')) j++
                output.append(' ')
                i = if (j + 1 < text.length) j + 2 else text.length
            } else {
                output.append(value)
                i++
            }
        }
        return output.toString()
    }
}
