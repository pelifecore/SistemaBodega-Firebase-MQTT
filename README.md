# Bodega Express — Sistema de Gestión de Bodega

Aplicación Android **nativa en Java** para que una bodega de barrio lleve el control de su
inventario en el propio teléfono. El caso que la origina es el **Mercadito P&P**, un almacén real:
varios empleados con responsabilidades distintas, mercadería que entra y sale a diario y la
necesidad de saber qué hay, cuánto vale y quién movió cada cosa.

Proyecto académico de Programación Android (**IEI-093**).

## Qué es y qué no es

- **Es** una app de inventario **local**: los datos viven en SQLite dentro del teléfono, con
  usuarios, roles y permisos, y funciona sin conexión salvo el mapa de la empresa.
- **No es** un sistema en la nube: no hay servidor, ni API, ni sincronización entre teléfonos. Dos
  dispositivos tienen dos inventarios distintos.
- **No** usa Room, Kotlin ni backend: SQLite directo con `SQLiteOpenHelper`, Java puro y Activities
  clásicas.

## Qué hace

| Ámbito | Función |
| --- | --- |
| Acceso | Inicio de sesión con usuario y contraseña; la sesión queda cifrada en el dispositivo y sobrevive a cerrar la app |
| Usuarios y roles | Alta, edición y baja de usuarios; roles con permisos por módulo (usuarios, productos, categorías, proveedores, movimientos, informes) |
| Catálogo | Productos con SKU único, código de barras, categoría, proveedor, precio y stock; búsqueda por nombre o SKU; semáforo de stock bajo |
| Movimientos | Entrada y salida de stock con cantidad, documento y motivo; la salida se rechaza si supera el stock disponible |
| Escáner | Lectura de código de barras con la cámara, con registro directo de entrada o salida sin salir de la cámara |
| Informes | Informe de stock con filtros por categoría y estado, historial general de movimientos y exportación del informe a PDF (Descargas o, si el sistema no deja, el almacenamiento de la app) |
| Módulos de apoyo | Categorías y proveedores, con validación de RUT |
| Empresa | Ubicación del local en un mapa embebido y ruta en Google Maps |

## Cómo está organizada

Todo el código vive en un solo paquete, `com.android.sistemabodegaappandroid`, ordenado por
responsabilidad:

- **Pantallas**: `Activity` en la raíz del paquete o en `ui/`, cada una con su layout en `res/layout`.
- **Datos**: `db/DatabaseHelper` (esquema, migraciones y consultas de usuarios, roles y categorías),
  `db/ProductoDao` (productos y movimientos) y `db/ProveedorDao` (proveedores).
- **Modelo**: POJOs en `model/`, leídos a mano desde `Cursor`. Sin anotaciones ni ORM.
- **Sesión y permisos**: `session/SessionManager` (preferencias cifradas) y `util/Permisos`,
  `util/AccesoModulo`, `util/ReglasAdmin`.
- **Soporte de interfaz**: `util/BarraInferior` (barra de cinco destinos), `util/EdgeToEdgeInsets`,
  `util/FormatoMoneda` y los adaptadores de `ui/adapter/`.

## Dónde va cada cosa

Guía para agregar o mover funcionalidad sin inventar una arquitectura nueva. La columna derecha es
el archivo que ya hace eso hoy y sirve de molde.

