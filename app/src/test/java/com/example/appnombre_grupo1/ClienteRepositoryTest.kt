package com.example.appnombre_grupo1

import com.example.appnombre_grupo1.data.model.Cliente
import com.example.appnombre_grupo1.data.model.database.dao.ClienteDao
import com.example.appnombre_grupo1.data.model.database.entity.ClienteEntity
import com.example.appnombre_grupo1.data.model.repository.ClienteRepository
import com.example.appnombre_grupo1.data.remote.ApiService
import com.example.appnombre_grupo1.data.remote.dto.ClienteDto
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import retrofit2.Response
import java.io.IOException

class ClienteRepositoryTest {

    private val dao = mockk<ClienteDao>(relaxed = true)
    private val api = mockk<ApiService>()
    private val repository = ClienteRepository(dao, api)

    @Test
    fun `guardar deja el cliente en Room aunque el servidor falle`() = runTest {
        coEvery { api.guardarCliente(any()) } throws IOException("Sin conexión")

        repository.guardar(Cliente(id = "c1", nombre = "Jumbo"))

        coVerify(exactly = 1) { dao.guardarConInstalaciones(ClienteEntity(id = "c1", nombre = "Jumbo"), any()) }
    }

    @Test
    fun `guardar genera un id cuando el cliente es nuevo`() = runTest {
        coEvery { api.guardarCliente(any()) } throws IOException("Sin conexión")
        val guardados = mutableListOf<ClienteEntity>()
        coEvery { dao.guardarConInstalaciones(capture(guardados), any()) } returns Unit

        repository.guardar(Cliente(id = "", nombre = "Lider"))

        guardados shouldHaveSize 1
        guardados[0].id.shouldNotBeBlank()
        guardados[0].nombre shouldBe "Lider"
    }

    @Test
    fun `guardar actualiza Room con la respuesta del servidor`() = runTest {
        val respuesta = mockk<Response<ClienteDto>> {
            every { isSuccessful } returns true
            every { body() } returns ClienteDto(id = "c1", nombre = "Jumbo Servidor")
        }
        coEvery { api.guardarCliente(any()) } returns respuesta
        val guardados = mutableListOf<ClienteEntity>()
        coEvery { dao.guardarConInstalaciones(capture(guardados), any()) } returns Unit

        repository.guardar(Cliente(id = "c1", nombre = "Jumbo"))

        guardados shouldHaveSize 2
        guardados[1].nombre shouldBe "Jumbo Servidor"
    }

    @Test
    fun `refrescarClientes devuelve error si el servidor responde 500`() = runTest {
        val respuesta = mockk<Response<List<ClienteDto>>> {
            every { isSuccessful } returns false
            every { code() } returns 500
        }
        coEvery { api.getClientes() } returns respuesta

        val resultado = repository.refrescarClientes()

        resultado.isFailure shouldBe true
        coVerify(exactly = 0) { dao.guardarConInstalaciones(any(), any()) }
    }

    @Test
    fun `refrescarClientes guarda en Room cada cliente recibido`() = runTest {
        val respuesta = mockk<Response<List<ClienteDto>>> {
            every { isSuccessful } returns true
            every { body() } returns listOf(
                ClienteDto(id = "c1", nombre = "Jumbo"),
                ClienteDto(id = "c2", nombre = "Lider"),
            )
        }
        coEvery { api.getClientes() } returns respuesta

        val resultado = repository.refrescarClientes()

        resultado.isSuccess shouldBe true
        coVerify(exactly = 2) { dao.guardarConInstalaciones(any(), any()) }
    }

    @Test
    fun `refrescarClientes devuelve error si no hay conexion`() = runTest {
        coEvery { api.getClientes() } throws IOException("Sin conexión")

        repository.refrescarClientes().isFailure shouldBe true
    }

    @Test
    fun `eliminar borra en Room y avisa al servidor`() = runTest {
        coEvery { api.eliminarCliente("c1") } returns mockk(relaxed = true)

        repository.eliminar("c1")

        coVerify(exactly = 1) { dao.eliminarCliente("c1") }
        coVerify(exactly = 1) { api.eliminarCliente("c1") }
    }

    @Test
    fun `eliminar con id vacio no hace nada`() = runTest {
        repository.eliminar("")

        coVerify(exactly = 0) { dao.eliminarCliente(any()) }
        coVerify(exactly = 0) { api.eliminarCliente(any()) }
    }
}
