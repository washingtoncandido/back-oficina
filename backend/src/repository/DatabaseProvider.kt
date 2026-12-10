package repository

import java.sql.Connection
import java.sql.DriverManager

interface DatabaseProvider {
    val databasePath: String
    fun openConnection(databasePath: String? = null, autoCommit: Boolean = true): Connection
}

class SqliteDatabaseProvider(override val databasePath: String) : DatabaseProvider {
    override fun openConnection(databasePath: String?, autoCommit: Boolean): Connection {
        val path = databasePath ?: this.databasePath
        return DriverManager.getConnection("jdbc:sqlite:$path").apply {
            this.autoCommit = autoCommit
            createStatement().use { statement ->
                statement.execute("PRAGMA busy_timeout = 10000")
                statement.execute("PRAGMA foreign_keys = ON")
            }
        }
    }

    companion object {
        fun fromEnvironment(): SqliteDatabaseProvider =
            SqliteDatabaseProvider(System.getenv("DATABASE_PATH") ?: "oficinas.db")
    }
}
