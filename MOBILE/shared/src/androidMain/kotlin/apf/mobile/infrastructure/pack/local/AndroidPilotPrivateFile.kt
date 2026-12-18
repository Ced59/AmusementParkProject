package apf.mobile.infrastructure.pack.local

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.RandomAccessFile

internal data class AndroidPilotPrivateFile(private val file: File) : PilotPrivateFile {
    override val path: String get() = file.absolutePath
    override val name: String get() = file.name
    override val parent: PilotPrivateFile get() = AndroidPilotPrivateFile(checkNotNull(file.parentFile))
    override val isSafe: Boolean get() = file.canonicalFile == file.absoluteFile &&
        try {
            val mode = Os.lstat(path).st_mode
            OsConstants.S_ISREG(mode) || OsConstants.S_ISDIR(mode)
        } catch (e: android.system.ErrnoException) {
            e.errno == OsConstants.ENOENT
        }
    override val isFile: Boolean get() = isSafe && file.isFile
    override val isDirectory: Boolean get() = isSafe && file.isDirectory
    override val usableSpace: Long get() = file.usableSpace

    override fun child(name: String): PilotPrivateFile {
        requirePilotChildName(name)
        return AndroidPilotPrivateFile(File(file, name))
    }

    override fun exists(): Boolean = file.exists()
    override fun length(): Long = file.length()
    override fun listFiles(): List<PilotPrivateFile> {
        require(isDirectory)
        return checkNotNull(file.listFiles()).map(::AndroidPilotPrivateFile)
    }
    override fun mkdir(): Boolean { require(isSafe); return file.mkdir() }
    override fun createNewFile(): Boolean { require(isSafe); return file.createNewFile() }
    override fun delete(): Boolean { require(isSafe); return file.delete() }

    override fun readExact(maximum: Int): ByteArray {
        require(isFile && maximum in 1..LocalPackEvidence.maximumObjectBytes)
        val length = file.length()
        require(length in 1L..maximum.toLong())
        val result = ByteArray(length.toInt())
        file.inputStream().use { input ->
            var offset = 0
            while (offset < result.size) {
                val count = input.read(result, offset, result.size - offset)
                check(count > 0) { "pilot_short" }
                offset += count
            }
            check(input.read() == -1) { "pilot_long" }
        }
        return result
    }

    override fun writeNew(bytes: ByteArray) {
        require(bytes.size in 1..LocalPackEvidence.maximumObjectBytes && isSafe)
        check(file.createNewFile())
        file.outputStream().use { out -> out.write(bytes); out.fd.sync() }
    }

    override fun sync() {
        require(isSafe)
        if (isDirectory) {
            val fd = Os.open(path, OsConstants.O_RDONLY or OsConstants.O_NOFOLLOW, 0)
            try {
                require(OsConstants.S_ISDIR(Os.fstat(fd).st_mode))
                Os.fsync(fd)
            } finally { Os.close(fd) }
        } else {
            require(isFile)
            RandomAccessFile(file, "rw").use { it.fd.sync() }
        }
    }

    override fun renameTo(target: PilotPrivateFile) {
        require(target is AndroidPilotPrivateFile && parent == target.parent && isFile && target.isSafe)
        Os.rename(path, target.path)
    }

    override fun acquire(): PilotFileLease {
        require(isSafe)
        val file = RandomAccessFile(this.file, "rw")
        try {
            val lease = checkNotNull(file.channel.tryLock()) { "pilot_busy" }
            return PilotFileLease { try { lease.release() } finally { file.close() } }
        } catch (failure: Throwable) {
            file.close()
            throw failure
        }
    }
}
