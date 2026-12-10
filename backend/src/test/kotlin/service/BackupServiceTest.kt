package service

import model.MovementType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import repository.SqliteDatabaseProvider
import repository.SqliteStockRepository
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BackupServiceTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `cria backup valido e lista arquivo`() {
        val databasePath = tempDir.resolve("oficinas.db").toString()
        val backupDirectory = tempDir.resolve("backups").toString()
        val provider = SqliteDatabaseProvider(databasePath)
        SqliteStockRepository(provider)
        val service = BackupService(provider, backupDirectory)

        val backup = service.createBackup()

        assertTrue(backup.name.endsWith(".db"))
        assertTrue(backup.sizeBytes > 0)
        assertEquals(1, service.listBackups().backups.size)
        assertTrue(Files.exists(Path.of(backupDirectory).resolve(backup.name)))
    }

    @Test
    fun `restaura banco e recupera estoque anterior`() {
        val databasePath = tempDir.resolve("restore.db").toString()
        val backupDirectory = tempDir.resolve("restore-backups").toString()
        val provider = SqliteDatabaseProvider(databasePath)
        val repository = SqliteStockRepository(provider)
        val service = BackupService(provider, backupDirectory)

        val backup = service.createBackup()
        repository.recordMovement(1, 1, MovementType.IN, 5)
        assertEquals(17, SqliteStockRepository(databasePath).getWorkshopStock(1, 1)?.quantity)

        val restored = service.restoreBackup(backup.name)

        assertEquals(backup.name, restored.restoredBackup)
        assertEquals("RESTORED", restored.status)
        assertEquals(12, SqliteStockRepository(databasePath).getWorkshopStock(1, 1)?.quantity)
    }

    @Test
    fun `backup inexistente gera erro padronizado`() {
        val provider = SqliteDatabaseProvider(tempDir.resolve("missing.db").toString())
        val service = BackupService(provider, tempDir.resolve("backups").toString())

        val exception = assertFailsWith<BackupNotFoundException> {
            service.restoreBackup("ausente.db")
        }

        assertEquals("BACKUP_NOT_FOUND", exception.code)
    }

    @Test
    fun `perfil de vendedor nao pode ser owner`() {
        val exception = assertFailsWith<ForbiddenException> {
            AuthService(SqliteUserRepositoryStub()).verifyRole("SELLER", setOf(model.UserRole.OWNER))
        }

        assertEquals("FORBIDDEN", exception.code)
    }

    private class SqliteUserRepositoryStub : repository.UserRepository {
        override fun findByUsername(username: String): Pair<model.AppUser, String>? = null
        override fun create(username: String, passwordHash: String, role: model.UserRole, workshopId: Long?) = Unit
    }
}
