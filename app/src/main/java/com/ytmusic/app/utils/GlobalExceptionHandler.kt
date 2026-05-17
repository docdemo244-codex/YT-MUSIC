package com.ytmusic.app.utils

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlin.system.exitProcess

class GlobalExceptionHandler(private val context: Context) : Thread.UncaughtExceptionHandler {
    private val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        Log.e("Crash", "Crash detectado", throwable)
        
        // Reportar el error antes de morir
        try {
            ErrorReporter.reportError(context, "App ha fallado (Crash)", throwable)
            // Dar un poco de tiempo para que la notificación se envíe
            Thread.sleep(1000)
        } catch (e: Exception) {
            Log.e("Crash", "Error reportando crash", e)
        }

        defaultHandler?.uncaughtException(thread, throwable)
    }

    companion object {
        fun register(context: Context) {
            Thread.setDefaultUncaughtExceptionHandler(GlobalExceptionHandler(context))
        }
    }
}
