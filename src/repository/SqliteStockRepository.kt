package repository

import model.CatalogItem
import model.ItemType
import model.MovementType
import model.StockMovement
import model.Workshop
import model.WorkshopStock
import java.math.BigDecimal
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant

class SqliteStockRepository(
    private val databasePath: String = System.getenv("DATABASE_PATH") ?: "oficinas.db"
) : StockRepository {

    private val lock = Any()

    init {
        synchronized(lock) {
            connection().use { connection ->
                createSchema(connection)
                seedData(connection)
            }
        }
    }

    private fun connection(): Connection =
        DriverManager.getConnection("jdbc:sqlite:$databasePath").apply {
            autoCommit = false
            createStatement().use { statement ->
                statement.execute("PRAGMA foreign_keys = ON")
                statement.execute("PRAGMA busy_timeout = 10000")
            }
        }

    private fun createSchema(connection: Connection) {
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
                actor_username TEXT,
                FOREIGN KEY (workshop_id) REFERENCES workshops(id),
                FOREIGN KEY (catalog_item_id) REFERENCES catalog_items(id)
            )"""
        )
        connection.createStatement().use { statement ->
            statements.forEach(statement::execute)

            var actorColumnExists = false
            statement.executeQuery("PRAGMA table_info(stock_movements)").use { result ->
                while (result.next()) {
                    if (result.getString("name") == "actor_username") actorColumnExists = true
                }
            }
            if (!actorColumnExists) {
                statement.execute("ALTER TABLE stock_movements ADD COLUMN actor_username TEXT")
            }
        }
        connection.commit()
    }

    private fun seedData(connection: Connection) {
        val workshopCount = connection.prepareStatement("SELECT COUNT(*) FROM workshops").use { statement ->
            statement.executeQuery().use { result -> if (result.next()) result.getInt(1) else 0 }
        }
        if (workshopCount == 0) {
            connection.prepareStatement("INSERT INTO workshops(id, name, location) VALUES (?, ?, ?)" ).use { statement ->
                listOf(
                    Triple(1L, "OFICINA CENTRAL", "CENTRO"),
                    Triple(2L, "OFICINA NORTE", "ZONA NORTE"),
                    Triple(3L, "OFICINA SUL", "ZONA SUL")
                ).forEach { (id, name, location) ->
                    statement.setLong(1, id); statement.setString(2, name); statement.setString(3, location)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        }

        val catalogCount = connection.prepareStatement("SELECT COUNT(*) FROM catalog_items").use { statement ->
            statement.executeQuery().use { result -> if (result.next()) result.getInt(1) else 0 }
        }
        if (catalogCount == 0) {
            connection.prepareStatement("INSERT INTO catalog_items(id, description, item_type, price) VALUES (?, ?, ?, ?)" ).use { statement ->
                val items = listOf(
                    Triple(1L, "BIELA FAZER 150 / XTZ 150 CROSSER AUDAX", "89.90" to ItemType.PECA),
                    Triple(2L, "ROLAMENTO 6305 ZZ C3 TKN", "42.50" to ItemType.PECA),
                    Triple(3L, "KIT CORRENTE FAZER 250 / LANDER 250 RK", "210.00" to ItemType.PECA),
                    Triple(4L, "TROCA DE ÓLEO E FILTRO", "75.00" to ItemType.SERVICO)
                )
                items.forEach { (id, description, priceAndType) ->
                    statement.setLong(1, id); statement.setString(2, description)
                    statement.setString(3, priceAndType.second.name); statement.setString(4, priceAndType.first)
                    statement.addBatch()
                }
                statement.executeBatch()
            }

            connection.prepareStatement("INSERT INTO workshop_stock(workshop_id, catalog_item_id, quantity) VALUES (?, ?, ?)" ).use { statement ->
                val stocks = listOf(
                    Triple(1L, 1L, 12), Triple(1L, 2L, 20), Triple(1L, 3L, 8),
                    Triple(2L, 1L, 7), Triple(2L, 2L, 15), Triple(2L, 3L, 5),
                    Triple(3L, 1L, 9), Triple(3L, 2L, 18), Triple(3L, 3L, 6)
                )
                stocks.forEach { (workshopId, itemId, quantity) ->
                    statement.setLong(1, workshopId); statement.setLong(2, itemId); statement.setInt(3, quantity)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        }
        connection.commit()
    }

    override fun getAllWorkshops(): List<Workshop> = synchronized(lock) {
        connection().use { connection ->
            connection.prepareStatement("SELECT id, name, location FROM workshops ORDER BY id").use { statement ->
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) add(Workshop(result.getLong(1), result.getString(2), result.getString(3)))
                    }
                }
            }.also { connection.commit() }
        }
    }

    override fun getWorkshopById(workshopId: Long): Workshop? = getAllWorkshops().firstOrNull { it.id == workshopId }

    override fun getAllCatalogItems(): List<CatalogItem> = synchronized(lock) {
        connection().use { connection ->
            connection.prepareStatement("SELECT id, description, item_type, price FROM catalog_items ORDER BY id").use { statement ->
                statement.executeQuery().use { result ->
                    buildList {
                        while (result.next()) add(readCatalogItem(result))
                    }
                }
            }.also { connection.commit() }
        }
    }

    override fun getCatalogItemById(catalogItemId: Long): CatalogItem? =
        getAllCatalogItems().firstOrNull { it.id == catalogItemId }

    override fun createCatalogItem(description: String, itemType: ItemType, price: BigDecimal, initialWorkshopId: Long?, initialStockQuantity: Int?): CatalogItem = synchronized(lock) {
        if (itemType == ItemType.SERVICO) {
            require(initialWorkshopId == null && initialStockQuantity == null) { "A SERVICO cannot have initial stock" }
        } else if (initialWorkshopId != null || initialStockQuantity != null) {
            require(initialWorkshopId != null && initialStockQuantity != null) { "Initial workshop and initial stock quantity must be provided together" }
            require(initialStockQuantity >= 0) { "Initial stock quantity cannot be negative" }
            require(getWorkshopById(initialWorkshopId) != null) { "Unknown workshop: $initialWorkshopId" }
        }

        connection().use { connection ->
            val normalizedDescription = if (itemType == ItemType.PECA) CatalogItem.normalizeDescription(description) else description.trim()
            val insert = connection.prepareStatement(
                "INSERT INTO catalog_items(description, item_type, price) VALUES (?, ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS
            ).use { statement ->
                statement.setString(1, normalizedDescription); statement.setString(2, itemType.name); statement.setString(3, price.toPlainString())
                statement.executeUpdate()
                statement.generatedKeys.use { keys -> if (keys.next()) keys.getLong(1) else throw IllegalStateException("Catalog item id was not generated") }
            }
            if (itemType == ItemType.PECA && initialWorkshopId != null && initialStockQuantity != null) {
                connection.prepareStatement("INSERT INTO workshop_stock(workshop_id, catalog_item_id, quantity) VALUES (?, ?, ?)" ).use { statement ->
                    statement.setLong(1, initialWorkshopId); statement.setLong(2, insert); statement.setInt(3, initialStockQuantity)
                    statement.executeUpdate()
                }
            }
            connection.commit()
            CatalogItem.create(insert, normalizedDescription, itemType, price)
        }
    }

    override fun getWorkshopStock(workshopId: Long, catalogItemId: Long): WorkshopStock? = synchronized(lock) {
        connection().use { connection ->
            connection.prepareStatement("SELECT quantity FROM workshop_stock WHERE workshop_id = ? AND catalog_item_id = ?").use { statement ->
                statement.setLong(1, workshopId); statement.setLong(2, catalogItemId)
                statement.executeQuery().use { result ->
                    val stock = if (result.next()) WorkshopStock(workshopId, catalogItemId, result.getInt(1)) else null
                    connection.commit()
                    stock
                }
            }
        }
    }

    override fun getStocksByCatalogItem(catalogItemId: Long): List<WorkshopStock> = synchronized(lock) {
        connection().use { connection ->
            connection.prepareStatement("SELECT workshop_id, quantity FROM workshop_stock WHERE catalog_item_id = ?").use { statement ->
                statement.setLong(1, catalogItemId)
                statement.executeQuery().use { result ->
                    buildList { while (result.next()) add(WorkshopStock(result.getLong(1), catalogItemId, result.getInt(2))) }
                }
            }.also { connection.commit() }
        }
    }

    override fun getStocksByWorkshop(workshopId: Long): List<WorkshopStock> = synchronized(lock) {
        connection().use { connection ->
            connection.prepareStatement("SELECT catalog_item_id, quantity FROM workshop_stock WHERE workshop_id = ?").use { statement ->
                statement.setLong(1, workshopId)
                statement.executeQuery().use { result ->
                    buildList { while (result.next()) add(WorkshopStock(workshopId, result.getLong(1), result.getInt(2))) }
                }
            }.also { connection.commit() }
        }
    }

    override fun getAllMovements(): List<StockMovement> = synchronized(lock) {
        connection().use { connection ->
            connection.prepareStatement("SELECT id, workshop_id, catalog_item_id, item_type, movement_type, quantity, previous_balance, resulting_balance, occurred_at, actor_username FROM stock_movements ORDER BY id").use { statement ->
                statement.executeQuery().use { result ->
                    buildList { while (result.next()) add(readMovement(result)) }
                }
            }.also { connection.commit() }
        }
    }

    override fun getMovementsByWorkshop(workshopId: Long): List<StockMovement> =
        getAllMovements().filter { it.workshopId == workshopId }

    override fun getMovementsByCatalogItem(catalogItemId: Long): List<StockMovement> =
        getAllMovements().filter { it.catalogItemId == catalogItemId }

    override fun recordMovement(workshopId: Long, catalogItemId: Long, movementType: MovementType, quantity: Int, actorUsername: String?): StockMovement = synchronized(lock) {
        require(getWorkshopById(workshopId) != null) { "Unknown workshop: $workshopId" }
        val item = getCatalogItemById(catalogItemId) ?: throw IllegalArgumentException("Unknown catalog item: $catalogItemId")
        require(item.itemType == ItemType.PECA) { "A SERVICO cannot have stock movements" }
        require(quantity != 0) { "Movement quantity must not be zero" }
        if (movementType != MovementType.ADJUSTMENT) require(quantity > 0) { "IN and OUT quantities must be positive" }

        connection().use { connection ->
            connection.autoCommit = true
            connection.createStatement().use { statement -> statement.execute("BEGIN IMMEDIATE") }

            try {
                val previous = connection.prepareStatement("SELECT quantity FROM workshop_stock WHERE workshop_id = ? AND catalog_item_id = ?").use { statement ->
                    statement.setLong(1, workshopId)
                    statement.setLong(2, catalogItemId)
                    statement.executeQuery().use { result -> if (result.next()) result.getInt(1) else 0 }
                }

                val resulting = when (movementType) {
                    MovementType.IN -> previous + quantity
                    MovementType.OUT -> previous - quantity
                    MovementType.ADJUSTMENT -> previous + quantity
                }
                require(resulting >= 0) { "Insufficient stock: resulting balance cannot be negative" }

                connection.prepareStatement("INSERT INTO workshop_stock(workshop_id, catalog_item_id, quantity) VALUES (?, ?, ?) ON CONFLICT(workshop_id, catalog_item_id) DO UPDATE SET quantity = excluded.quantity").use { statement ->
                    statement.setLong(1, workshopId); statement.setLong(2, catalogItemId); statement.setInt(3, resulting)
                    statement.executeUpdate()
                }

                val movementInsert = connection.prepareStatement(
                    "INSERT INTO stock_movements(workshop_id, catalog_item_id, item_type, movement_type, quantity, previous_balance, resulting_balance, occurred_at, actor_username) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS
                )
                movementInsert.use { statement ->
                    statement.setLong(1, workshopId); statement.setLong(2, catalogItemId); statement.setString(3, item.itemType.name)
                    statement.setString(4, movementType.name); statement.setInt(5, quantity); statement.setInt(6, previous)
                    val occurredAt = Instant.now()
                    statement.setInt(7, resulting); statement.setString(8, occurredAt.toString())
                    if (actorUsername == null) statement.setNull(9, java.sql.Types.VARCHAR)
                    else statement.setString(9, actorUsername)
                    statement.executeUpdate()
                    val movementId = statement.generatedKeys.use { keys -> if (keys.next()) keys.getLong(1) else throw IllegalStateException("Movement id was not generated") }
                    connection.createStatement().use { statement -> statement.execute("COMMIT") }
                    return@synchronized StockMovement(movementId, workshopId, catalogItemId, item.itemType, movementType, quantity, previous, resulting, occurredAt, actorUsername)
                }
            } catch (exception: Exception) {
                connection.createStatement().use { statement -> statement.execute("ROLLBACK") }
                throw exception
            }
        }
    }

    private fun readCatalogItem(result: java.sql.ResultSet): CatalogItem =
        CatalogItem.create(
            id = result.getLong(1),
            description = result.getString(2),
            itemType = ItemType.valueOf(result.getString(3)),
            price = BigDecimal(result.getString(4))
        )

    private fun readMovement(result: java.sql.ResultSet): StockMovement =
        StockMovement(
            id = result.getLong(1), workshopId = result.getLong(2), catalogItemId = result.getLong(3),
            itemType = ItemType.valueOf(result.getString(4)), movementType = MovementType.valueOf(result.getString(5)),
            quantity = result.getInt(6), previousBalance = result.getInt(7), resultingBalance = result.getInt(8),
            occurredAt = Instant.parse(result.getString(9)),
            actorUsername = result.getString(10)
        )
}
