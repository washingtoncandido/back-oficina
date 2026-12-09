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

class SqliteStockRepositoryTest {
    @TempDir
    lateinit var tempDir: Path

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
