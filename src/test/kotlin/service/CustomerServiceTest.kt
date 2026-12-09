package service

import model.CreateCustomerRequest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import repository.SqliteCustomerRepository
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CustomerServiceTest {
    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `cadastra cliente com dois contatos`() {
        val repository = SqliteCustomerRepository(tempDir.resolve("customer.db").toString())
        val service = CustomerService(repository)

        val customer = service.create(
            CreateCustomerRequest(
                name = "João Silva",
                email = "joao.silva@example.com",
                contact1 = "62999990001",
                contact2 = "62988880002"
            )
        )

        assertEquals("João Silva", customer.name)
        assertEquals("joao.silva@example.com", customer.email)
        assertEquals("62999990001", customer.contact1)
        assertEquals("62988880002", customer.contact2)
    }

    @Test
    fun `cadastra cliente com contato secundario opcional`() {
        val repository = SqliteCustomerRepository(tempDir.resolve("customer2.db").toString())
        val service = CustomerService(repository)

        val customer = service.create(CreateCustomerRequest("Maria Souza", "maria@example.com", "62977770003"))

        assertEquals(null, customer.contact2)
    }

    @Test
    fun `busca cliente por nome ou contato`() {
        val repository = SqliteCustomerRepository(tempDir.resolve("search.db").toString())
        val service = CustomerService(repository)
        service.create(CreateCustomerRequest("João Silva", "joao@example.com", "62999990001", "62988880002"))
        service.create(CreateCustomerRequest("Maria Souza", "maria@example.com", "62977770003", null))

        assertEquals(1, service.list("joão").size)
        assertEquals(1, service.list("7777").size)
    }

    @Test
    fun `cliente inexistente gera erro`() {
        val repository = SqliteCustomerRepository(tempDir.resolve("missing.db").toString())
        val service = CustomerService(repository)

        val exception = assertFailsWith<CustomerNotFoundException> {
            service.getById(999)
        }

        assertEquals("CUSTOMER_NOT_FOUND", exception.code)
    }

    @Test
    fun `nome vazio gera erro padronizado`() {
        val repository = SqliteCustomerRepository(tempDir.resolve("invalid.db").toString())
        val service = CustomerService(repository)

        val exception = assertFailsWith<InvalidCustomerException> {
            service.create(CreateCustomerRequest("", "joao@example.com", "62999990001"))
        }

        assertEquals("INVALID_CUSTOMER", exception.code)
    }

    @Test
    fun `email invalido gera erro padronizado`() {
        val repository = SqliteCustomerRepository(tempDir.resolve("email.db").toString())
        val service = CustomerService(repository)

        val exception = assertFailsWith<InvalidCustomerException> {
            service.create(CreateCustomerRequest("João Silva", "email-invalido", "62999990001"))
        }

        assertEquals("INVALID_CUSTOMER", exception.code)
    }

    @Test
    fun `dados persistidos apos reinicializar repositorio`() {
        val databasePath = tempDir.resolve("persist.db").toString()
        val firstRepository = SqliteCustomerRepository(databasePath)
        val firstService = CustomerService(firstRepository)
        val customer = firstService.create(CreateCustomerRequest("Ana Lima", "ana@example.com", "62966660004"))

        val restartedService = CustomerService(SqliteCustomerRepository(databasePath))

        assertEquals(customer, restartedService.getById(customer.id))
    }
}
