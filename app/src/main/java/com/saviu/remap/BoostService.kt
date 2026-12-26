package com.saviu.remap

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.IBinder
import android.widget.Toast

class BoostService : Service() {

    private var efeito: LoudnessEnhancer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        val db = (intent?.getIntExtra("db", 0) ?: 0).coerceIn(0, 15)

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
            .build())

        try {
            val e = efeito ?: LoudnessEnhancer(0).also { efeito = it }
            e.setTargetGain(db * 100)
            e.enabled = true
        } catch (ex: Exception) {
            Toast.makeText(this, "Seu celular não permite o volume extra", Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        efeito?.release()
        efeito = null
        super.onDestroy()
    }
}
