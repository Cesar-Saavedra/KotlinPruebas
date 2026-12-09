package com.example.appnombre_grupo1.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.appnombre_grupo1.data.model.RegistroGuardado
import com.example.appnombre_grupo1.data.model.Usuario
import com.example.appnombre_grupo1.di.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RegistrosViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = container.registroRepository

    // Registros activos (técnicos y administradores)
    val registros: StateFlow<List<RegistroGuardado>> =
        repository.registros.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Registros archivados (solo administradores)
    val archivados: StateFlow<List<RegistroGuardado>> =
        repository.archivados.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()

    private val _errorSincronizacion = MutableStateFlow<String?>(null)
    val errorSincronizacion: StateFlow<String?> = _errorSincronizacion.asStateFlow()

    private val _equipoConsultado = MutableStateFlow("")

    // Se guarda solo el id del registro abierto; el detalle se busca en las listas, así
    // se actualiza solo cuando el registro se edita, se archiva o se restaura
    private val idSeleccionado = MutableStateFlow<String?>(null)

    val registroSeleccionado: StateFlow<RegistroGuardado?> =
        combine(registros, archivados, idSeleccionado) { activos, archivados, id ->
            activos.firstOrNull { it.id == id } ?: archivados.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        refrescar()
    }

    fun refrescar() {
        if (_sincronizando.value) return
        viewModelScope.launch {
            _sincronizando.value = true
            _errorSincronizacion.value = null
            repository.refrescarRegistros()
                .onFailure { throwable ->
                    _errorSincronizacion.value = throwable.message ?: "No se pudieron sincronizar los registros"
                }
            _sincronizando.value = false
        }
    }

    fun seleccionar(registro: RegistroGuardado) {
        idSeleccionado.value = registro.id
    }

    // "Eliminar": el registro pasa a Archivados
    fun archivar(administrador: Usuario) {
        val id = idSeleccionado.value ?: return
        viewModelScope.launch { repository.archivar(id, administrador) }
    }

    fun restaurar() {
        val id = idSeleccionado.value ?: return
        viewModelScope.launch { repository.restaurar(id) }
    }

    fun buscarRegistroAnteriorPorEquipo(codigoEquipo: String) {
        _equipoConsultado.value = codigoEquipo.trim()
    }

    val registroAnteriorPorEquipo: StateFlow<RegistroGuardado?> =
        combine(registros, _equipoConsultado) { activos, codigo ->
            if (codigo.isBlank()) return@combine null

            activos
                .filter { registro ->
                    registro.datosGenerales.codigoEquipo.equals(codigo, ignoreCase = true)
                }
                .maxByOrNull { it.fechaMillis }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val registroAnteriorAlSeleccionado: StateFlow<RegistroGuardado?> =
        combine(registros, registroSeleccionado) { activos, actual ->
            if (actual == null) return@combine null
            activos
                .filter { candidato ->
                    candidato.id != actual.id &&
                            candidato.datosGenerales.codigoEquipo.equals(actual.datosGenerales.codigoEquipo, ignoreCase = true) &&
                            candidato.fechaMillis < actual.fechaMillis
                }
                .maxByOrNull { it.fechaMillis }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
