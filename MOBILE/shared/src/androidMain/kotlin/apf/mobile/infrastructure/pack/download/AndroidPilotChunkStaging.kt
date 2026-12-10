package apf.mobile.infrastructure.pack.download

import android.content.Context
import android.system.Os
import android.system.OsConstants
import apf.mobile.infrastructure.contract.pack.PackManifestV1
import apf.mobile.infrastructure.contract.pack.PackManifestV1ChunksItem
import apf.mobile.infrastructure.pack.local.LocalPackEvidence
import apf.mobile.infrastructure.pack.local.PackChoiceScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

/**
 * Private Dev staging, separate from installed packs and journal. A durable file
 * lock covers the entire network session. Keep at most one authenticated revision
 * and four bounded partial objects per scope. Checkpoints use fsync + atomic rename;
 * a torn temporary file is discarded on restart, never treated as downloaded bytes.
 */
internal class AndroidPilotChunkStaging(context: Context, private val scope: PackChoiceScope) : PilotChunkStaging {
    private val app = context.applicationContext
    private val root = File(app.noBackupFilesDir.canonicalFile, "apf-pilot-download-v1")
    private val directory = File(root, scope.parkId + "-" + scope.locale + "-essential")
    private val revisionName = Regex("r[1-9][0-9]{0,9}-[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
    private val partName = Regex("(catalog|items|points|zones)-[a-f0-9]{64}\\.part(?:\\.tmp)?")

    init {
        scope.validate()
        require(scope.tier == "essential")
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
    }

    override suspend fun <T> withManifest(manifest: PackManifestV1,
                                          block: suspend (PilotChunkSession) -> T): T = withContext(Dispatchers.IO) {
        require(manifest.parkId == scope.parkId && manifest.locale == scope.locale &&
            manifest.tier == scope.tier && manifest.revisionSequence in 1L..2147483647L &&
            Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(manifest.revisionId))
        require(manifest.chunks.size == 4 && manifest.chunks.map { it.role }.toSet() == LocalPackEvidence.roles &&
            manifest.chunks.all { it.id == it.role && it.transferBytes in 1L..LocalPackEvidence.maximumObjectBytes.toLong() &&
                Regex("[a-f0-9]{64}").matches(it.sha256) && it.etag == "\"" + it.sha256 + "\"" })
        ensureDirectory(root)
        ensureDirectory(directory)
        val lock = File(directory, "scope.lock")
        require(lock.canonicalFile == lock.absoluteFile)
        RandomAccessFile(lock, "rw").use { file ->
            val lease = checkNotNull(file.channel.tryLock()) { "pilot_download_busy" }
            try {
                val revision = File(directory, "r${manifest.revisionSequence}-${manifest.revisionId}")
                val entries = checkNotNull(directory.listFiles())
                require(entries.size <= 3 && entries.all {
                    it.canonicalFile == it.absoluteFile && (it.name == "scope.lock" && it.isFile ||
                        revisionName.matches(it.name) && it.isDirectory)
                }) { "pilot_download_inventory" }
                // Validate all children before deleting an obsolete revision.
                for (other in entries.filter { it.isDirectory && it != revision }) {
                    val files = checkedParts(other)
                    for (part in files) check(part.delete())
                    check(other.delete())
                }
                ensureDirectory(revision)
                val names = manifest.chunks.map { name(it) }.toSet()
                for (part in checkedParts(revision)) {
                    // Temp files may be incomplete after an abrupt process death.
                    if (part.name !in names) check(part.delete())
                }
                syncDirectory(revision)
                syncDirectory(directory)
                require(directory.usableSpace >= 2L * 1024 * 1024) { "pilot_download_space" }
                val session = Session(revision, manifest.chunks.associateBy { it.role })
                block(session)
            } finally { lease.release() }
        }
    }

    private inner class Session(private val folder: File,
                                private val descriptors: Map<String, PackManifestV1ChunksItem>) : PilotChunkSession {
        private fun part(chunk: PackManifestV1ChunksItem): File {
            require(descriptors[chunk.role] == chunk) { "pilot_download_descriptor" }
            return File(folder, name(chunk)).also { require(it.canonicalFile == it.absoluteFile) }
        }

        override fun readPrefix(chunk: PackManifestV1ChunksItem): ByteArray {
            val path = part(chunk)
            if (!path.exists()) return ByteArray(0)
            require(path.isFile)
            val length = path.length()
            if (length !in 1L..chunk.transferBytes) {
                discard(chunk)
                return ByteArray(0)
            }
            val result = ByteArray(length.toInt())
            path.inputStream().use { input ->
                var offset = 0
                while (offset < result.size) {
                    val count = input.read(result, offset, result.size - offset)
                    check(count > 0) { "pilot_download_short" }
                    offset += count
                }
                check(input.read() == -1) { "pilot_download_long" }
            }
            return result
        }

        override fun checkpoint(chunk: PackManifestV1ChunksItem, prefix: ByteArray) {
            val target = part(chunk)
            require(prefix.size.toLong() in 1L..chunk.transferBytes)
            val temp = File(folder, target.name + ".tmp")
            require(temp.canonicalFile == temp.absoluteFile)
            if (temp.exists()) check(temp.isFile && temp.delete())
            check(temp.createNewFile())
            temp.outputStream().use { out -> out.write(prefix); out.fd.sync() }
            Os.rename(temp.absolutePath, target.absolutePath)
            syncDirectory(folder)
        }

        override fun discard(chunk: PackManifestV1ChunksItem) {
            val target = part(chunk)
            for (file in listOf(target, File(folder, target.name + ".tmp"))) {
                require(file.canonicalFile == file.absoluteFile)
                if (file.exists()) check(file.isFile && file.delete())
            }
            syncDirectory(folder)
        }
    }

    private fun name(chunk: PackManifestV1ChunksItem) = "${chunk.role}-${chunk.sha256}.part"

    private fun checkedParts(folder: File): List<File> {
        require(folder.isDirectory && folder.canonicalFile == folder.absoluteFile)
        val files = checkNotNull(folder.listFiles()).toList()
        require(files.size <= 8 && files.all {
            it.isFile && it.canonicalFile == it.absoluteFile && partName.matches(it.name)
        }) { "pilot_download_inventory" }
        return files
    }

    private fun ensureDirectory(file: File) {
        require(file.canonicalFile == file.absoluteFile)
        if (!file.isDirectory) {
            check(file.mkdir() || file.isDirectory)
            syncDirectory(checkNotNull(file.parentFile))
        }
        require(file.isDirectory)
    }

    private fun syncDirectory(file: File) {
        val fd = Os.open(file.absolutePath, OsConstants.O_RDONLY, 0)
        try {
            require(OsConstants.S_ISDIR(Os.fstat(fd).st_mode))
            Os.fsync(fd)
        } finally { Os.close(fd) }
    }
}
