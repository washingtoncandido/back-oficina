package model

data class Customer(
    val id: Long,
    val name: String,
    val email: String?,
    val contact1: String,
    val contact2: String?
) {
    init {
        require(id > 0) { "Customer id must be greater than zero" }
        require(name.isNotBlank()) { "Customer name is required" }
        if (email != null) require(email.matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))) { "Customer email is invalid" }
        require(contact1.isNotBlank()) { "Customer primary contact is required" }
        if (contact2 != null) {
            require(contact2.isNotBlank()) { "Customer secondary contact cannot be blank" }
        }
    }
}

data class CreateCustomerRequest(
    val name: String,
    val email: String? = null,
    val contact1: String,
    val contact2: String? = null
)
