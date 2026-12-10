package com.example.appnombre_grupo1.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.appnombre_grupo1.data.model.Cliente
import com.example.appnombre_grupo1.data.model.RegistroGuardado
import com.example.appnombre_grupo1.data.model.RolUsuario
import com.example.appnombre_grupo1.data.model.Usuario
import com.example.appnombre_grupo1.ui.screens.LoginScreen
import com.example.appnombre_grupo1.ui.screens.admin.AdminInicioScreen
import com.example.appnombre_grupo1.ui.screens.admin.ClienteFormScreen
import com.example.appnombre_grupo1.ui.screens.admin.ClientesScreen
import com.example.appnombre_grupo1.ui.screens.admin.UsuarioFormScreen
import com.example.appnombre_grupo1.ui.screens.admin.UsuariosScreen
import com.example.appnombre_grupo1.ui.screens.forms.InicioRegistroScreen
import com.example.appnombre_grupo1.ui.screens.forms.MantenimientoScreen
import com.example.appnombre_grupo1.ui.screens.forms.PruebasElectricasScreen
import com.example.appnombre_grupo1.ui.screens.forms.RegistroGeneralScreen
import com.example.appnombre_grupo1.ui.screens.registros.RegistroDetalleScreen
import com.example.appnombre_grupo1.ui.screens.registros.RegistrosScreen
import com.example.appnombre_grupo1.viewmodels.AuthViewModel
import com.example.appnombre_grupo1.viewmodels.ClientesViewModel
import com.example.appnombre_grupo1.viewmodels.FormularioViewModel
import com.example.appnombre_grupo1.viewmodels.MainViewModel
import com.example.appnombre_grupo1.viewmodels.RegistrosViewModel
import com.example.appnombre_grupo1.viewmodels.ResultadoGuardado
import com.example.appnombre_grupo1.viewmodels.UsuariosViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.appnombre_grupo1.ui.utils.navEnterTransition
import com.example.appnombre_grupo1.ui.utils.navExitTransition
import com.example.appnombre_grupo1.ui.utils.navPopEnterTransition
import com.example.appnombre_grupo1.ui.utils.navPopExitTransition

// Pantalla de inicio que corresponde a cada rol
private fun inicioSegunRol(usuario: Usuario): Screen =
    if (usuario.rol == RolUsuario.ADMINISTRADOR) Screen.AdminHome else Screen.Form

fun NavHostController.safePopBackStack() {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED &&
        previousBackStackEntry != null ) {
        popBackStack()
    }
}

