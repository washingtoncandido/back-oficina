package service

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import model.LoginRequest
import model.LoginResponse
import model.UserRole
import org.mindrot.jbcrypt.BCrypt
import repository.UserRepository
import java.util.Date

class AuthService(
    private val repository: UserRepository,
    private val jwtSecret: String = System.getenv("JWT_SECRET") ?: "change-this-development-secret",
    private val expirationMillis: Long = 8 * 60 * 60 * 1000
) {
    fun login(request: LoginRequest): LoginResponse {
        val record = repository.findByUsername(request.username.trim())
            ?: throw InvalidCredentialsException()
        val (user, passwordHash) = record

        if (!BCrypt.checkpw(request.password, passwordHash)) {
            throw InvalidCredentialsException()
        }

        val now = System.currentTimeMillis()
        val token = JWT.create()
            .withIssuer("oficinas-api")
            .withSubject(user.id.toString())
            .withClaim("username", user.username)
            .withClaim("role", user.role.name)
            .withClaim("workshopId", user.workshopId)
            .withIssuedAt(Date(now))
            .withExpiresAt(Date(now + expirationMillis))
            .sign(Algorithm.HMAC256(jwtSecret))

        return LoginResponse(accessToken = token, user = user)
    }

    fun verifyRole(roleName: String?, allowedRoles: Set<UserRole>) {
        val role = roleName?.let {
            try {
                UserRole.valueOf(it)
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: throw ForbiddenException()
        if (role !in allowedRoles) throw ForbiddenException()
    }
}