| Necesidad | Dónde va |
| --- | --- |
| Pantalla nueva | Una `Activity` (raíz del paquete si es principal, `ui/` si es secundaria), su layout en `res/layout`, sus textos en `res/values/strings.xml` y su entrada en `AndroidManifest.xml` con `parentActivityName` apuntando a `MainActivity` |
| Sumar un destino a la barra inferior | `util/BarraInferior.enlazar` (son cinco huecos; el permiso del rol los oculta sin reordenar) |
| Sumar un módulo al menú "Más" | `MainActivity.intentDeModulo` y la fila correspondiente en `ui/MasActivity` |
| Proteger una pantalla por permiso | `AccesoModulo.permitido(...)` al inicio de `onCreate`, con el token nuevo declarado en `util/Permisos` |
| Consulta de productos o movimientos | Método nuevo en `db/ProductoDao`, reusando `SELECT_CON_JOINS` y argumentos parametrizados |
| Consulta de proveedores | `db/ProveedorDao` |
| Consulta de usuarios, roles o categorías | `db/DatabaseHelper` (esas tablas no tienen DAO propio); si la lista se pinta sola, seguir el par `observarX()` / `refrescarX()` con `LiveData` y executor |
| Diálogo | Layout `dialog_*.xml` inflado con `MaterialAlertDialogBuilder`, sobrescribiendo el botón positivo para validar sin cerrar: ver `ui/MovimientoStockDialog` y `ui/admin/RolesFragment` |
| Lista nueva | Adaptador en `ui/adapter/`: `ListAdapter` + `DiffUtil` si el modelo ya existe, `RecyclerView.Adapter` simple si no |
| Validación de formulario | En el `guardar()` de la pantalla; si la regla se repite, en `util/` como método estático (`util/ReglasAdmin` es el ejemplo) |
| Contraseñas y sesión | `util/PasswordUtils` y `session/SessionManager` |
| Compartir un archivo generado | `res/xml/file_paths.xml` + `FileProvider` con `FLAG_GRANT_READ_URI_PERMISSION`: ver `ui/InformesActivity.mostrarDialogoPdfDescargado` |
| Datos de demostración | `util/DemoSeeder` (solo siembra con la base vacía) |
| Dinero y fechas | `util/FormatoMoneda` para pesos sin decimales; el formato de fecha canónico es `yyyy-MM-dd HH:mm:ss` en UTC y lo comparten los DAO y las migraciones |

## Mapa de pantallas

`LoginActivity` es el único punto de entrada. Con sesión abierta se entra directo al panel
(`MainActivity`); sin sesión, cualquier pantalla vuelve al login.

Desde el panel y la barra inferior se llega a cinco destinos: **Inicio** (`MainActivity`),
**Productos** (`ProductosActivity`), **Escanear** (`BarcodeScannerActivity`), **Informes**
(`InformesActivity`) y **Más** (`MasActivity`). Desde "Más" se abren categorías, proveedores,
usuarios y roles (`ui/admin/UserRoleAdminActivity`, con dos pestañas), la ubicación de la empresa y
el cierre de sesión.

Del catálogo se abre el formulario de producto (`ProductoFormActivity`, alta y edición en la misma
pantalla) y el diálogo de movimiento (`ui/MovimientoStockDialog`). El escáner puede devolver el
código al formulario o abrir el diálogo de movimiento ya preseleccionado.

## Requisito → dónde se implementa

| Requisito | Implementación |
| --- | --- |
| CU-01 / RF-01 Iniciar sesión | `LoginActivity` + `DatabaseHelper.autenticar` (PBKDF2) + `SessionManager.createLoginSession` |
| CU-02 / RF-02 Cerrar sesión | `ui/MasActivity.mostrarDialogoCerrarSesion` + `SessionManager.logoutUser` |
| CU-03 / RF-03 Registrar producto | `ProductoFormActivity.guardar` + `ProductoDao.insertarProductoConStockInicial` (alta y stock inicial en una transacción) |
| RF-04 / RF-05 Consultar y buscar | `ProductosActivity` + `DatabaseHelper.observarProductos` (LiveData + executor) |
| RF-07 Modificar producto | `ProductoFormActivity.guardarEdicion` + `ProductoDao.updateProducto` |
| RF-08 Deshabilitar producto | `ProductoDao.updateProductoEstado` + interruptor de deshabilitados en `ProductosActivity` |
| CU-04 / CU-05 Entradas y salidas | `ui/MovimientoStockDialog` + `ProductoDao.actualizarStock` (transaccional) + columnas `documento` y `motivo` |
| RF-19 / RF-22 Informe de stock | `ui/InformesActivity` + `ProductoDao.getInformeProductos` |
| RF-20 Escaneo por código de barras | `ui/BarcodeScannerActivity` (ZXing `DecoratedBarcodeView`) + `ProductoDao.getProductoByCodigoBarrasIncluyendoInactivos` |
| RF-21 Historial de movimientos | `ui/InformesActivity` (pestaña Historial) + `ProductoDao.getHistorialMovimientosGeneral` |
| RF-24 Ubicación de la empresa | `ui/UbicacionEmpresaActivity` (mapa embebido, intent `geo:` y ruta en Maps) |
| CU-09 Categorías | `CategoriasActivity` + `DatabaseHelper.observarCategoriasActivas` |
| CU-11 / CU-12 Proveedores | `ProveedoresActivity`, `ProveedorFormActivity`, `ProveedorDao` |
| CU-27 / RF-27 Usuarios y roles | `ui/admin/UsuariosFragment`, `ui/admin/RolesFragment`, `ui/admin/UserRoleAdminActivity` |
| RF-27 Permisos por rol | `DatabaseHelper.getPermisosDeRol` + `Permisos.tiene` + `AccesoModulo.permitido` |

