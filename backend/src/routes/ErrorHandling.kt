package routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import model.ErrorResponse
import service.CatalogItemNotFoundException
import service.StockDomainException
import service.InvalidCredentialsException
import service.ForbiddenException
import service.BackupNotFoundException
import service.CustomerNotFoundException
import service.MotorcycleNotFoundException
import service.InvalidCustomerException
import service.InvalidBackupException
import service.WorkshopNotFoundException
import service.ServiceRequestNotFoundException

fun Application.configureErrorHandling() {
    install(StatusPages) {
        exception<Throwable> { call, cause ->
            val status = when (cause) {
                is InvalidCredentialsException -> HttpStatusCode.Unauthorized
                is ForbiddenException -> HttpStatusCode.Forbidden
                is WorkshopNotFoundException,
                is CatalogItemNotFoundException,
                is BackupNotFoundException,
                is ServiceRequestNotFoundException,
                is CustomerNotFoundException,
                is MotorcycleNotFoundException -> HttpStatusCode.NotFound
                is InvalidBackupException,
                is InvalidCustomerException,
                is service.InvalidMotorcycleException -> HttpStatusCode.UnprocessableEntity
                is StockDomainException -> HttpStatusCode.UnprocessableEntity
                is BadRequestException,
                is ContentTransformationException,
                is IllegalArgumentException,
                is NumberFormatException -> HttpStatusCode.BadRequest
                else -> HttpStatusCode.InternalServerError
            }

            val response = if (cause is StockDomainException) {
                ErrorResponse(cause.code, cause.message)
            } else if (status == HttpStatusCode.InternalServerError) {
                ErrorResponse("INTERNAL_SERVER_ERROR", "Internal server error")
            } else {
                ErrorResponse("INVALID_REQUEST", cause.message ?: "Invalid or malformed request")
            }
            call.respond(status, response)
        }
    }
}
