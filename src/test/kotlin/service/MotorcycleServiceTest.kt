package service

import model.CreateCustomerRequest
import model.CreateMotorcycleRequest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import repository.SqliteCustomerRepository
import repository.SqliteMotorcycleRepository
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MotorcycleServiceTest {
    @TempDir
    lateinit var tempDir: Path

    private fun createServices(databaseName: String): Pair<MotorcycleService, CustomerService> {
        val databasePath = tempDir.resolve(databaseName).toString()
        val customerRepository = SqliteCustomerRepository(databasePath)
        val motorcycleRepository = SqliteMotorcycleRepository(databasePath)
        return Pair(MotorcycleService(motorcycleRepository, customerRepository), CustomerService(customerRepository))
    }

    @Test
    fun `cadastra moto vinculada ao cliente`() {
        val (motorcycleService, customerService) = createServices("motorcycle.db")
        val customer = customerService.create(CreateCustomerRequest("João Silva", null, "62999990001"))

        val motorcycle = motorcycleService.create(
            customer.id,
            CreateMotorcycleRequest("abc1d23", "Yamaha", "Fazer 150", 2024)
        )

        assertEquals("ABC1D23", motorcycle.plate)
        assertEquals("Yamaha", motorcycle.brand)
        assertEquals("Fazer 150", motorcycle.model)
        assertEquals(2024, motorcycle.year)
    }

    @Test
    fun `lista motos do cliente e rejeita cliente inexistente`() {
        val (motorcycleService, customerService) = createServices("motorcycle-list.db")
        val customer = customerService.create(CreateCustomerRequest("Maria Souza", null, "62977770003"))
        motorcycleService.create(customer.id, CreateMotorcycleRequest("XYZ9K99", "Honda", "Bros 160", 2023))

        assertEquals(1, motorcycleService.listByCustomer(customer.id).size)
        assertFailsWith<CustomerNotFoundException> {
            motorcycleService.listByCustomer(999)
        }
    }

    @Test
    fun `dados invalidos geram erro padronizado`() {
        val (motorcycleService, customerService) = createServices("motorcycle-invalid.db")
        val customer = customerService.create(CreateCustomerRequest("Ana Lima", null, "62966660004"))

        val exception = assertFailsWith<InvalidMotorcycleException> {
            motorcycleService.create(customer.id, CreateMotorcycleRequest("", "Honda", "CG 160", 2022))
        }
        assertEquals("INVALID_MOTORCYCLE", exception.code)
    }
}