## Dependencias

Las del módulo `app` se declaran como alias del *version catalog*
[`gradle/libs.versions.toml`](gradle/libs.versions.toml); `app/build.gradle.kts` no fija versiones
por su cuenta.

| Dependencia | Versión | Para qué |
| --- | --- | --- |
| `com.android.application` (AGP) | 9.3.0 | Plugin de aplicación Android |
| `androidx.appcompat` | 1.8.0 | `AppCompatActivity` y compatibilidad de temas |
| `com.google.android.material` | 1.14.0 | Material 3: toolbar, `TextInputLayout`, `MaterialSwitch`, FAB, radios |
| `androidx.activity` (`activity-ktx`) | 1.13.0 | API de Activity que usan los componentes |
| `androidx.constraintlayout` | 2.2.2 | Layouts de las pantallas |
| `androidx.lifecycle` (`lifecycle-livedata`) | 2.6.2 | Listas reactivas (productos, categorías, proveedores, usuarios) |
| `androidx.security` (`security-crypto`) | 1.1.0 | Sesión cifrada en `SessionManager` |
| `com.journeyapps` (`zxing-android-embedded`) | 4.3.0 | Cámara y decodificación del código de barras |
| `junit` | 4.13.2 | Pruebas unitarias |
| `org.robolectric` | 4.17 | Pruebas de SQLite y layouts sobre la JVM, sin dispositivo |
| `androidx.test.ext:junit` | 1.3.0 | Pruebas instrumentadas |
| `androidx.test.espresso:espresso-core` | 3.7.0 | Pruebas instrumentadas |

Hay dos versiones que no están en el catálogo porque no son dependencias del módulo: el plugin
`org.gradle.toolchains.foojay-resolver-convention` 1.0.0 (`settings.gradle.kts`) y la JVM del
daemon de Gradle, fijada en 17 en `gradle/gradle-daemon-jvm.properties`.

Decisiones que conviene saber antes de agregar dependencias:

- **No hay Room.** El acceso a datos es SQLite directo con `SQLiteOpenHelper` y `Cursor`; el
  esquema se versiona a mano en `DatabaseHelper`.
- **No hay Kotlin.** El módulo es Java puro: las tareas `compileDebugKotlin` salen `NO-SOURCE`.
- **Los repositorios se resuelven solo en `settings.gradle.kts`** (`FAIL_ON_PROJECT_REPOS`): un
  bloque `repositories {}` dentro de un módulo rompe la configuración.

## Compilar y ejecutar

| Componente | Versión | Nota |
| --- | --- | --- |
| JDK | 17 para el daemon de Gradle | Fijado en `gradle/gradle-daemon-jvm.properties`; el *launcher* puede ser más nuevo (probado con 21) |
| Gradle | 9.6.0 | Va en el wrapper (`./gradlew`): no hace falta instalarlo |
| Android SDK Platform | `platforms;android-37.0` | `compileSdk = 37` |
| Android SDK Build-Tools | `build-tools;37.0.0` | Plataforma de compilación |
| Java del código | 11 | `compileOptions` de `app/build.gradle.kts`; no hay toolchain de `javac` declarado |
| Android en el dispositivo | API 30 o superior | `minSdk 30`, `targetSdk 37` |

`local.properties` con la ruta del SDK **no se versiona**:

```bash
printf 'sdk.dir=/ruta/a/tu/Android/Sdk\n' > local.properties
```

Si el proyecto se abre en Android Studio, el IDE genera ese archivo solo.

```bash
./gradlew :app:assembleDebug        # APK de depuración
./gradlew :app:testDebugUnitTest    # pruebas en la JVM, sin dispositivo
./gradlew :app:assembleRelease      # APK de entrega, firmado si hay claves
```

