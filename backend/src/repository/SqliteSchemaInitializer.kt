package repository

import java.sql.Connection

class SqliteSchemaInitializer(private val databaseProvider: DatabaseProvider) {
    private val lock = Any()

    fun initialize() = synchronized(lock) {
        databaseProvider.openConnection(autoCommit = false).use { connection ->
            createMigrationTable(connection)
            applyMigration(connection, 1, "base_schema") { createBaseSchema(connection) }
            applyMigration(connection, 2, "stock_movement_actor") { ensureColumn(connection, "stock_movements", "actor_username", "TEXT") }
            applyMigration(connection, 3, "customer_email") { ensureColumn(connection, "customers", "email", "TEXT") }
            applyMigration(connection, 4, "motorcycles") { createMotorcyclesTable(connection) }
            applyMigration(connection, 5, "service_requests") { createServiceRequestsTable(connection) }
            seedData(connection)
            connection.commit()
        }
    }

    private fun createMigrationTable(connection: Connection) {
        connection.createStatement().use { statement ->
            statement.execute("""
                CREATE TABLE IF NOT EXISTS schema_migrations (
                    version INTEGER PRIMARY KEY,
                    name TEXT NOT NULL,
                    applied_at TEXT NOT NULL
                )
            """)
        }
    }

    private fun applyMigration(connection: Connection, version: Int, name: String, migration: () -> Unit) {
        val applied = connection.prepareStatement("SELECT 1 FROM schema_migrations WHERE version = ?").use { statement ->
            statement.setInt(1, version)
            statement.executeQuery().use { result -> result.next() }
        }
        if (!applied) {
            migration()
            connection.prepareStatement(
                "INSERT INTO schema_migrations(version, name, applied_at) VALUES (?, ?, strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))"
            ).use { statement ->
                statement.setInt(1, version)
                statement.setString(2, name)
                statement.executeUpdate()
            }
            connection.commit()
        }
    }

    private fun createBaseSchema(connection: Connection) {
        val statements = listOf(
            """CREATE TABLE IF NOT EXISTS workshops (
                id INTEGER PRIMARY KEY,
                name TEXT NOT NULL,
                location TEXT NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS catalog_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                description TEXT NOT NULL,
                item_type TEXT NOT NULL,
                price TEXT NOT NULL
            )""",
            """CREATE TABLE IF NOT EXISTS workshop_stock (
                workshop_id INTEGER NOT NULL,
                catalog_item_id INTEGER NOT NULL,
                quantity INTEGER NOT NULL CHECK (quantity >= 0),
                PRIMARY KEY (workshop_id, catalog_item_id),
                FOREIGN KEY (workshop_id) REFERENCES workshops(id),
                FOREIGN KEY (catalog_item_id) REFERENCES catalog_items(id)
            )""",
            """CREATE TABLE IF NOT EXISTS stock_movements (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                workshop_id INTEGER NOT NULL,
                catalog_item_id INTEGER NOT NULL,
                item_type TEXT NOT NULL,
                movement_type TEXT NOT NULL,
                quantity INTEGER NOT NULL,
                previous_balance INTEGER NOT NULL,
                resulting_balance INTEGER NOT NULL,
                occurred_at TEXT NOT NULL,
                FOREIGN KEY (workshop_id) REFERENCES workshops(id),
                FOREIGN KEY (catalog_item_id) REFERENCES catalog_items(id)
            )""",
            """CREATE TABLE IF NOT EXISTS app_users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT NOT NULL UNIQUE,
                password_hash TEXT NOT NULL,
                role TEXT NOT NULL,
                workshop_id INTEGER,
                FOREIGN KEY (workshop_id) REFERENCES workshops(id)
            )""",
            """CREATE TABLE IF NOT EXISTS customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                email TEXT,
                contact1 TEXT NOT NULL,
                contact2 TEXT,
                created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
            )""",
            "CREATE INDEX IF NOT EXISTS idx_customers_name ON customers(name)",
            "CREATE INDEX IF NOT EXISTS idx_customers_contact1 ON customers(contact1)",
            "CREATE INDEX IF NOT EXISTS idx_customers_contact2 ON customers(contact2)"
        )
        connection.createStatement().use { statement ->
            statements.forEach(statement::execute)
        }
    }

