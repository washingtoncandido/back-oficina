package service

import model.LoginRequest
import model.UserRole
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mindrot.jbcrypt.BCrypt
import repository.SqliteUserRepository
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AuthServiceTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `login valido gera token JWT`() {
        val databasePath = tempDir.resolve("auth.db").toString()
        val repository = SqliteUserRepository(databasePath)
        repository.create("vendedor1", BCrypt.hashpw("senha123", BCrypt.gensalt()), UserRole.SELLER, null)
        val service = AuthService(repository, "test-secret")

        val response = service.login(LoginRequest("vendedor1", "senha123"))

        assertEquals("vendedor1", response.user.username)
        assertEquals(UserRole.SELLER, response.user.role)
        assertEquals("Bearer", response.tokenType)
        assertEquals(true, response.accessToken.isNotBlank())
    }

    @Test
    fun `login invalido retorna erro padronizado`() {
        val databasePath = tempDir.resolve("invalid.db").toString()
        val repository = SqliteUserRepository(databasePath)
        repository.create("owner", BCrypt.hashpw("senha123", BCrypt.gensalt()), UserRole.OWNER, null)
        val service = AuthService(repository, "test-secret")

        val exception = assertFailsWith<InvalidCredentialsException> {
            service.login(LoginRequest("owner", "senhaErrada"))
        }

        assertEquals("INVALID_CREDENTIALS", exception.code)
    }

    @Test
    fun `perfil sem permissao gera forbidden`() {
        val repository = SqliteUserRepository(tempDir.resolve("role.db").toString())
        val service = AuthService(repository, "test-secret")

        val exception = assertFailsWith<ForbiddenException> {
            service.verifyRole(UserRole.SELLER.name, setOf(UserRole.OWNER))
        }

        assertEquals("FORBIDDEN", exception.code)
    }
}
