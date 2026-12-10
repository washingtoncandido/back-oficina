package service

import model.CreateServiceRequest
import model.ItemType
import model.ServiceRequest
import repository.CustomerRepository
import repository.MotorcycleRepository
import repository.ServiceRequestRepository
import repository.StockRepository

class ServiceRequestService(
    private val serviceRequestRepository: ServiceRequestRepository,
    private val customerRepository: repository.CustomerRepository,
    private val motorcycleRepository: MotorcycleRepository,
    private val stockRepository: StockRepository
) {
    fun create(request: CreateServiceRequest): ServiceRequest {
        customerRepository.getById(request.customerId)
            ?: throw CustomerNotFoundException(request.customerId)

        val catalogItem = stockRepository.getCatalogItemById(request.catalogItemId)
            ?: throw CatalogItemNotFoundException(request.catalogItemId)

        val motorcycleId = validateMotorcycle(request.customerId, request.motorcycleId, catalogItem.itemType)

        return try {
            serviceRequestRepository.create(request.customerId, motorcycleId, catalogItem)
        } catch (exception: IllegalArgumentException) {
            throw InvalidServiceRequestException(exception.message ?: "Invalid service request")
        }
    }

    fun getById(serviceRequestId: Long): ServiceRequest =
        serviceRequestRepository.getById(serviceRequestId)
            ?: throw ServiceRequestNotFoundException(serviceRequestId)

    fun listByCustomer(customerId: Long): List<ServiceRequest> {
        customerRepository.getById(customerId) ?: throw CustomerNotFoundException(customerId)
        return serviceRequestRepository.getByCustomerId(customerId)
    }

    private fun validateMotorcycle(customerId: Long, motorcycleId: Long?, itemType: ItemType): Long? {
        if (itemType == ItemType.SERVICO && motorcycleId == null) {
            throw InvalidServiceRequestException("A motorcycle is required for a service request")
        }
        if (motorcycleId == null) return null

        val motorcycle = motorcycleRepository.getById(motorcycleId)
            ?: throw MotorcycleNotFoundException(motorcycleId)
        if (motorcycle.customerId != customerId) {
            throw InvalidServiceRequestException("Motorcycle $motorcycleId does not belong to customer $customerId")
        }
        return motorcycleId
    }
}
