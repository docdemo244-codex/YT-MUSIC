package com.ytmusic.app.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.ytmusic.app.R

object ErrorReporter {
    private const val CHANNEL_ID = "app_errors"
    private const val NOTIFICATION_ID = 999

    fun init(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Errores de la App",
                NotificationManager.IMPORTANCE_HIGH
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun reportError(context: Context, title: String, error: Throwable) {
        val stackTrace = error.stackTraceToString()
        
        // Copiar al portapapeles automáticamente opcionalmente, 
        // pero mejor dar la opción en la notificación
        val clipboardIntent = Intent(context, ErrorCopyReceiver::class.java).apply {
            putExtra("log", stackTrace)
        }
        val pIntent = PendingIntent.getBroadcast(
            context, 0, clipboardIntent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(error.message ?: "Error desconocido")
            .setStyle(NotificationCompat.BigTextStyle().bigText(stackTrace))
            .addAction(android.R.drawable.ic_menu_edit, "Copiar Log", pIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }
}

class ErrorCopyReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val log = intent.getStringExtra("log") ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("App Error Log", log)
        clipboard.setPrimaryClip(clip)
        android.widget.Toast.makeText(context, "Log copiado al portapapeles", android.widget.Toast.LENGTH_SHORT).show()
    }
}
