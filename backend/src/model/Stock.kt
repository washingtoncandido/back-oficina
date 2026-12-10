package model

import java.time.Instant

data class WorkshopStock(
    val workshopId: Long,
    val catalogItemId: Long,
    val quantity: Int
) {
    init {
        require(workshopId > 0) { "Workshop id must be greater than zero" }
        require(catalogItemId > 0) { "Catalog item id must be greater than zero" }
        require(quantity >= 0) { "Stock quantity cannot be negative" }
    }
}

enum class MovementType {
    IN,
    OUT,
    ADJUSTMENT
}

data class StockMovement(
    val id: Long,
    val workshopId: Long,
    val catalogItemId: Long,
    val itemType: ItemType,
    val movementType: MovementType,
    val quantity: Int,
    val previousBalance: Int,
    val resultingBalance: Int,
    val occurredAt: Instant,
    val actorUsername: String? = null
) {
    init {
        require(id > 0) { "Movement id must be greater than zero" }
        require(workshopId > 0) { "Workshop id must be greater than zero" }
        require(catalogItemId > 0) { "Catalog item id must be greater than zero" }
        require(itemType != ItemType.SERVICO) { "A SERVICO cannot have stock movements" }
        require(quantity != 0) { "Movement quantity must not be zero" }
        require(previousBalance >= 0) { "Previous stock balance cannot be negative" }
        require(resultingBalance >= 0) { "Resulting stock balance cannot be negative" }

        val expectedBalance = when (movementType) {
            MovementType.IN -> previousBalance + quantity
            MovementType.OUT -> previousBalance - quantity
            MovementType.ADJUSTMENT -> previousBalance + quantity
        }
        require(quantity > 0 || movementType == MovementType.ADJUSTMENT) {
            "IN and OUT quantities must be positive"
        }
        require(expectedBalance == resultingBalance) {
            "Resulting balance does not match the movement"
        }
    }
}
