package routes

import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.options
import io.ktor.client.request.header

import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.gson.gson
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.testing.testApplication
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import java.lang.reflect.Type
import java.time.Instant
import org.junit.jupiter.api.Test
import repository.InMemoryStockRepository
import service.StockService
import kotlin.test.assertContains
import kotlin.test.assertEquals

class StockRoutesTest {
    private fun Application.configureTestModule() {
        install(CORS) {
            allowHeader(HttpHeaders.ContentType)
            allowMethod(HttpMethod.Get)
            allowMethod(HttpMethod.Post)
            allowOrigins { origin ->
                origin.startsWith("http://localhost") || origin.startsWith("https://localhost") ||
                    origin.startsWith("http://127.0.0.1") || origin.startsWith("https://127.0.0.1")
            }
        }
        install(ContentNegotiation) {
            gson {
                registerTypeAdapter(Instant::class.java, InstantAdapter())
            }
        }
        configureErrorHandling()
        configureStockRoutes(StockService(InMemoryStockRepository()))
    }

    @Test
    fun `health retorna UP`() = testApplication {
        application { configureTestModule() }
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertContains(response.bodyAsText(), "UP")
    }

    @Test
    fun `lista as tres oficinas`() = testApplication {
        application { configureTestModule() }
        val response = client.get("/workshops")
        assertEquals(HttpStatusCode.OK, response.status)
        assertContains(response.bodyAsText(), "OFICINA CENTRAL")
        assertContains(response.bodyAsText(), "OFICINA NORTE")
        assertContains(response.bodyAsText(), "OFICINA SUL")
    }

    @Test
    fun `consulta saldo nas tres oficinas`() = testApplication {
        application { configureTestModule() }
        val response = client.get("/stock/1?currentWorkshopId=2")
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertContains(body, "\"quantity\":12")
        assertContains(body, "\"quantity\":7")
        assertContains(body, "\"quantity\":9")
        assertContains(body, "\"currentWorkshopId\":2")
    }

    @Test
    fun `registra entrada e consulta movimentacao`() = testApplication {
        application { configureTestModule() }
        val movementResponse = client.post("/stock-movements") {
            contentType(ContentType.Application.Json)
            setBody("""{"workshopId":1,"catalogItemId":1,"movementType":"IN","quantity":5}""")
        }
        assertEquals(HttpStatusCode.Created, movementResponse.status)
        assertContains(movementResponse.bodyAsText(), "\"previousBalance\":12")
        assertContains(movementResponse.bodyAsText(), "\"resultingBalance\":17")

        val movements = client.get("/stock-movements?workshopId=1&catalogItemId=1")
        assertEquals(HttpStatusCode.OK, movements.status)
        assertContains(movements.bodyAsText(), "resultingBalance")
    }

    @Test
    fun `retorna 404 para oficina inexistente`() = testApplication {
        application { configureTestModule() }
        val response = client.get("/workshops/999")
        assertEquals(HttpStatusCode.NotFound, response.status)
        assertContains(response.bodyAsText(), "WORKSHOP_NOT_FOUND")
    }

    @Test
    fun `retorna 422 para saldo insuficiente`() = testApplication {
        application { configureTestModule() }
        val response = client.post("/stock-movements") {
            contentType(ContentType.Application.Json)
            setBody("""{"workshopId":1,"catalogItemId":1,"movementType":"OUT","quantity":13}""")
        }
        assertEquals(HttpStatusCode.UnprocessableEntity, response.status)
        assertContains(response.bodyAsText(), "INSUFFICIENT_STOCK")
    }

    @Test
    fun `retorna 422 para movimentacao em SERVICO`() = testApplication {
        application { configureTestModule() }
        val response = client.post("/stock-movements") {
            contentType(ContentType.Application.Json)
            setBody("""{"workshopId":1,"catalogItemId":4,"movementType":"IN","quantity":1}""")
        }
        assertEquals(HttpStatusCode.UnprocessableEntity, response.status)
        assertContains(response.bodyAsText(), "SERVICE_STOCK_NOT_ALLOWED")
    }

    @Test
    fun `retorna 400 para parametro invalido`() = testApplication {
        application { configureTestModule() }
        val response = client.get("/workshops/abc")
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertContains(response.bodyAsText(), "INVALID_REQUEST")
    }

    @Test
    fun `permite preflight CORS do app local`() = testApplication {
        application { configureTestModule() }
        val response = client.options("/stock-movements") {
            header(HttpHeaders.Origin, "http://localhost")
            header(HttpHeaders.AccessControlRequestMethod, "POST")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("http://localhost", response.headers[HttpHeaders.AccessControlAllowOrigin])
    }

    @Test
    fun `retorna 400 para JSON incompleto`() = testApplication {
        application { configureTestModule() }
        val response = client.post("/stock-movements") {
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertContains(response.bodyAsText(), "INVALID_REQUEST")
    }
}

private class InstantAdapter : JsonSerializer<Instant>, JsonDeserializer<Instant> {
    override fun serialize(source: Instant, typeOfSource: Type, context: JsonSerializationContext): JsonElement =
        JsonPrimitive(source.toString())

    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): Instant =
        Instant.parse(json.asString)
}
