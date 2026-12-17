package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackManifestV1
import apf.mobile.infrastructure.contract.pack.PackManifestV1ChunksItem
import apf.mobile.infrastructure.pack.local.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * Private Dev staging, separate from installed packs and journal. A durable file
 * lock covers the entire network session. Keep at most one authenticated revision
 * and four bounded partial objects per scope. Checkpoints use fsync + atomic rename;
 * a torn temporary file is discarded on restart, never treated as downloaded bytes.
 */
internal class DurablePilotChunkStaging(baseDirectory: PilotPrivateFile,
                                         private val scope: PackChoiceScope) : PilotChunkStaging {
    private val root = baseDirectory.child("apf-pilot-download-v1")
    private val directory = root.child(scope.parkId + "-" + scope.locale + "-essential")
    private val revisionName = Regex("r[1-9][0-9]{0,9}-[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
    private val partName = Regex("(catalog|items|points|zones)-[a-f0-9]{64}\\.part(?:\\.tmp)?")

    init {
        scope.validate()
        require(scope.tier == "essential")
    }

    override suspend fun <T> withManifest(manifest: PackManifestV1,
                                          block: suspend (PilotChunkSession) -> T): T = withContext(Dispatchers.IO) {
        require(manifest.parkId == scope.parkId && manifest.locale == scope.locale &&
            manifest.tier == scope.tier && manifest.revisionSequence in 1L..2147483647L &&
            Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(manifest.revisionId))
        require(manifest.chunks.size == 4 && manifest.chunks.map { it.role }.toSet() == LocalPackEvidence.roles &&
            manifest.chunks.all { it.id == it.role && it.transferBytes in 1L..LocalPackEvidence.maximumObjectBytes.toLong() &&
                Regex("[a-f0-9]{64}").matches(it.sha256) && it.etag == "\"" + it.sha256 + "\"" })
        ensurePilotDirectory(root)
        ensurePilotDirectory(directory)
        val lock = directory.child("scope.lock")
        require(lock.isSafe)
        val lease = lock.acquire()
        try {
                val revision = directory.child("r${manifest.revisionSequence}-${manifest.revisionId}")
                val entries = directory.listFiles()
                require(entries.size <= 3 && entries.all {
                    it.isSafe && (it.name == "scope.lock" && it.isFile ||
                        revisionName.matches(it.name) && it.isDirectory)
                }) { "pilot_download_inventory" }
                // Validate all children before deleting an obsolete revision.
                for (other in entries.filter { it.isDirectory && it != revision }) {
                    val files = checkedParts(other)
                    for (part in files) check(part.delete())
                    check(other.delete())
                }
                ensurePilotDirectory(revision)
                val names = manifest.chunks.map { name(it) }.toSet()
                for (part in checkedParts(revision)) {
                    // Temp files may be incomplete after an abrupt process death.
                    if (part.name !in names) check(part.delete())
                }
                syncPilotDirectory(revision)
                syncPilotDirectory(directory)
                require(directory.usableSpace >= 2L * 1024 * 1024) { "pilot_download_space" }
                val session = Session(revision, manifest.chunks.associateBy { it.role })
                block(session)
        } finally { lease.release() }
    }

    override suspend fun hasStaged(): Boolean = withContext(Dispatchers.IO) {
        if (!directory.exists()) return@withContext false
        require(directory.isDirectory && directory.isSafe)
        directory.listFiles().any { it.isDirectory }
    }

    override suspend fun clearStaged(): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!directory.exists()) return@withContext true
            require(directory.isDirectory && directory.isSafe)
            val lock = directory.child("scope.lock")
            require(lock.isSafe)
            val lease = lock.acquire()
            try {
                val entries = directory.listFiles()
                require(entries.size <= 3 && entries.all {
                    it.isSafe && (it.name == "scope.lock" && it.isFile ||
                        revisionName.matches(it.name) && it.isDirectory)
                }) { "pilot_download_inventory" }
                for (revision in entries.filter { it.isDirectory }) {
                    for (part in checkedParts(revision)) check(part.delete())
                    check(revision.delete())
                }
                syncPilotDirectory(directory)
                directory.listFiles().none { it.isDirectory }
            } finally { lease.release() }
        } catch (_: Exception) { false }
    }

    private inner class Session(private val folder: PilotPrivateFile,
                                private val descriptors: Map<String, PackManifestV1ChunksItem>) : PilotChunkSession {
        private fun part(chunk: PackManifestV1ChunksItem): PilotPrivateFile {
            require(descriptors[chunk.role] == chunk) { "pilot_download_descriptor" }
            return folder.child(name(chunk)).also { require(it.isSafe) }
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
            return path.readExact(chunk.transferBytes.toInt())
        }

        override fun checkpoint(chunk: PackManifestV1ChunksItem, prefix: ByteArray) {
            val target = part(chunk)
            require(prefix.size.toLong() in 1L..chunk.transferBytes)
            val temp = folder.child(target.name + ".tmp")
            require(temp.isSafe)
            if (temp.exists()) check(temp.isFile && temp.delete())
            temp.writeNew(prefix)
            temp.renameTo(target)
            syncPilotDirectory(folder)
        }

        override fun discard(chunk: PackManifestV1ChunksItem) {
            val target = part(chunk)
            for (file in listOf(target, folder.child(target.name + ".tmp"))) {
                require(file.isSafe)
                if (file.exists()) check(file.isFile && file.delete())
            }
            syncPilotDirectory(folder)
        }
    }

    private fun name(chunk: PackManifestV1ChunksItem) = "${chunk.role}-${chunk.sha256}.part"

    private fun checkedParts(folder: PilotPrivateFile): List<PilotPrivateFile> {
        require(folder.isDirectory && folder.isSafe)
        val files = folder.listFiles()
        require(files.size <= 8 && files.all {
            it.isFile && it.isSafe && partName.matches(it.name)
        }) { "pilot_download_inventory" }
        return files
    }

    private fun syncPilotDirectory(file: PilotPrivateFile) {
        require(file.isDirectory && file.isSafe)
        file.sync()
    }
}
