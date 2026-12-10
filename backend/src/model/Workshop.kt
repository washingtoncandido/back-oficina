package model

data class Workshop(
    val id: Long,
    val name: String,
    val location: String
) {
    init {
        require(id > 0) { "Workshop id must be greater than zero" }
        require(name.isNotBlank()) { "Workshop name is required" }
        require(location.isNotBlank()) { "Workshop location is required" }
    }
}
