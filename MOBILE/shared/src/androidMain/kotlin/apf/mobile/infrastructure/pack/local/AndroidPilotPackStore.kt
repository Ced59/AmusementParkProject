package apf.mobile.infrastructure.pack.local

import android.content.Context
import android.system.Os
import android.system.OsConstants
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.download.PilotPackReadiness
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

/**
 * Real Essential bytes, separate from every Dev diagnostic/fixture, account and journal.
 * One configured pilot scope per instance. Original envelope and chunks are retained
 * beside the app-created SQLite DB; every open reauthenticates and compares all rows.
 * Private non-backup directory, fsync before pointer commit, no TTL/lock stealing.
 *
 * Not registered in the app yet: caller must provision independent authenticated trust,
 * clock and revocation policy. Never use a fixture key or simulated time here.
 */
internal class AndroidPilotPackStore(
    context: Context,
    private val scope: PackChoiceScope,
    private val trust: () -> PackTrustSnapshot,
    private val policy: (Long) -> PackValidationContext,
) : LocalPilotPackStore {
    private val app = context.applicationContext
    private val root = File(app.noBackupFilesDir.canonicalFile, "apf-pilot-packs-v1")
    private val directory = File(root, scope.parkId + "-" + scope.locale + "-essential")
    private val registryFile = File(directory, "registry.db")
    private val preparer = LocalPackImportPreparer(AndroidLocalPackGzipDecoder)
    private val revisionName = Regex("r([1-9][0-9]{0,9})")
    private val maxDatabaseBytes = 4L * 1024 * 1024
    private val reserveBytes = 8L * 1024 * 1024

    init {
        scope.validate()
        require(scope.tier == "essential")
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
    }

    override suspend fun highWater(): Long = withContext(Dispatchers.IO) {
        fenced { withRegistry { it.state().highWater } }
    }

    override suspend fun activeIdentity(): LocalPackIdentity? = withContext(Dispatchers.IO) {
        fenced {
            withRegistry { registry ->
                val identity = registry.state().active ?: return@withRegistry null
                identity.takeIf { !registry.isRevoked(it) && verifyStored(it, it.revisionSequence - 1) != null }
            }
        }
    }

    override suspend fun install(evidence: LocalPackEvidence,
                                 currentOffer: PilotPackReadiness.Available): LocalPackIdentity = withContext(Dispatchers.IO) {
        val jobContext = currentCoroutineContext()
        jobContext.ensureActive()
        fenced {
            withRegistry { registry ->
                val state = registry.state()
                val context = currentContext(state.highWater)
                val pack = evidence.prepare(trust(), ::AndroidPackSignatureVerifier, context, preparer)
                val identity = LocalPackIdentity.from(pack)
                require(LocalPackInstallPolicy.isCurrent(currentOffer, pack, evidence, context, state.highWater))
                require(state.contains(identity) && identity.revisionSequence > state.highWater)
                require(pack.manifest.requiredFreeBytes <= directory.usableSpace &&
                    reserveBytes <= directory.usableSpace - pack.manifest.requiredFreeBytes) { "pilot_space" }

                // Reclaim only unreferenced directories after reading the durable registry.
                // Never delete a candidate after an ambiguous commit; the next fenced
                // operation must inspect the registry first.
                cleanup(state)
                val candidate = revisionDirectory(identity.revisionSequence)
                check(!candidate.exists())
                ensureDirectory(candidate)
                writeNew(File(candidate, "envelope.json"), evidence.copyEnvelope())
                for (role in LocalPackEvidence.roles) writeNew(File(candidate, "$role.gz"), evidence.copyChunk(role))
                val dbFile = File(candidate, "catalog.db")
                check(dbFile.createNewFile())
                val db = AndroidLocalPackSqliteConnection.open(dbFile, false)
                try {
                    durableSqlite(db)
                    require(LocalPackCatalogWriter.write(db, pack) == identity)
                } finally { db.close() }
                syncFile(dbFile)
                syncDirectory(candidate)
                syncDirectory(directory)

                jobContext.ensureActive()
                check(registry.activate(identity, { requested ->
                    if (requested == identity) {
                        val verified = verifyStored(requested, state.highWater)
                        verified != null && LocalPackInstallPolicy.isCurrent(currentOffer, verified, evidence,
                            currentContext(state.highWater), state.highWater)
                    } else verifyStored(requested, requested.revisionSequence - 1) != null
                }) {
                    // Recheck the independent trust, known revocations and offer deadline
                    // inside the same transaction, before advancing the active pointer.
                    jobContext.ensureActive()
                    val fresh = currentContext(state.highWater)
                    val verified = readEvidence(identity.revisionSequence)
                        .prepare(trust(), ::AndroidPackSignatureVerifier, fresh, preparer)
                    require(LocalPackIdentity.from(verified) == identity &&
                        LocalPackInstallPolicy.isCurrent(currentOffer, verified, evidence, fresh, state.highWater))
                    jobContext.ensureActive()
                }) { "pilot_activation" }
                syncDirectory(directory)
                // Defer cleanup to the next fenced install, so a cleanup failure cannot
                // falsely report a successfully committed activation as unsuccessful.
                identity
            }
        }
    }

    override suspend fun readActive(): LocalPackCatalog? = withContext(Dispatchers.IO) {
        fenced {
            withRegistry { registry ->
                val state = registry.state()
                val active = state.active ?: return@withRegistry null
                if (registry.isRevoked(active)) return@withRegistry null
                // Only the retained exact active identity can use seq-1 when checking
                // its existing signature; this NEVER authorizes a new older import.
                // An unavailable/corrupt active copy does not authorize an old fallback.
                verifyStored(active, active.revisionSequence - 1)?.catalog
            }
        }
    }

    private fun currentContext(highWater: Long): PackValidationContext =
        policy(highWater).also {
            require(it.parkId == scope.parkId && it.locale == scope.locale && it.tier == scope.tier &&
                it.platform == "android" && it.capabilities == setOf("catalog") &&
                it.lastAcceptedSequence == highWater && it.clockTrusted) { "pilot_policy" }
        }

    private fun <T> fenced(block: () -> T): T {
        ensureDirectory(root)
        ensureDirectory(directory)
        val lock = File(directory, "scope.lock")
        require(lock.canonicalFile == lock.absoluteFile)
        RandomAccessFile(lock, "rw").use { file ->
            val lease = checkNotNull(file.channel.tryLock()) { "pilot_busy" }
            try { return block() } finally { lease.release() }
        }
    }

    private fun <T> withRegistry(block: (LocalPackRegistry) -> T): T {
        require(registryFile.canonicalFile == registryFile.absoluteFile)
        initializeRegistryIfAbsent()
        require(registryFile.isFile && registryFile.length() in 1L..maxDatabaseBytes)
        val db = AndroidLocalPackSqliteConnection.openRegistry(registryFile)
        try {
            durableSqlite(db)
            return block(LocalPackRegistry(db, scope.parkId, scope.locale, scope.tier, false))
        } finally { db.close() }
    }

    private fun initializeRegistryIfAbsent() {
        val temp = File(directory, "registry.init.db")
        val scratch = listOf(temp, File(temp.path + "-journal"), File(temp.path + "-wal"), File(temp.path + "-shm"))
        // Only this never-published filename can be removed after interruption.
        // Never reset an existing final registry, including an empty/corrupt one.
        require(scratch.all { it.canonicalFile == it.absoluteFile && (!it.exists() || it.isFile) })
        if (registryFile.exists()) {
            require(scratch.none { it.exists() }) { "pilot_registry_ambiguous" }
            return
        }
        require(revisions().isEmpty()) { "pilot_registry_missing" }
        require(listOf("-journal", "-wal", "-shm").none { File(registryFile.path + it).exists() })
        for (file in scratch) if (file.exists()) check(file.delete())
        check(temp.createNewFile())
        val db = AndroidLocalPackSqliteConnection.open(temp, false)
        try {
            durableSqlite(db)
            require(LocalPackRegistry(db, scope.parkId, scope.locale, scope.tier, true).state().highWater == 0L)
        } finally { db.close() }
        require(scratch.drop(1).none { it.exists() })
        syncFile(temp)
        // Exclusive scope fence held; final path must not already exist.
        check(!registryFile.exists())
        Os.rename(temp.absolutePath, registryFile.absolutePath)
        syncDirectory(directory)
    }

    private fun durableSqlite(db: LocalPackSqliteConnection) {
        require(db.query("PRAGMA journal_mode=DELETE", maximumRows = 1) == listOf(listOf("delete")))
        db.execute("PRAGMA synchronous=FULL")
        require(db.query("PRAGMA synchronous", maximumRows = 1) == listOf(listOf("2")))
    }

    private fun verifyStored(identity: LocalPackIdentity, highWater: Long): PreparedLocalPack? {
        return try {
            identity.validate()
            val pack = readEvidence(identity.revisionSequence)
                .prepare(trust(), ::AndroidPackSignatureVerifier, currentContext(highWater), preparer)
            if (LocalPackIdentity.from(pack) != identity) return null
            val path = File(revisionDirectory(identity.revisionSequence), "catalog.db")
            if (!path.isFile || path.canonicalFile != path.absoluteFile ||
                path.length() !in 1L..maxDatabaseBytes ||
                listOf("-wal", "-shm", "-journal").any { File(path.path + it).exists() }) return null
            val db = AndroidLocalPackSqliteConnection.open(path, true)
            try {
                val reader = LocalPackCatalogReader(db, identity)
                if (db.query("PRAGMA quick_check(1)", maximumRows = 1) != listOf(listOf("ok")) ||
                    db.query("PRAGMA foreign_key_check", maximumRows = 1).isNotEmpty() ||
                    !reader.matchesSignedCatalog(pack.catalog)) null else pack
            } finally { db.close() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { null }
    }

    private fun readEvidence(sequence: Long): LocalPackEvidence {
        val path = revisionDirectory(sequence)
        require(path.isDirectory && path.canonicalFile == path.absoluteFile)
        return LocalPackEvidence(readBounded(File(path, "envelope.json")),
            LocalPackEvidence.roles.associateWith { readBounded(File(path, "$it.gz")) })
    }

    private fun readBounded(file: File): ByteArray {
        require(file.isFile && file.canonicalFile == file.absoluteFile &&
            file.length() in 1L..LocalPackEvidence.maximumObjectBytes.toLong())
        val bytes = ByteArray(file.length().toInt())
        file.inputStream().use { input ->
            var offset = 0
            while (offset < bytes.size) {
                val count = input.read(bytes, offset, bytes.size - offset)
                check(count > 0) { "pilot_short" }
                offset += count
            }
            check(input.read() == -1) { "pilot_long" }
        }
        return bytes
    }

    private fun writeNew(file: File, bytes: ByteArray) {
        require(bytes.size in 1..LocalPackEvidence.maximumObjectBytes && file.canonicalFile == file.absoluteFile)
        check(file.createNewFile())
        file.outputStream().use { out -> out.write(bytes); out.fd.sync() }
    }

    private fun revisions(): List<Long> {
        val entries = checkNotNull(directory.listFiles())
        require(entries.size <= 12) { "pilot_inventory" }
        return entries.mapNotNull { file ->
            val match = revisionName.matchEntire(file.name)
            if (match == null) {
                require(file.name in setOf("scope.lock", "registry.db", "registry.db-journal", "registry.db-wal", "registry.db-shm",
                    "registry.init.db", "registry.init.db-journal", "registry.init.db-wal", "registry.init.db-shm")
                    && file.isFile && file.canonicalFile == file.absoluteFile) { "pilot_inventory" }
                null
            } else {
                require(file.isDirectory && file.canonicalFile == file.absoluteFile)
                match.groupValues[1].toLong().also { require(it in 1L..2147483647L) }
            }
        }
    }

    private fun cleanup(state: LocalPackActivationState) {
        val retained = listOfNotNull(state.active?.revisionSequence, state.previous?.revisionSequence)
        for (sequence in revisions()) if (sequence !in retained) {
            val folder = revisionDirectory(sequence)
            val files = checkNotNull(folder.listFiles())
            val allowed = setOf("envelope.json", "catalog.db", "catalog.db-journal", "catalog.db-wal", "catalog.db-shm") +
                LocalPackEvidence.roles.map { "$it.gz" }
            // Validate every entry before deleting anything. No recursive deletion.
            require(files.size <= allowed.size && files.all {
                it.name in allowed && it.isFile && it.canonicalFile == it.absoluteFile
            }) { "pilot_inventory" }
            for (file in files) check(file.delete())
            check(folder.delete())
        }
        syncDirectory(directory)
    }

    private fun revisionDirectory(sequence: Long): File {
        require(sequence in 1L..2147483647L)
        return File(directory, "r$sequence")
    }

    private fun ensureDirectory(file: File) {
        require(file.canonicalFile == file.absoluteFile)
        if (!file.isDirectory) {
            check(file.mkdir() || file.isDirectory)
            syncDirectory(checkNotNull(file.parentFile))
        }
        require(file.isDirectory)
    }

    private fun syncFile(file: File) {
        require(file.isFile && file.canonicalFile == file.absoluteFile && file.length() in 1L..maxDatabaseBytes)
        RandomAccessFile(file, "rw").use { it.fd.sync() }
    }

    private fun syncDirectory(file: File) {
        val fd = Os.open(file.absolutePath, OsConstants.O_RDONLY, 0)
        try {
            require(OsConstants.S_ISDIR(Os.fstat(fd).st_mode))
            Os.fsync(fd)
        } finally { Os.close(fd) }
    }
}
