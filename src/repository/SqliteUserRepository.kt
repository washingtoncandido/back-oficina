package repository

import model.AppUser
import model.UserRole
import java.sql.DriverManager

class SqliteUserRepository(
    private val databasePath: String = System.getenv("DATABASE_PATH") ?: "oficinas.db"
) : UserRepository {

    init {
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA foreign_keys = ON")
                statement.execute("""CREATE TABLE IF NOT EXISTS app_users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT NOT NULL UNIQUE,
                    password_hash TEXT NOT NULL,
                    role TEXT NOT NULL,
                    workshop_id INTEGER,
                    FOREIGN KEY (workshop_id) REFERENCES workshops(id)
                )""")
            }
        }
    }

    override fun findByUsername(username: String): Pair<AppUser, String>? {
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            connection.prepareStatement(
                "SELECT id, username, password_hash, role, workshop_id FROM app_users WHERE username = ?"
            ).use { statement ->
                statement.setString(1, username)
                statement.executeQuery().use { result ->
                    if (!result.next()) return null
                    val workshopId = result.getObject(5)?.let { (it as Number).toLong() }
                    val user = AppUser(
                        id = result.getLong(1),
                        username = result.getString(2),
                        role = UserRole.valueOf(result.getString(4)),
                        workshopId = workshopId
                    )
                    return user to result.getString(3)
                }
            }
        }
    }

    override fun create(username: String, passwordHash: String, role: UserRole, workshopId: Long?) {
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            connection.prepareStatement(
                "INSERT OR IGNORE INTO app_users(username, password_hash, role, workshop_id) VALUES (?, ?, ?, ?)"
            ).use { statement ->
                statement.setString(1, username)
                statement.setString(2, passwordHash)
                statement.setString(3, role.name)
                if (workshopId == null) statement.setNull(4, java.sql.Types.INTEGER)
                else statement.setLong(4, workshopId)
                statement.executeUpdate()
            }
        }
    }
}
