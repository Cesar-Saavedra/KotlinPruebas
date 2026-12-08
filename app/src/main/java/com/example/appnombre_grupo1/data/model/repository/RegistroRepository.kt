package com.example.appnombre_grupo1.data.model.repository

import com.example.appnombre_grupo1.data.model.DatosGeneralesErrores
import com.example.appnombre_grupo1.data.model.DetectorCambios
import com.example.appnombre_grupo1.data.model.EdicionRegistro
import com.example.appnombre_grupo1.data.model.MantenimientoState
import com.example.appnombre_grupo1.data.model.PruebasElectricasState
import com.example.appnombre_grupo1.data.model.RegistroGuardado
import com.example.appnombre_grupo1.data.model.TipoRegistro
import com.example.appnombre_grupo1.data.model.Usuario
import com.example.appnombre_grupo1.data.model.database.dao.RegistroDao
import com.example.appnombre_grupo1.data.model.database.toEntity
import com.example.appnombre_grupo1.data.model.database.toModel
import com.example.appnombre_grupo1.data.remote.ApiService
import com.example.appnombre_grupo1.data.remote.aRegistroGuardado
import com.example.appnombre_grupo1.data.remote.dto.CrearRegistroTerrenoRequestDto
import com.example.appnombre_grupo1.data.remote.dto.PruebaElectricaDto
import com.example.appnombre_grupo1.data.remote.dto.EdicionRegistroDto
import com.example.appnombre_grupo1.data.model.EstadoComponente
import com.example.appnombre_grupo1.data.remote.dto.DetalleMantenimientoDto
import com.example.appnombre_grupo1.ui.utils.Ubicacion
import com.example.appnombre_grupo1.data.remote.parseFechaToMillis
import com.example.appnombre_grupo1.data.model.DatosGeneralesForm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import retrofit2.Response
import java.util.UUID
import android.util.Log
import kotlinx.coroutines.flow.toList

