package com.saviu.remap

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast

class BoostService : Service() {

    private var efeito: LoudnessEnhancer? = null
    private var db = 0
    private var falhas = 0
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("remap", MODE_PRIVATE) }

    // Reaplica o ganho, caso o Android ou outro app derrube o efeito
    private val reaplicar = object : Runnable {
        override fun run() {
            aplicar()
            handler.postDelayed(this, 3000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            prefs.edit().putInt("db", 0).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        // Se o Android reiniciar o servico, o intent vem nulo: usa o valor salvo
        db = prefs.getInt("db", 0).coerceIn(0, 15)

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("boost", "Volume extra", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "boost")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val parar = PendingIntent.getService(this, 0,
            Intent(this, BoostService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, builder
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Volume extra: +$db dB")
            .setContentText("Toque para desligar")
            .setContentIntent(parar)
            .setOngoing(true)
            .build())

        if (db == 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        handler.removeCallbacks(reaplicar)
        reaplicar.run()
        return START_STICKY
    }

    private fun aplicar() {
        try {
            val e = efeito ?: LoudnessEnhancer(0).also { efeito = it }
            e.setTargetGain(db * 100)
            e.enabled = true
            falhas = 0
        } catch (ex: Exception) {
            efeito?.release()
            efeito = null
            if (++falhas == 3) {
                Toast.makeText(this, "Seu celular não está aceitando o volume extra", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(reaplicar)
        efeito?.release()
        efeito = null
        super.onDestroy()
    }
}
