package com.example.appnombre_grupo1.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.appnombre_grupo1.data.model.RolUsuario
import com.example.appnombre_grupo1.data.model.Usuario
import com.example.appnombre_grupo1.data.model.UsuarioForm
import com.example.appnombre_grupo1.di.container
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.util.Log

class UsuariosViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = container.usuarioRepository

    // Lista que se actualiza sola cada vez que cambia la base de datos
    val usuarios: StateFlow<List<Usuario>> =
        repository.usuarios.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _form = MutableStateFlow(UsuarioForm())
    val form: StateFlow<UsuarioForm> = _form.asStateFlow()

    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()

    private val _guardando = MutableStateFlow(false)
    val guardando: StateFlow<Boolean> = _guardando.asStateFlow()

    private val _eliminando = MutableStateFlow(false)
    val eliminando: StateFlow<Boolean> = _eliminando.asStateFlow()

    init {
        refrescar()
    }

    fun refrescar() {
        if (_sincronizando.value) return
        viewModelScope.launch {
            _sincronizando.value = true
            repository.refrescarUsuarios()
                .onFailure { throwable ->
                    _form.update {
                        it.copy(error = throwable.message ?: "No se pudieron sincronizar los usuarios")
                    }
                }
            _sincronizando.value = false
        }
    }

    fun nuevoUsuario() {
        _form.value = UsuarioForm()
    }

    fun editarUsuario(usuario: Usuario, usernameActual: String) {
        _form.value = UsuarioForm(
            esNuevo = false,
            username = usuario.username,
            nombre = usuario.nombre,
            rol = usuario.rol,
            esUsuarioActual = usuario.username == usernameActual,
        )
    }


    fun actualizarUsername(username: String) {
        // Sin espacios para que sea fácil de escribir al iniciar sesión
        _form.update { it.copy(username = username.replace(" ", ""), error = null) }
    }

    fun actualizarNombre(nombre: String) {
        _form.update { it.copy(nombre = nombre, error = null) }
    }

    fun actualizarRol(rol: RolUsuario) {
        _form.update { if (it.esUsuarioActual) it else it.copy(rol = rol) }
    }

    fun actualizarPassword(password: String) {
        _form.update { it.copy(password = password, error = null) }
    }

    // Devuelve true si el formulario pasó validaciones locales
    fun guardar(): Boolean {
        val form = _form.value
        val error = when {
            form.username.isBlank() -> "Ingrese el nombre de usuario"
            form.esNuevo && usuarios.value.any { it.username == form.username } -> "Ese nombre de usuario ya existe"
            form.nombre.isBlank() -> "Ingrese el nombre completo"
            form.esNuevo && form.password.length < 4 -> "La contraseña debe tener al menos 4 caracteres"
            !form.esNuevo && form.password.isNotEmpty() && form.password.length < 4 ->
                "La contraseña debe tener al menos 4 caracteres"
            else -> null
        }
        if (error != null) {
            _form.update { it.copy(error = error) }
            return false
        }

        val idExistente = if (!form.esNuevo) {
            usuarios.value.firstOrNull { it.username == form.username }?.id.orEmpty()
        } else {
            ""
        }

        viewModelScope.launch {
            _guardando.value = true
            try {
                Log.d("GUARDAR_DEBUG", "formNombre=${form.nombre}, idExistente=$idExistente")
                repository.guardarUsuario(
                    Usuario(
                        id = idExistente,
                        username = form.username,
                        nombre = form.nombre.trim(),
                        rol = form.rol,
                    ),
                    password = form.password.ifEmpty { null },
                )
            } catch (e: Exception) {
                _form.update {
                    it.copy(error = e.message ?: "Error al guardar el usuario")
                }
            } finally {
                _guardando.value = false
            }
        }
        return true
    }

    // El administrador no puede eliminarse a sí mismo
    fun eliminar() {
        val form = _form.value
        if (!form.esNuevo && !form.esUsuarioActual) {
            viewModelScope.launch {
                _eliminando.value = true
                try {
                    repository.eliminarUsuario(form.username)
                } catch (e: Exception) {
                    _form.update {
                        it.copy(error = e.message ?: "Error al eliminar el usuario")
                    }
                } finally {
                    _eliminando.value = false
                }
            }
        }
    }
}
