package com.example.appnombre_grupo1.viewmodels

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.appnombre_grupo1.di.container
import com.example.appnombre_grupo1.data.model.Cliente
import com.example.appnombre_grupo1.data.model.DatosGeneralesForm
import com.example.appnombre_grupo1.data.model.MantenimientoState
import com.example.appnombre_grupo1.data.model.PruebasElectricasState
import com.example.appnombre_grupo1.data.model.RegistroGuardado
import com.example.appnombre_grupo1.data.model.TipoRegistro
import com.example.appnombre_grupo1.data.model.Usuario
import com.example.appnombre_grupo1.data.model.validation.DatosGeneralesValidator
import com.example.appnombre_grupo1.ui.utils.Ubicacion
import com.example.appnombre_grupo1.ui.utils.UbicacionUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import android.util.Log

// Resultado de tocar "Guardar", para que la navegación sepa a dónde ir y qué mensaje mostrar
enum class ResultadoGuardado { NUEVO, EDITADO, SIN_CAMBIOS }

// Maneja el formulario de un registro. Se usa una instancia para crear registros nuevos y
// otra distinta (key = "edicion") para editar registros guardados, así no se mezclan.
class FormularioViewModel(application: Application) : AndroidViewModel(application) {

    private val registroRepository = container.registroRepository
    private val fotoRepository = container.fotoRepository
    private val validator = DatosGeneralesValidator()

