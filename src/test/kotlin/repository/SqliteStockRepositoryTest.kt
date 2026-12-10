package repository

import model.ItemType
import model.MovementType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.math.BigDecimal
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import repository.SqliteDatabaseProvider
import repository.SqliteSchemaInitializer

class SqliteStockRepositoryTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `provedor habilita configuracoes sqlite em toda conexao`() {
        val databasePath = tempDir.resolve("provider.db").toString()
        val provider = SqliteDatabaseProvider(databasePath)

        provider.openConnection().use { connection ->
            connection.createStatement().use { statement ->
                val foreignKeys = statement.executeQuery("PRAGMA foreign_keys").use { result ->
                    assertEquals(true, result.next())
                    result.getInt(1)
                }
                val busyTimeout = statement.executeQuery("PRAGMA busy_timeout").use { result ->
                    assertEquals(true, result.next())
                    result.getInt(1)
                }

                assertEquals(1, foreignKeys)
                assertEquals(10000, busyTimeout)
            }
        }
    }

    @Test
    fun `inicializador central cria o esquema e aplica migracoes repetidamente`() {
        val databasePath = tempDir.resolve("schema.db").toString()
        val provider = SqliteDatabaseProvider(databasePath)

        provider.openConnection().use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("""CREATE TABLE stock_movements (
                    id INTEGER PRIMARY KEY,
                    workshop_id INTEGER NOT NULL,
                    catalog_item_id INTEGER NOT NULL,
                    item_type TEXT NOT NULL,
                    movement_type TEXT NOT NULL,
                    quantity INTEGER NOT NULL,
                    previous_balance INTEGER NOT NULL,
                    resulting_balance INTEGER NOT NULL,
                    occurred_at TEXT NOT NULL
                )""")
                statement.execute("""CREATE TABLE customers (
                    id INTEGER PRIMARY KEY,
                    name TEXT NOT NULL,
                    contact1 TEXT NOT NULL,
                    contact2 TEXT,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""")
            }
        }

        SqliteSchemaInitializer(provider).initialize()
        SqliteSchemaInitializer(provider).initialize()

        provider.openConnection().use { connection ->
            connection.createStatement().use { statement ->
                fun hasColumn(table: String, column: String): Boolean {
                    statement.executeQuery("PRAGMA table_info($table)").use { result ->
                        while (result.next()) if (result.getString("name") == column) return true
                    }
                    return false
                }

                assertEquals(true, hasColumn("stock_movements", "actor_username"))
                assertEquals(true, hasColumn("customers", "email"))
                assertEquals(true, hasColumn("motorcycles", "customer_id"))
                assertEquals(5, statement.executeQuery("SELECT COUNT(*) FROM schema_migrations").use { result ->
                    result.next()
                    result.getInt(1)
                })
            }
        }
    }

    @Test
    fun `persiste movimentacao apos reinicializar o repositorio`() {
        val databasePath = tempDir.resolve("oficinas.db").toString()

        val firstRepository = SqliteStockRepository(databasePath)
        firstRepository.recordMovement(1, 1, MovementType.IN, 5)

        val restartedRepository = SqliteStockRepository(databasePath)

        assertEquals(17, restartedRepository.getWorkshopStock(1, 1)?.quantity)
        assertEquals(1, restartedRepository.getMovementsByWorkshop(1).size)
        assertEquals(17, restartedRepository.getAllMovements().single().resultingBalance)
    }

    @Test
    fun `inicializa oficinas catalogo e estoques nas tres unidades`() {
        val databasePath = tempDir.resolve("seed.db").toString()
        val repository = SqliteStockRepository(databasePath)

        assertEquals(listOf(1L, 2L, 3L), repository.getAllWorkshops().map { it.id })
        assertEquals(4, repository.getAllCatalogItems().size)
        assertEquals(12, repository.getWorkshopStock(1, 1)?.quantity)
        assertEquals(7, repository.getWorkshopStock(2, 1)?.quantity)
        assertEquals(9, repository.getWorkshopStock(3, 1)?.quantity)
    }

    @Test
    fun `movimentacoes concorrentes nao perdem entradas`() {
        val databasePath = tempDir.resolve("concurrent-in.db").toString()
        SqliteStockRepository(databasePath)

        val threadCount = 10
        val executor = Executors.newFixedThreadPool(threadCount)
        val start = CountDownLatch(1)
        val tasks = List(threadCount) {
            executor.submit {
                start.await()
                SqliteStockRepository(databasePath).recordMovement(1, 1, MovementType.IN, 1)
            }
        }

        start.countDown()
        tasks.forEach { it.get(10, TimeUnit.SECONDS) }
        executor.shutdown()

        val repository = SqliteStockRepository(databasePath)
        assertEquals(22, repository.getWorkshopStock(1, 1)?.quantity)
        assertEquals(threadCount, repository.getMovementsByWorkshop(1).size)
    }

    @Test
    fun `movimentacoes concorrentes impedem saidas além do saldo`() {
        val databasePath = tempDir.resolve("concurrent-out.db").toString()
        SqliteStockRepository(databasePath)

        val threadCount = 20
        val executor = Executors.newFixedThreadPool(threadCount)
        val start = CountDownLatch(1)
        val tasks = List(threadCount) {
            executor.submit<Boolean> {
                start.await()
                try {
                    SqliteStockRepository(databasePath).recordMovement(1, 1, MovementType.OUT, 1)
                    true
                } catch (_: IllegalArgumentException) {
                    false
                }
            }
        }

        start.countDown()
        val successful = tasks.count { it.get(10, TimeUnit.SECONDS) }
        executor.shutdown()

        val repository = SqliteStockRepository(databasePath)
        assertEquals(12, successful)
        assertEquals(0, repository.getWorkshopStock(1, 1)?.quantity)
        assertEquals(12, repository.getMovementsByWorkshop(1).size)
    }

    @Test
    fun `persiste usuario responsavel pela movimentacao`() {
        val databasePath = tempDir.resolve("audit.db").toString()
        val repository = SqliteStockRepository(databasePath)

        repository.recordMovement(1, 1, MovementType.IN, 5, "vendedor1")

        val movement = SqliteStockRepository(databasePath).getAllMovements().single()
        assertEquals("vendedor1", movement.actorUsername)
    }

    @Test
    fun `persiste catalogo criado apos reinicializar`() {
        val databasePath = tempDir.resolve("catalog.db").toString()
        val firstRepository = SqliteStockRepository(databasePath)

        val item = firstRepository.createCatalogItem(
            description = "PINO DA EMBREAGEM CG 160 HONDA",
            itemType = ItemType.PECA,
            price = BigDecimal("18.90"),
            initialWorkshopId = 2,
            initialStockQuantity = 6
        )

        val restartedRepository = SqliteStockRepository(databasePath)

        assertNotNull(restartedRepository.getCatalogItemById(item.id))
        assertEquals(6, restartedRepository.getWorkshopStock(2, item.id)?.quantity)
    }
}
