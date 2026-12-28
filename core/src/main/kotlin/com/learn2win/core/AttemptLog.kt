package com.learn2win.core

import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/** Append-only file with one attempt per line. A line cut short by a crash is skipped, not fatal. */
class AttemptLog(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun read(): List<Attempt> = if (!file.exists()) emptyList() else file.readLines().mapNotNull { line ->
        runCatching { json.decodeFromString<Attempt>(line) }.getOrNull()
    }

    @Synchronized
    fun append(attempt: Attempt) {
        // The leading newline keeps a previously truncated line from swallowing this one.
        FileOutputStream(file, true).use {
            it.write(("\n" + json.encodeToString(attempt)).toByteArray())
            it.fd.sync()
        }
    }
}
