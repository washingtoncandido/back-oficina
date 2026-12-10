package repository

import model.CatalogItem
import model.MovementType
import model.StockMovement
import model.StockMovementRequest
import model.ItemType
import model.Workshop
import model.WorkshopStock

interface StockRepository {
    fun getAllWorkshops(): List<Workshop>
    fun getWorkshopById(workshopId: Long): Workshop?

    fun getAllCatalogItems(): List<CatalogItem>
    fun getCatalogItemById(catalogItemId: Long): CatalogItem?
    fun createCatalogItem(
        description: String,
        itemType: ItemType,
        price: java.math.BigDecimal,
        initialWorkshopId: Long? = null,
        initialStockQuantity: Int? = null
    ): CatalogItem

    fun getWorkshopStock(workshopId: Long, catalogItemId: Long): WorkshopStock?
    fun getStocksByCatalogItem(catalogItemId: Long): List<WorkshopStock>
    fun getStocksByWorkshop(workshopId: Long): List<WorkshopStock>

    fun getAllMovements(): List<StockMovement>
    fun getMovementsByWorkshop(workshopId: Long): List<StockMovement>
    fun getMovementsByCatalogItem(catalogItemId: Long): List<StockMovement>

    fun recordMovement(
        workshopId: Long,
        catalogItemId: Long,
        movementType: MovementType,
        quantity: Int,
        actorUsername: String? = null
    ): StockMovement

    fun recordMovement(request: StockMovementRequest, actorUsername: String? = null): StockMovement =
        recordMovement(
            workshopId = request.workshopId,
            catalogItemId = request.catalogItemId,
            movementType = request.movementType,
            quantity = request.quantity,
            actorUsername = actorUsername
        )

    fun getWorkshops(): List<Workshop> = getAllWorkshops()
    fun getCatalogItems(): List<CatalogItem> = getAllCatalogItems()
    fun getMovements(): List<StockMovement> = getAllMovements()
    fun getStock(workshopId: Long, catalogItemId: Long): WorkshopStock? =
        getWorkshopStock(workshopId, catalogItemId)

    fun findAllWorkshops(): List<Workshop> = getAllWorkshops()
    fun findWorkshopById(workshopId: Long): Workshop? = getWorkshopById(workshopId)
    fun findAllCatalogItems(): List<CatalogItem> = getAllCatalogItems()
    fun findCatalogItemById(catalogItemId: Long): CatalogItem? = getCatalogItemById(catalogItemId)
    fun findStock(workshopId: Long, catalogItemId: Long): WorkshopStock? =
        getWorkshopStock(workshopId, catalogItemId)
    fun findStocksByCatalogItem(catalogItemId: Long): List<WorkshopStock> =
        getStocksByCatalogItem(catalogItemId)
    fun findMovementsByWorkshop(workshopId: Long): List<StockMovement> =
        getMovementsByWorkshop(workshopId)
}
