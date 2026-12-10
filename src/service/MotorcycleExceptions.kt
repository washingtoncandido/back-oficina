package service

class MotorcycleNotFoundException(motorcycleId: Long) :
    StockDomainException("MOTORCYCLE_NOT_FOUND", "Motorcycle $motorcycleId was not found")

class InvalidMotorcycleException(message: String) :
    StockDomainException("INVALID_MOTORCYCLE", message)
