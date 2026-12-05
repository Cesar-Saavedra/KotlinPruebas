# Induztek – Registro de Terreno

Aplicación Android profesional desarrollada para registrar en terreno los **protocolos de mantenimiento** y las **pruebas eléctricas** de equipos eléctricos (transformadores, tableros, celdas de media tensión, etc.) instalados en las instalaciones de los clientes.

La aplicación opera en conjunto con un microservicio backend desarrollado en **Spring Boot** con base de datos **PostgreSQL**, desplegado en la nube (**Render**).

---

## 1. Nombre del Proyecto
- **Nombre de la App:** Induztek – Registro de Terreno

---

## 2. Integrantes del Grupo
- César Saavedra
- Emilio Rojo

---

## 3. Funcionalidades Principales

### Autenticación y Control de Roles
- **Login seguro:** Validación mediante API REST (con fallback local cifrado en Room con SHA-256).
- **Persistencia de sesión:** Mantiene la sesión activa hasta que el usuario decida cerrarla explícitamente.
- **Roles diferenciados:**
  - **Administrador:** Acceso completo a gestión de clientes, instalaciones, equipos, usuarios, revisión de historial y archivado/restauración de registros.
  - **Técnico:** Realización de nuevos registros de mantenimiento y pruebas eléctricas con validación por GPS y comparación con registros anteriores del mismo equipo.

### Módulo Técnico (Terreno)
- **Selección jerárquica:** Clientes, instalaciones y tipos de equipo desplegados en listas dependientes filtradas en tiempo real.
- **Verificación GPS (Radio de 100m):** Obliga al técnico a encontrarse a menos de 100 metros de la instalación geográfica del cliente, incluyendo opción de **Auto-detectar** instalación cercana.
- **Protocolos de Mantenimiento:** Evaluación de 7 componentes críticos (estado Bueno, Regular, Malo, N/A), observaciones detalladas y captura de **fotografía** (cámara o galería).
- **Pruebas Eléctricas:** Medición de resistencia de aislamiento, resistencia de contacto, voltaje de línea, corriente de carga y veredicto técnico (Aprobado, Observado, Rechazado).
- **Historial y Edición:** Consulta de registros anteriores, comparación con mediciones previas del equipo y edición de registros con trazabilidad de cambios.

### Módulo Administrador
- **Gestión de Clientes e Instalaciones:** Creación, edición y eliminación de clientes, sus instalaciones (con latitud/longitud) y tipos de equipo.
- **Gestión de Usuarios:** Creación, modificación de roles y contraseñas de técnicos y administradores.
- **Eliminación Lógica (Archivado):** Los registros archivados no se eliminan permanentemente, sino que pasan a una bandeja de **Archivados** mediante endpoints dedicados, con posibilidad de ser restaurados.

---

## 4. Endpoints Utilizados (API REST / Microservicio Spring Boot con PostgreSQL)

El backend se encuentra desplegado y alojado en **Render**:
- **URL Base:** `https://induztekbackend.onrender.com/`

### Resumen de Endpoints del Microservicio:
1. **Autenticación:**
   - `POST /api/auth/login` – Autenticación de usuarios (retorna token, id, username y rol).
2. **Usuarios:**
   - `GET /api/usuarios` – Obtener listado de usuarios.
   - `POST /api/usuarios` – Crear nuevo usuario.
   - `PUT /api/usuarios/{id}` – Actualizar usuario existente.
   - `DELETE /api/usuarios/{id}` – Eliminar usuario.
3. **Clientes e Instalaciones:**
   - `GET /api/clientes` – Listar clientes con instalaciones y tipos de equipo.
   - `POST /api/clientes` – Guardar o actualizar cliente e instalaciones.
   - `DELETE /api/clientes/{id}` – Eliminar cliente.
4. **Registros de Terreno (Mantenimientos y Pruebas):**
   - `GET /api/registros?archived=false` – Obtener registros activos.
   - `GET /api/registros?archived=true` – Obtener registros archivados.
   - `POST /api/registros` – Crear nuevo registro de terreno (mantenimiento o pruebas eléctricas).
   - `PUT /api/registros/{id}` – Actualizar registro existente.
5. **Archivado y Restauración:**
   - `PUT /api/registros/archive/{id}` – Archivar registro (eliminación lógica).
   - `PUT /api/registros/restore/{id}` – Restaurar registro archivado.

---

## 5. Pasos para Ejecutar

### Requisitos Técnicos
- **Android Studio** (versión reciente compatible con AGP 9.3).
- **Android SDK 37**.
- Dispositivo físico o emulador con **Android 8.1 (API 27) o superior**.

### Usuarios y Credenciales por Defecto
Al iniciar la aplicación por primera vez, se inicializan automáticamente los datos de prueba (incluyendo los clientes *Jumbo* y *Falabella*) con los siguientes usuarios:

| Rol | Usuario | Contraseña |
|---|---|---|
| **Administrador** | `admin` | `admin` |
| **Técnico** | `user` | `user` |

### Instrucciones de Ejecución
1. Clonar el repositorio del proyecto:
   ```bash
   git clone https://github.com/Cesar-Saavedra/KotlinPruebas.git
   ```
2. Abrir **Android Studio** y seleccionar **File → Open**, eligiendo la carpeta del proyecto clonado.
3. Esperar a que Gradle sincronice las dependencias.
4. Conectar un dispositivo físico con depuración USB habilitada o iniciar un emulador Android (con API 27+).
5. Hacer clic en el botón **Run ▶** (`Shift + F10`) en Android Studio.

---

## 6. Evidencias, Artefactos y Control de Versiones

### Código Fuente – App Móvil (Android)
- **Repositorio:** [GitHub - App Móvil (Kotlin / Compose)](https://github.com/Cesar-Saavedra/KotlinPruebas)
- **Historial de Commits:** En el repositorio se puede verificar la trazabilidad y autoría de los commits realizados de forma colaborativa por **César Saavedra** y **Emilio Rojo**.

### Código Fuente – Microservicio Backend (Spring Boot + PostgreSQL)
- **Repositorio Backend:** [GitHub - Microservicio Spring Boot](https://github.com/MiloRoNu/InduztekBackend) *(o repositorio correspondiente del microservicio)*.
- **Base de Datos:** PostgreSQL alojada en la nube (Render).
- **Trazabilidad:** El historial de commits refleja el desarrollo conjunto de los endpoints REST, seguridad, migraciones y conexión con PostgreSQL.

### APK Firmado y Llave de Firma (`.jks`)
- **APK Release Firmado:** Generado en `app/release/app-release.apk` (o `app/build/outputs/apk/release/app-release.apk`).
- **Llave de Firma (`firmaInduztek.jks`):** Generada mediante Android Studio (*Build → Generate Signed Bundle / APK*), ubicada de forma segura para la firma digital de la aplicación en producción.
