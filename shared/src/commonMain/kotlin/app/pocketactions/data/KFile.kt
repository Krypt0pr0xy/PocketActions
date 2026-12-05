package app.pocketactions.data

import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM

/** java.io.File-like helper on okio, so the storage code is the same on Android and iOS. */
class KFile(val path: Path) {
    constructor(path: String) : this(path.toPath())
    constructor(dir: KFile, name: String) : this(dir.path / name)

    private val fs get() = FileSystem.SYSTEM
    val name: String get() = path.name
    fun exists() = fs.exists(path)
    fun mkdirs(): Boolean = runCatching { fs.createDirectories(path); true }.getOrDefault(false)
    fun readText(): String = fs.read(path) { readUtf8() }
    fun writeText(s: String) { fs.write(path) { writeUtf8(s) } }
    fun delete(): Boolean = runCatching { fs.delete(path); true }.getOrDefault(false)
    fun lastModified(): Long = fs.metadataOrNull(path)?.lastModifiedAtMillis ?: 0L
    fun listFiles(): List<KFile>? = runCatching { fs.list(path).map { KFile(it) } }.getOrNull()

    /** Atomic replace (write a temp file, then move it over the target). */
    fun writeAtomic(s: String) {
        val tmp = path.parent!! / "${path.name}.${kotlin.random.Random.nextInt(0, Int.MAX_VALUE)}.tmp"
        fs.write(tmp) { writeUtf8(s) }
        fs.atomicMove(tmp, path)
    }

    override fun toString() = path.toString()
}
