import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import io.ktor.serialization.gson.gson
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.routing.routing
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.request.httpMethod
import io.ktor.server.request.uri
import io.ktor.server.plugins.callloging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import model.UserRole
import org.mindrot.jbcrypt.BCrypt
import repository.SqliteUserRepository
import routes.authRoutes
import service.AuthService
import repository.SqliteStockRepository
import repository.SqliteCustomerRepository
import repository.SqliteMotorcycleRepository
import repository.SqliteDatabaseProvider
import repository.SqliteSchemaInitializer
import routes.configureErrorHandling
import routes.configureStockRoutes
import routes.configureBackupRoutes
import routes.configureMetricsRoutes
import routes.configureCustomerRoutes
import routes.configureMotorcycleRoutes
import routes.configureServiceRequestRoutes
import service.StockService
import service.BackupService
import service.OperationalMetrics
import service.CustomerService
import service.MotorcycleService
import repository.SqliteServiceRequestRepository
import service.ServiceRequestService
import java.lang.reflect.Type
import java.time.Instant

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull()?.takeIf { it > 0 } ?: 8080
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    install(CallLogging) {
        format { call: ApplicationCall ->
            "method=${call.request.httpMethod.value} path=${call.request.uri} status=${call.response.status()?.value ?: 0}"
        }
    }

    intercept(ApplicationCallPipeline.Call) {
        OperationalMetrics.recordRequest()
        try {
            proceed()
        } finally {
            OperationalMetrics.recordResponse(call.response.status()?.value ?: 200)
        }
    }

    install(ContentNegotiation) {
        gson {
            registerTypeAdapter(Instant::class.java, InstantAdapter())
            setPrettyPrinting()
        }
    }
    install(CORS) {
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)

        val configuredHosts = System.getenv("CORS_ALLOWED_HOSTS")
            ?.split(',')
            ?.map(String::trim)
            ?.filter(String::isNotEmpty)
            .orEmpty()

        val hosts = if (configuredHosts.isEmpty()) listOf("localhost", "127.0.0.1") else configuredHosts
        hosts.forEach { host ->
            val parts = host.split("://", limit = 2)
            if (parts.size == 2) {
                allowHost(parts[1], listOf(parts[0]))
            } else {
                allowHost(host, listOf("http", "https"))
            }
        }

        allowOrigins { origin ->
            origin.startsWith("http://localhost") || origin.startsWith("https://localhost") ||
                origin.startsWith("http://127.0.0.1") || origin.startsWith("https://127.0.0.1")
        }
    }

    configureErrorHandling()

    val jwtSecret = System.getenv("JWT_SECRET") ?: "change-this-development-secret"
    val jwtAlgorithm = Algorithm.HMAC256(jwtSecret)
    install(Authentication) {
        jwt("auth-jwt") {
            realm = "oficinas-api"
            verifier(JWT.require(jwtAlgorithm).withIssuer("oficinas-api").build())
            validate { credential -> JWTPrincipal(credential.payload) }
        }
    }

    val databaseProvider = SqliteDatabaseProvider.fromEnvironment()
    SqliteSchemaInitializer(databaseProvider).initialize()
    val userRepository = SqliteUserRepository(databaseProvider)
    val ownerUsername = System.getenv("ADMIN_USERNAME") ?: "owner"
    val ownerPassword = System.getenv("ADMIN_PASSWORD") ?: "change-me"
    userRepository.create(ownerUsername, BCrypt.hashpw(ownerPassword, BCrypt.gensalt()), UserRole.OWNER, null)

    val authService = AuthService(userRepository, jwtSecret)
    routing {
        authRoutes(authService)
    }

    val repository = SqliteStockRepository(databaseProvider)
    val service = StockService(repository)

    configureStockRoutes(service, authService)
    configureBackupRoutes(authService, BackupService(databaseProvider))
    configureMetricsRoutes(authService)
    val customerRepository = SqliteCustomerRepository(databaseProvider)
    val customerService = CustomerService(customerRepository)
    val motorcycleService = MotorcycleService(SqliteMotorcycleRepository(databaseProvider), customerRepository)
    configureCustomerRoutes(authService, customerService)
    configureMotorcycleRoutes(authService, motorcycleService)
    val serviceRequestRepository = SqliteServiceRequestRepository(databaseProvider)
    val serviceRequestService = ServiceRequestService(
        serviceRequestRepository,
        customerRepository,
        SqliteMotorcycleRepository(databaseProvider),
        repository
    )
    configureServiceRequestRoutes(authService, serviceRequestService)
}

private class InstantAdapter : JsonSerializer<Instant>, JsonDeserializer<Instant> {
    override fun serialize(source: Instant, typeOfSource: Type, context: JsonSerializationContext): JsonElement =
        JsonPrimitive(source.toString())

    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): Instant =
        Instant.parse(json.asString)
}