package apf.mobile.infrastructure.pack.local

import android.content.Context
import apf.mobile.application.*
import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.download.AndroidFixtureChunkDownload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.io.File
import java.security.MessageDigest
import kotlin.time.Instant
import kotlin.time.TimeSource

/**
 * Explicitly synthetic acceptance probe. Fixture assets are present only in the dev flavor.
 * No network, actual registry, actual park, account or journal access. Fixed fixture clock
 * and public test key are NEVER used to validate real APF packs.
 */
class AndroidLocalPackRecipeProbe(context: Context) : PackRecipeProbe {
    private val app = context.applicationContext
    private val directory = File(app.noBackupFilesDir, "imp017-recipe-only")
    private val active = File(directory, "fixture.db")
    private val staging = File(directory, "candidate.db")
    private val mutex = Mutex()
    private val atomicInstall = AndroidAtomicInstallRecipe(app)
    private val downloadDirectory = File(app.noBackupFilesDir, "imp018-recipe-only")

    init {
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
    }

    override suspend fun run(action: PackRecipeAction): PackRecipeResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val start = TimeSource.Monotonic.markNow()
            try {
                when (action) {
                    PackRecipeAction.CREATE -> create()
                    PackRecipeAction.READ -> read()
                    PackRecipeAction.CORRUPT -> corrupt()
                    PackRecipeAction.CLEAR -> clear()
                    PackRecipeAction.DOWNLOAD_PAUSE -> download(pause = true)
                    PackRecipeAction.DOWNLOAD_RESUME -> download()
                    PackRecipeAction.DOWNLOAD_CORRUPT -> download(corrupt = true)
                    PackRecipeAction.INSTALL_FIRST, PackRecipeAction.INSTALL_UPDATE,
                    PackRecipeAction.INSTALL_FAIL_BEFORE, PackRecipeAction.INSTALL_FAIL_DURING,
                    PackRecipeAction.INSTALL_RECOVER, PackRecipeAction.INSTALL_REVOKE,
                    PackRecipeAction.INSTALL_RESET -> atomicInstall.run(action)
                    PackRecipeAction.DOWNLOAD_CLEAR -> {
                        AndroidFixtureChunkDownload(downloadDirectory).clear()
                        PackRecipeResult(PackRecipeOutcome.DOWNLOAD_CLEARED)
                    }
                }.copy(elapsedMillis = start.elapsedNow().inWholeMilliseconds)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                PackRecipeResult(PackRecipeOutcome.FAILED)
            }
        }
    }

    override suspend fun manage(request: ManagementRecipeRequest): ManagementRecipeResult =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try { atomicInstall.manage(request) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { ManagementRecipeResult(failed = true) }
            }
        }

    private fun create(): PackRecipeResult {
        if (active.exists()) return PackRecipeResult(PackRecipeOutcome.ALREADY_EXISTS)
        val pack = prepare(false)
        check(directory.isDirectory || directory.mkdir())
        check(staging.createNewFile()) { "recipe_staging_exists" }
        try {
            val db = AndroidLocalPackSqliteConnection.open(staging, false)
            try { LocalPackCatalogWriter.write(db, pack) } finally { db.close() }
            // This isolated fixture is not the IMP-019 registry/pointer install protocol.
            check(!active.exists() && staging.renameTo(active))
            return read().copy(outcome = PackRecipeOutcome.CREATED)
        } finally {
            if (staging.exists()) staging.delete()
        }
    }

    private fun read(): PackRecipeResult {
        if (!active.isFile) return PackRecipeResult(PackRecipeOutcome.MISSING)
        val prepared = prepare(false)
        val db = AndroidLocalPackSqliteConnection.open(active, true)
        try {
            val reader = LocalPackCatalogReader(db, LocalPackIdentity.from(prepared))
            val items = reader.items(limit = 10)
            check(reader.parkName() == prepared.catalog.name &&
                reader.zones() == prepared.catalog.zones &&
                items == prepared.catalog.items.sortedWith(compareBy<LocalPackItem> { it.name }.thenBy { it.id }) &&
                reader.items("Attraction", "z1").size == 2 &&
                reader.item("ride-1")?.name == "Attraction A") { "recipe_data" }
            return PackRecipeResult(PackRecipeOutcome.READ, reader.parkName(), items.map { it.name },
                databaseBytes = active.length())
        } finally { db.close() }
    }

    private fun corrupt(): PackRecipeResult {
        val before = read()
        if (before.outcome != PackRecipeOutcome.READ) return before
        val beforeDigest = fileDigest()
        val error = try {
            prepare(true)
            null
        } catch (e: IllegalArgumentException) { e.message }
        check(error == "chunk_hash") { "recipe_expected_hash_rejection" }
        val after = read()
        check(after == before && beforeDigest.contentEquals(fileDigest())) { "recipe_fixture_changed" }
        return after.copy(outcome = PackRecipeOutcome.CORRUPTION_REJECTED)
    }

    private fun fileDigest(): ByteArray {
        require(active.length() in 1L..2_097_152L)
        val digest = MessageDigest.getInstance("SHA-256")
        active.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                check(count > 0)
                total += count
                require(total <= 2_097_152L)
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest()
    }

    private fun clear(): PackRecipeResult {
        // Only the two exact fixture names and their SQLite sidecars; no recursive delete.
        for (file in listOf(active, staging)) {
            for (suffix in listOf("", "-journal", "-wal", "-shm")) {
                val target = File(file.path + suffix)
                check(!target.exists() || target.delete())
            }
        }
        return PackRecipeResult(PackRecipeOutcome.CLEARED)
    }

    private fun download(pause: Boolean = false, corrupt: Boolean = false): PackRecipeResult {
        val transport = AndroidFixtureChunkDownload(downloadDirectory)
        val before = if (active.isFile) fileDigest() else null
        if (pause || corrupt) transport.clear()
        var paused = false
        val result = try {
            val pack = prepare(false) { chunk, bytes ->
                if (corrupt && chunk.role == "items") bytes[0] = (bytes[0].toInt() xor 1).toByte()
                transport.fetch(chunk, bytes, pause && chunk.role == "items") ?: run {
                    paused = true
                    throw IllegalArgumentException("fixture_paused")
                }
            }
            check(!pause && !corrupt) { "fixture_expected_interruption" }
            PackRecipeResult(PackRecipeOutcome.DOWNLOAD_VERIFIED, pack.catalog.name,
                pack.catalog.items.map { it.name })
        } catch (failure: IllegalArgumentException) {
            when {
                pause && paused && failure.message == "fixture_paused" ->
                    PackRecipeResult(PackRecipeOutcome.DOWNLOAD_PAUSED)
                corrupt && failure.message == "chunk_hash" ->
                    PackRecipeResult(PackRecipeOutcome.DOWNLOAD_REJECTED)
                else -> throw failure
            }
        }
        check(if (before == null) !active.exists() else active.isFile && before.contentEquals(fileDigest()))
        return result.copy(receivedBytes = transport.receivedBytes,
            resumedBytes = transport.resumedBytes, partialBytes = transport.partialBytes)
    }

    private fun prepare(corrupt: Boolean,
        transfer: ((PackManifestV1ChunksItem, ByteArray) -> ByteArray)? = null): PreparedLocalPack {
        val bytes = app.assets.open("imp017-catalog-fixture.json").use { stream ->
            val buffer = ByteArray(16 * 1024 + 1)
            var size = 0
            while (size < buffer.size) {
                val n = stream.read(buffer, size, buffer.size - size)
                if (n == -1) break
                check(n > 0)
                size += n
            }
            require(size in 1..16 * 1024)
            buffer.copyOf(size)
        }
        val root = PackStrictJson.parse(bytes, 16 * 1024).jsonObject
        require(root.keys == setOf("payload", "signature", "chunks"))
        val payload = root.getValue("payload").jsonPrimitive.content.encodeToByteArray()
        val signature = root.getValue("signature").jsonPrimitive.content
        val chunks = root.getValue("chunks").jsonObject
        require(chunks.keys == setOf("catalog", "zones", "items", "points"))
        val envelope = buildJsonObject {
            put("keyId", "fixture-only-p256")
            put("algorithm", "ES256-P1363")
            put("payloadBase64Url", PackContractReader.encodeBase64Url(payload))
            put("signatureBase64Url", signature)
        }.toString().encodeToByteArray()
        val now = Instant.parse("2026-12-08T00:00:00Z")
        val end = Instant.parse("2027-01-01T00:00:00Z")
        val key = PackTrustedKey("fixture-only-p256",
            PackContractReader.decodeBase64Url("MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaxfR8uEsQkf4vOblY6RA8ncDfYEt6zOg9KE5RdiYwpZP40Li_hp_m47n60p8D54WK84zV2sxXs7LtkBoN79R9Q", 200),
            Instant.parse("2026-12-01T00:00:00Z"), end)
        val context = PackValidationContext("fixture-park", "fr", "essential", "android", "0.2.0",
            now, true, setOf("catalog"), 0, emptySet())
        return LocalPackImportPreparer(AndroidLocalPackGzipDecoder).prepare(
            envelope, PackTrustSnapshot(listOf(key), emptySet(), end), ::AndroidPackSignatureVerifier, context
        ) { chunk ->
            val bytes = PackContractReader.decodeBase64Url(chunks.getValue(chunk.role).jsonPrimitive.content, 2048)
            if (corrupt && chunk.role == "items") bytes[0] = (bytes[0].toInt() xor 1).toByte()
            transfer?.invoke(chunk, bytes) ?: bytes
        }.also {
            check(it.payloadSha256 == "9141320318d5b4a5f7db417a512b47ad2d11ecdb9582b66104d1be1d9bca59ba")
        }
    }
}
