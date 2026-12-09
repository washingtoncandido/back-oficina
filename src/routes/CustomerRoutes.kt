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
import model.CreateCustomerRequest
import model.UserRole
import service.AuthService
import service.CustomerService

fun Application.configureCustomerRoutes(authService: AuthService, customerService: CustomerService) {
    routing {
        authenticate("auth-jwt") {
            customerRoutes(authService, customerService)
        }
    }
}

fun Route.customerRoutes(authService: AuthService, customerService: CustomerService) {
    route("/customers") {
        post {
            requireCustomerRole(call.principal<JWTPrincipal>(), authService)
            val request = call.receive<CreateCustomerRequest>()
            call.respond(HttpStatusCode.Created, customerService.create(request))
        }
        get {
            requireCustomerRole(call.principal<JWTPrincipal>(), authService)
            val query = call.request.queryParameters["query"]
            call.respond(HttpStatusCode.OK, customerService.list(query))
        }
        get("/{customerId}") {
            requireCustomerRole(call.principal<JWTPrincipal>(), authService)
            val customerId = call.parameters["customerId"]
                .toPositiveLong("customerId")
            call.respond(HttpStatusCode.OK, customerService.getById(customerId))
        }
    }
}

private fun requireCustomerRole(principal: JWTPrincipal?, authService: AuthService) {
    val role = principal?.payload?.getClaim("role")?.asString()
    authService.verifyRole(role, setOf(UserRole.SELLER, UserRole.MECHANIC, UserRole.OWNER))
}
