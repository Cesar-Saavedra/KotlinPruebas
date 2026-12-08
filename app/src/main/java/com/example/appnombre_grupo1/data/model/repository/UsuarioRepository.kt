package com.example.appnombre_grupo1.data.model.repository

import android.content.Context
import com.example.appnombre_grupo1.data.model.RolUsuario
import com.example.appnombre_grupo1.data.model.Usuario
import com.example.appnombre_grupo1.data.remote.ApiService
import com.example.appnombre_grupo1.data.remote.dto.LoginRequestDto
import com.example.appnombre_grupo1.data.remote.dto.UsuarioDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.util.Log

// Los usuarios se guardan en la tabla "usuarios" (Room) y se sincronizan con la API REST (Retrofit).
class UsuarioRepository(
    context: Context,
    private val apiService: ApiService,
) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _usuarios = MutableStateFlow<List<Usuario>>(emptyList())
    val usuarios: StateFlow<List<Usuario>> = _usuarios.asStateFlow()
    // Username del usuario con sesión iniciada
    private val _sesion = MutableStateFlow(prefs.getString(KEY_SESION, null))
    val sesion: StateFlow<String?> = _sesion.asStateFlow()

    private val _sesionId = MutableStateFlow(prefs.getString(KEY_SESION_ID, null))
    val sesionId: StateFlow<String?> = _sesionId.asStateFlow()

    suspend fun refrescarUsuarios(): Result<Unit> {
        return try {
            val response = apiService.getUsuarios()
            if (!response.isSuccessful) {
                return Result.failure(Exception("Error al obtener usuarios (HTTP ${response.code()})"))
            }

            val remotos = response.body().orEmpty()
            _usuarios.value = remotos
                .map { dto ->
                    Usuario(
                        id = dto.id.orEmpty(),
                        username = dto.username,
                        nombre = dto.nombre.ifBlank { dto.username },
                        rol = dto.rol ?: RolUsuario.TECNICO,
                    )
                }
                .groupBy { it.username.trim().lowercase() }
                .map { (_, grupo) ->
                    grupo.firstOrNull { it.id.isNotBlank() } ?: grupo.first()
                }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Intenta autenticar remotamente con Retrofit; si la API no responde o falla, realiza autenticación local (Room)
    suspend fun autenticar(username: String, password: String): Usuario? {
        val trimmedUser = username.trim()
        return try {
            val response = apiService.login(LoginRequestDto(trimmedUser, password))
            if (!response.isSuccessful) return null

            val body = response.body() ?: return null
            val resolvedUsername = body.username ?: return null
            val resolvedRol = body.rol ?: return null
            val idUsuario = body.id.orEmpty()
            val nombre = body.name?.takeIf { it.isNotBlank() } ?: resolvedUsername

            Usuario(
                id = idUsuario,
                username = resolvedUsername,
                nombre = nombre,
                rol = resolvedRol,
            )
        } catch (_: Exception) {
            null
        }
    }
    fun guardarSesion(usuario: Usuario) {
        prefs.edit()
            .putString(KEY_SESION, usuario.username)
            .putString(KEY_SESION_ID, usuario.id)
            .putString(KEY_SESION_ROL, usuario.rol.name)
            .putString(KEY_SESION_NOMBRE, usuario.nombre)
            .apply()
        _sesion.value = usuario.username
        _sesionId.value = usuario.id
    }

    fun cerrarSesion() {
        prefs.edit()
            .remove(KEY_SESION)
            .remove(KEY_SESION_ID)
            .remove(KEY_SESION_ROL)
            .remove(KEY_SESION_NOMBRE)
            .apply()
        _sesion.value = null
        _sesionId.value = null
        _usuarios.value = emptyList()
    }

    fun obtenerRolSesion(): RolUsuario? {
        val rolGuardado = prefs.getString(KEY_SESION_ROL, null) ?: return null
        return runCatching { RolUsuario.valueOf(rolGuardado) }.getOrNull()
    }

    // Crea o actualiza un usuario en la API remota y luego actualiza Room
    suspend fun guardarUsuario(usuario: Usuario, password: String?) {
        val passwordParaApi = password?.takeIf { it.isNotBlank() }
        val esNuevo = usuario.id.isBlank() && _usuarios.value.none {
            it.username.equals(usuario.username, ignoreCase = true)
        }

        val idParaRuta = usuario.id.ifBlank { usuario.username }
        val usuarioDto = UsuarioDto(
            id = idParaRuta,
            username = usuario.username,
            nombre = usuario.nombre,
            rol = usuario.rol,
            password = passwordParaApi,
        )

        val resp = if (esNuevo) {
            apiService.crearUsuario(usuarioDto).also {
                Log.d("SYNC_USUARIO", "crearUsuario -> code=${it.code()}, ok=${it.isSuccessful}")
            }
        } else {
            apiService.actualizarUsuario(
                id = idParaRuta,
                currentUser = _sesion.value ?: "admin",
                usuarioDto = usuarioDto,
            ).also {
                Log.d("SYNC_USUARIO", "actualizarUsuario -> code=${it.code()}, ok=${it.isSuccessful}")
            }
        }

        if (resp.isSuccessful) {
            refrescarUsuarios()
        }

    }
    suspend fun eliminarUsuario(username: String) {
        val resp = apiService.eliminarUsuario(username)
        if (resp.isSuccessful) {
            _usuarios.value = _usuarios.value.filterNot {
                it.username.equals(username, ignoreCase = true)
            }
        }
    }

    private companion object {
        const val PREFS_NAME = "usuarios_prefs"
        const val KEY_SESION = "usuario_sesion"

        const val KEY_SESION_ID = "usuario_sesion_id"
        const val KEY_SESION_ROL = "usuario_sesion_rol"
        const val KEY_SESION_NOMBRE = "usuario_sesion_nombre"
    }
}
