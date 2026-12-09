package model

import java.time.Instant

data class OperationalMetricsResponse(
    val startedAt: Instant,
    val uptimeSeconds: Long,
    val totalRequests: Long,
    val successfulResponses: Long,
    val clientErrors: Long,
    val serverErrors: Long,
    val stockMovements: Long,
    val stockMovementsByType: Map<String, Long>
)
