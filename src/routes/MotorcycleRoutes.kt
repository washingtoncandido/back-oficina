package routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import model.CreateMotorcycleRequest
import model.UserRole
import service.AuthService
import service.MotorcycleService

fun Application.configureMotorcycleRoutes(authService: AuthService, motorcycleService: MotorcycleService) {
    routing {
        authenticate("auth-jwt") {
            motorcycleRoutes(authService, motorcycleService)
        }
    }
}

fun Route.motorcycleRoutes(authService: AuthService, motorcycleService: MotorcycleService) {
    route("/customers/{customerId}/motorcycles") {
        post {
            requireMotorcycleRole(call.principal<JWTPrincipal>(), authService)
            val customerId = call.parameters["customerId"].toPositiveLong("customerId")
            val request = call.receive<CreateMotorcycleRequest>()
            call.respond(HttpStatusCode.Created, motorcycleService.create(customerId, request))
        }
        get {
            requireMotorcycleRole(call.principal<JWTPrincipal>(), authService)
            val customerId = call.parameters["customerId"].toPositiveLong("customerId")
            call.respond(HttpStatusCode.OK, motorcycleService.listByCustomer(customerId))
        }
    }
    get("/motorcycles/{motorcycleId}") {
        requireMotorcycleRole(call.principal<JWTPrincipal>(), authService)
        val motorcycleId = call.parameters["motorcycleId"].toPositiveLong("motorcycleId")
        call.respond(HttpStatusCode.OK, motorcycleService.getById(motorcycleId))
    }
}

private fun requireMotorcycleRole(principal: JWTPrincipal?, authService: AuthService) {
    val role = principal?.payload?.getClaim("role")?.asString()
    authService.verifyRole(role, setOf(UserRole.SELLER, UserRole.MECHANIC, UserRole.OWNER))
}
