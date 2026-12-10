package apf.mobile.infrastructure.pack.local

import kotlinx.cinterop.*
import platform.Foundation.*
import platform.posix.*

/** Darwin file operations with exclusive nonblocking flock, no links and bounded
 * reads. All children are internal names. Never open a pack-provided filesystem path.
 */
@OptIn(ExperimentalForeignApi::class)
internal data class IosPilotPrivateFile(override val path: String) : PilotPrivateFile {
    override val name: String get() = path.substringAfterLast('/')
    override val parent: PilotPrivateFile get() = IosPilotPrivateFile(path.substringBeforeLast('/'))
    private fun kind(): Int? = memScoped {
        val info = alloc<stat>()
        if (lstat(path, info.ptr) != 0) {
            check(errno == ENOENT) { "pilot_stat" }
            null
        } else info.st_mode.toInt() and S_IFMT.toInt()
    }

    override val isSafe: Boolean get() {
        val type = kind()
        return if (type == null) canonical(parent.path) == parent.path
        else type in setOf(S_IFREG.toInt(), S_IFDIR.toInt()) && canonical(path) == path
    }
    override val isFile: Boolean get() = kind() == S_IFREG.toInt() && isSafe
    override val isDirectory: Boolean get() = kind() == S_IFDIR.toInt() && isSafe
    override val usableSpace: Long get() =
        (NSFileManager.defaultManager.attributesOfFileSystemForPath(path, error = null)
            ?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: -1L

    override fun child(name: String): PilotPrivateFile {
        requirePilotChildName(name)
        return IosPilotPrivateFile("$path/$name")
    }
    override fun exists(): Boolean = kind() != null
    override fun length(): Long = memScoped {
        val info = alloc<stat>()
        check(isFile && lstat(path, info.ptr) == 0) { "pilot_stat" }
        info.st_size
    }
    override fun listFiles(): List<PilotPrivateFile> {
        require(isDirectory)
        val entries = checkNotNull(NSFileManager.defaultManager.contentsOfDirectoryAtPath(path, error = null))
        return entries.map { child(it as String) }
    }
    override fun mkdir(): Boolean {
        require(isSafe)
        return platform.posix.mkdir(path, 448.convert()) == 0
    }

    override fun createNewFile(): Boolean {
        require(isSafe)
        val fd = open(path, O_WRONLY or O_CREAT or O_EXCL or O_NOFOLLOW, 384)
        if (fd < 0) return false
        check(close(fd) == 0)
        return true
    }

    override fun delete(): Boolean {
        require(isSafe)
        return when {
            isDirectory -> rmdir(path) == 0
            isFile -> unlink(path) == 0
            else -> false
        }
    }

    override fun readExact(maximum: Int): ByteArray {
        require(isFile && maximum in 1..LocalPackEvidence.maximumObjectBytes)
        val fd = open(path, O_RDONLY or O_NOFOLLOW)
        check(fd >= 0)
        try {
            val length = memScoped {
                val info = alloc<stat>()
                check(fstat(fd, info.ptr) == 0 && (info.st_mode.toInt() and S_IFMT.toInt()) == S_IFREG.toInt())
                info.st_size
            }
            require(length in 1L..maximum.toLong())
            val result = ByteArray(length.toInt())
            result.usePinned { bytes ->
                var offset = 0
                while (offset < result.size) {
                    val count = read(fd, bytes.addressOf(offset), (result.size - offset).convert()).toInt()
                    check(count > 0) { "pilot_short" }
                    offset += count
                }
            }
            val extra = ByteArray(1)
            check(extra.usePinned { read(fd, it.addressOf(0), 1.convert()) } == 0L) { "pilot_long" }
            return result
        } finally { close(fd) }
    }

    override fun writeNew(bytes: ByteArray) {
        require(isSafe && bytes.size in 1..LocalPackEvidence.maximumObjectBytes)
        val fd = open(path, O_WRONLY or O_CREAT or O_EXCL or O_NOFOLLOW, 384)
        check(fd >= 0) { "pilot_create" }
        try {
            bytes.usePinned { pinned ->
                var offset = 0
                while (offset < bytes.size) {
                    val count = write(fd, pinned.addressOf(offset), (bytes.size - offset).convert()).toInt()
                    check(count > 0) { "pilot_write" }
                    offset += count
                }
            }
            check(fsync(fd) == 0) { "pilot_sync" }
        } finally { close(fd) }
    }

    override fun sync() {
        require(isFile || isDirectory)
        val fd = open(path, O_RDONLY or O_NOFOLLOW)
        check(fd >= 0)
        try { check(fsync(fd) == 0) { "pilot_sync" } }
        finally { close(fd) }
    }

    override fun renameTo(target: PilotPrivateFile) {
        require(target is IosPilotPrivateFile && parent == target.parent && isFile && target.isSafe)
        check(rename(path, target.path) == 0) { "pilot_rename" }
    }

    override fun acquire(): PilotFileLease {
        require(isSafe)
        val fd = open(path, O_RDWR or O_CREAT or O_NOFOLLOW, 384)
        check(fd >= 0)
        try {
            memScoped {
                val info = alloc<stat>()
                check(fstat(fd, info.ptr) == 0 && (info.st_mode.toInt() and S_IFMT.toInt()) == S_IFREG.toInt())
            }
            check(flock(fd, LOCK_EX or LOCK_NB) == 0) { "pilot_busy" }
            return PilotFileLease { check(close(fd) == 0) }
        } catch (failure: Throwable) {
            close(fd)
            throw failure
        }
    }

    companion object {
        internal fun canonical(path: String): String? = memScoped {
            val buffer = allocArray<ByteVar>(PATH_MAX)
            realpath(path, buffer)?.toKString()
        }

        /** Dedicated non-backed-up Application Support directory. No cache purge or
         * cloud restore of an older anti-rollback registry. No external URL or entitlement.
         */
        fun devBase(): PilotPrivateFile {
            require(NSBundle.mainBundle.bundleIdentifier == "fun.amusementparks.dev")
            val manager = NSFileManager.defaultManager
            val support = NSHomeDirectory() + "/Library/Application Support"
            check(manager.createDirectoryAtPath(support, withIntermediateDirectories = true, attributes = null, error = null))
            val parent = IosPilotPrivateFile(checkNotNull(canonical(support)))
            require(parent.isDirectory)
            val root = parent.child("apf-private-offline-v1")
            ensurePilotDirectory(root)
            check(NSURL.fileURLWithPath(root.path).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)) {
                "pilot_backup_exclusion"
            }
            return root
        }
    }
}
