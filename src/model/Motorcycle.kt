package model

import java.time.Year

data class Motorcycle(
    val id: Long,
    val customerId: Long,
    val plate: String,
    val brand: String,
    val model: String,
    val year: Int
) {
    init {
        require(id > 0) { "Motorcycle id must be greater than zero" }
        require(customerId > 0) { "Customer id must be greater than zero" }
        require(plate.isNotBlank()) { "Motorcycle plate is required" }
        require(brand.isNotBlank()) { "Motorcycle brand is required" }
        require(model.isNotBlank()) { "Motorcycle model is required" }
        require(year in 1900..Year.now().value + 1) { "Motorcycle year is invalid" }
    }
}

data class CreateMotorcycleRequest(
    val plate: String,
    val brand: String,
    val model: String,
    val year: Int
)
