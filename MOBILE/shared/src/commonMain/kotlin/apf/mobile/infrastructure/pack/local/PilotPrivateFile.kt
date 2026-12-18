package apf.mobile.infrastructure.pack.local

/** Platform-private path adapter. Only app-owned validated child names; never
 * take paths from a manifest, server URL or UI. Implementations reject links,
 * perform bounded IO and explicitly synchronize durability boundaries.
 */
internal interface PilotPrivateFile {
    val path: String
    val name: String
    val parent: PilotPrivateFile
    val isSafe: Boolean
    val isFile: Boolean
    val isDirectory: Boolean
    val usableSpace: Long
    fun child(name: String): PilotPrivateFile
    fun exists(): Boolean
    fun length(): Long
    fun listFiles(): List<PilotPrivateFile>
    fun mkdir(): Boolean
    fun createNewFile(): Boolean
    fun delete(): Boolean
    fun readExact(maximum: Int): ByteArray
    fun writeNew(bytes: ByteArray)
    fun sync()
    fun renameTo(target: PilotPrivateFile)
    fun acquire(): PilotFileLease
}

internal fun interface PilotFileLease {
    fun release()
}

internal fun requirePilotChildName(name: String) {
    require(name.length in 1..220 && name != "." && name != ".." &&
        name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "._-" })
}

internal fun ensurePilotDirectory(file: PilotPrivateFile) {
    require(file.isSafe)
    if (!file.isDirectory) {
        check(file.mkdir() || file.isDirectory)
        file.parent.sync()
    }
    require(file.isSafe && file.isDirectory)
}
