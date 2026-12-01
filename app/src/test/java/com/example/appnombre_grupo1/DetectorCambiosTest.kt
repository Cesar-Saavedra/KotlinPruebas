package com.example.appnombre_grupo1

import com.example.appnombre_grupo1.data.model.DetectorCambios
import com.example.appnombre_grupo1.data.model.EstadoComponente
import com.example.appnombre_grupo1.data.model.MantenimientoState
import com.example.appnombre_grupo1.data.model.PruebasElectricasState
import com.example.appnombre_grupo1.data.model.VeredictoPrueba
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test

class DetectorCambiosTest {

    private val pruebasAntes = PruebasElectricasState(
        voltajeLineaV = "220",
        veredicto = VeredictoPrueba.APROBADO,
    )

    private val mantenimientoAntes = MantenimientoState(
        estadoCables = EstadoComponente.BUENO,
        observaciones = "Sin novedad",
    )

    @Test
    fun `pruebas detecta cambio de voltaje y veredicto`() {
        val despues = pruebasAntes.copy(
            voltajeLineaV = "380",
            veredicto = VeredictoPrueba.RECHAZADO,
        )

        DetectorCambios.pruebas(pruebasAntes, despues) shouldContainExactly listOf("Voltaje", "Veredicto")
    }

    @Test
    fun `pruebas sin cambios devuelve lista vacia`() {
        DetectorCambios.pruebas(pruebasAntes, pruebasAntes.copy()).shouldBeEmpty()
    }

    @Test
    fun `pruebas detecta cambio en los datos generales`() {
        val despues = pruebasAntes.copy(
            datosGenerales = pruebasAntes.datosGenerales.copy(cliente = "Lider"),
        )

        DetectorCambios.pruebas(pruebasAntes, despues) shouldContainExactly listOf("Cliente")
    }

    @Test
    fun `mantenimiento detecta cambio de estado de cables`() {
        val despues = mantenimientoAntes.copy(estadoCables = EstadoComponente.MALO)

        DetectorCambios.mantenimiento(mantenimientoAntes, despues) shouldContainExactly listOf("Cables")
    }

    @Test
    fun `mantenimiento cuenta estado y descripcion del mismo componente como un solo cambio`() {
        val despues = mantenimientoAntes.copy(
            estadoCables = EstadoComponente.REGULAR,
            descripcionCables = "Aislación dañada",
        )

        DetectorCambios.mantenimiento(mantenimientoAntes, despues) shouldContainExactly listOf("Cables")
    }

    @Test
    fun `mantenimiento detecta observaciones y fotografia`() {
        val despues = mantenimientoAntes.copy(
            observaciones = "Se cambió un contactor",
            fotoPath = "fotos/equipo.jpg",
        )

        DetectorCambios.mantenimiento(mantenimientoAntes, despues) shouldContainExactly
            listOf("Observaciones", "Fotografía")
    }

    @Test
    fun `mantenimiento sin cambios devuelve lista vacia`() {
        DetectorCambios.mantenimiento(mantenimientoAntes, mantenimientoAntes.copy()).shouldBeEmpty()
    }
}
