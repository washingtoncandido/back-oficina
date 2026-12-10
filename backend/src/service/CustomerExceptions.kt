package service

class CustomerNotFoundException(customerId: Long) :
    StockDomainException("CUSTOMER_NOT_FOUND", "Customer $customerId was not found")

class InvalidCustomerException(message: String) :
    StockDomainException("INVALID_CUSTOMER", message)
