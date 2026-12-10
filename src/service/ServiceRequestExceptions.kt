package service

class InvalidServiceRequestException(message: String) :
    StockDomainException("INVALID_SERVICE_REQUEST", message)

class ServiceRequestNotFoundException(serviceRequestId: Long) :
    StockDomainException("SERVICE_REQUEST_NOT_FOUND", "Service request $serviceRequestId was not found")
