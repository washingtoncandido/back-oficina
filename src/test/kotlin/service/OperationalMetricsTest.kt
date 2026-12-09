package service

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OperationalMetricsTest {
    @BeforeEach
    fun setUp() {
        OperationalMetrics.resetForTests()
    }

    @Test
    fun `gera formato textual Prometheus`() {
        OperationalMetrics.recordRequest()
        OperationalMetrics.recordResponse(200)
        OperationalMetrics.recordStockMovement("IN")

        val text = OperationalMetrics.toPrometheusText()

        assertTrue(text.contains("oficinas_http_requests_total 1"))
        assertTrue(text.contains("oficinas_stock_movements_total 1"))
        assertTrue(text.contains("oficinas_stock_movements_by_type_total{type=\"IN\"} 1"))
        assertTrue(text.contains("# TYPE oficinas_uptime_seconds gauge"))
    }

    @Test
    fun `registra respostas e movimentacoes por tipo`() {
        OperationalMetrics.recordRequest()
        OperationalMetrics.recordRequest()
        OperationalMetrics.recordResponse(200)
        OperationalMetrics.recordResponse(422)
        OperationalMetrics.recordStockMovement("IN")
        OperationalMetrics.recordStockMovement("IN")
        OperationalMetrics.recordStockMovement("OUT")

        val metrics = OperationalMetrics.snapshot()

        assertEquals(2, metrics.totalRequests)
        assertEquals(1, metrics.successfulResponses)
        assertEquals(1, metrics.clientErrors)
        assertEquals(0, metrics.serverErrors)
        assertEquals(3, metrics.stockMovements)
        assertEquals(2, metrics.stockMovementsByType["IN"])
        assertEquals(1, metrics.stockMovementsByType["OUT"])
    }

    @Test
    fun `registra erros internos separadamente`() {
        OperationalMetrics.recordResponse(500)
        OperationalMetrics.recordResponse(503)

        val metrics = OperationalMetrics.snapshot()

        assertEquals(2, metrics.serverErrors)
        assertEquals(0, metrics.successfulResponses)
    }
}
