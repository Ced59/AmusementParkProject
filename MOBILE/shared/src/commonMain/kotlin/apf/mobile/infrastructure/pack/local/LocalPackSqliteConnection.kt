package apf.mobile.infrastructure.pack.local

/** Internal adapter for an app-created staging DB or a read-only catalog DB.
 * Only static, app-owned SQL and bound values are accepted by the repository.
 * No networking, registry switching, filesystem path resolution or private journal. */
internal interface LocalPackSqliteConnection {
    val readOnly: Boolean
    fun execute(sql: String, args: List<Any?> = emptyList())
    fun query(sql: String, args: List<String> = emptyList(), maximumRows: Int): List<List<String?>>
    fun transaction(block: () -> Unit)
    fun close()
}
