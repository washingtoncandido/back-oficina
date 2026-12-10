package repository

import model.CatalogItem
import model.ServiceRequest

interface ServiceRequestRepository {
    fun create(
        customerId: Long,
        motorcycleId: Long?,
        catalogItem: CatalogItem
    ): ServiceRequest

    fun getById(serviceRequestId: Long): ServiceRequest?
    fun getByCustomerId(customerId: Long): List<ServiceRequest>
}
