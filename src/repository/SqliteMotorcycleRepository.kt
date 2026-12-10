package repository

import model.Motorcycle

class SqliteMotorcycleRepository constructor(
    private val databaseProvider: DatabaseProvider
) : MotorcycleRepository {

    constructor(databasePath: String) : this(SqliteDatabaseProvider(databasePath))

    constructor() : this(SqliteDatabaseProvider.fromEnvironment())

    init {
        SqliteSchemaInitializer(databaseProvider).initialize()
    }

    override fun create(customerId: Long, plate: String, brand: String, model: String, year: Int): Motorcycle {
        val normalizedPlate = plate.trim().replace(Regex("[^A-Za-z0-9]"), "").uppercase()
        val normalizedBrand = brand.trim().replace(Regex("\\s+"), " ")
        val normalizedModel = model.trim().replace(Regex("\\s+"), " ")

        require(normalizedPlate.isNotBlank()) { "Motorcycle plate is required" }
        require(normalizedBrand.isNotBlank()) { "Motorcycle brand is required" }
        require(normalizedModel.isNotBlank()) { "Motorcycle model is required" }

        var created: Motorcycle? = null
        databaseProvider.openConnection().use { connection ->
            connection.prepareStatement("SELECT 1 FROM motorcycles WHERE customer_id = ? AND plate = ?").use { statement ->
                statement.setLong(1, customerId)
                statement.setString(2, normalizedPlate)
                statement.executeQuery().use { result ->
                    require(!result.next()) { "Motorcycle plate is already registered for this customer" }
                }
            }
            val statement = connection.prepareStatement(
                "INSERT INTO motorcycles(customer_id, plate, brand, model, year) VALUES (?, ?, ?, ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS
            )
            statement.use { insert ->
                insert.setLong(1, customerId)
                insert.setString(2, normalizedPlate)
                insert.setString(3, normalizedBrand)
                insert.setString(4, normalizedModel)
                insert.setInt(5, year)
                insert.executeUpdate()
                insert.generatedKeys.use { keys ->
                    require(keys.next()) { "Motorcycle id was not generated" }
                    created = Motorcycle(keys.getLong(1), customerId, normalizedPlate, normalizedBrand, normalizedModel, year)
                }
            }
        }
        return created ?: throw IllegalStateException("Motorcycle id was not generated")
    }

    override fun getById(motorcycleId: Long): Motorcycle? {
        var motorcycle: Motorcycle? = null
        databaseProvider.openConnection().use { connection ->
            connection.prepareStatement(
                "SELECT id, customer_id, plate, brand, model, year FROM motorcycles WHERE id = ?"
            ).use { statement ->
                statement.setLong(1, motorcycleId)
                statement.executeQuery().use { result ->
                    if (result.next()) motorcycle = readMotorcycle(result)
                }
            }
        }
        return motorcycle
    }

    override fun getByCustomerId(customerId: Long): List<Motorcycle> {
        val motorcycles = mutableListOf<Motorcycle>()
        databaseProvider.openConnection().use { connection ->
            connection.prepareStatement(
                "SELECT id, customer_id, plate, brand, model, year FROM motorcycles WHERE customer_id = ? ORDER BY id"
            ).use { statement ->
                statement.setLong(1, customerId)
                statement.executeQuery().use { result ->
                    while (result.next()) motorcycles += readMotorcycle(result)
                }
            }
        }
        return motorcycles
    }

    private fun readMotorcycle(result: java.sql.ResultSet): Motorcycle = Motorcycle(
        id = result.getLong(1),
        customerId = result.getLong(2),
        plate = result.getString(3),
        brand = result.getString(4),
        model = result.getString(5),
        year = result.getInt(6)
    )
}