// Único grafo de navegación de la app: conecta cada pantalla (View) con su ViewModel
@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    mainViewModel: MainViewModel = viewModel(),
    authViewModel: AuthViewModel = viewModel(),
    formularioViewModel: FormularioViewModel = viewModel(),
    // Segunda instancia del mismo ViewModel, solo para editar registros guardados,
    // así editar no borra un registro nuevo que se esté llenando
    edicionViewModel: FormularioViewModel = viewModel(key = "edicion"),
    clientesViewModel: ClientesViewModel = viewModel(),
    usuariosViewModel: UsuariosViewModel = viewModel(),
    registrosViewModel: RegistrosViewModel = viewModel(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val usuarioActual by authViewModel.usuarioActual.collectAsState()
    val sesion by authViewModel.sesion.collectAsState()

    // Mientras se lee la base de datos al abrir la app se muestra un círculo de carga
    val sesionLeida = sesion ?: run {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // Si ya había una sesión guardada en el teléfono, se salta el login
    val startDestination = remember {
        sesionLeida.usuario?.let { inicioSegunRol(it).route } ?: Screen.Login.route
    }

    val buscandoUbicacion by clientesViewModel.buscandoUbicacion.collectAsState()

    val guardandoCliente by clientesViewModel.guardando.collectAsState()
    val guardandoUsuario by usuariosViewModel.guardando.collectAsState()
    val eliminandoCliente by clientesViewModel.eliminando.collectAsState()
    val eliminandoUsuario by usuariosViewModel.eliminando.collectAsState()
    val refrescandoCliente by clientesViewModel.sincronizando.collectAsState()
    val refrescandoUsuario by usuariosViewModel.sincronizando.collectAsState()
    val refrescandoRegistros by registrosViewModel.sincronizando.collectAsState()
    // Observa los eventos de navegación emitidos por el MainViewModel
    LaunchedEffect(navController) {
        mainViewModel.navigationEvents.collectLatest { event ->
            when (event) {
                is NavigationEvent.NavigateTo -> {
                    navController.navigate(event.route.route) {
                        if (event.limpiarHistorial) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        } else {
                            event.popUpToRoute?.let { target ->
                                popUpTo(target.route) {
                                    inclusive = event.inclusive
                                }
                            }
                        }
                        launchSingleTop = event.singleTop
                        restoreState = true
                    }
                }
                is NavigationEvent.PopBackStack -> navController.safePopBackStack()
                is NavigationEvent.NavigateUp -> navController.navigateUp()
            }
        }
    }

    // Cuando el inicio de sesión es correcto se va al inicio que corresponde al rol.
    // Se limpia el historial para que "atrás" no vuelva al login.
    LaunchedEffect(Unit) {
        authViewModel.inicioSesion.collect { usuario ->
            mainViewModel.navigateTo(inicioSegunRol(usuario), limpiarHistorial = true)
        }
    }

    // Cuando termina de guardarse un registro nuevo: vuelve al inicio y muestra el mensaje
    LaunchedEffect(Unit) {
        formularioViewModel.registroGuardado.collect {
            mainViewModel.navigateTo(Screen.Form, popUpToRoute = Screen.Form, inclusive = true)
            snackbarHostState.showSnackbar("Registro guardado")
        }
    }

    // Cuando termina de guardarse una edición: vuelve al detalle del registro (ya actualizado)
    LaunchedEffect(Unit) {
        edicionViewModel.registroGuardado.collect { resultado ->
            mainViewModel.navigateTo(Screen.RegistroDetalle, popUpToRoute = Screen.RegistroDetalle, inclusive = true)
            snackbarHostState.showSnackbar(
                if (resultado == ResultadoGuardado.EDITADO) "Cambios guardados" else "No se detectaron cambios",
            )
        }
    }

    // Para mostrar mensajes desde los botones (ej. "Registro archivado")
    val scope = rememberCoroutineScope()

    // Abre el detalle de un registro guardado (lo usan el administrador y el técnico)
    val verRegistro: (RegistroGuardado) -> Unit = { registro ->
        registrosViewModel.seleccionar(registro)
        mainViewModel.navigateTo(Screen.RegistroDetalle)
    }

    val cerrarSesion = {
        authViewModel.cerrarSesion()
        mainViewModel.navigateTo(Screen.Login, limpiarHistorial = true)
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = navEnterTransition,
        exitTransition = navExitTransition,
        popEnterTransition = navPopEnterTransition,
        popExitTransition = navPopExitTransition,
    ) {
        composable(Screen.Login.route) {
            val loginForm by authViewModel.loginForm.collectAsState()

            LoginScreen(
                state = loginForm,
                onUsernameChange = authViewModel::actualizarUsername,
                onPasswordChange = authViewModel::actualizarPassword,
                onLoginClick = authViewModel::iniciarSesion,
            )
        }

        // Flujo de registro de terreno (técnico)
        composable(Screen.Form.route) {
            // Tras cerrar sesión el usuario es null mientras se navega al login
            val usuarioBase = usuarioActual ?: return@composable
            val listaUsuarios by usuariosViewModel.usuarios.collectAsState()

            val usuario = listaUsuarios.firstOrNull {
                (usuarioBase.id.isNotBlank() && it.id == usuarioBase.id) ||
                        it.username.equals(usuarioBase.username, ignoreCase = true)
            }?.let { encontrado ->
                usuarioBase.copy(
                    id = encontrado.id.ifBlank { usuarioBase.id },
                    nombre = encontrado.nombre.ifBlank { usuarioBase.nombre },
                    rol = encontrado.rol,
                )
            } ?: usuarioBase

            LaunchedEffect(Unit) {
                usuariosViewModel.refrescar()
            }

            InicioRegistroScreen(
                usuario = usuario,
                onNuevoRegistro = {
                    formularioViewModel.reiniciarRegistro(usuario)
                    mainViewModel.navigateTo(Screen.GeneralForm)
                },
                onRegistrosAnteriores = { mainViewModel.navigateTo(Screen.Registros) },
                onCerrarSesion = cerrarSesion,
            )
        }

        composable(Screen.GeneralForm.route) {
            FormularioGeneral(
                viewModel = formularioViewModel,
                // Al crear un registro el técnico debe estar a menos de 100 m de la instalación
                verificarGps = true,
                onContinuarMantenimiento = { mainViewModel.navigateTo(Screen.Maintenance) },
                onContinuarPruebas = { mainViewModel.navigateTo(Screen.Test) },
                onBackClick = mainViewModel::navigateBack,
            )
        }

        composable(Screen.Maintenance.route) {
            FormularioMantenimiento(
                viewModel = formularioViewModel,
                onVerRegistroAnterior = verRegistro,
                onBackClick = mainViewModel::navigateBack,
            )
        }

        composable(Screen.Test.route) {
            FormularioPruebas(
                viewModel = formularioViewModel,
                onVerRegistroAnterior = verRegistro,
                onBackClick = mainViewModel::navigateBack,
            )
        }

        // Edición de un registro guardado (técnicos y administradores)
        composable(Screen.EditarGeneral.route) {
            FormularioGeneral(
                viewModel = edicionViewModel,
                verificarGps = false,
                onContinuarMantenimiento = { mainViewModel.navigateTo(Screen.EditarMantenimiento) },
                onContinuarPruebas = { mainViewModel.navigateTo(Screen.EditarPrueba) },
                onBackClick = mainViewModel::navigateBack,
            )
        }

        composable(Screen.EditarMantenimiento.route) {
            FormularioMantenimiento(
                viewModel = edicionViewModel,
                onVerRegistroAnterior = verRegistro,
                onBackClick = mainViewModel::navigateBack,
            )
        }

        composable(Screen.EditarPrueba.route) {
            FormularioPruebas(
                viewModel = edicionViewModel,
                onVerRegistroAnterior = verRegistro,
                onBackClick = mainViewModel::navigateBack,
            )
        }

        // Panel de administración
        composable(Screen.AdminHome.route) {
            val usuario = usuarioActual ?: return@composable

            AdminInicioScreen(
                usuario = usuario,
                onClientesClick = { mainViewModel.navigateTo(Screen.Clientes) },
                onUsuariosClick = { mainViewModel.navigateTo(Screen.Usuarios) },
                onNewRegistroClick = {
                    formularioViewModel.reiniciarRegistro(usuario)
                    mainViewModel.navigateTo(Screen.GeneralForm)
                },
                onRegistrosClick = { mainViewModel.navigateTo(Screen.Registros) },
                onArchivadosClick = { mainViewModel.navigateTo(Screen.Archivados) },
                onCerrarSesion = cerrarSesion,
            )
        }

        composable(Screen.Clientes.route) {
            val clientes by clientesViewModel.clientes.collectAsState()

            LaunchedEffect(Unit) {
                clientesViewModel.refrescar()
            }
            ClientesScreen(
                clientes = clientes,
                estaRefrescando = refrescandoCliente,
                onClienteClick = { cliente: Cliente ->
                    clientesViewModel.editarCliente(cliente)
                    mainViewModel.navigateTo(Screen.ClienteForm)
                },
                onAgregarClick = {
                    clientesViewModel.nuevoCliente()
                    mainViewModel.navigateTo(Screen.ClienteForm)
                },
                onRefresh = clientesViewModel::refrescar,
                onBackClick = mainViewModel::navigateBack,
            )
        }

        composable(Screen.ClienteForm.route) {
            val form by clientesViewModel.form.collectAsState()

            ClienteFormScreen(
                state = form,
                buscandoUbicacion = buscandoUbicacion,
                guardando = guardandoCliente,
                eliminando = eliminandoCliente,
                onNombreChange = clientesViewModel::actualizarNombre,
                onNuevaInstalacionChange = clientesViewModel::actualizarNuevaInstalacion,
                onAgregarInstalacion = clientesViewModel::agregarInstalacion,
                onQuitarInstalacion = clientesViewModel::quitarInstalacion,
                onNuevoTipoEquipoChange = clientesViewModel::actualizarNuevoTipoEquipo,
                onAgregarTipoEquipo = clientesViewModel::agregarTipoEquipo,
                onQuitarTipoEquipo = clientesViewModel::quitarTipoEquipo,
                onCoordenadasChange = clientesViewModel::actualizarCoordenadasInstalacion,
                onCapturarGps = clientesViewModel::capturarUbicacionActualInstalacion,
                onGuardarClick = {
                    clientesViewModel.guardar {
                        mainViewModel.navigateBack()
                    }
                },
                onEliminarClick = {
                    clientesViewModel.eliminar()
                    mainViewModel.navigateBack()
                },
                onBackClick = mainViewModel::navigateBack,
            )
        }

        composable(Screen.Usuarios.route) {
            val usuarios by usuariosViewModel.usuarios.collectAsState()

            UsuariosScreen(
                usuarios = usuarios,
                estaRefrescando = refrescandoUsuario,
                usernameActual = usuarioActual?.username.orEmpty(),
                onUsuarioClick = { usuario ->
                    usuariosViewModel.editarUsuario(usuario, usuarioActual?.username.orEmpty())
                    mainViewModel.navigateTo(Screen.UsuarioForm)
                },
                onAgregarClick = {
                    usuariosViewModel.nuevoUsuario()
                    mainViewModel.navigateTo(Screen.UsuarioForm)
                },
                onBackClick = mainViewModel::navigateBack,
                onRefresh = usuariosViewModel::refrescar,
            )
        }

        composable(Screen.UsuarioForm.route) {
            val form by usuariosViewModel.form.collectAsState()

            UsuarioFormScreen(
                state = form,
                guardando = guardandoUsuario,
                eliminando = eliminandoUsuario,
                onUsernameChange = usuariosViewModel::actualizarUsername,
                onNombreChange = usuariosViewModel::actualizarNombre,
                onRolChange = usuariosViewModel::actualizarRol,
                onPasswordChange = usuariosViewModel::actualizarPassword,
                onGuardarClick = {
                    if (usuariosViewModel.guardar()) mainViewModel.navigateBack()
                },
                onEliminarClick = {
                    usuariosViewModel.eliminar()
                    mainViewModel.navigateBack()
                },
                onBackClick = mainViewModel::navigateBack,
            )
        }

        composable(Screen.Registros.route) {
            val registros by registrosViewModel.registros.collectAsState()

            RegistrosScreen(
                registros = registros,
                estaRefrescando = refrescandoRegistros,
                onRegistroClick = verRegistro,
                onBackClick = mainViewModel::navigateBack,
                onRefresh = registrosViewModel::refrescar,
            )
        }

        // Solo los administradores llegan aquí (desde su panel)
        composable(Screen.Archivados.route) {
            val archivados by registrosViewModel.archivados.collectAsState()

            RegistrosScreen(
                registros = archivados,
                estaRefrescando = refrescandoRegistros,
                onRegistroClick = verRegistro,
                onBackClick = mainViewModel::navigateBack,
                onRefresh = registrosViewModel::refrescar,
                titulo = "Archivados",
                textoVacio = "No hay registros archivados",
            )
        }

        composable(Screen.RegistroDetalle.route) {
            val registro by registrosViewModel.registroSeleccionado.collectAsState()
            val usuario = usuarioActual ?: return@composable
            val esAdmin = usuario.rol == RolUsuario.ADMINISTRADOR

            registro?.let { actual ->
                val archivado = actual.archivado != null
                Log.d("DETALLE_DEBUG", "rol=${usuario.rol}, esAdmin=$esAdmin, archivado=${actual.archivado}")

                RegistroDetalleScreen(
                    registro = actual,
                    puedeEditar = !archivado,
                    puedeArchivar = esAdmin && !archivado,
                    puedeRestaurar = esAdmin && archivado,
                    onEditarClick = {
                        edicionViewModel.iniciarEdicion(actual, usuario)
                        mainViewModel.navigateTo(Screen.EditarGeneral)
                    },
                    onArchivarClick = {
                        registrosViewModel.archivar(usuario)
                        mainViewModel.navigateBack()
                        scope.launch { snackbarHostState.showSnackbar("Registro archivado") }
                    },
                    onRestaurarClick = {
                        registrosViewModel.restaurar()
                        mainViewModel.navigateBack()
                        scope.launch { snackbarHostState.showSnackbar("Registro restaurado") }
                    },
                    onBackClick = mainViewModel::navigateBack,
                )
            }
        }


    }
}

