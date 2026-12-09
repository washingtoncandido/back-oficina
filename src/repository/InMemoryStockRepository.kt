package repository

import model.CatalogItem
import model.ItemType
import model.MovementType
import model.StockMovement
import model.Workshop
import model.WorkshopStock
import java.math.BigDecimal
import java.time.Instant

class InMemoryStockRepository(
    initialWorkshops: List<Workshop> = defaultWorkshops(),
    initialCatalogItems: List<CatalogItem> = defaultCatalogItems(),
    initialStocks: List<WorkshopStock> = defaultStocks()
) : StockRepository {

    private val lock = Any()
    private val workshops = linkedMapOf<Long, Workshop>()
    private val catalogItems = linkedMapOf<Long, CatalogItem>()
    private val stocks = linkedMapOf<Pair<Long, Long>, WorkshopStock>()
    private val movements = mutableListOf<StockMovement>()
    private var nextMovementId = 1L
    private var nextCatalogItemId = 1L

    init {
        workshops.values.clear()
        catalogItems.values.clear()
        stocks.values.clear()

        workshops.putAll(initialWorkshops.associateBy { it.id })
        catalogItems.putAll(initialCatalogItems.associateBy { it.id })
        nextCatalogItemId = (catalogItems.keys.maxOrNull() ?: 0L) + 1L
        initialStocks.forEach { stock ->
            require(workshops.containsKey(stock.workshopId)) { "Unknown workshop: ${stock.workshopId}" }
            require(catalogItems.containsKey(stock.catalogItemId)) { "Unknown catalog item: ${stock.catalogItemId}" }
            require(catalogItems.getValue(stock.catalogItemId).itemType == ItemType.PECA) {
                "A SERVICO cannot have stock"
            }
            stocks[stock.workshopId to stock.catalogItemId] = stock
        }
    }

    override fun getAllWorkshops(): List<Workshop> = synchronized(lock) {
        workshops.values.toList()
    }

    override fun getWorkshopById(workshopId: Long): Workshop? = synchronized(lock) {
        workshops[workshopId]
    }

    override fun getAllCatalogItems(): List<CatalogItem> = synchronized(lock) {
        catalogItems.values.toList()
    }

    override fun getCatalogItemById(catalogItemId: Long): CatalogItem? = synchronized(lock) {
        catalogItems[catalogItemId]
    }

    override fun createCatalogItem(
        description: String,
        itemType: ItemType,
        price: java.math.BigDecimal,
        initialWorkshopId: Long?,
        initialStockQuantity: Int?
    ): CatalogItem = synchronized(lock) {
        if (itemType == ItemType.SERVICO) {
            require(initialWorkshopId == null && initialStockQuantity == null) {
                "A SERVICO cannot have initial stock"
            }
        } else {
            if (initialWorkshopId != null || initialStockQuantity != null) {
                require(initialWorkshopId != null && initialStockQuantity != null) {
                    "Initial workshop and initial stock quantity must be provided together"
                }
                require(workshops.containsKey(initialWorkshopId)) {
                    "Unknown workshop: $initialWorkshopId"
                }
                require(initialStockQuantity >= 0) { "Initial stock quantity cannot be negative" }
            }
        }

        val item = CatalogItem.create(
            id = nextCatalogItemId++,
            description = description,
            itemType = itemType,
            price = price
        )
        catalogItems[item.id] = item

        if (itemType == ItemType.PECA && initialWorkshopId != null && initialStockQuantity != null) {
            stocks[initialWorkshopId to item.id] = WorkshopStock(
                workshopId = initialWorkshopId,
                catalogItemId = item.id,
                quantity = initialStockQuantity
            )
        }
        item
    }

    override fun getWorkshopStock(workshopId: Long, catalogItemId: Long): WorkshopStock? =
        synchronized(lock) {
            stocks[workshopId to catalogItemId]
        }

    override fun getStocksByCatalogItem(catalogItemId: Long): List<WorkshopStock> =
        synchronized(lock) {
            stocks.values.filter { it.catalogItemId == catalogItemId }.toList()
        }

    override fun getStocksByWorkshop(workshopId: Long): List<WorkshopStock> = synchronized(lock) {
        stocks.values.filter { it.workshopId == workshopId }.toList()
    }

    override fun getAllMovements(): List<StockMovement> = synchronized(lock) {
        movements.toList()
    }

    override fun getMovementsByWorkshop(workshopId: Long): List<StockMovement> = synchronized(lock) {
        movements.filter { it.workshopId == workshopId }.toList()
    }

    override fun getMovementsByCatalogItem(catalogItemId: Long): List<StockMovement> =
        synchronized(lock) {
            movements.filter { it.catalogItemId == catalogItemId }.toList()
        }

    override fun recordMovement(
        workshopId: Long,
        catalogItemId: Long,
        movementType: MovementType,
        quantity: Int,
        actorUsername: String?
    ): StockMovement = synchronized(lock) {
        require(workshops.containsKey(workshopId)) { "Unknown workshop: $workshopId" }

        val item = catalogItems[catalogItemId]
            ?: throw IllegalArgumentException("Unknown catalog item: $catalogItemId")
        require(item.itemType == ItemType.PECA) { "A SERVICO cannot have stock movements" }

        require(quantity != 0) { "Movement quantity must not be zero" }
        if (movementType != MovementType.ADJUSTMENT) {
            require(quantity > 0) { "IN and OUT quantities must be positive" }
        }

        val previous = stocks[workshopId to catalogItemId]?.quantity ?: 0
        val resulting = when (movementType) {
            MovementType.IN -> previous + quantity
            MovementType.OUT -> previous - quantity
            MovementType.ADJUSTMENT -> previous + quantity
        }
        require(resulting >= 0) { "Insufficient stock: resulting balance cannot be negative" }

        val movement = StockMovement(
            id = nextMovementId++,
            workshopId = workshopId,
            catalogItemId = catalogItemId,
            itemType = item.itemType,
            movementType = movementType,
            quantity = quantity,
            previousBalance = previous,
            resultingBalance = resulting,
            occurredAt = Instant.now(),
            actorUsername = actorUsername
        )

        stocks[workshopId to catalogItemId] = WorkshopStock(
            workshopId = workshopId,
            catalogItemId = catalogItemId,
            quantity = resulting
        )
        movements += movement
        movement
    }

    companion object {
        private fun defaultWorkshops(): List<Workshop> = listOf(
            Workshop(id = 1, name = "OFICINA CENTRAL", location = "CENTRO"),
            Workshop(id = 2, name = "OFICINA NORTE", location = "ZONA NORTE"),
            Workshop(id = 3, name = "OFICINA SUL", location = "ZONA SUL")
        )

        private fun defaultCatalogItems(): List<CatalogItem> = listOf(
            CatalogItem.part(
                id = 1,
                description = "BIELA FAZER 150 / XTZ 150 CROSSER AUDAX",
                price = BigDecimal("89.90")
            ),
            CatalogItem.part(
                id = 2,
                description = "ROLAMENTO 6305 ZZ C3 TKN",
                price = BigDecimal("42.50")
            ),
            CatalogItem.part(
                id = 3,
                description = "KIT CORRENTE FAZER 250 / LANDER 250 RK",
                price = BigDecimal("210.00")
            ),
            CatalogItem.service(
                id = 4,
                description = "TROCA DE ÓLEO E FILTRO",
                fixedPrice = BigDecimal("75.00")
            )
        )

        private fun defaultStocks(): List<WorkshopStock> = listOf(
            WorkshopStock(1, 1, 12), WorkshopStock(1, 2, 20), WorkshopStock(1, 3, 8),
            WorkshopStock(2, 1, 7), WorkshopStock(2, 2, 15), WorkshopStock(2, 3, 5),
            WorkshopStock(3, 1, 9), WorkshopStock(3, 2, 18), WorkshopStock(3, 3, 6)
        )
    }
}
