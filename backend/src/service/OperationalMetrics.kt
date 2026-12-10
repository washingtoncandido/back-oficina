package service

import model.OperationalMetricsResponse
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

object OperationalMetrics {
    private val startedAt = Instant.now()
    private val totalRequests = AtomicLong(0)
    private val successfulResponses = AtomicLong(0)
    private val clientErrors = AtomicLong(0)
    private val serverErrors = AtomicLong(0)
    private val stockMovements = AtomicLong(0)
    private val movementsByType = ConcurrentHashMap<String, AtomicLong>()

    fun recordRequest() {
        totalRequests.incrementAndGet()
    }

    fun recordResponse(statusCode: Int) {
        when (statusCode) {
            in 200..399 -> successfulResponses.incrementAndGet()
            in 400..499 -> clientErrors.incrementAndGet()
            in 500..599 -> serverErrors.incrementAndGet()
        }
    }

    fun recordStockMovement(movementType: String) {
        stockMovements.incrementAndGet()
        movementsByType.computeIfAbsent(movementType) { AtomicLong(0) }.incrementAndGet()
    }

    fun snapshot(): OperationalMetricsResponse {
        val now = Instant.now()
        return OperationalMetricsResponse(
            startedAt = startedAt,
            uptimeSeconds = java.time.Duration.between(startedAt, now).seconds,
            totalRequests = totalRequests.get(),
            successfulResponses = successfulResponses.get(),
            clientErrors = clientErrors.get(),
            serverErrors = serverErrors.get(),
            stockMovements = stockMovements.get(),
            stockMovementsByType = movementsByType.mapValues { it.value.get() }.toSortedMap()
        )
    }

    fun toPrometheusText(): String {
        val metrics = snapshot()
        val builder = StringBuilder()
        builder.append("# HELP oficinas_uptime_seconds Tempo em segundos desde o inicio da API.\n")
        builder.append("# TYPE oficinas_uptime_seconds gauge\n")
        builder.append("oficinas_uptime_seconds ").append(metrics.uptimeSeconds).append('\n')
        builder.append("# HELP oficinas_http_requests_total Total de requisicoes HTTP recebidas.\n")
        builder.append("# TYPE oficinas_http_requests_total counter\n")
        builder.append("oficinas_http_requests_total ").append(metrics.totalRequests).append('\n')
        builder.append("# HELP oficinas_http_responses_total Respostas HTTP por classe.\n")
        builder.append("# TYPE oficinas_http_responses_total counter\n")
        builder.append("oficinas_http_responses_total{class=\"2xx-3xx\"} ").append(metrics.successfulResponses).append('\n')
        builder.append("oficinas_http_responses_total{class=\"4xx\"} ").append(metrics.clientErrors).append('\n')
        builder.append("oficinas_http_responses_total{class=\"5xx\"} ").append(metrics.serverErrors).append('\n')
        builder.append("# HELP oficinas_stock_movements_total Movimentacoes de estoque.\n")
        builder.append("# TYPE oficinas_stock_movements_total counter\n")
        builder.append("oficinas_stock_movements_total ").append(metrics.stockMovements).append('\n')
        metrics.stockMovementsByType.forEach { (type, count) ->
            builder.append("oficinas_stock_movements_by_type_total{type=\"")
                .append(type.replace("\\", "\\\\").replace("\"", "\\\""))
                .append("\"} ").append(count).append('\n')
        }
        return builder.toString()
    }

    fun resetForTests() {
        totalRequests.set(0)
        successfulResponses.set(0)
        clientErrors.set(0)
        serverErrors.set(0)
        stockMovements.set(0)
        movementsByType.clear()
    }
}