// Las pantallas del registro se usan con dos ViewModels: el de registros nuevos y el de edición.
// Estas funciones conectan cada pantalla con el ViewModel que reciben.

@Composable
private fun FormularioGeneral(
    viewModel: FormularioViewModel,
    verificarGps: Boolean,
    onContinuarMantenimiento: () -> Unit,
    onContinuarPruebas: () -> Unit,
    onBackClick: () -> Unit,
) {
    val datosGenerales by viewModel.datosGenerales.collectAsState()
    val clientes by viewModel.clientes.collectAsState()
    val mostrarErrores by viewModel.mostrarErrores.collectAsState()
    val registroEnEdicion by viewModel.registroEnEdicion.collectAsState()
    val distanciaMetros by viewModel.distanciaMetros.collectAsState()
    val buscandoUbicacion by viewModel.buscandoUbicacion.collectAsState()
    val errorGps by viewModel.errorGps.collectAsState()

    // Datos completos y, si corresponde, técnico dentro del rango de la instalación
    val puedeContinuar = { viewModel.validarDatosGenerales() && (!verificarGps || viewModel.validarRangoGps()) }

    RegistroGeneralScreen(
        state = datosGenerales,
        clientes = clientes,
        mostrarErrores = mostrarErrores,
        distanciaMetros = distanciaMetros,
        buscandoUbicacion = buscandoUbicacion,
        errorGps = errorGps,
        onStateChange = viewModel::actualizarDatosGenerales,
        onClienteChange = viewModel::seleccionarCliente,
        onInstalacionChange = viewModel::seleccionarInstalacion,
        onDetectarInstalacionGps = viewModel::detectarInstalacionAutomatica,
        onActualizarUbicacionGps = viewModel::actualizarUbicacionGps,
        onContinuarMantenimiento = { if (puedeContinuar()) onContinuarMantenimiento() },
        onContinuarPruebas = { if (puedeContinuar()) onContinuarPruebas() },
        protocoloEnEdicion = registroEnEdicion?.tipo,
        onBackClick = onBackClick,
    )
}

