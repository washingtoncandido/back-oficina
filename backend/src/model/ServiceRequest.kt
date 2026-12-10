package model

import java.math.BigDecimal
import java.time.Instant

data class ServiceRequest(
    val id: Long,
    val customerId: Long,
    val motorcycleId: Long?,
    val catalogItemId: Long,
    val itemType: ItemType,
    val description: String,
    val price: BigDecimal,
    val createdAt: Instant
) {
    init {
        require(id > 0) { "Service request id must be greater than zero" }
        require(customerId > 0) { "Customer id must be greater than zero" }
        require(catalogItemId > 0) { "Catalog item id must be greater than zero" }
        require(motorcycleId == null || motorcycleId > 0) { "Motorcycle id must be greater than zero" }
        if (itemType == ItemType.SERVICO) {
            require(motorcycleId != null) { "A motorcycle is required for a service request" }
        }
        require(description.isNotBlank()) { "Service request description is required" }
        require(price >= BigDecimal.ZERO) { "Service request price cannot be negative" }
    }
}

data class CreateServiceRequest(
    val customerId: Long,
    val catalogItemId: Long,
    val motorcycleId: Long? = null
)
