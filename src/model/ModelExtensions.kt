package model

fun CatalogItem.toResponse(): CatalogItemResponse = CatalogItemResponse(
    id = id,
    description = description,
    itemType = itemType,
    price = price
)
