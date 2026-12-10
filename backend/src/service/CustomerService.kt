package service

import model.CreateCustomerRequest
import model.Customer
import repository.CustomerRepository

class CustomerService(private val repository: CustomerRepository) {
    fun create(request: CreateCustomerRequest): Customer =
        try {
            repository.create(request.name, request.email, request.contact1, request.contact2)
        } catch (exception: IllegalArgumentException) {
            throw InvalidCustomerException(exception.message ?: "Invalid customer")
        }

    fun getById(customerId: Long): Customer =
        repository.getById(customerId)
            ?: throw CustomerNotFoundException(customerId)

    fun list(query: String? = null): List<Customer> {
        val normalizedQuery = query?.trim().orEmpty()
        return if (normalizedQuery.isEmpty()) repository.getAll()
        else repository.search(normalizedQuery)
    }
}
