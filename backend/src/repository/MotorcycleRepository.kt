package repository

import model.Motorcycle

interface MotorcycleRepository {
    fun create(customerId: Long, plate: String, brand: String, model: String, year: Int): Motorcycle
    fun getById(motorcycleId: Long): Motorcycle?
    fun getByCustomerId(customerId: Long): List<Motorcycle>
}