// Registros de terreno, guardados en las tablas "registros", "mantenimientos",
// "pruebas_electricas" y "ediciones_registro" (Room). El más reciente primero.
class RegistroRepository(
    private val dao: RegistroDao,
    private val apiService: ApiService,
) {

    // Registros activos: los que ven técnicos y administradores
    val registros: Flow<List<RegistroGuardado>> = dao.observarActivos().map { lista -> lista.map { it.toModel() } }

    // Registros archivados: solo los ve el administrador
    val archivados: Flow<List<RegistroGuardado>> = dao.observarArchivados().map { lista -> lista.map { it.toModel() } }

    private val cacheNombresUsuarios = mutableMapOf<String, String>()

    private suspend fun resolverNombreUsuario(username: String?): String {
        val limpio = username?.trim().orEmpty()
        if (limpio.isEmpty()) return ""

        cacheNombresUsuarios[limpio.lowercase()]?.let { return it }

        return try {
            val resp = apiService.getUsuario(limpio)
            if (resp.isSuccessful) {
                val dto = resp.body()
                val nombreResuelto = dto?.nombre?.takeIf { it.isNotBlank() } ?: limpio
                cacheNombresUsuarios[limpio.lowercase()] = nombreResuelto
                nombreResuelto
            } else {
                limpio
            }
        } catch (_: Exception) {
            limpio
        }
    }

    suspend fun refrescarRegistros(): Result<Unit> {
        return try {
            val activosResp = apiService.getRegistros(archived = false)
            val archivadosResp = apiService.getRegistros(archived = true)


            if (!activosResp.isSuccessful || !archivadosResp.isSuccessful) {
                val codigo =
                    if (!activosResp.isSuccessful) activosResp.code() else archivadosResp.code()
                return Result.failure(Exception("Error al sincronizar registros (HTTP $codigo)"))
            }

            val todosRemotos = activosResp.body().orEmpty() + archivadosResp.body().orEmpty()

            val usernameUnicos = todosRemotos
                .flatMap { dto ->
                    listOfNotNull(dto.technicianUsername, dto.adminUsernameArchived) +
                            dto.edits.orEmpty().mapNotNull { it.editorUsername }
                }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }

            val mapaNombres: Map<String, String> = usernameUnicos.associate { user ->
                user.lowercase() to resolverNombreUsuario(user)
            }

            todosRemotos.forEach { dto ->
                val remoto = dto.aRegistroGuardado(mapaNombres)
                val existente = dao.obtenerPorId(remoto.id)?.toModel()

                val historialRemoto = obtenerHistorialRemoto(remoto.id, mapaNombres)
                val edicionesFinales = historialRemoto.ifEmpty {
                    remoto.ediciones.ifEmpty { existente?.ediciones.orEmpty() }
                }

                val obsLocal =
                    existente?.mantenimiento?.observaciones?.trim()?.takeIf { it.isNotBlank() }
                val obsRemoto =
                    remoto.mantenimiento?.observaciones?.trim()?.takeIf { it.isNotBlank() }

                val base = remoto.copy(ediciones = edicionesFinales)
                val finalRegistro =
                    if (base.mantenimiento != null && obsRemoto == null && obsLocal != null) {
                        base.copy(mantenimiento = base.mantenimiento.copy(observaciones = obsLocal))
                    } else {
                        base
                    }
                dao.guardar(finalRegistro.toEntity())

                dao.eliminarEdicionesPorRegistro(finalRegistro.id)
                val entidadesEdicion = finalRegistro.ediciones.map { it.toEntity(finalRegistro.id) }
                if (entidadesEdicion.isNotEmpty()) {
                    dao.insertarEdiciones(entidadesEdicion)
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
        Log.e("SYNC_REGISTROS", "Excepción en refrescarRegistros()", e)
            Result.failure(e)
        }
    }



    suspend fun guardarMantenimiento(registro: MantenimientoState, tecnico: Usuario, ubicacion: Ubicacion? = null) {
        val limpio = sinErrores(registro)
        val nuevo = nuevoRegistro(TipoRegistro.MANTENIMIENTO, tecnico).copy(mantenimiento = limpio)
        enviarCreacionYGuardarLocal(nuevo, tecnico, ubicacion)
    }
    suspend fun guardarPruebas(registro: PruebasElectricasState, tecnico: Usuario, ubicacion: Ubicacion? = null) {
        val limpio = sinErrores(registro)
        val nuevo = nuevoRegistro(TipoRegistro.PRUEBAS_ELECTRICAS, tecnico).copy(pruebas = limpio)
        enviarCreacionYGuardarLocal(nuevo, tecnico, ubicacion)
    }

    // Guarda los cambios de un mantenimiento y anota quién lo editó y qué cambió.
    // Devuelve false si no había ningún cambio (en ese caso no se guarda nada).
    suspend fun actualizarMantenimiento(original: RegistroGuardado, nuevo: MantenimientoState, editor: Usuario): Boolean {
        val anterior = original.mantenimiento ?: return false
        val limpio = sinErrores(nuevo)
        val cambios = DetectorCambios.mantenimiento(anterior, limpio)
        if (cambios.isEmpty()) return false

        val registroActualizado = original.copy(mantenimiento = limpio)
        enviarEdicionYActualizarLocal(
            original = original,
            actualizado = registroActualizado,
            editor = editor,
            cambios = cambios
        )
        return true
    }

    suspend fun actualizarPruebas(original: RegistroGuardado, nuevo: PruebasElectricasState, editor: Usuario): Boolean {
        val anterior = original.pruebas ?: return false
        val limpio = sinErrores(nuevo)
        val cambios = DetectorCambios.pruebas(anterior, limpio)
        if (cambios.isEmpty()) return false

        val registroActualizado = original.copy(pruebas = limpio)
        enviarEdicionYActualizarLocal(
            original = original,
            actualizado = registroActualizado,
            editor = editor,
            cambios = cambios
        )
        return true
    }

    // "Eliminar" un registro: queda archivado y solo los administradores lo pueden ver
    suspend fun archivar(registroId: String, administrador: Usuario) {
        dao.archivar(registroId, administrador.username, administrador.nombre, System.currentTimeMillis())
        try {
            apiService.archivarRegistro(registroId, administrador.username)
        } catch (_: Exception) {
            // Queda archivado en Room; se podrá sincronizar después
        }
    }

    suspend fun restaurar(registroId: String) {
        dao.restaurar(registroId)
        try {
            apiService.restaurarRegistro(registroId)
        } catch (_: Exception) {
            // Queda restaurado en Room; se podrá sincronizar después
        }
    }

    suspend fun encontrarUsuarioConUsername(username: String): Usuario? {
        val objetivo = username.trim()
        if(objetivo.isEmpty()) return null

        return try {
            val response = apiService.getUsuarios()
            if(response.isSuccessful) {
                response.body().orEmpty().firstOrNull() { usuario ->
                    usuario.username.trim().equals(objetivo, ignoreCase = true)
                }
            } else {
                Log.e("BUSCAR_USUARIO", "Error al obtener usuarios: HTTP ${response.code()}")
                null
            }
        } catch (e: Exception) {
            Log.e("BUSCAR_USUARIO", "Excepción al buscar usuario por username", e)
            null
        }
    }

    suspend fun encontrarUbicacionConNombreInstalacionYCliente(
        nombreCliente: String,
        nombreInstalacion: String,
    ): Ubicacion? {
        val clienteBuscado = nombreCliente.trim()
        val instalacionBuscada = nombreInstalacion.trim()
        if (instalacionBuscada.isEmpty()) return null

        return try {
            val response = apiService.getClientes()
            if (!response.isSuccessful) {
                Log.e("BUSCAR_UBICACION", "Error al obtener clientes: HTTP ${response.code()}")
                return null
            }

            val clientesDto = response.body().orEmpty()

            val clientesCandidatos = if (clienteBuscado.isNotEmpty()) {
                clientesDto.filter { cliente ->
                    cliente.nombre.trim().equals(clienteBuscado, ignoreCase = true) ||
                            cliente.id.trim().equals(clienteBuscado, ignoreCase = true)
                }.ifEmpty { clientesDto }
            } else {
                clientesDto
            }

            val instalacionEncontrada = clientesCandidatos
                .asSequence()
                .flatMap { it.instalaciones.asSequence() }
                .firstOrNull { inst ->
                    inst.nombre.trim().equals(instalacionBuscada, ignoreCase = true) ||
                            inst.id?.trim().equals(instalacionBuscada, ignoreCase = true)
                }

            val lat = instalacionEncontrada?.latitud
            val lon = instalacionEncontrada?.longitud

            if (lat != null && lon != null) {
                Ubicacion(latitud = lat, longitud = lon)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e("BUSCAR_UBICACION", "Excepción al buscar ubicación de instalación", e)
            null
        }
    }

    // true si algún registro guardado (activo o archivado) usa esa foto
    suspend fun fotoEnUso(fotoPath: String): Boolean = dao.contarUsosDeFoto(fotoPath) > 0

    private suspend fun enviarCreacionYGuardarLocal(nuevo: RegistroGuardado, tecnico: Usuario, ubicacion: Ubicacion? = null) {
        // 1. Guardar siempre primero en Room
        dao.guardar(nuevo.toEntity())

        // 2. Intentar sincronizar con el backend vía Retrofit
        try {
            val requestDto = nuevo.aCrearRegistroRequestDto(tecnico, ubicacion)
            Log.d(
                "SYNC_REGISTRO",
                "Payload ubicacion -> facilityId=${requestDto.facilityId}, lat=${requestDto.latitudUsuario}, lon=${requestDto.longitudUsuario}"
            )
            val response = apiService.guardarRegistro(requestDto)
            if (response.isSuccessful) {
                val mapa = mapOf(tecnico.username.lowercase() to tecnico.nombre.ifBlank { tecnico.username })
                val registroServidor = response.body()?.aRegistroGuardado(mapa)
                if (registroServidor != null) {
                    dao.guardar(registroServidor.toEntity())
                }
            } else {
                Log.e("SYNC_REGISTRO", "HTTP ${response.code()}: ${response.errorBody()?.string()}")
            }
        } catch (e: Exception) {
            Log.e("SYNC_REGISTRO", "Error enviando registro por Retrofit", e)
        }
    }

    private fun pruebaElectricaPorDefectoDto(): PruebaElectricaDto =
        PruebasElectricasState(
            tensionPruebaAislamiento = "0.0",
            resistenciaAislamientoMOhm = "0.0",
            resistenciaContactoMicroOhm = "0.0",
            voltajeLineaV = "0.0",
            corrienteCargaA = "0.0",
        ).aPruebaElectricaDto().copy()



    private suspend fun enviarEdicionYActualizarLocal(
        original: RegistroGuardado,
        actualizado: RegistroGuardado,
        editor: Usuario,
        cambios: List<String>,
    ) {
        val itemsDto = if (actualizado.tipo == TipoRegistro.PRUEBAS_ELECTRICAS) {
            emptyList()
        } else {
            actualizado.mantenimiento?.aItemsMantenimientoDto() ?: emptyList()
        }

        val pruebaDto = if (actualizado.pruebas != null) {
            actualizado.pruebas.aPruebaElectricaDto()
        } else {
            pruebaElectricaPorDefectoDto()
        }

        val dtoEdicion = EdicionRegistroDto(
            editorUsername = editor.username,
            editorName = editor.nombre.ifBlank { editor.username },
            codEquipo = actualizado.datosGenerales.codigoEquipo.trim(),
            changes = cambios,
            fotoUrlOrBase64 = actualizado.mantenimiento?.fotoPath,
            itemsMantenimiento = itemsDto,
            pruebaElectrica = pruebaDto,
        )

        var registroParaGuardar = actualizado

        try {
            val response = apiService.actualizarRegistro(original.id, dtoEdicion)
            if (response.isSuccessful) {

                val mapa = mapOf(
                    original.tecnicoUsername.lowercase() to original.tecnicoNombre.ifBlank { original.tecnicoUsername },
                    editor.username.lowercase() to editor.nombre.ifBlank { editor.username },
                )
                val remoto = response.body()?.aRegistroGuardado(mapa)
                if (remoto != null) {
                    val obsLocal = actualizado.mantenimiento?.observaciones?.trim()?.takeIf { it.isNotBlank() }
                    val obsRemoto = remoto.mantenimiento?.observaciones?.trim()?.takeIf { it.isNotBlank() }

                    registroParaGuardar = if (remoto.mantenimiento != null && obsRemoto == null && obsLocal != null) {
                        remoto.copy(
                            id = original.id,
                            mantenimiento = remoto.mantenimiento.copy(observaciones = obsLocal),
                        )
                    } else {
                        remoto.copy(id = original.id)
                    }
                }
            } else {
                Log.e(
                    "EDIT_REGISTRO",
                    "HTTP ${response.code()} al editar ${original.id}: ${response.errorBody()?.string()}",
                )
            }
        } catch (e: Exception) {
            Log.e("EDIT_REGISTRO", "Error de red/serialización al editar ${original.id}", e)
        }

        val nuevaEdicion = edicion(original, editor, cambios)
        dao.actualizar(registroParaGuardar.toEntity(), nuevaEdicion)
    }





    private fun <T> verificarRespuestaExitosa(response: Response<T>, mensajePorDefecto: String) {
        if (!response.isSuccessful) {
            val detalle = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
            throw Exception(detalle ?: "$mensajePorDefecto (HTTP ${response.code()})")
        }
    }

    private fun edicion(original: RegistroGuardado, editor: Usuario, cambios: List<String>) =
        EdicionRegistro(
            fechaMillis = System.currentTimeMillis(),
            editorUsername = editor.username,
            editorNombre = editor.nombre.ifBlank { editor.username },
            cambios = cambios,
        ).toEntity(original.id)


    private fun sinErrores(estado: MantenimientoState) =
        estado.copy(datosGenerales = estado.datosGenerales.copy(errores = DatosGeneralesErrores()))

    private fun sinErrores(estado: PruebasElectricasState) =
        estado.copy(datosGenerales = estado.datosGenerales.copy(errores = DatosGeneralesErrores()))

    private fun nuevoRegistro(tipo: TipoRegistro, tecnico: Usuario): RegistroGuardado {
        val nombreTecnico = tecnico.nombre.ifBlank { tecnico.username }
        return RegistroGuardado(
            id = UUID.randomUUID().toString(),
            tipo = tipo,
            fechaMillis = System.currentTimeMillis(),
            tecnicoUsername = tecnico.username,
            mantenimiento = if (tipo == TipoRegistro.MANTENIMIENTO) {
                MantenimientoState(datosGenerales = DatosGeneralesForm(tecnico = nombreTecnico))
            } else {
                null
            },
            pruebas = if (tipo == TipoRegistro.PRUEBAS_ELECTRICAS) {
                PruebasElectricasState(datosGenerales = DatosGeneralesForm(tecnico = nombreTecnico))
            } else {
                null
            },
        )
    }

    private fun RegistroGuardado.fotoPath(): String? =
    mantenimiento?.fotoPath

private fun RegistroGuardado.aCrearRegistroRequestDto(
    tecnico: Usuario? = null,
    ubicacion: Ubicacion? = null,
): CrearRegistroTerrenoRequestDto {
    val datos = datosGenerales
    val items = if (tipo == TipoRegistro.PRUEBAS_ELECTRICAS) {
        emptyList()
    } else {
        mantenimiento?.aItemsMantenimientoDto() ?: emptyList()
    }

    val pruebaDto = if (tipo == TipoRegistro.PRUEBAS_ELECTRICAS) {
        pruebas?.aPruebaElectricaDto()
    } else {
        null
    }

    return CrearRegistroTerrenoRequestDto(
        id = id,
        clientId = datos.cliente,
        facilityId = datos.instalacion,
        equipmentTypeId = datos.tipoEquipo,
        codEquipo = datos.codigoEquipo,
        technicianId = tecnico!!.id.ifBlank { tecnico.username },
        technicianUsername = tecnico.username,
        latitudUsuario = ubicacion?.latitud ?: 0.0,
        longitudUsuario = ubicacion?.longitud ?: 0.0,
        fotoUrlOrBase64 = fotoPath(),
        itemsMantenimiento = items,
        pruebaElectrica = pruebaDto,
    )
}


private fun PruebasElectricasState.aPruebaElectricaDto(): PruebaElectricaDto = PruebaElectricaDto(
    aislacionA = resistenciaAislamientoMOhm.replace(",",".").toDoubleOrNull(),
    aislacionV = tensionPruebaAislamiento.replace(",",".").toDoubleOrNull(),
    contacto = resistenciaContactoMicroOhm.replace(",",".").toDoubleOrNull(),
    voltaje = voltajeLineaV.replace(",", ".").toDoubleOrNull(),
    corriente = corrienteCargaA.replace(",", ".").toDoubleOrNull(),
    veredicto = veredicto.name,
    notasTecnicas = notasTecnicas.trim().takeIf { it.isNotBlank() }
)

companion object {
    private const val PREFIJO_OBS_GENERAL = "[OBS_GRAL]: "
}

private fun MantenimientoState.aItemsMantenimientoDto(): List<DetalleMantenimientoDto> {
    val obsGeneral = observaciones.trim().takeIf { it.isNotBlank() }

    fun item(
        nombreComponente: String,
        estado: EstadoComponente,
        descripcion: String,
        incluirObsGeneral: Boolean = false,
    ): DetalleMantenimientoDto {
        val obsComponente = descripcion.trim().takeIf { it.isNotBlank() }
        val obsCombinada = if (incluirObsGeneral && obsGeneral != null) {
            val bloqueGeneral = "$PREFIJO_OBS_GENERAL$obsGeneral"
            if (obsComponente != null) "$obsComponente\n$bloqueGeneral" else bloqueGeneral
        } else {
            obsComponente
        }

        return DetalleMantenimientoDto(
            nombreComponente = nombreComponente,
            estado = estado.name,
            observaciones = obsCombinada,
        )
    }

    return listOf(
        item("Físico exterior", estadoFisicoExterior, descripcionFisicoExterior, incluirObsGeneral = true),
        item("Aisladores", estadoAisladores, descripcionAisladores),
        item("Regletas", estadoRegletas, descripcionRegletas),
        item("Contactores", estadoContactores, descripcionContactores),
        item("Cables", estadoCables, descripcionCables),
        item("Luces piloto", estadoLucesPiloto, descripcionLucesPiloto),
        item("Canaletas", estadoCanaletas, descripcionCanaletas),
    )
}

    private suspend fun obtenerHistorialRemoto(
        registroId: String,
        nombresPorUsername: Map<String, String> = emptyMap(),
    ): List<EdicionRegistro> {
        return try {
            val resp = apiService.getHistorial(id = registroId)
            if(!resp.isSuccessful) {
                Log.e("SYNC_HISTORIAL", "HTTP ${resp.code()} al obtener historial de $registroId")
                return emptyList()
            }

            resp.body().orEmpty()
                .map { dto ->
                    val username = dto.editorUsername.orEmpty()
                    val nombre = dto.editorName?.takeIf { it.isNotBlank() }
                        ?: nombresPorUsername[username.trim().lowercase()]?.takeIf { it.isNotBlank() }
                        ?: username

                    EdicionRegistro(
                        fechaMillis = parseFechaToMillis(dto.editedAt),
                        editorUsername = username,
                        editorNombre = nombre,
                        cambios = dto.changes.orEmpty().filter { it.isNotBlank() },
                    )
                }
                .sortedByDescending { it.fechaMillis }
        } catch (e: Exception) {
            Log.e("SYNC_HISTORIAL", "Error de red obteniendo historial de $registroId", e)
            emptyList()
        }
    }

}


