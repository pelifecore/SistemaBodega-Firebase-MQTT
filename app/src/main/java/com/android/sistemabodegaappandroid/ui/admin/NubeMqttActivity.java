package com.android.sistemabodegaappandroid.ui.admin;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.android.sistemabodegaappandroid.R;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.SSLSocketFactory;

public class NubeMqttActivity extends AppCompatActivity {

    // Variables Firebase
    private DatabaseReference dbRef;
    private EditText etFirebaseCodigo, etFirebaseDetalle;
    private ListView lvDatosFirebase;
    private ArrayAdapter<String> adapterFirebase;
    private ArrayList<String> listaRegistros;

    // Lanzador del escáner de códigos de barras
    private final ActivityResultLauncher<ScanOptions> scannerLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    etFirebaseCodigo.setText(result.getContents());
                    Toast.makeText(this, "Codigo escaneado: " + result.getContents(), Toast.LENGTH_SHORT).show();
                }
            });

    // Variables MQTT (puerto SSL 8883 para evitar bloqueos de red móvil + respaldo)
    private static final String BROKER_PRINCIPAL = "ssl://broker.hivemq.com:8883";
    private static final String BROKER_RESPALDO = "tcp://test.mosquitto.org:1883";
    private static final String TOPICO = "santotomas/bodega/alertas";
    private MqttClient mqttClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView tvEstadoMqtt, tvMensajesRecibidosMqtt;
    private EditText etMqttMensaje;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_nube_mqtt);

        // 1. Vincular vistas de Firebase
        etFirebaseCodigo = findViewById(R.id.etFirebaseCodigo);
        etFirebaseDetalle = findViewById(R.id.etFirebaseDetalle);
        ImageButton btnEscanearFirebase = findViewById(R.id.btnEscanearFirebase);
        Button btnEnviarFirebase = findViewById(R.id.btnEnviarFirebase);
        Button btnLeerFirebase = findViewById(R.id.btnLeerFirebase);
        lvDatosFirebase = findViewById(R.id.lvDatosFirebase);

        listaRegistros = new ArrayList<>();
        adapterFirebase = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, listaRegistros);
        lvDatosFirebase.setAdapter(adapterFirebase);

        dbRef = FirebaseDatabase.getInstance().getReference("solicitudes_bodega");

        btnEscanearFirebase.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Escanea el codigo de barras del producto");
            options.setBeepEnabled(true);
            options.setOrientationLocked(false);
            scannerLauncher.launch(options);
        });

        btnEnviarFirebase.setOnClickListener(v -> guardarEnFirebase());
        btnLeerFirebase.setOnClickListener(v -> leerDesdeFirebase());

        // 2. Vincular vistas de MQTT
        tvEstadoMqtt = findViewById(R.id.tvEstadoMqtt);
        tvMensajesRecibidosMqtt = findViewById(R.id.tvMensajesRecibidosMqtt);
        etMqttMensaje = findViewById(R.id.etMqttMensaje);
        Button btnEnviarMqtt = findViewById(R.id.btnEnviarMqtt);

        conectarMqtt();
        btnEnviarMqtt.setOnClickListener(v -> publicarMensajeMqtt());

        // 3. Botón volver a la pantalla anterior
        Button btnVolverNubeMqtt = findViewById(R.id.btnVolverNubeMqtt);
        btnVolverNubeMqtt.setOnClickListener(v -> finish());
    }

    // --- MÉTODOS FIREBASE ---
    private void guardarEnFirebase() {
        String codigo = etFirebaseCodigo.getText().toString().trim();
        String detalle = etFirebaseDetalle.getText().toString().trim();

        if (codigo.isEmpty() || detalle.isEmpty()) {
            Toast.makeText(this, "Completa codigo y detalle", Toast.LENGTH_SHORT).show();
            return;
        }

        String id = dbRef.push().getKey();
        Map<String, Object> registro = new HashMap<>();
        registro.put("codigo", codigo);
        registro.put("detalle", detalle);
        registro.put("timestamp", System.currentTimeMillis());

        if (id != null) {
            dbRef.child(id).setValue(registro)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Guardado en Firebase", Toast.LENGTH_SHORT).show();
                        etFirebaseCodigo.setText("");
                        etFirebaseDetalle.setText("");
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Error Firebase: " + e.getMessage(), Toast.LENGTH_LONG).show()
                    );
        }
    }

    private void leerDesdeFirebase() {
        dbRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                listaRegistros.clear();
                for (DataSnapshot item : snapshot.getChildren()) {
                    String codigo = item.child("codigo").getValue(String.class);
                    String detalle = item.child("detalle").getValue(String.class);
                    listaRegistros.add("Producto: " + codigo + " | " + detalle);
                }
                adapterFirebase.notifyDataSetChanged();
                Toast.makeText(NubeMqttActivity.this, "Cargados " + listaRegistros.size() + " registros", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(NubeMqttActivity.this, "Error lectura: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // --- MÉTODOS MQTT ---
    private void conectarMqtt() {
        runOnUiThread(() -> tvEstadoMqtt.setText("Estado MQTT: Conectando..."));
        executor.execute(() -> {
            if (!intentarConexion(BROKER_PRINCIPAL, true)) {
                intentarConexion(BROKER_RESPALDO, false);
            }
        });
    }

    private boolean intentarConexion(String brokerUrl, boolean usarSsl) {
        try {
            String clientId = "AndroidBodega_" + UUID.randomUUID().toString().substring(0, 8);
            mqttClient = new MqttClient(brokerUrl, clientId, new MemoryPersistence());

            MqttConnectOptions options = new MqttConnectOptions();
            options.setCleanSession(true);
            options.setAutomaticReconnect(true);
            options.setConnectionTimeout(10);
            if (usarSsl) {
                options.setSocketFactory(SSLSocketFactory.getDefault());
            }

            mqttClient.setCallback(new MqttCallback() {
                @Override
                public void connectionLost(Throwable cause) {
                    runOnUiThread(() -> tvEstadoMqtt.setText("Estado MQTT: Desconectado"));
                }

                @Override
                public void messageArrived(String topic, MqttMessage message) {
                    String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
                    runOnUiThread(() -> {
                        String actual = tvMensajesRecibidosMqtt.getText().toString();
                        if (actual.equals("Esperando mensajes...")) actual = "";
                        tvMensajesRecibidosMqtt.setText("[" + topic + "]: " + payload + "\n" + actual);
                    });
                }

                @Override
                public void deliveryComplete(IMqttDeliveryToken token) {}
            });

            mqttClient.connect(options);
            mqttClient.subscribe(TOPICO, 1);

            runOnUiThread(() -> tvEstadoMqtt.setText("Estado MQTT: Conectado (" + TOPICO + ")"));
            return true;
        } catch (Exception e) {
            runOnUiThread(() -> tvEstadoMqtt.setText("Error MQTT: " + e.getMessage()));
            return false;
        }
    }

    private void publicarMensajeMqtt() {
        String texto = etMqttMensaje.getText().toString().trim();
        if (texto.isEmpty()) {
            Toast.makeText(this, "Escribe un mensaje", Toast.LENGTH_SHORT).show();
            return;
        }

        executor.execute(() -> {
            try {
                if (mqttClient != null && mqttClient.isConnected()) {
                    MqttMessage msg = new MqttMessage(texto.getBytes(StandardCharsets.UTF_8));
                    msg.setQos(1);
                    mqttClient.publish(TOPICO, msg);
                    runOnUiThread(() -> {
                        etMqttMensaje.setText("");
                        Toast.makeText(this, "Mensaje enviado al broker", Toast.LENGTH_SHORT).show();
                    });
                } else {
                    runOnUiThread(() -> Toast.makeText(this, "Cliente MQTT no conectado", Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Error al publicar: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.execute(() -> {
            try {
                if (mqttClient != null && mqttClient.isConnected()) {
                    mqttClient.disconnect();
                    mqttClient.close();
                }
            } catch (Exception ignored) {}
        });
        executor.shutdown();
    }
}