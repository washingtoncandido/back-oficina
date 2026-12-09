package repository

import model.CatalogItem
import model.ItemType
import model.MovementType
import model.StockMovement
import model.Workshop
import model.WorkshopStock
import java.math.BigDecimal
import java.sql.Connection
import java.time.Instant

class SqliteStockRepository constructor(
    private val databaseProvider: DatabaseProvider
) : StockRepository {

    constructor(databasePath: String) : this(SqliteDatabaseProvider(databasePath))

    constructor() : this(SqliteDatabaseProvider.fromEnvironment())

    private val lock = Any()

    init {
        SqliteSchemaInitializer(databaseProvider).initialize()
    }

    private fun connection(): Connection = databaseProvider.openConnection(autoCommit = false)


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
