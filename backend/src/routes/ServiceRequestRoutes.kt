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
import model.CreateServiceRequest
import model.UserRole
import service.AuthService
import service.ServiceRequestService

fun Application.configureServiceRequestRoutes(authService: AuthService, service: ServiceRequestService) {
    routing {
        authenticate("auth-jwt") {
            serviceRequestRoutes(authService, service)
        }
    }
}

fun Route.serviceRequestRoutes(authService: AuthService, service: ServiceRequestService) {
    route("/service-requests") {
        post {
            requireServiceRequestRole(call.principal<JWTPrincipal>(), authService)
            val request = call.receive<CreateServiceRequest>()
            call.respond(HttpStatusCode.Created, service.create(request))
        }
        get("/{serviceRequestId}") {
            requireServiceRequestRole(call.principal<JWTPrincipal>(), authService)
            val id = call.parameters["serviceRequestId"].toPositiveLong("serviceRequestId")
            call.respond(HttpStatusCode.OK, service.getById(id))
        }
    }
    route("/customers/{customerId}/service-requests") {
        get {
            requireServiceRequestRole(call.principal<JWTPrincipal>(), authService)
            val customerId = call.parameters["customerId"].toPositiveLong("customerId")
            call.respond(HttpStatusCode.OK, service.listByCustomer(customerId))
        }
    }
}

private fun requireServiceRequestRole(principal: JWTPrincipal?, authService: AuthService) {
    val role = principal?.payload?.getClaim("role")?.asString()
    authService.verifyRole(role, setOf(UserRole.SELLER, UserRole.MECHANIC, UserRole.OWNER))
}