@Composable
private fun FormularioMantenimiento(
    viewModel: FormularioViewModel,
    onVerRegistroAnterior: (RegistroGuardado) -> Unit,
    onBackClick: () -> Unit,
) {
    val mantenimientoState by viewModel.mantenimientoState.collectAsState()
    val guardando by viewModel.guardando.collectAsState()
    val registroAnterior by viewModel.mantenimientoAnterior.collectAsState()
    val procesandoFoto by viewModel.procesandoFoto.collectAsState()
    val registroEnEdicion by viewModel.registroEnEdicion.collectAsState()

    MantenimientoScreen(
        state = mantenimientoState,
        guardando = guardando,
        editando = registroEnEdicion != null,
        registroAnterior = registroAnterior,
        procesandoFoto = procesandoFoto,
        onStateChange = viewModel::actualizarMantenimiento,
        onVerRegistroAnterior = onVerRegistroAnterior,
        onPrepararCamara = viewModel::prepararFotoCamara,
        onResultadoCamara = viewModel::resultadoCamara,
        onFotoGaleria = viewModel::fotoDeGaleria,
        onQuitarFoto = viewModel::quitarFoto,
        onSaveClick = viewModel::guardarMantenimiento,
        onBackClick = onBackClick,
    )
}

@Composable
private fun FormularioPruebas(
    viewModel: FormularioViewModel,
    onVerRegistroAnterior: (RegistroGuardado) -> Unit,
    onBackClick: () -> Unit,
) {
    val pruebasState by viewModel.pruebasElectricasState.collectAsState()
    val guardando by viewModel.guardando.collectAsState()
    val registroAnterior by viewModel.pruebaAnterior.collectAsState()
    val registroEnEdicion by viewModel.registroEnEdicion.collectAsState()

    PruebasElectricasScreen(
        state = pruebasState,
        guardando = guardando,
        editando = registroEnEdicion != null,
        registroAnterior = registroAnterior,
        onStateChange = viewModel::actualizarPruebas,
        onVerRegistroAnterior = onVerRegistroAnterior,
        onSaveClick = viewModel::guardarPruebas,
        onBackClick = onBackClick,
    )
}
