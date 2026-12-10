package service

import model.CreateCatalogItemRequest
import model.ItemType
import model.MovementType
import model.StockMovementRequest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import repository.InMemoryStockRepository
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StockServiceTest {
    private lateinit var service: StockService

    @BeforeEach
    fun setUp() {
        service = StockService(InMemoryStockRepository())
    }

    @Test
    fun `lista as tres oficinas`() {
        val workshops = service.listWorkshops()

        assertEquals(3, workshops.size)
        assertEquals(listOf(1L, 2L, 3L), workshops.map { it.id })
    }

    @Test
    fun `cria PECA com estoque inicial em uma oficina`() {
        val item = service.createCatalogItem(
            CreateCatalogItemRequest(
                description = "PINO DA EMBREAGEM CG 160 HONDA",
                itemType = ItemType.PECA,
                price = BigDecimal("18.90"),
                initialWorkshopId = 1,
                initialStockQuantity = 6
            )
        )

        assertEquals(6, service.getWorkshopStock(1, item.id).quantity)
    }

    @Test
    fun `cria SERVICO sem estoque`() {
        val item = service.createCatalogItem(
            CreateCatalogItemRequest(
                description = "Troca de óleo",
                itemType = ItemType.SERVICO,
                price = BigDecimal("75.00")
            )
        )

        assertEquals(ItemType.SERVICO, item.itemType)
        assertEquals(0, service.getWorkshopStock(1, item.id).quantity)
    }

    @Test
    fun `impede estoque inicial em SERVICO`() {
        assertFailsWith<CatalogItemStockNotAllowedException> {
            service.createCatalogItem(
                CreateCatalogItemRequest(
                    description = "Troca de óleo",
                    itemType = ItemType.SERVICO,
                    price = BigDecimal("75.00"),
                    initialWorkshopId = 1,
                    initialStockQuantity = 2
                )
            )
        }
    }

    @Test
    fun `entrada aumenta o saldo e registra saldo anterior e resultante`() {
        val result = service.registerMovement(
            StockMovementRequest(1, 1, MovementType.IN, 5)
        )

        assertEquals(12, result.movement.previousBalance)
        assertEquals(17, result.movement.resultingBalance)
        assertEquals(17, service.getWorkshopStock(1, 1).quantity)
    }

    @Test
    fun `saida diminui o saldo corretamente`() {
        val result = service.registerMovement(
            StockMovementRequest(1, 1, MovementType.OUT, 4)
        )

        assertEquals(12, result.movement.previousBalance)
        assertEquals(8, result.movement.resultingBalance)
        assertEquals(8, service.getWorkshopStock(1, 1).quantity)
    }

    @Test
    fun `ajuste positivo e negativo altera o saldo`() {
        val positive = service.registerMovement(
            StockMovementRequest(1, 1, MovementType.ADJUSTMENT, 3)
        )
        val negative = service.registerMovement(
            StockMovementRequest(1, 1, MovementType.ADJUSTMENT, -5)
        )

        assertEquals(15, positive.movement.resultingBalance)
        assertEquals(10, negative.movement.resultingBalance)
        assertEquals(10, service.getWorkshopStock(1, 1).quantity)
    }

    @Test
    fun `impede saida que deixa saldo negativo`() {
        val exception = assertFailsWith<InsufficientStockException> {
            service.registerMovement(
                StockMovementRequest(1, 1, MovementType.OUT, 13)
            )
        }

        assertEquals("INSUFFICIENT_STOCK", exception.code)
        assertEquals(12, service.getWorkshopStock(1, 1).quantity)
    }

    @Test
    fun `impede ajuste que deixa saldo negativo`() {
        val exception = assertFailsWith<InsufficientStockException> {
            service.registerMovement(
                StockMovementRequest(1, 1, MovementType.ADJUSTMENT, -13)
            )
        }

        assertEquals("INSUFFICIENT_STOCK", exception.code)
        assertEquals(12, service.getWorkshopStock(1, 1).quantity)
    }

    @Test
    fun `impede movimentacao de SERVICO`() {
        assertFailsWith<StockMovementNotAllowedException> {
            service.registerMovement(
                StockMovementRequest(1, 4, MovementType.IN, 1)
            )
        }
    }

    @Test
    fun `estoques das oficinas continuam independentes`() {
        service.registerMovement(
            StockMovementRequest(1, 1, MovementType.OUT, 2)
        )

        assertEquals(10, service.getWorkshopStock(1, 1).quantity)
        assertEquals(7, service.getWorkshopStock(2, 1).quantity)
        assertEquals(9, service.getWorkshopStock(3, 1).quantity)
    }

    @Test
    fun `consulta estoque do item nas tres oficinas`() {
        val response = service.getItemStock(1, 2)

        assertEquals(2, response.currentWorkshopId)
        assertEquals(listOf(12, 7, 9), response.stocks.map { it.quantity })
        assertTrue(response.stocks.none { it.quantity < 0 })
    }

    @Test
    fun `impede quantidade zero em movimentacao`() {
        val exception = assertFailsWith<InvalidStockMovementException> {
            service.registerMovement(
                StockMovementRequest(1, 1, MovementType.IN, 0)
            )
        }

        assertEquals("INVALID_STOCK_MOVEMENT", exception.code)
    }

    @Test
    fun `impede quantidade negativa em entrada e saida`() {
        val exception = assertFailsWith<InvalidStockMovementException> {
            service.registerMovement(
                StockMovementRequest(1, 1, MovementType.OUT, -2)
            )
        }

        assertEquals("INVALID_STOCK_MOVEMENT", exception.code)
    }

    @Test
    fun `lança excecao para oficina inexistente`() {
        val exception = assertFailsWith<WorkshopNotFoundException> {
            service.getWorkshop(99)
        }

        assertEquals("WORKSHOP_NOT_FOUND", exception.code)
    }

    @Test
    fun `lança excecao para catalogo inexistente`() {
        val exception = assertFailsWith<CatalogItemNotFoundException> {
            service.getCatalogItem(99)
        }

        assertEquals("CATALOG_ITEM_NOT_FOUND", exception.code)
    }
}
