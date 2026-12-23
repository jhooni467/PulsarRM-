package com.pulsarrm.nativeplayer

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

class PulsarApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashDiagnostics.install(this)
        L10nLoader.load(this)
    }
}

/** Captura el último cierre inesperado para que se pueda copiar desde Ajustes al volver a abrir. */
object CrashDiagnostics {
    private const val PREFS = "pulsar_diagnostics"
    private const val KEY_LAST_CRASH = "last_crash"
    private const val KEY_LAST_CRASH_AT = "last_crash_at"
    private const val TAG = "PulsarRM-Crash"

    @Volatile private var installed = false

    @Synchronized
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val report = buildString {
                    appendLine(tr("PulsarRM+ · cierre inesperado"))
                    appendLine(tr("Fecha: {0}", timestamp))
                    appendLine(tr("Android: {0} (API {1})", Build.VERSION.RELEASE, Build.VERSION.SDK_INT))
                    appendLine(tr("Dispositivo: {0} {1}", Build.MANUFACTURER, Build.MODEL))
                    appendLine(tr("Hilo: {0}", thread.name))
                    appendLine()
                    append(error.stackTraceToString())
                }.takeLast(MAX_REPORT_CHARS)
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_LAST_CRASH, report)
                    .putString(KEY_LAST_CRASH_AT, timestamp)
                    .commit()
                Log.e(TAG, "Se guardó el último cierre inesperado.", error)
            }
            if (previous != null) previous.uncaughtException(thread, error)
            else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    fun readLastCrash(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_CRASH, null).orEmpty()

    fun clearLastCrash(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_LAST_CRASH)
            .remove(KEY_LAST_CRASH_AT)
            .apply()
    }

    private const val MAX_REPORT_CHARS = 12_000
}
