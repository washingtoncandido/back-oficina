package service

import model.CatalogItem
import model.CreateCatalogItemRequest
import model.ItemStockResponse
import model.ItemType
import model.MovementType
import model.StockMovement
import model.StockMovementRequest
import model.StockMovementResponse
import model.Workshop
import model.WorkshopStock
import repository.StockRepository
import java.math.BigDecimal

class StockService(private val repository: StockRepository) {

    fun listWorkshops(): List<Workshop> = repository.getAllWorkshops()

    fun getWorkshop(workshopId: Long): Workshop =
        repository.getWorkshopById(workshopId)
            ?: throw WorkshopNotFoundException(workshopId)

    fun listCatalogItems(): List<CatalogItem> = repository.getAllCatalogItems()

    fun getCatalogItem(catalogItemId: Long): CatalogItem =
        repository.getCatalogItemById(catalogItemId)
            ?: throw CatalogItemNotFoundException(catalogItemId)

    fun createCatalogItem(request: CreateCatalogItemRequest): CatalogItem {
        if (request.itemType == ItemType.SERVICO) {
            if (request.initialWorkshopId != null || request.initialStockQuantity != null) {
                throw CatalogItemStockNotAllowedException()
            }
        } else {
            if (request.initialWorkshopId != null || request.initialStockQuantity != null) {
                if (request.initialWorkshopId == null || request.initialStockQuantity == null) {
                    throw InvalidCatalogItemException(
                        "Initial workshop and initial stock quantity must be provided together"
                    )
                }
                getWorkshop(request.initialWorkshopId)
            }
        }

        return try {
            repository.createCatalogItem(
                description = request.description,
                itemType = request.itemType,
                price = request.price,
                initialWorkshopId = request.initialWorkshopId,
                initialStockQuantity = request.initialStockQuantity
            )
        } catch (exception: IllegalArgumentException) {
            throw InvalidCatalogItemException(exception.message ?: "Invalid catalog item")
        }
    }

    fun searchCatalogItems(query: String): List<CatalogItem> =
        filterCatalogItems(query = query)

    fun filterCatalogItems(
        query: String? = null,
        brand: String? = null,
        minPrice: BigDecimal? = null,
        maxPrice: BigDecimal? = null
    ): List<CatalogItem> {
        validateCatalogFilters(minPrice, maxPrice)

        val normalizedQuery = query?.trim()?.lowercase()
        val normalizedBrand = brand?.trim()?.lowercase()

        return listCatalogItems().filter { item ->
            matchesCatalogQuery(item, normalizedQuery)
                && matchesCatalogBrand(item, normalizedBrand)
                && matchesPriceRange(item, minPrice, maxPrice)
        }
    }

    private fun validateCatalogFilters(minPrice: BigDecimal?, maxPrice: BigDecimal?) {
        if (minPrice != null && minPrice < BigDecimal.ZERO) {
            throw InvalidCatalogFilterException("minPrice cannot be negative")
        }
        if (maxPrice != null && maxPrice < BigDecimal.ZERO) {
            throw InvalidCatalogFilterException("maxPrice cannot be negative")
        }
        if (minPrice != null && maxPrice != null && minPrice > maxPrice) {
            throw InvalidCatalogFilterException("minPrice must be less than or equal to maxPrice")
        }
    }

    private fun matchesCatalogQuery(item: CatalogItem, query: String?): Boolean {
        if (query.isNullOrBlank()) return true
        val searchable = "${item.id} ${item.description}".lowercase()
        return searchable.contains(query)
    }

    private fun matchesCatalogBrand(item: CatalogItem, brand: String?): Boolean {
        if (brand.isNullOrBlank()) return true
        return item.description.lowercase().contains(brand)
    }

    private fun matchesPriceRange(
        item: CatalogItem,
        minPrice: BigDecimal?,
        maxPrice: BigDecimal?
    ): Boolean =
        (minPrice == null || item.price >= minPrice)
            && (maxPrice == null || item.price <= maxPrice)

    fun getItemStock(catalogItemId: Long, currentWorkshopId: Long): ItemStockResponse {
        val item = getCatalogItem(catalogItemId)
        getWorkshop(currentWorkshopId)

        val stocksByWorkshop = repository.getStocksByCatalogItem(catalogItemId)
            .associateBy { it.workshopId }
        val stocks = repository.getAllWorkshops().map { workshop ->
            stocksByWorkshop[workshop.id]
                ?: WorkshopStock(workshop.id, catalogItemId, 0)
        }

        return ItemStockResponse(
            catalogItem = item,
            stocks = stocks,
            currentWorkshopId = currentWorkshopId
        )
    }

    fun getWorkshopStock(workshopId: Long, catalogItemId: Long): WorkshopStock {
        getWorkshop(workshopId)
        getCatalogItem(catalogItemId)
        return repository.getWorkshopStock(workshopId, catalogItemId)
            ?: WorkshopStock(workshopId, catalogItemId, 0)
    }

    fun registerMovement(request: StockMovementRequest, actorUsername: String? = null): StockMovementResponse {
        validateMovementRequest(request)
        val workshop = getWorkshop(request.workshopId)
        val item = getCatalogItem(request.catalogItemId)

        if (item.itemType == ItemType.SERVICO) {
            throw StockMovementNotAllowedException()
        }

        val previous = repository.getWorkshopStock(workshop.id, item.id)?.quantity ?: 0
        val resulting = calculateResultingBalance(request.movementType, previous, request.quantity)

        if (resulting < 0) {
            throw InsufficientStockException(
                workshopId = workshop.id,
                catalogItemId = item.id,
                requestedQuantity = request.quantity,
                availableQuantity = previous
            )
        }

        val movement = repository.recordMovement(request, actorUsername)
        OperationalMetrics.recordStockMovement(movement.movementType.name)
        return StockMovementResponse(movement)
    }

    fun registerMovement(
        workshopId: Long,
        catalogItemId: Long,
        movementType: MovementType,
        quantity: Int
    ): StockMovementResponse = registerMovement(
        StockMovementRequest(workshopId, catalogItemId, movementType, quantity)
    )

    fun listMovements(): List<StockMovement> = repository.getAllMovements()

    fun listMovementsByWorkshop(workshopId: Long): List<StockMovement> {
        getWorkshop(workshopId)
        return repository.getMovementsByWorkshop(workshopId)
    }

    fun listMovementsByCatalogItem(catalogItemId: Long): List<StockMovement> {
        getCatalogItem(catalogItemId)
        return repository.getMovementsByCatalogItem(catalogItemId)
    }

    private fun validateMovementRequest(request: StockMovementRequest) {
        if (request.quantity == 0) {
            throw InvalidStockMovementException("Movement quantity must not be zero")
        }
        if (request.movementType != MovementType.ADJUSTMENT && request.quantity < 0) {
            throw InvalidStockMovementException("IN and OUT quantities must be positive")
        }
    }

    private fun calculateResultingBalance(
        movementType: MovementType,
        previousBalance: Int,
        quantity: Int
    ): Int = try {
        when (movementType) {
            MovementType.IN -> Math.addExact(previousBalance, quantity)
            MovementType.OUT -> Math.subtractExact(previousBalance, quantity)
            MovementType.ADJUSTMENT -> Math.addExact(previousBalance, quantity)
        }
    } catch (_: ArithmeticException) {
        throw InvalidStockMovementException("Movement quantity exceeds the supported stock range")
    }
}
