package repository

import model.Customer

interface CustomerRepository {
    fun create(name: String, email: String?, contact1: String, contact2: String?): Customer
    fun getById(customerId: Long): Customer?
    fun getAll(): List<Customer>
    fun search(query: String): List<Customer>
}
