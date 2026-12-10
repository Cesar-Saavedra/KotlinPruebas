package com.example.appnombre_grupo1.ui.screens.admin

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.example.appnombre_grupo1.R
import com.example.appnombre_grupo1.data.model.Usuario

@Composable
private fun OpcionAdmin(
    icono: ImageVector,
    titulo: String,
    descripcion: String,
    onClick: () -> Unit,
) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icono, contentDescription = null, modifier = Modifier.size(32.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            ) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                Text(descripcion, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminInicioScreen(
    usuario: Usuario,
    onClientesClick: () -> Unit,
    onUsuariosClick: () -> Unit,
    onNewRegistroClick: () -> Unit,
    onRegistrosClick: () -> Unit,
    onArchivadosClick: () -> Unit,
    onCerrarSesion: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    var mostrarDialogoCerrarSesion by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar( title = {Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(
                        id = if (isDark) com.example.appnombre_grupo1.R.drawable.icono_induztec_modo_oscuro else R.drawable.icono_induztec
                    ),
                    contentDescription = "Icono Induztek",
                    modifier = Modifier.height(25.dp),
                    contentScale = ContentScale.Fit
                )
                Text("Panel de Administración")
            }}
                ,
                actions = {
                    IconButton(onClick = { mostrarDialogoCerrarSesion = true}) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Cerrar sesión")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Bienvenido, ${usuario.nombre}", style = MaterialTheme.typography.titleLarge)
            Text(
                usuario.rol.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
            )

            Spacer(modifier = Modifier.height(8.dp))

            OpcionAdmin(
                icono = Icons.Default.Business,
                titulo = "Clientes",
                descripcion = "Agregar o editar clientes, sus instalaciones y tipos de equipo",
                onClick = onClientesClick,
            )
            OpcionAdmin(
                icono = Icons.Default.Group,
                titulo = "Usuarios",
                descripcion = "Agregar o editar técnicos y administradores",
                onClick = onUsuariosClick,
            )
            OpcionAdmin(
                icono = Icons.AutoMirrored.Outlined.Assignment,
                titulo = "Nuevo registro",
                descripcion = "Crea un nuevo registro de mantenimiento o prueba eléctrica",
                onClick = onNewRegistroClick,
            )
            OpcionAdmin(
                icono = Icons.AutoMirrored.Filled.Assignment,
                titulo = "Registros anteriores",
                descripcion = "Revisar los registros hechos por los técnicos",
                onClick = onRegistrosClick,
            )
            OpcionAdmin(
                icono = Icons.Default.Archive,
                titulo = "Archivados",
                descripcion = "Registros eliminados: solo los ven los administradores y se pueden restaurar",
                onClick = onArchivadosClick,
            )
        }
    }

    if (mostrarDialogoCerrarSesion) {
        AlertDialog(
            onDismissRequest = {mostrarDialogoCerrarSesion = false},
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text("Cerrar sesión")
            },
            text = {
                Text("¿Estás seguro de que quieres cerrar sesión?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mostrarDialogoCerrarSesion = false
                        onCerrarSesion()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Cerrar Sesión")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarDialogoCerrarSesion = false}) {
                    Text("Cancelar")
                }
            }
        )
    }
}
