package com.example.appnombre_grupo1.ui.screens.forms

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.appnombre_grupo1.R
import com.example.appnombre_grupo1.data.model.Usuario

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InicioRegistroScreen(
    usuario: Usuario,
    onNuevoRegistro: () -> Unit,
    onRegistrosAnteriores: () -> Unit,
    onCerrarSesion: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    var mostrarDialogoCerrarSesion by rememberSaveable { mutableStateOf(false) }


    Scaffold(
        topBar = {
            TopAppBar(
                title = { Row (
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
                    Text("- Registro de Terreno") }},
                actions = {
                    IconButton(onClick = { mostrarDialogoCerrarSesion = true }) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Cerrar sesión")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Bienvenido, ${usuario.nombre}", style = MaterialTheme.typography.titleLarge)
            Text(
                usuario.rol.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
            )

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = onNuevoRegistro,
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(56.dp)
            ) {
                Text("Nuevo Registro", style = MaterialTheme.typography.titleMedium)
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onRegistrosAnteriores,
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(56.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text("Registros anteriores", style = MaterialTheme.typography.titleMedium)
            }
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