El APK de depuración queda en `app/build/outputs/apk/debug/` y se instala con
`adb install -r <archivo>.apk`. Para firmar la entrega, `app/build.gradle.kts` lee cuatro
propiedades de `local.properties` (`release.storeFile`, `release.storePassword`, `release.keyAlias`,
`release.keyPassword`): sin ellas el *release* compila igual, solo que sin firmar. La clave privada
no está en el repositorio.

## Instalar el APK

La entrega publicada está en
**[releases/latest](https://github.com/samueleduardobuguenovega-lang/SistemaBodegaAppAndroid/releases/latest)**:
descargar `Bodega-1.9.apk`, abrirlo en el teléfono y aceptar la instalación de origen desconocido
cuando Android la pida. No hace falta compilar nada.

Entrar con **`admin` / `admin`**: el usuario se crea en la primera apertura, sobre la base local del
teléfono.

Antes de instalar sobre una versión anterior, conviene copiar el archivo `sistema_bodega.db` del
dispositivo: la app aplica migraciones al abrir.

## Base de datos

SQLite local, archivo `sistema_bodega.db`, **versión 9**. Seis tablas (`ROL`, `USUARIO`,
`CATEGORIA`, `PROVEEDOR`, `PRODUCTO`, `MOVIMIENTO`) e índices por SKU, por código de barras y por
producto en el movimiento.

Las migraciones son incrementales e idempotentes: cada `ALTER TABLE` consulta antes
`PRAGMA table_info`, así que repetir un paso no rompe nada y un fallo a medias se reintenta en el
arranque siguiente. Si al abrir falta un permiso en un rol, la reparación corre sola.

| Versión | Cambio |
| --- | --- |
| v4 | `MOVIMIENTO.id_proveedor`: proveedor de la entrada |
| v5 | `ROL.permisos`, con relleno de los roles existentes |
| v6 | `PRODUCTO.codigo_barras` (único cuando se informa) y `unidad_medida` |
| v7 | Índices de SKU, código de barras y movimiento; fechas ordenables |
| v8 | `MOVIMIENTO.documento` y `MOVIMIENTO.motivo` |
| v9 | `INFORMES` agregado a `ROL.permisos` de los roles que ya operan inventario |

Las migraciones que tocan datos se pueden reproducir sin dispositivo, contra SQLite real:

```bash
python3 tools/simular_migracion_v5.py          # ROL.permisos y su relleno
python3 tools/simular_reparacion_permisos.py   # base marcada como migrada sin la columna
python3 tools/simular_migracion_v8.py          # documento y motivo sin perder movimientos
python3 tools/simular_migracion_v9.py          # permiso de informes en los roles existentes
```

## Usuarios de prueba

La primera apertura crea la base, siembra tres roles (Administrador, Operador y Vendedor, con
permisos distintos) y el usuario **`admin` / `admin`**.

Si la base está vacía, `util/DemoSeeder` carga además datos de demostración: `supervisor`/`3333`
(administradora), `bodega`/`2222`, `cajero`/`1111` y `temporal`/`4444` (inactivo), con categorías,
proveedores, productos y movimientos de ejemplo.

## Pruebas

```bash
./gradlew :app:testDebugUnitTest
```

**215 pruebas en 37 clases**, sin necesidad de dispositivo. Una parte verifica estructura y
contratos leyendo el propio fuente (métodos, columnas, textos, y también el orden del guardado del
PDF en `InformePdfTest`); otra comprueba lógica pura (hash de contraseñas, formato de moneda,
reglas de permisos y de administración); y 16 clases corren con **Robolectric** contra SQLite real:
informe con filtros, historial con el nombre del producto, rechazo de una salida mayor al stock y la
migración v8 → v9.

Robolectric sí abre `Activity`, pero solo actividades de prueba que envuelven un layout: las
pantallas reales no se levantan en la JVM porque `SessionManager` usa preferencias cifradas, que
necesitan el keystore del teléfono. Por eso el recorrido completo de pantallas se prueba en un
dispositivo, y las migraciones que tocan datos se pueden reproducir con los scripts de `tools/`.

## Límites conocidos

- Un solo inventario por teléfono: no hay sincronización ni respaldo automático.
- El mapa y la ruta necesitan conexión; el resto de la app funciona sin internet.
- La base no está cifrada: la contraseña va hasheada con PBKDF2, pero los datos de inventario
  quedan legibles en el almacenamiento de la app.
- El recorrido de pantallas se valida en un dispositivo, no en integración continua.
