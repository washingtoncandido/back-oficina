package repository

import model.CatalogItem
import model.ItemType
import model.ServiceRequest
import java.math.BigDecimal
import java.sql.ResultSet
import java.time.Instant

class SqliteServiceRequestRepository(
    private val databaseProvider: DatabaseProvider
) : ServiceRequestRepository {

    constructor(databasePath: String) : this(SqliteDatabaseProvider(databasePath))
    constructor() : this(SqliteDatabaseProvider.fromEnvironment())

    init {
        SqliteSchemaInitializer(databaseProvider).initialize()
    }

    override fun create(customerId: Long, motorcycleId: Long?, catalogItem: CatalogItem): ServiceRequest {
        if (catalogItem.itemType == ItemType.SERVICO) {
            require(motorcycleId != null) { "A motorcycle is required for a service request" }
        }

        val createdAt = Instant.now()
        var created: ServiceRequest? = null
        databaseProvider.openConnection().use { connection ->
            val insert = connection.prepareStatement(
                """INSERT INTO service_requests
                   (customer_id, motorcycle_id, catalog_item_id, item_type, description, price, created_at)
                   VALUES (?, ?, ?, ?, ?, ?, ?)""",
                java.sql.Statement.RETURN_GENERATED_KEYS
            )
            insert.use { statement ->
                statement.setLong(1, customerId)
                if (motorcycleId == null) statement.setNull(2, java.sql.Types.BIGINT) else statement.setLong(2, motorcycleId)
                statement.setLong(3, catalogItem.id)
                statement.setString(4, catalogItem.itemType.name)
                statement.setString(5, catalogItem.description)
                statement.setString(6, catalogItem.price.toPlainString())
                statement.setString(7, createdAt.toString())
                statement.executeUpdate()
                statement.generatedKeys.use { keys ->
                    require(keys.next()) { "Service request id was not generated" }
                    created = ServiceRequest(
                        keys.getLong(1), customerId, motorcycleId, catalogItem.id,
                        catalogItem.itemType, catalogItem.description, catalogItem.price, createdAt
                    )
                }
            }
        }
        return created ?: throw IllegalStateException("Service request id was not generated")
    }

    override fun getById(serviceRequestId: Long): ServiceRequest? {
        var request: ServiceRequest? = null
        databaseProvider.openConnection().use { connection ->
            connection.prepareStatement(
                "SELECT id, customer_id, motorcycle_id, catalog_item_id, item_type, description, price, created_at FROM service_requests WHERE id = ?"
            ).use { statement ->
                statement.setLong(1, serviceRequestId)
                statement.executeQuery().use { result -> if (result.next()) request = read(result) }
            }
        }
        return request
    }

    override fun getByCustomerId(customerId: Long): List<ServiceRequest> {
        val requests = mutableListOf<ServiceRequest>()
        databaseProvider.openConnection().use { connection ->
            connection.prepareStatement(
                "SELECT id, customer_id, motorcycle_id, catalog_item_id, item_type, description, price, created_at FROM service_requests WHERE customer_id = ? ORDER BY id"
            ).use { statement ->
                statement.setLong(1, customerId)
                statement.executeQuery().use { result -> while (result.next()) requests += read(result) }
            }
        }
        return requests
    }

    private fun read(result: ResultSet): ServiceRequest {
        val motorcycleId = result.getLong(3).takeIf { !result.wasNull() }
        return ServiceRequest(
            id = result.getLong(1),
            customerId = result.getLong(2),
            motorcycleId = motorcycleId,
            catalogItemId = result.getLong(4),
            itemType = ItemType.valueOf(result.getString(5)),
            description = result.getString(6),
            price = BigDecimal(result.getString(7)),
            createdAt = Instant.parse(result.getString(8))
        )
    }
}
