package dji.sampleV5.aircraft.models

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.MutableLiveData
import dji.v5.common.callback.CommonCallbacks
import dji.v5.common.error.IDJIError
import dji.v5.manager.aircraft.payload.PayloadCenter
import dji.v5.manager.aircraft.payload.PayloadIndexType
import dji.v5.manager.aircraft.payload.listener.PayloadDataListener
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

class PayLoadDataVM : DJIViewModel() {
    companion object {
        private const val SENSOR_SERVER_URL = "http://192.168.2.36:5544/api/sensors"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val SCAN_INTERVAL_MS = 3000L
    }

    private val httpClient = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val registeredPorts = mutableSetOf<PayloadIndexType>()
    val receiveMessageLiveData = MutableLiveData<String>()

    private val payloadDataListener = PayloadDataListener {
        val newValueString = String(it)
        Log.d("MI_PRUEBA", "📥 [DATO RECIBIDO]: $newValueString")
        postSensorDataToServer(newValueString)
        receiveMessageLiveData.postValue(newValueString)
    }

    private fun postSensorDataToServer(json: String) {
        val request = Request.Builder()
            .url(SENSOR_SERVER_URL)
            .post(json.toRequestBody(JSON_MEDIA_TYPE))
            .build()
            
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("MI_PRUEBA", "❌ ERROR SERVIDOR: ${e.message}")
            }
            override fun onResponse(call: Call, response: Response) {
                Log.d("MI_PRUEBA", "✅ SERVIDOR OK: ${response.code}")
                response.close()
            }
        })
    }

    fun startAutoDetection() {
        mainHandler.removeCallbacksAndMessages(null)
        val scanRunnable = object : Runnable {
            override fun run() {
                val allManagers = PayloadCenter.getInstance().payloadManager
                val availablePorts = allManagers.keys
                
                if (availablePorts.isEmpty()) {
                    Log.w("MI_PRUEBA", "🔍 Buscando Payloads... (Ninguno detectado aún)")
                }

                for (port in availablePorts) {
                    if (!registeredPorts.contains(port)) {
                        val manager = allManagers[port]
                        manager?.addPayloadDataListener(payloadDataListener)
                        registeredPorts.add(port)
                        Log.d("MI_PRUEBA", "✅ AUTO-REGISTRADO EXITOSAMENTE en puerto: ${port.name}")
                    }
                }
                mainHandler.postDelayed(this, SCAN_INTERVAL_MS)
            }
        }
        mainHandler.post(scanRunnable)
        Log.d("MI_PRUEBA", "🚀 Auto-detección de Payloads iniciada")
    }

    fun initPayloadDataListener(type: PayloadIndexType) {
        // Ignoramos el puerto específico y activamos el escáner global
        startAutoDetection()
    }

    override fun onCleared() {
        super.onCleared()
        mainHandler.removeCallbacksAndMessages(null)
        val allManagers = PayloadCenter.getInstance().payloadManager
        for (port in registeredPorts) {
            allManagers[port]?.removePayloadDataListener(payloadDataListener)
        }
    }

    fun sendMessageToPayLoadSdk(byteArray: ByteArray) {
        // Enviar al primer puerto disponible por defecto
        registeredPorts.firstOrNull()?.let { port ->
            PayloadCenter.getInstance().payloadManager[port]?.sendDataToPayload(byteArray, object : CommonCallbacks.CompletionCallback {
                override fun onSuccess() { Log.d("MI_PRUEBA", "Enviado a PSDK") }
                override fun onFailure(error: IDJIError) { Log.e("MI_PRUEBA", "Error PSDK: $error") }
            })
        }
    }
}