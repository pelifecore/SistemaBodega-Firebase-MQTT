package com.android.sistemabodegaappandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.view.ContextThemeWrapper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Login: la única acción de la pantalla tiene que quedar al alcance del pulgar.
 *
 * En la captura de 780x1688 px el botón quedaba a media pantalla con 300 dp
 * vacíos debajo. Acá se infla el layout a 390x844 dp (xhdpi) y se mide: el
 * botón tiene que empezar pasada la línea de 1180 px y conservar sus 56 dp.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xhdpi")
public class LoginPulgarTest {

    private View inflarLogin() {
        Context ctx = new ContextThemeWrapper(RuntimeEnvironment.getApplication(),
                R.style.Theme_SistemaBodegaAppAndroid);
        return LayoutInflater.from(ctx).inflate(R.layout.activity_login, null, false);
    }

    @Test
    public void elBotonDeIngresoQuedaEnElTercioInferior() {
        View login = inflarLogin();

        login.measure(
                View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1688, View.MeasureSpec.EXACTLY));
        login.layout(0, 0, 780, 1688);

        View btnLogin = login.findViewById(R.id.btnLogin);
        assertTrue("el login necesita su botón de ingreso", btnLogin != null);

        assertTrue("btnLogin.getTop()=" + btnLogin.getTop()
                        + " px: el botón queda en la mitad de la pantalla y no al alcance del pulgar",
                btnLogin.getTop() > 1180);
        assertEquals("el botón de ingreso conserva 56 dp (112 px a xhdpi)",
                112, btnLogin.getHeight());

        View cardNotice = login.findViewById(R.id.cardNotice);
        assertTrue("el aviso va debajo del botón, sin taparlo",
                cardNotice.getTop() >= btnLogin.getBottom());
    }
}
