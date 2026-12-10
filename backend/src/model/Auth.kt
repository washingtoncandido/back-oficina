package model

enum class UserRole {
    SELLER,
    MECHANIC,
    OWNER
}

data class AppUser(
    val id: Long,
    val username: String,
    val role: UserRole,
    val workshopId: Long?
)

data class LoginRequest(
    val username: String,
    val password: String
)

data class LoginResponse(
    val accessToken: String,
    val tokenType: String = "Bearer",
    val user: AppUser
)
