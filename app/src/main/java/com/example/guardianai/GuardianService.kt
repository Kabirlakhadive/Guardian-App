package com.example.guardianai

import android.app.*
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.*
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.HttpURLConnection
import java.net.URL

class GuardianService : Service(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private lateinit var audioManager: AudioManager
    private var accelerometer: Sensor? = null
    private var toneGenerator: ToneGenerator? = null

    private var lastUpdate: Long = 0
    private var gForceThreshold = 8.0f // New default: 8G to ignore hand-shaking

    private val handler = Handler(Looper.getMainLooper())
    private val beepRunnable = object : Runnable {
        override fun run() {
            if (_isSirenActive.value) {
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
                toneGenerator?.startTone(ToneGenerator.TONE_SUP_ERROR, 250)
                
                // Add heavy vibration for maximum impact
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
                    vibrator.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                }

                handler.postDelayed(this, 400)
            }
        }
    }

    companion object {
        private val _isSirenActive = MutableStateFlow(false)
        val isSirenActive = _isSirenActive.asStateFlow()

        private val _sensitivity = MutableStateFlow(8.0f)
        val sensitivity = _sensitivity.asStateFlow()

        fun stopSiren() {
            _isSirenActive.value = false
        }

        fun updateSensitivity(value: Float) {
            _sensitivity.value = value
        }
    }

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)

        // Load saved sensitivity
        val prefs = getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
        _sensitivity.value = prefs.getFloat("sensitivity", 8.0f)

        createNotificationChannel()
        startForeground(1, createNotification("Guardian is active and protecting you."))

        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        // Observe sensitivity changes
        CoroutineScope(Dispatchers.Main).launch {
            sensitivity.collect {
                gForceThreshold = it
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]

            // Calculate G-force magnitude
            val gravity = 9.81f
            val gForce = kotlin.math.sqrt((x * x + y * y + z * z).toDouble()).toFloat() / gravity

            if (gForce > gForceThreshold) {
                val curTime = System.currentTimeMillis()
                if (curTime - lastUpdate > 1000) { // Debounce triggers
                    lastUpdate = curTime
                    if (!_isSirenActive.value) {
                        _isSirenActive.value = true
                        handler.post(beepRunnable)
                        updateNotification("EMERGENCY DETECTED! G-Force: ${"%.1f".format(gForce)}G")
                        bringAppToForeground()
                        makeEmergencyCall()
                    }
                }
            }
        }
    }

    private fun makeEmergencyCall() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val url = URL("https://glorifier-hammock-trio.ngrok-free.dev/call")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("ngrok-skip-browser-warning", "true")
                conn.doOutput = true

                val jsonInputString = "{\"to_phone\": \"+917559375437\", \"from_phone\": \"+19517206315\"}"
                
                conn.outputStream.use { os ->
                    val input = jsonInputString.toByteArray(Charsets.UTF_8)
                    os.write(input, 0, input.size)
                }

                val responseCode = conn.responseCode
                Log.d("GuardianService", "Emergency call response code: $responseCode")
                conn.disconnect()
            } catch (e: Exception) {
                Log.e("GuardianService", "Failed to trigger emergency call", e)
            }
        }
    }

    private fun updateNotification(content: String) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(1, createNotification(content, true))
    }

    private fun bringAppToForeground() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        
        // On newer Android versions, background activity starts are restricted.
        // We use the notification as the primary way to get the user's attention,
        // but try to start the activity for the flashing effect.
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // Log or handle the case where activity cannot be started
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "guardian_channel",
                "Guardian Service Channel",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Monitoring for sudden jerks and accidents"
                setSound(null, null) // We handle sound via ToneGenerator
                enableVibration(true)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(content: String, isEmergency: Boolean = false): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, "guardian_channel")
            .setContentTitle(if (isEmergency) "⚠️ GUARDIAN ALERT" else "Guardian AI")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setPriority(if (isEmergency) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_LOW)
            .setCategory(if (isEmergency) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .setOngoing(true)

        if (isEmergency) {
            builder.setFullScreenIntent(pendingIntent, true)
            builder.setColor(0xFFFF0000.toInt())
        }

        return builder.build()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        _isSirenActive.value = false
        handler.removeCallbacks(beepRunnable)
        sensorManager.unregisterListener(this)
        toneGenerator?.release()
    }
}
