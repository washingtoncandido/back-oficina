package repository

import model.ItemType
import model.MovementType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.math.BigDecimal
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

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
