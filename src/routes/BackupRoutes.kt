package routes

import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.http.HttpStatusCode
import model.UserRole
import service.AuthService
import service.BackupService

fun Application.configureBackupRoutes(authService: AuthService, backupService: BackupService) {
    routing {
        authenticate("auth-jwt") {
            backupRoutes(authService, backupService)
        }
    }
}

fun Route.backupRoutes(authService: AuthService, backupService: BackupService) {
    route("/admin/backups") {
        get {
            requireOwner(call.principal<JWTPrincipal>(), authService)
            call.respond(HttpStatusCode.OK, backupService.listBackups())
        }
        post {
            requireOwner(call.principal<JWTPrincipal>(), authService)
            call.respond(HttpStatusCode.Created, backupService.createBackup())
        }
        post("/{backupName}/restore") {
            requireOwner(call.principal<JWTPrincipal>(), authService)
            val name = call.parameters["backupName"]
                ?: throw IllegalArgumentException("backupName is required")
            call.respond(HttpStatusCode.OK, backupService.restoreBackup(name))
        }
    }
}

private fun requireOwner(principal: JWTPrincipal?, authService: AuthService) {
    val role = principal?.payload?.getClaim("role")?.asString()
    authService.verifyRole(role, setOf(UserRole.OWNER))
}
