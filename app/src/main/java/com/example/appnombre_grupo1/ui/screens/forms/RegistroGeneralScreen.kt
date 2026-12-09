package com.example.appnombre_grupo1.ui.screens.forms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.appnombre_grupo1.data.model.Cliente
import com.example.appnombre_grupo1.data.model.DatosGeneralesForm
import com.example.appnombre_grupo1.data.model.TipoRegistro
import com.example.appnombre_grupo1.ui.components.SelectorDesplegable
import com.example.appnombre_grupo1.ui.components.rememberAccionConPermisoUbicacion
import com.example.appnombre_grupo1.ui.utils.AnimacionEntradaFormulario
import com.example.appnombre_grupo1.ui.utils.UbicacionUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistroGeneralScreen(
    state: DatosGeneralesForm,
    clientes: List<Cliente>,
    mostrarErrores: Boolean,
    distanciaMetros: Float? = null,
    buscandoUbicacion: Boolean = false,
    errorGps: String? = null,
    onStateChange: (DatosGeneralesForm) -> Unit,
    onClienteChange: (String) -> Unit,
    onInstalacionChange: (String) -> Unit,
    onDetectarInstalacionGps: () -> Unit = {},
    onActualizarUbicacionGps: () -> Unit = {},
    onContinuarMantenimiento: () -> Unit,
    onContinuarPruebas: () -> Unit,
    // Al editar un registro guardado: su protocolo (solo se puede continuar a ese). null = registro nuevo
    protocoloEnEdicion: TipoRegistro? = null,
    onBackClick: () -> Unit,
) {
    val editando = protocoloEnEdicion != null

    val focusManager = LocalFocusManager.current
    val ejecutarConPermisoGps = rememberAccionConPermisoUbicacion()

    // Buscar por ID o por nombre para máxima compatibilidad
    val clienteSeleccionado = clientes.firstOrNull { it.id == state.cliente || it.nombre.equals(state.cliente, true) }
    val instalacionSeleccionada = clienteSeleccionado?.instalaciones?.firstOrNull { it.id == state.instalacion || it.nombre.equals(state.instalacion, true) }
    val tiposEquipoSeleccionado = instalacionSeleccionada?.tiposEquipo?.firstOrNull { it.id == state.tipoEquipo || it.nombre.equals(state.tipoEquipo, true) }

    // Nombres visibles para los selectores
    val opcionesClientes = clientes.map { it.nombre }
    val opcionesInstalaciones = clienteSeleccionado?.instalaciones.orEmpty().map { it.nombre }
    val opcionesTiposEquipo = instalacionSeleccionada?.tiposEquipo.orEmpty().map { it.nombre }

    val clienteError = state.errores.cliente.takeIf { mostrarErrores }
    val instalacionError = state.errores.instalacion.takeIf { mostrarErrores }
    val tecnicoError = state.errores.tecnico.takeIf { mostrarErrores }
    val tipoEquipoError = state.errores.tipoEquipo.takeIf { mostrarErrores }
    val codigoEquipoError = state.errores.codigoEquipo.takeIf { mostrarErrores }

    var visible by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (editando) "Editar Registro" else "Nuevo Registro de Terreno") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                    }
                },
            )
        },
    ) { paddingValues ->
        AnimacionEntradaFormulario(visible = visible) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Datos del Cliente y Equipo", style = MaterialTheme.typography.titleMedium)

                // --- Verificación y auto-detección GPS (solo al crear: al editar se corrige desde cualquier lugar) ---
                if (!editando) {
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "📍 Verificación GPS (Máx. 100m)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (buscandoUbicacion) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { ejecutarConPermisoGps(onDetectarInstalacionGps) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !buscandoUbicacion
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Auto-detectar", style = MaterialTheme.typography.labelMedium)
                                }

                                OutlinedButton(
                                    onClick = { ejecutarConPermisoGps(onActualizarUbicacionGps) },
                                    enabled = !buscandoUbicacion
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }

                            if (instalacionSeleccionada != null) {
                                if (instalacionSeleccionada.latitud != null && instalacionSeleccionada.longitud != null) {
                                    if (distanciaMetros != null) {
                                        val enRango = distanciaMetros <= UbicacionUtils.RANGO_MAXIMO_METROS
                                        Surface(
                                            color = if (enRango) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.LocationOn,
                                                    contentDescription = null,
                                                    tint = if (enRango) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = if (enRango) {
                                                        "✅ En rango permitido (%.0f m de la instalación)".format(distanciaMetros)
                                                    } else {
                                                        "⚠️ Fuera de rango (%.0f m de la instalación, máx 100m)".format(distanciaMetros)
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (enRango) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    } else {
                                        Text(
                                            "Presione 'Auto-detectar' o 'Actualizar GPS' para verificar distancia.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                } else {
                                    Text(
                                        "ℹ️ Esta instalación no tiene coordenadas GPS asignadas por el administrador.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }

                            errorGps?.let { error ->
                                Text(
                                    text = error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                SelectorDesplegable(
                    etiqueta = "Cliente *",
                    seleccion = clienteSeleccionado?.nombre.orEmpty(),
                    opciones = opcionesClientes,
                    onSeleccionar = { nombreElegido ->
                        val idElegido = clientes.firstOrNull { it.nombre == nombreElegido }?.id.orEmpty()
                        onClienteChange(idElegido)
                    },
                    error = clienteError,
                    textoDeshabilitado = "No hay clientes registrados. Contacte al administrador",
                    modifier = Modifier.fillMaxWidth(),
                )

                SelectorDesplegable(
                    etiqueta = "Instalación / Subestación *",
                    seleccion = instalacionSeleccionada?.nombre.orEmpty(),
                    opciones = opcionesInstalaciones,
                    onSeleccionar = { nombreElegido ->
                        val idElegido = clienteSeleccionado?.instalaciones
                            ?.firstOrNull { it.nombre == nombreElegido }
                            ?.id
                            .orEmpty()
                        onInstalacionChange(idElegido)
                    },
                    error = instalacionError,
                    textoDeshabilitado = "Seleccione primero un cliente",
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = state.tecnico,
                    onValueChange = {},
                    readOnly = true,
                    enabled = !editando,
                    label = { Text("Técnico / Ingeniero a cargo") },
                    isError = tecnicoError != null,
                    supportingText = {
                        Text(
                            tecnicoError ?: if (editando) {
                                "Usuario creador del registro (no editable)"
                            } else {
                                "Usuario con sesión iniciada"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                SelectorDesplegable(
                    etiqueta = "Tipo de Equipo *",
                    seleccion = tiposEquipoSeleccionado?.nombre.orEmpty(),
                    opciones = opcionesTiposEquipo,
                    onSeleccionar = { nombreElegido ->
                        val idElegido = instalacionSeleccionada?.tiposEquipo
                            ?.firstOrNull() { it.nombre == nombreElegido }
                            ?.id
                            .orEmpty()
                        onStateChange(state.copy(tipoEquipo = idElegido))
                    },
                    error = tipoEquipoError,
                    textoDeshabilitado = "Seleccione primero una instalación",
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = state.codigoEquipo,
                    onValueChange = { onStateChange(state.copy(codigoEquipo = it)) },
                    label = { Text("Código / ID / Tag del Equipo *") },
                    isError = codigoEquipoError != null,
                    supportingText = {
                        codigoEquipoError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (!editando) {
                    Text("Seleccione el Protocolo a Realizar:", style = MaterialTheme.typography.titleSmall)
                }

                if (protocoloEnEdicion == null || protocoloEnEdicion == TipoRegistro.MANTENIMIENTO) {
                    Button(
                        onClick = onContinuarMantenimiento,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(if (editando) "Continuar al Mantenimiento" else "Ir a Protocolo de Mantenimiento")
                    }
                }

                if (protocoloEnEdicion == null || protocoloEnEdicion == TipoRegistro.PRUEBAS_ELECTRICAS) {
                    Button(
                        onClick = onContinuarPruebas,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    ) {
                        Icon(Icons.Default.ElectricBolt, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(if (editando) "Continuar a las Pruebas Eléctricas" else "Ir a Protocolo de Pruebas Eléctricas")
                    }
                }
            }
        }
    }
}