    private fun createMotorcyclesTable(connection: Connection) {
        connection.createStatement().use { statement ->
            statement.execute("""
                CREATE TABLE IF NOT EXISTS motorcycles (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    customer_id INTEGER NOT NULL,
                    plate TEXT NOT NULL,
                    brand TEXT NOT NULL,
                    model TEXT NOT NULL,
                    year INTEGER NOT NULL,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE(customer_id, plate),
                    FOREIGN KEY (customer_id) REFERENCES customers(id)
                )
            """)
            statement.execute("CREATE INDEX IF NOT EXISTS idx_motorcycles_customer ON motorcycles(customer_id)")
            statement.execute("CREATE INDEX IF NOT EXISTS idx_motorcycles_plate ON motorcycles(plate)")
        }
    }

    private fun createServiceRequestsTable(connection: Connection) {
        connection.createStatement().use { statement ->
            statement.execute("""
                CREATE TABLE IF NOT EXISTS service_requests (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    customer_id INTEGER NOT NULL,
                    motorcycle_id INTEGER,
                    catalog_item_id INTEGER NOT NULL,
                    item_type TEXT NOT NULL,
                    description TEXT NOT NULL,
                    price TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (customer_id) REFERENCES customers(id),
                    FOREIGN KEY (motorcycle_id) REFERENCES motorcycles(id),
                    FOREIGN KEY (catalog_item_id) REFERENCES catalog_items(id)
                )
            """)
            statement.execute("CREATE INDEX IF NOT EXISTS idx_service_requests_customer ON service_requests(customer_id)")
            statement.execute("CREATE INDEX IF NOT EXISTS idx_service_requests_motorcycle ON service_requests(motorcycle_id)")
        }
    }

    private fun ensureColumn(connection: Connection, table: String, column: String, type: String) {
        var exists = false
        connection.createStatement().use { statement ->
            statement.executeQuery("PRAGMA table_info($table)").use { result ->
                while (result.next()) {
                    if (result.getString("name") == column) exists = true
                }
            }
            if (!exists) statement.execute("ALTER TABLE $table ADD COLUMN $column $type")
        }
    }

    private fun seedData(connection: Connection) {
        val workshopCount = connection.prepareStatement("SELECT COUNT(*) FROM workshops").use { statement ->
            statement.executeQuery().use { result -> if (result.next()) result.getInt(1) else 0 }
        }
        if (workshopCount == 0) {
            connection.prepareStatement("INSERT INTO workshops(id, name, location) VALUES (?, ?, ?)").use { statement ->
                listOf(
                    Triple(1L, "OFICINA CENTRAL", "CENTRO"),
                    Triple(2L, "OFICINA NORTE", "ZONA NORTE"),
                    Triple(3L, "OFICINA SUL", "ZONA SUL")
                ).forEach { (id, name, location) ->
                    statement.setLong(1, id)
                    statement.setString(2, name)
                    statement.setString(3, location)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        }

        val catalogCount = connection.prepareStatement("SELECT COUNT(*) FROM catalog_items").use { statement ->
            statement.executeQuery().use { result -> if (result.next()) result.getInt(1) else 0 }
        }
        if (catalogCount == 0) {
            connection.prepareStatement("INSERT INTO catalog_items(id, description, item_type, price) VALUES (?, ?, ?, ?)").use { statement ->
                listOf(
                    Triple(1L, "BIELA FAZER 150 / XTZ 150 CROSSER AUDAX", "89.90" to "PECA"),
                    Triple(2L, "ROLAMENTO 6305 ZZ C3 TKN", "42.50" to "PECA"),
                    Triple(3L, "KIT CORRENTE FAZER 250 / LANDER 250 RK", "210.00" to "PECA"),
                    Triple(4L, "TROCA DE ÓLEO E FILTRO", "75.00" to "SERVICO")
                ).forEach { (id, description, priceAndType) ->
                    statement.setLong(1, id)
                    statement.setString(2, description)
                    statement.setString(3, priceAndType.second)
                    statement.setString(4, priceAndType.first)
                    statement.addBatch()
                }
                statement.executeBatch()
            }

            connection.prepareStatement("INSERT INTO workshop_stock(workshop_id, catalog_item_id, quantity) VALUES (?, ?, ?)").use { statement ->
                listOf(
                    Triple(1L, 1L, 12), Triple(1L, 2L, 20), Triple(1L, 3L, 8),
                    Triple(2L, 1L, 7), Triple(2L, 2L, 15), Triple(2L, 3L, 5),
                    Triple(3L, 1L, 9), Triple(3L, 2L, 18), Triple(3L, 3L, 6)
                ).forEach { (workshopId, itemId, quantity) ->
                    statement.setLong(1, workshopId)
                    statement.setLong(2, itemId)
                    statement.setInt(3, quantity)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        }
    }
}
