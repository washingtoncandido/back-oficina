package routes

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.options
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.auth.jwt.JWTPrincipal
import model.UserRole
import service.AuthService
import io.ktor.server.application.ApplicationCall
import model.CreateCatalogItemRequest
import model.StockMovementRequest
import java.math.BigDecimal
import service.CatalogItemNotFoundException
import service.InsufficientStockException
import service.InvalidStockMovementException
import service.StockMovementNotAllowedException
import service.StockService
import service.WorkshopNotFoundException

fun Application.configureStockRoutes(service: StockService, authService: AuthService? = null) {
    routing {
        get("/health") {
            call.respond(HttpStatusCode.OK, mapOf("status" to "UP"))
        }
        if (authService == null) {
            stockRoutes(service)
        } else {
            authenticate("auth-jwt") {
                stockRoutes(service, authService)
            }
        }
    }
}

fun Route.stockRoutes(service: StockService, authService: AuthService? = null) {
    route("/workshops") {
        get { call.respond(HttpStatusCode.OK, service.listWorkshops()) }
        get("/{workshopId}") {
            val workshopId = call.parameters["workshopId"].toPositiveLong("workshopId")
            call.respond(HttpStatusCode.OK, service.getWorkshop(workshopId))
        }
    }

    route("/catalog-items") {
        get {
            val query = call.request.queryParameters["query"]
            val brand = call.request.queryParameters["brand"]
            val minPrice = call.request.queryParameters["minPrice"].toOptionalBigDecimal("minPrice")
            val maxPrice = call.request.queryParameters["maxPrice"].toOptionalBigDecimal("maxPrice")
            val result = service.filterCatalogItems(query, brand, minPrice, maxPrice)
            call.respond(HttpStatusCode.OK, result)
        }
        post {
            requireRole(call, authService, setOf(UserRole.OWNER))
            val request = call.receive<CreateCatalogItemRequest>()
            call.respond(HttpStatusCode.Created, service.createCatalogItem(request))
        }
        get("/{catalogItemId}") {
            val catalogItemId = call.parameters["catalogItemId"].toPositiveLong("catalogItemId")
            call.respond(HttpStatusCode.OK, service.getCatalogItem(catalogItemId))
        }
    }

    route("/stock") {
        get("/{catalogItemId}") {
            val catalogItemId = call.parameters["catalogItemId"].toPositiveLong("catalogItemId")
            val currentWorkshopId = call.request.queryParameters["currentWorkshopId"]
                ?.toPositiveLong("currentWorkshopId") ?: 1L
            call.respond(HttpStatusCode.OK, service.getItemStock(catalogItemId, currentWorkshopId))
        }
        get("/workshops/{workshopId}/items/{catalogItemId}") {
            val workshopId = call.parameters["workshopId"].toPositiveLong("workshopId")
            val catalogItemId = call.parameters["catalogItemId"].toPositiveLong("catalogItemId")
            call.respond(HttpStatusCode.OK, service.getWorkshopStock(workshopId, catalogItemId))
        }
    }

    route("/stock-movements") {
        options {
            val origin = call.request.headers[HttpHeaders.Origin]
            if (origin != null && (
                    origin.startsWith("http://localhost") || origin.startsWith("https://localhost") ||
                    origin.startsWith("http://127.0.0.1") || origin.startsWith("https://127.0.0.1")
                )) {
                call.response.headers.append(HttpHeaders.AccessControlAllowOrigin, origin)
                call.response.headers.append(HttpHeaders.AccessControlAllowMethods, "GET, POST, PUT, DELETE")
                call.response.headers.append(HttpHeaders.AccessControlAllowHeaders, "Content-Type, Authorization")
            }
            call.respond(HttpStatusCode.OK)
        }
        get {
            val workshopId = call.request.queryParameters["workshopId"]
                ?.toPositiveLong("workshopId")
            val catalogItemId = call.request.queryParameters["catalogItemId"]
                ?.toPositiveLong("catalogItemId")

            val movements = when {
                workshopId != null && catalogItemId != null -> {
                    val workshopMovements = service.listMovementsByWorkshop(workshopId)
                    workshopMovements.filter { it.catalogItemId == catalogItemId }
                }
                workshopId != null -> service.listMovementsByWorkshop(workshopId)
                catalogItemId != null -> service.listMovementsByCatalogItem(catalogItemId)
                else -> service.listMovements()
            }
            call.respond(HttpStatusCode.OK, movements)
        }
        post {
            requireRole(call, authService, setOf(UserRole.SELLER, UserRole.MECHANIC, UserRole.OWNER))
            val request = call.receive<StockMovementRequest>()
            if (request.workshopId <= 0 || request.catalogItemId <= 0 || request.quantity == 0) {
                throw IllegalArgumentException("Workshop id, catalog item id and movement quantity must be valid")
            }
            val actorUsername = call.principal<JWTPrincipal>()?.payload?.getClaim("username")?.asString()
            call.respond(HttpStatusCode.Created, service.registerMovement(request, actorUsername))
        }
    }
}

fun String?.toOptionalBigDecimal(parameterName: String): BigDecimal? {
    if (isNullOrBlank()) return null
    return try {
        BigDecimal(trim())
    } catch (_: NumberFormatException) {
        throw IllegalArgumentException("$parameterName must be a valid decimal number")
    }
}

fun String?.toPositiveLong(parameterName: String): Long {
    val value = this?.toLongOrNull()
        ?: throw IllegalArgumentException("$parameterName must be a valid positive integer")
    require(value > 0) { "$parameterName must be greater than zero" }
    return value
}

private fun requireRole(call: ApplicationCall, authService: AuthService?, allowedRoles: Set<UserRole>) {
    if (authService == null) return
    val role = call.principal<JWTPrincipal>()?.payload?.getClaim("role")?.asString()
    authService.verifyRole(role, allowedRoles)
}
