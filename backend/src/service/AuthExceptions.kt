package service

class InvalidCredentialsException :
    StockDomainException("INVALID_CREDENTIALS", "Invalid username or password")

class ForbiddenException(message: String = "Insufficient permissions") :
    StockDomainException("FORBIDDEN", message)
