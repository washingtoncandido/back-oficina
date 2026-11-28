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
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import repository.InMemoryStockRepository
import routes.configureErrorHandling
import routes.configureStockRoutes
import service.StockService
import java.lang.reflect.Type
import java.time.Instant

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull()?.takeIf { it > 0 } ?: 8080
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    install(ContentNegotiation) {
        gson {
            registerTypeAdapter(Instant::class.java, InstantAdapter())
            setPrettyPrinting()
        }
    }
    configureErrorHandling()

    val repository = InMemoryStockRepository()
    val service = StockService(repository)
    configureStockRoutes(service)
}

private class InstantAdapter : JsonSerializer<Instant>, JsonDeserializer<Instant> {
    override fun serialize(source: Instant, typeOfSource: Type, context: JsonSerializationContext): JsonElement =
        JsonPrimitive(source.toString())

    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): Instant =
        Instant.parse(json.asString)
}