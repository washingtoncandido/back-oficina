package service

import model.CreateMotorcycleRequest
import model.Motorcycle
import repository.CustomerRepository
import repository.MotorcycleRepository

class MotorcycleService(
    private val motorcycleRepository: MotorcycleRepository,
    private val customerRepository: CustomerRepository
) {
    fun create(customerId: Long, request: CreateMotorcycleRequest): Motorcycle {
        customerRepository.getById(customerId) ?: throw CustomerNotFoundException(customerId)
        return try {
            motorcycleRepository.create(customerId, request.plate, request.brand, request.model, request.year)
        } catch (exception: IllegalArgumentException) {
            throw InvalidMotorcycleException(exception.message ?: "Invalid motorcycle")
        }
    }

    fun getById(motorcycleId: Long): Motorcycle =
        motorcycleRepository.getById(motorcycleId)
            ?: throw MotorcycleNotFoundException(motorcycleId)

    fun listByCustomer(customerId: Long): List<Motorcycle> {
        customerRepository.getById(customerId) ?: throw CustomerNotFoundException(customerId)
        return motorcycleRepository.getByCustomerId(customerId)
    }
}
