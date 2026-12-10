package service

import model.CreateCustomerRequest
import model.CreateMotorcycleRequest
import model.CreateServiceRequest
import model.ItemType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import repository.SqliteCustomerRepository
import repository.SqliteMotorcycleRepository
import repository.SqliteServiceRequestRepository
import repository.SqliteStockRepository
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ServiceRequestServiceTest {
    @TempDir
    lateinit var tempDir: Path

    private fun createServices(databaseName: String): Triple<ServiceRequestService, CustomerService, MotorcycleService> {
        val databasePath = tempDir.resolve(databaseName).toString()
        val customerRepository = SqliteCustomerRepository(databasePath)
        val motorcycleRepository = SqliteMotorcycleRepository(databasePath)
        val stockRepository = SqliteStockRepository(databasePath)
        val requestRepository = SqliteServiceRequestRepository(databasePath)
        return Triple(
            ServiceRequestService(requestRepository, customerRepository, motorcycleRepository, stockRepository),
            CustomerService(customerRepository),
            MotorcycleService(motorcycleRepository, customerRepository)
        )
    }

    @Test
    fun `peca pode ser solicitada sem motocicleta`() {
        val (requestService, customerService, _) = createServices("part-request.db")
        val customer = customerService.create(CreateCustomerRequest("João Silva", null, "62999990001"))

        val request = requestService.create(CreateServiceRequest(customer.id, 1L, null))

        assertEquals(ItemType.PECA, request.itemType)
        assertNull(request.motorcycleId)
    }

    @Test
    fun `servico exige motocicleta vinculada ao cliente`() {
        val (requestService, customerService, motorcycleService) = createServices("service-request.db")
        val customer = customerService.create(CreateCustomerRequest("Maria Souza", null, "62977770003"))
        val motorcycle = motorcycleService.create(customer.id, CreateMotorcycleRequest("ABC1D23", "Honda", "CG 160", 2024))

        val request = requestService.create(CreateServiceRequest(customer.id, 4L, motorcycle.id))

        assertEquals(ItemType.SERVICO, request.itemType)
        assertEquals(motorcycle.id, request.motorcycleId)

        val exception = assertFailsWith<InvalidServiceRequestException> {
            requestService.create(CreateServiceRequest(customer.id, 4L, null))
        }
        assertEquals("INVALID_SERVICE_REQUEST", exception.code)
    }

    @Test
    fun `rejeita motocicleta de outro cliente`() {
        val (requestService, customerService, motorcycleService) = createServices("wrong-owner-request.db")
        val first = customerService.create(CreateCustomerRequest("Ana Lima", null, "62966660004"))
        val second = customerService.create(CreateCustomerRequest("Carlos Lima", null, "62955550005"))
        val motorcycle = motorcycleService.create(first.id, CreateMotorcycleRequest("XYZ9K99", "Yamaha", "Fazer 150", 2023))

        assertFailsWith<InvalidServiceRequestException> {
            requestService.create(CreateServiceRequest(second.id, 4L, motorcycle.id))
        }
    }
}
