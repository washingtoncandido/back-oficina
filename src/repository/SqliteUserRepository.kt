package repository

import model.AppUser
import model.UserRole

class SqliteUserRepository constructor(
    private val databaseProvider: DatabaseProvider
) : UserRepository {

    constructor(databasePath: String) : this(SqliteDatabaseProvider(databasePath))

    constructor() : this(SqliteDatabaseProvider.fromEnvironment())

    init {
        SqliteSchemaInitializer(databaseProvider).initialize()
    }

    override fun findByUsername(username: String): Pair<AppUser, String>? {
        databaseProvider.openConnection().use { connection ->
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
        databaseProvider.openConnection().use { connection ->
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
