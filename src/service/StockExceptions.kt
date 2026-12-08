package service

open class StockDomainException(
    val code: String,
    override val message: String
) : RuntimeException(message)

class WorkshopNotFoundException(workshopId: Long) :
    StockDomainException("WORKSHOP_NOT_FOUND", "Workshop $workshopId was not found")

class CatalogItemNotFoundException(catalogItemId: Long) :
    StockDomainException("CATALOG_ITEM_NOT_FOUND", "Catalog item $catalogItemId was not found")

class InvalidCatalogItemException(message: String) :
    StockDomainException("INVALID_CATALOG_ITEM", message)

class InvalidCatalogFilterException(message: String) :
    StockDomainException("INVALID_CATALOG_FILTER", message)

class CatalogItemStockNotAllowedException :
    StockDomainException("SERVICE_STOCK_NOT_ALLOWED", "A SERVICO cannot have initial stock")

class InvalidStockMovementException(message: String) :
    StockDomainException("INVALID_STOCK_MOVEMENT", message)

class StockMovementNotAllowedException :
    StockDomainException("SERVICE_STOCK_NOT_ALLOWED", "A SERVICO cannot have stock movements")

class InsufficientStockException(
    workshopId: Long,
    catalogItemId: Long,
    requestedQuantity: Int,
    availableQuantity: Int
) : StockDomainException(
    "INSUFFICIENT_STOCK",
    "Insufficient stock in workshop $workshopId for catalog item $catalogItemId: " +
        "requested $requestedQuantity, available $availableQuantity"
)
