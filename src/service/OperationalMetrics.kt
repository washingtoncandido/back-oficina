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

    fun resetForTests() {
        totalRequests.set(0)
        successfulResponses.set(0)
        clientErrors.set(0)
        serverErrors.set(0)
        stockMovements.set(0)
        movementsByType.clear()
    }
}
