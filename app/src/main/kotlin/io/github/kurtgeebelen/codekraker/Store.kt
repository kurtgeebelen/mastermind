package io.github.kurtgeebelen.codekraker

import android.util.AtomicFile
import java.io.File
import java.io.IOException

/** Something kept while the app is closed (the current game, the settings). */
interface Store<T> {
    fun load(): T?
    fun save(value: T)
    fun delete()
}

/**
 * A value stored as JSON in a file in the app's private storage. AtomicFile writes
 * to a temporary file first, so a crash mid-write never leaves a half file.
 */
class JsonFileStore<T>(
    file: File,
    private val encode: (T) -> String,
    private val decode: (String) -> T?,
) : Store<T> {
    private val file = AtomicFile(file)

    override fun load(): T? = runCatching { file.readFully().decodeToString() }.getOrNull()?.let(decode)

    override fun save(value: T) {
        val out = file.startWrite()
        try {
            out.write(encode(value).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
        }
    }

    override fun delete() = file.delete()
}
