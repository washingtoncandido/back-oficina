package repository

import model.Customer
import java.sql.DriverManager

class SqliteCustomerRepository(
    private val databasePath: String = System.getenv("DATABASE_PATH") ?: "oficinas.db"
) : CustomerRepository {

    init {
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA busy_timeout = 10000")
                statement.execute("""CREATE TABLE IF NOT EXISTS customers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    contact1 TEXT NOT NULL,
                    contact2 TEXT,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_customers_name ON customers(name)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_customers_contact1 ON customers(contact1)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_customers_contact2 ON customers(contact2)")
            }
        }
    }

    override fun create(name: String, contact1: String, contact2: String?): Customer {
        val normalizedName = name.trim().replace(Regex("\\s+"), " ")
        val normalizedContact1 = contact1.trim()
        val normalizedContact2 = contact2?.trim()?.takeIf(String::isNotBlank)

        require(normalizedName.isNotBlank()) { "Customer name is required" }
        require(normalizedContact1.isNotBlank()) { "Customer primary contact is required" }

        var created: Customer? = null
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            val statement = connection.prepareStatement(
                "INSERT INTO customers(name, contact1, contact2) VALUES (?, ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS
            )
            statement.use { insert ->
                insert.setString(1, normalizedName)
                insert.setString(2, normalizedContact1)
                if (normalizedContact2 == null) insert.setNull(3, java.sql.Types.VARCHAR)
                else insert.setString(3, normalizedContact2)
                insert.executeUpdate()
                insert.generatedKeys.use { keys ->
                    require(keys.next()) { "Customer id was not generated" }
                    val id = keys.getLong(1)
                    created = Customer(id, normalizedName, normalizedContact1, normalizedContact2)
                }
            }
        }
        return created ?: throw IllegalStateException("Customer id was not generated")
    }

    override fun getById(customerId: Long): Customer? {
        var customer: Customer? = null
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            connection.prepareStatement("SELECT id, name, contact1, contact2 FROM customers WHERE id = ?").use { statement ->
                statement.setLong(1, customerId)
                statement.executeQuery().use { result ->
                    if (result.next()) customer = readCustomer(result)
                }
            }
        }
        return customer
    }

    override fun getAll(): List<Customer> {
        val customers = mutableListOf<Customer>()
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            connection.prepareStatement("SELECT id, name, contact1, contact2 FROM customers ORDER BY name, id").use { statement ->
                statement.executeQuery().use { result ->
                    while (result.next()) customers += readCustomer(result)
                }
            }
        }
        return customers
    }

    override fun search(query: String): List<Customer> {
        val normalizedQuery = query.trim().lowercase()
        if (normalizedQuery.isEmpty()) return getAll()

        val customers = mutableListOf<Customer>()
        DriverManager.getConnection("jdbc:sqlite:$databasePath").use { connection ->
            connection.prepareStatement(
                """SELECT id, name, contact1, contact2 FROM customers
                   WHERE LOWER(name) LIKE ? OR LOWER(contact1) LIKE ? OR LOWER(contact2) LIKE ?
                   ORDER BY name, id"""
            ).use { statement ->
                val pattern = "%$normalizedQuery%"
                statement.setString(1, pattern)
                statement.setString(2, pattern)
                statement.setString(3, pattern)
                statement.executeQuery().use { result ->
                    while (result.next()) customers += readCustomer(result)
                }
            }
        }
        return customers
    }

    private fun readCustomer(result: java.sql.ResultSet): Customer =
        Customer(
            id = result.getLong(1),
            name = result.getString(2),
            contact1 = result.getString(3),
            contact2 = result.getString(4)
        )
}