    // Opciones definidas por el administrador
    val clientes: StateFlow<List<Cliente>> =
        container.clienteRepository.clientes.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            emptyList()
        )

    // Técnico que está llenando el registro actual
    private var tecnico: Usuario? = null

    // Modo edición: registro guardado que se está editando (null = registro nuevo) y quién lo edita
    private val _registroEnEdicion = MutableStateFlow<RegistroGuardado?>(null)
    val registroEnEdicion: StateFlow<RegistroGuardado?> = _registroEnEdicion.asStateFlow()
    private var editor: Usuario? = null

    // Estado de cada formulario (sobrevive a la rotación de pantalla)
    private val _datosGenerales = MutableStateFlow(DatosGeneralesForm())
    val datosGenerales: StateFlow<DatosGeneralesForm> = _datosGenerales.asStateFlow()

    // Los errores solo se muestran después del primer intento de continuar
    private val _mostrarErrores = MutableStateFlow(false)
    val mostrarErrores: StateFlow<Boolean> = _mostrarErrores.asStateFlow()

    private val _mantenimientoState = MutableStateFlow(MantenimientoState())
    val mantenimientoState: StateFlow<MantenimientoState> = _mantenimientoState.asStateFlow()

    private val _pruebasElectricasState = MutableStateFlow(PruebasElectricasState())
    val pruebasElectricasState: StateFlow<PruebasElectricasState> =
        _pruebasElectricasState.asStateFlow()

    // true mientras se está guardando un registro (muestra el círculo de carga)
    private val _guardando = MutableStateFlow(false)
    val guardando: StateFlow<Boolean> = _guardando.asStateFlow()

    // Evento que se emite una vez cuando el registro terminó de guardarse
    private val _registroGuardado = MutableSharedFlow<ResultadoGuardado>()
    val registroGuardado: SharedFlow<ResultadoGuardado> = _registroGuardado.asSharedFlow()

    // Último registro de cada protocolo hecho al mismo equipo, para compararlo con el actual
    val mantenimientoAnterior: StateFlow<RegistroGuardado?> =
        registroAnterior(TipoRegistro.MANTENIMIENTO)
    val pruebaAnterior: StateFlow<RegistroGuardado?> =
        registroAnterior(TipoRegistro.PRUEBAS_ELECTRICAS)

    // true mientras se copia una foto elegida de la galería
    private val _procesandoFoto = MutableStateFlow(false)
    val procesandoFoto: StateFlow<Boolean> = _procesandoFoto.asStateFlow()

    // Archivo que se entregó a la cámara y que aún no tiene foto confirmada
    private var fotoPendiente: File? = null

    fun actualizarDatosGenerales(nuevosDatos: DatosGeneralesForm) {
        val validados = validator.validate(nuevosDatos)
        _datosGenerales.value = validados
        _mantenimientoState.update { it.copy(datosGenerales = validados) }
        _pruebasElectricasState.update { it.copy(datosGenerales = validados) }
    }

    // Al cambiar de cliente se limpian la instalación y el equipo, que dependen de él
    fun seleccionarCliente(idCliente: String) {
        val actual = _datosGenerales.value
        if (actual.cliente == idCliente) return
        actualizarDatosGenerales(
            actual.copy(
                cliente = idCliente,
                instalacion = "",
                tipoEquipo = ""
            )
        )
        calcularDistanciaAInstalacion()
    }

    fun seleccionarInstalacion(idInstalacion: String) {
        val actual = _datosGenerales.value
        if (actual.instalacion == idInstalacion) return
        actualizarDatosGenerales(actual.copy(instalacion = idInstalacion, tipoEquipo = ""))
        calcularDistanciaAInstalacion()
    }


    // --- Verificación GPS y Selección Automática ---
    private val _ubicacionTecnico = MutableStateFlow<Ubicacion?>(null)
    val ubicacionTecnico: StateFlow<Ubicacion?> = _ubicacionTecnico.asStateFlow()

    private val _distanciaMetros = MutableStateFlow<Float?>(null)
    val distanciaMetros: StateFlow<Float?> = _distanciaMetros.asStateFlow()

    private val _buscandoUbicacion = MutableStateFlow(false)
    val buscandoUbicacion: StateFlow<Boolean> = _buscandoUbicacion.asStateFlow()

    private val _errorGps = MutableStateFlow<String?>(null)
    val errorGps: StateFlow<String?> = _errorGps.asStateFlow()

    // La ubicación se pide con el contexto de la aplicación (no el de la pantalla) para no retenerla en memoria
    fun actualizarUbicacionGps() {
        _buscandoUbicacion.value = true
        _errorGps.value = null
        UbicacionUtils.obtenerUbicacionActual(getApplication<Application>()) { ubicacion, error ->
            _buscandoUbicacion.value = false
            if (ubicacion != null) {
                _ubicacionTecnico.value = ubicacion
                calcularDistanciaAInstalacion()
            } else {
                _errorGps.value = error
            }
        }
    }

    fun detectarInstalacionAutomatica() {
        _buscandoUbicacion.value = true
        _errorGps.value = null
        UbicacionUtils.obtenerUbicacionActual(getApplication<Application>()) { ubicacion, error ->
            _buscandoUbicacion.value = false
            if (ubicacion != null) {
                _ubicacionTecnico.value = ubicacion
                var menorDistancia = Float.MAX_VALUE
                var clienteElegido: Cliente? = null
                var instalacionElegida: String? = null

                clientes.value.forEach { cliente ->
                    cliente.instalaciones.forEach { inst ->
                        if (inst.latitud != null && inst.longitud != null) {
                            val dist = UbicacionUtils.calcularDistanciaMetros(
                                ubicacion.latitud, ubicacion.longitud,
                                inst.latitud, inst.longitud
                            )
                            if (dist < menorDistancia) {
                                menorDistancia = dist
                                clienteElegido = cliente
                                instalacionElegida = inst.id
                            }
                        }
                    }
                }

                if (clienteElegido != null && instalacionElegida != null && menorDistancia <= UbicacionUtils.RANGO_MAXIMO_METROS) {
                    val actual = _datosGenerales.value
                    actualizarDatosGenerales(
                        actual.copy(
                            cliente = clienteElegido.id,
                            instalacion = instalacionElegida,
                            tipoEquipo = ""
                        )
                    )
                    _distanciaMetros.value = menorDistancia
                } else if (clienteElegido != null) {
                    _errorGps.value =
                        "La instalación más cercana es '$instalacionElegida' a %.0f metros (máx 100m).".format(
                            menorDistancia
                        )
                } else {
                    _errorGps.value = "No hay instalaciones georreferenciadas registradas."
                }
            } else {
                _errorGps.value = error
            }
        }
    }

    fun calcularDistanciaAInstalacion() {
        val ubicacion = _ubicacionTecnico.value ?: run {
            _distanciaMetros.value = null
            return
        }
        val datos = _datosGenerales.value
        val clienteObj = clientes.value.firstOrNull { it.id == datos.cliente }
        val instObj = clienteObj?.instalaciones?.firstOrNull { it.id == datos.instalacion }

        if (instObj?.latitud != null && instObj.longitud != null) {
            _distanciaMetros.value = UbicacionUtils.calcularDistanciaMetros(
                ubicacion.latitud, ubicacion.longitud,
                instObj.latitud, instObj.longitud
            )
        } else {
            _distanciaMetros.value = null
        }
    }

    fun validarRangoGps(): Boolean {
        val datos = _datosGenerales.value
        val clienteObj = clientes.value.firstOrNull { it.id == datos.cliente }
        val instObj = clienteObj?.instalaciones?.firstOrNull { it.id == datos.instalacion }


        if (instObj?.latitud != null && instObj.longitud != null) {
            val dist = _distanciaMetros.value
            if (dist == null || dist > UbicacionUtils.RANGO_MAXIMO_METROS) {
                _errorGps.value = if (dist != null) {
                    "Está a %.0f metros de la instalación. Debe estar a menos de 100m para realizar pruebas.".format(
                        dist
                    )
                } else {
                    "Obtenga su ubicación GPS para verificar la cercanía a la instalación."
                }
                return false
            }
        }
        return true
    }

    // Activa la visualización de errores y devuelve true si se puede continuar
    fun validarDatosGenerales(): Boolean {
        _mostrarErrores.value = true
        actualizarDatosGenerales(_datosGenerales.value)
        return _datosGenerales.value.errores.isValid
    }

    fun actualizarMantenimiento(nuevoEstado: MantenimientoState) {
        _mantenimientoState.value = nuevoEstado
    }

    fun actualizarPruebas(nuevoEstado: PruebasElectricasState) {
        _pruebasElectricasState.value = nuevoEstado
    }

    fun guardarMantenimiento() {
        val original = _registroEnEdicion.value
        if (original == null) {
            val tecnicoActual = tecnico ?: return
            val ubicacionActual = _ubicacionTecnico.value
            guardar {
                registroRepository.guardarMantenimiento(
                    _mantenimientoState.value,
                    tecnicoActual,
                    ubicacionActual,
                )
                ResultadoGuardado.NUEVO
            }
        } else {
            val editorActual = editor ?: return
            guardar {
                val nuevo = _mantenimientoState.value
                val huboCambios =
                    registroRepository.actualizarMantenimiento(original, nuevo, editorActual)
                // Si se reemplazó la foto, la anterior ya no la usa ningún registro
                original.mantenimiento?.fotoPath
                    ?.takeIf { huboCambios && it != nuevo.fotoPath }
                    ?.let { eliminarFotoSiNoSeUsa(it) }
                terminarEdicion(huboCambios)
            }
        }
    }

    fun guardarPruebas() {
        val original = _registroEnEdicion.value
        if (original == null) {
            val tecnicoActual = tecnico ?: return
            val ubicacionActual = _ubicacionTecnico.value
            guardar {
                registroRepository.guardarPruebas(
                    _pruebasElectricasState.value,
                    tecnicoActual,
                    ubicacionActual,
                )
                ResultadoGuardado.NUEVO
            }


        } else {
            val editorActual = editor ?: return
            guardar {
                val huboCambios = registroRepository.actualizarPruebas(
                    original,
                    _pruebasElectricasState.value,
                    editorActual
                )
                terminarEdicion(huboCambios)
            }
        }
    }

    // El modo edición se mantiene hasta salir de la pantalla, así el título no cambia mientras se navega
    private fun terminarEdicion(huboCambios: Boolean): ResultadoGuardado =
        if (huboCambios) ResultadoGuardado.EDITADO else ResultadoGuardado.SIN_CAMBIOS

    // Guarda en una corrutina mostrando la carga y avisa a la vista cuando termina
    private fun guardar(accion: suspend () -> ResultadoGuardado) {
        if (_guardando.value) return

        viewModelScope.launch {
            _guardando.value = true
            try {
                delay(TIEMPO_GUARDADO_MS)
                val resultado = accion()
                _registroGuardado.emit(resultado)
            } catch (e: Exception) {
                // Manejar error aquí (ej. loguear y/o exponer mensaje de error)
            } finally {
                _guardando.value = false
            }
        }
    }

    // Carga un registro guardado en el formulario para corregirlo.
    // El técnico original y la fecha de creación no cambian; "usuario" queda como editor.
    fun iniciarEdicion(registro: RegistroGuardado, usuario: Usuario) {
        // Si quedó una foto de una edición anterior que no se guardó, se borra
        _mantenimientoState.value.fotoPath?.let { eliminarFotoSiNoSeUsa(it) }
        _registroEnEdicion.value = registro
        editor = usuario
        tecnico = null

        val tecnicoCreador = registro.tecnicoUsername.ifBlank {
            registro.datosGenerales.tecnico
        }
        val datosConTecnico = registro.datosGenerales.copy(tecnico = tecnicoCreador)
        val datos = validator.validate(datosConTecnico)

        _datosGenerales.value = datos
        _mostrarErrores.value = false
        _mantenimientoState.value = registro.mantenimiento?.copy(datosGenerales = datos)
            ?: MantenimientoState(datosGenerales = datos)
        _pruebasElectricasState.value = registro.pruebas?.copy(datosGenerales = datos)
            ?: PruebasElectricasState(datosGenerales = datos)
    }


    // Crea el archivo donde la cámara guardará la foto y devuelve su Uri
    fun prepararFotoCamara(): Uri {
        val archivo = fotoRepository.nuevoArchivo()
        fotoPendiente = archivo
        return fotoRepository.uriParaCamara(archivo)
    }

    fun resultadoCamara(fotoTomada: Boolean) {
        val archivo = fotoPendiente ?: return
        fotoPendiente = null
        if (fotoTomada && archivo.length() > 0) {
            asignarFoto(archivo.absolutePath)
        } else {
            archivo.delete()
        }
    }

    fun fotoDeGaleria(uri: Uri) {
        viewModelScope.launch {
            _procesandoFoto.value = true
            fotoRepository.copiarDesdeGaleria(uri)?.let { asignarFoto(it) }
            _procesandoFoto.value = false
        }
    }

    fun quitarFoto() {
        asignarFoto(null)
    }

    // Reemplaza la foto del mantenimiento. El archivo anterior se borra solo si ningún
    // registro guardado lo usa (al editar, la foto original se conserva hasta guardar).
    private fun asignarFoto(path: String?) {
        val anterior = _mantenimientoState.value.fotoPath
        _mantenimientoState.update { it.copy(fotoPath = path) }
        if (anterior != null && anterior != path) eliminarFotoSiNoSeUsa(anterior)
    }

    private fun eliminarFotoSiNoSeUsa(path: String) {
        viewModelScope.launch {
            if (!registroRepository.fotoEnUso(path)) fotoRepository.eliminar(path)
        }
    }

    private fun registroAnterior(tipo: TipoRegistro): StateFlow<RegistroGuardado?> =
        combine(registroRepository.registros, _datosGenerales, clientes) { registros, datos, _ ->
            registros.firstOrNull { it.tipo == tipo && esMismoEquipo(it.datosGenerales, datos) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)


    private fun esMismoEquipo(a: DatosGeneralesForm, b: DatosGeneralesForm): Boolean {
        if (b.codigoEquipo.isBlank()) return false

        val mismoCodigo = a.codigoEquipo.trim().equals(b.codigoEquipo.trim(), ignoreCase = true)
        if (!mismoCodigo) return false

        val clienteA = resolverNombreCliente(a.cliente)
        val clienteB = resolverNombreCliente(b.cliente)

        val instA = resolverNombreInstalacion(a.instalacion)
        val instB = resolverNombreInstalacion(b.instalacion)

        return clienteA.equals(clienteB, ignoreCase = true) &&
                instA.equals(instB, ignoreCase = true)
    }

    private fun resolverNombreCliente(valor: String): String {
        val limpio = valor.trim()
        return clientes.value.firstOrNull {
            it.id.equals(
                limpio,
                ignoreCase = true
            )
        }?.nombre?.trim()
            ?: limpio
    }

    private fun resolverNombreInstalacion(valor: String): String {
        val limpio = valor.trim()
        return clientes.value
            .flatMap { it.instalaciones }
            .firstOrNull { it.id.equals(limpio, ignoreCase = true) }
            ?.nombre?.trim()
            ?: limpio
    }

    // Comienza un registro nuevo con el técnico que tiene la sesión iniciada
    fun reiniciarRegistro(usuario: Usuario) {
        // Borra la foto del registro anterior si nunca llegó a guardarse
        _mantenimientoState.value.fotoPath?.let { eliminarFotoSiNoSeUsa(it) }
        _registroEnEdicion.value = null
        editor = null
        tecnico = usuario
        // La verificación GPS se hace de nuevo en cada registro: no se reutiliza la ubicación
        // de un registro anterior (podría ser de otro lugar u otra hora)
        _ubicacionTecnico.value = null
        _distanciaMetros.value = null
        _errorGps.value = null
        _datosGenerales.value = DatosGeneralesForm(tecnico = usuario.nombre)
        _mostrarErrores.value = false
        _mantenimientoState.value = MantenimientoState(datosGenerales = _datosGenerales.value)
        _pruebasElectricasState.value =
            PruebasElectricasState(datosGenerales = _datosGenerales.value)
        viewModelScope.launch {
            registroRepository.refrescarRegistros()
        }
    }

    private companion object {
        const val TIEMPO_GUARDADO_MS = 3_000L
    }
}
