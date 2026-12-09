package routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import service.InvalidCredentialsException
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import model.UserRole
import service.AuthService
import service.OperationalMetrics

fun Application.configureMetricsRoutes(authService: AuthService) {
    routing {
        get("/metrics") {
            val configuredToken = System.getenv("METRICS_TOKEN")?.trim().orEmpty()
            if (configuredToken.isNotEmpty()) {
                val header = call.request.headers[HttpHeaders.Authorization]
                if (header != "Bearer $configuredToken") throw InvalidCredentialsException()
            }
            call.respondText(
                text = OperationalMetrics.toPrometheusText(),
                contentType = ContentType.parse("text/plain; version=0.0.4; charset=utf-8")
            )
        }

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
