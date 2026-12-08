package model

import java.math.BigDecimal

data class StockMovementRequest(
    val workshopId: Long,
    val catalogItemId: Long,
    val movementType: MovementType,
    val quantity: Int
) {
    init {
        require(workshopId > 0) { "Workshop id must be greater than zero" }
        require(catalogItemId > 0) { "Catalog item id must be greater than zero" }
        require(quantity != 0) { "Movement quantity must not be zero" }
        if (movementType != MovementType.ADJUSTMENT) {
            require(quantity > 0) { "IN and OUT quantities must be positive" }
        }
    }
}

data class StockMovementResponse(
    val movement: StockMovement
)

data class ItemStockResponse(
    val catalogItem: CatalogItem,
    val stocks: List<WorkshopStock>,
    val currentWorkshopId: Long
)

data class CreateCatalogItemRequest(
    val description: String,
    val itemType: ItemType,
    val price: BigDecimal,
    val initialWorkshopId: Long? = null,
    val initialStockQuantity: Int? = null
) {
    init {
        require(price >= BigDecimal.ZERO) { "Catalog item price cannot be negative" }

        if (itemType == ItemType.PECA) {
            val normalized = CatalogItem.normalizeDescription(description)
            require(normalized.isNotEmpty()) { "A PECA description is required" }
            require(description.trim() == normalized) {
                "A PECA description must be in uppercase (TYPE + MODELS + BRAND/SPECIFICATION)"
            }

            if (initialWorkshopId != null || initialStockQuantity != null) {
                require(initialWorkshopId != null && initialStockQuantity != null) {
                    "Initial workshop and initial stock quantity must be provided together"
                }
                require(initialWorkshopId > 0) { "Initial workshop id must be greater than zero" }
                require(initialStockQuantity >= 0) { "Initial stock quantity cannot be negative" }
            }
        } else {
            require(description.isNotBlank()) { "A SERVICO description is required" }
            require(initialWorkshopId == null && initialStockQuantity == null) {
                "A SERVICO cannot have initial stock"
            }
        }
    }
}

data class CatalogItemResponse(
    val id: Long,
    val description: String,
    val itemType: ItemType,
    val price: BigDecimal
)

data class ErrorResponse(
    val code: String,
    val message: String
)
