package com.android.sistemabodegaappandroid.session;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import com.android.sistemabodegaappandroid.LoginActivity;
import com.android.sistemabodegaappandroid.model.Usuario;

import java.io.IOException;
import java.security.GeneralSecurityException;
import com.android.sistemabodegaappandroid.db.DatabaseHelper;
import com.android.sistemabodegaappandroid.util.Permisos;

public class SessionManager {
    private static final String PREF_NAME = "SistemaBodegaSession";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_USER_ID = "userId";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_NOMBRE_COMPLETO = "nombreCompleto";
    private static final String KEY_ROLE_ID = "roleId";
    private static final String KEY_ROLE_NAME = "roleName";

    /** Milisegundos que se reutiliza la lectura de permisos del rol. */
    private static final long VIGENCIA_PERMISOS_MS = 2000;

    // Abrir las preferencias cifradas crea una MasterKey del keystore y levanta
    // Tink: son cientos de milisegundos, y se pagaban varias veces por pantalla
    // (una por cada destino de la barra inferior que consulta permisos). Una
    // sola instancia por proceso.
    private static volatile SharedPreferences prefCacheada;
    private static volatile DatabaseHelper dbCacheado;
    private static final Object CANDADO = new Object();
    private static int rolDePermisos = -1;
    private static String permisosDeRol = "";
    private static long leidosEn = 0L;

    private final SharedPreferences pref;
    private final SharedPreferences.Editor editor;
    private final Context context;

    public SessionManager(Context context) {
        this.context = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        pref = preferencias(this.context);
        editor = pref.edit();
    }

    /**
     * Preferencias cifradas compartidas por todas las pantallas del proceso.
     *
     * El costo está en la MasterKey y en cargar el archivo cifrado, no en leer
     * una clave. Compartir la instancia no relaja nada: el archivo en disco
     * sigue cifrado igual.
     */
    private static SharedPreferences preferencias(Context contexto) {
        SharedPreferences local = prefCacheada;
        if (local != null) {
            return local;
        }
        synchronized (CANDADO) {
            if (prefCacheada == null) {
                prefCacheada = abrirPreferenciasCifradas(contexto);
            }
            return prefCacheada;
        }
    }

    /** Ayudante de base compartido: abrir SQLite por pantalla también se nota. */
    private static DatabaseHelper baseDeDatos(Context contexto) {
        DatabaseHelper local = dbCacheado;
        if (local != null) {
            return local;
        }
        synchronized (CANDADO) {
            if (dbCacheado == null) {
                dbCacheado = new DatabaseHelper(contexto);
            }
            return dbCacheado;
        }
    }

    /**
     * Abre las preferencias de sesión cifradas con una MasterKey del keystore.
     *
     * El CU-01 paso 7 exige que la sesión no quede en disco en claro. Como las
     * preferencias cambian de nombre/almacenamiento al cifrarse, una sesión que
     * existiera en las preferencias planas anteriores no se migra: ese usuario
     * vuelve a la pantalla de login una sola vez, que es lo esperable.
     *
     * minSdk 30, así que no hace falta ninguna guarda por versión de Android.
     */
    private static SharedPreferences abrirPreferenciasCifradas(Context context) {
        try {
            MasterKey masterKey = new MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            return EncryptedSharedPreferences.create(
                    context,
                    PREF_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (GeneralSecurityException | IOException error) {
            // Sin keystore no hay sesión segura: se falla explícito en lugar de
            // degradar a preferencias en claro, que es justamente lo que se evita.
            throw new IllegalStateException(
                    "No se pudieron abrir las preferencias de sesión cifradas", error);
        }
    }

    public void createLoginSession(Usuario usuario) {
        editor.putBoolean(KEY_IS_LOGGED_IN, true);
        editor.putInt(KEY_USER_ID, usuario.getIdUsuario());
        editor.putString(KEY_USERNAME, usuario.getUsername());
        editor.putString(KEY_NOMBRE_COMPLETO, usuario.getNombreCompleto());
        editor.putInt(KEY_ROLE_ID, usuario.getIdRol());
        editor.putString(KEY_ROLE_NAME, usuario.getNombreRol() != null ? usuario.getNombreRol() : "");
        editor.apply();
    }

    public boolean isLoggedIn() {
        return pref.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    public int getUserId() {
        return pref.getInt(KEY_USER_ID, -1);
    }

    public String getUsername() {
        return pref.getString(KEY_USERNAME, "");
    }

    public String getNombreCompleto() {
        return pref.getString(KEY_NOMBRE_COMPLETO, "");
    }

    public int getRoleId() {
        return pref.getInt(KEY_ROLE_ID, -1);
    }

    public String getRoleName() {
        return pref.getString(KEY_ROLE_NAME, "");
    }

    /**
     * Indica si el usuario en sesion tiene privilegios de Administrador.
     *
     * Los permisos se leen de ROL por el id del rol guardado en la sesion, no
     * por su nombre: renombrar «Administrador» no debe cambiar lo que el rol
     * puede hacer, y un rol nuevo con el permiso marcado tiene que entrar.
     *
     * @return true solo si el rol de la sesion declara el permiso USUARIOS.
     */
    public boolean esAdministrador() {
        return tienePermiso(Permisos.USUARIOS);
    }

    /**
     * Indica si el rol del usuario en sesión tiene habilitado un módulo.
     *
     * Se consulta ROL.permisos en la base y no una copia en las preferencias:
     * el administrador puede cambiar los permisos de un rol y el efecto debe
     * notarse al abrir el módulo, sin volver a iniciar sesión. El id del rol sí
     * se guarda en la sesión porque no cambia.
     *
     * @param permiso token de {@link Permisos}.
     * @return true solo si hay sesión, el rol existe y declara ese permiso.
     */
    public boolean tienePermiso(String permiso) {
        int idRol = pref.getInt(KEY_ROLE_ID, -1);
        if (idRol <= 0) {
            return false;
        }
        return Permisos.tiene(permisosDelRol(idRol), permiso);
    }

    /**
     * Permisos del rol, con una ventana corta de reutilización.
     *
     * La barra inferior pregunta tres permisos y cada pantalla agrega los
     * suyos: eran cuatro o cinco consultas a disco por cada cambio de pantalla.
     * Con dos segundos de vigencia un cambio de permisos hecho por el
     * administrador se sigue viendo al instante al abrir otro módulo, sin pagar
     * la consulta en cada toque.
     */
    private String permisosDelRol(int idRol) {
        long ahora = SystemClock.elapsedRealtime();
        if (idRol == rolDePermisos && ahora - leidosEn < VIGENCIA_PERMISOS_MS) {
            return permisosDeRol;
        }
        synchronized (CANDADO) {
            if (idRol == rolDePermisos
                    && SystemClock.elapsedRealtime() - leidosEn < VIGENCIA_PERMISOS_MS) {
                return permisosDeRol;
            }
            permisosDeRol = baseDeDatos(context).getPermisosDeRol(idRol);
            rolDePermisos = idRol;
            leidosEn = SystemClock.elapsedRealtime();
            return permisosDeRol;
        }
    }

    public void logoutUser() {
        editor.clear();
        editor.apply();

        Intent intent = new Intent(context, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
    }
}
