package com.example.appnombre_grupo1

import com.example.appnombre_grupo1.data.model.DatosGeneralesForm
import com.example.appnombre_grupo1.data.model.validation.DatosGeneralesValidator
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class DatosGeneralesValidatorTest {

    private val validator = DatosGeneralesValidator()

    private val formCompleto = DatosGeneralesForm(
        cliente = "Jumbo",
        instalacion = "Jumbo La Florida",
        tecnico = "user",
        tipoEquipo = "Transformador",
        codigoEquipo = "T-01",
    )

    @Test
    fun `formulario vacio marca todos los campos obligatorios`() {
        val errores = validator.validate(DatosGeneralesForm()).errores

        errores.cliente shouldBe "Este campo es obligatorio"
        errores.instalacion shouldBe "Este campo es obligatorio"
        errores.tecnico shouldBe "Este campo es obligatorio"
        errores.tipoEquipo shouldBe "Este campo es obligatorio"
        errores.codigoEquipo shouldBe "Este campo es obligatorio"
        errores.isValid shouldBe false
    }

    @Test
    fun `formulario completo no tiene errores`() {
        val errores = validator.validate(formCompleto).errores

        errores.cliente.shouldBeNull()
        errores.instalacion.shouldBeNull()
        errores.tecnico.shouldBeNull()
        errores.tipoEquipo.shouldBeNull()
        errores.codigoEquipo.shouldBeNull()
        errores.isValid shouldBe true
    }

    @Test
    fun `un campo con solo espacios cuenta como vacio`() {
        val errores = validator.validate(formCompleto.copy(codigoEquipo = "   ")).errores

        errores.codigoEquipo shouldBe "Este campo es obligatorio"
        errores.isValid shouldBe false
    }

    @Test
    fun `temperatura y humedad vacias no generan error`() {
        val form = formCompleto.copy(temperaturaAmbiente = "", humedadRelativa = "")

        validator.validate(form).errores.isValid shouldBe true
    }

    @Test
    fun `validar no modifica los datos ingresados`() {
        val resultado = validator.validate(formCompleto)

        resultado.copy(errores = formCompleto.errores) shouldBe formCompleto
    }
}
