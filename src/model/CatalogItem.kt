package model

import java.math.BigDecimal

enum class ItemType {
    PECA,
    SERVICO
}

data class CatalogItem(
    val id: Long,
    val description: String,
    val itemType: ItemType,
    val price: BigDecimal
) {
    init {
        require(id > 0) { "Catalog item id must be greater than zero" }
        require(price >= BigDecimal.ZERO) { "Catalog item price cannot be negative" }

        if (itemType == ItemType.PECA) {
            val normalized = normalizeDescription(description)
            require(normalized.isNotEmpty()) { "A PECA description is required" }
            require(description.trim() == normalized) {
                "A PECA description must be normalized in uppercase (TYPE + MODELS + BRAND/SPECIFICATION)"
            }
        } else {
            require(description.isNotBlank()) { "A SERVICO description is required" }
        }
    }

    companion object {
        fun normalizeDescription(description: String): String =
            description.trim()
                .replace(Regex("\\s+"), " ")
                .uppercase()

        fun create(
            id: Long,
            description: String,
            itemType: ItemType,
            price: BigDecimal
        ): CatalogItem = CatalogItem(
            id = id,
            description = if (itemType == ItemType.PECA) {
                normalizeDescription(description)
            } else {
                description.trim()
            },
            itemType = itemType,
            price = price
        )

        fun service(id: Long, description: String, fixedPrice: BigDecimal): CatalogItem =
            create(id, description, ItemType.SERVICO, fixedPrice)

        fun part(id: Long, description: String, price: BigDecimal): CatalogItem =
            create(id, description, ItemType.PECA, price)
    }
}
