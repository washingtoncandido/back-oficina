package routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import model.UserRole
import service.AuthService
import service.OperationalMetrics

fun Application.configureMetricsRoutes(authService: AuthService) {
    routing {
        authenticate("auth-jwt") {
            metricsRoutes(authService)
        }
    }
}

fun Route.metricsRoutes(authService: AuthService) {
    route("/admin/metrics") {
        get {
            val role = call.principal<JWTPrincipal>()?.payload?.getClaim("role")?.asString()
            authService.verifyRole(role, setOf(UserRole.OWNER))
            call.respond(HttpStatusCode.OK, OperationalMetrics.snapshot())
        }
    }
}
