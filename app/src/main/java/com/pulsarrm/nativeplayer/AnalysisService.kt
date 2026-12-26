package com.pulsarrm.nativeplayer

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import android.media.AudioManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections

/** Almacén y estado compartidos entre la interfaz y el servicio de análisis. */
object AnalysisCenter {
    @Volatile private var storeInstance: MusicAnalysisStore? = null

    fun store(context: Context): MusicAnalysisStore =
        storeInstance ?: synchronized(this) {
            storeInstance ?: MusicAnalysisStore(context.applicationContext).also { storeInstance = it }
        }

    val failed: MutableSet<Long> = Collections.synchronizedSet(HashSet<Long>())

    /** Última razón por la que el análisis se detuvo antes de terminar (ahorro de batería, etc.). */
    var stopReason by androidx.compose.runtime.mutableStateOf<String?>(null)

    @Volatile private var pendingQueue: List<MusicTrack> = emptyList()

    /**
     * La interfaz y el servicio viven en el mismo proceso: se entrega la lista completa de canciones,
     * con sus URI reales. Así también se analizan las importadas con el selector del sistema, que no
     * existen en MediaStore y antes se omitían en silencio.
     */
    fun enqueue(tracks: List<MusicTrack>) { pendingQueue = tracks }
    fun takeQueue(): List<MusicTrack> = pendingQueue.also { pendingQueue = emptyList() }
    var running by androidx.compose.runtime.mutableStateOf(false)
    var revision by androidx.compose.runtime.mutableIntStateOf(0)
}

/** Analiza Find Your Mood localmente y continúa con una notificación cuando la app pasa al fondo. */
class AnalysisService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        wakeLock = runCatching {
            (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PulsarRM:analysis")
                .apply { setReferenceCounted(false) }
        }.getOrNull()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopWork()
            return START_NOT_STICKY
        }

        val ids = intent?.getLongArrayExtra(EXTRA_TRACK_IDS)?.toList().orEmpty()
        if (ids.isEmpty()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        ensureChannel()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(0, ids.size, null),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
            )
        } catch (_: Exception) {
            AnalysisCenter.running = false
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startWork(ids)
        return START_NOT_STICKY
    }

    private fun startWork(allowedIds: List<Long>) {
        if (job?.isActive == true) return
        AnalysisCenter.running = true
        job = scope.launch {
            AnalysisCenter.stopReason = null
            try {
                val context = applicationContext
                val store = AnalysisCenter.store(context)
                // La interfaz entrega las canciones ya ordenadas (historial y fecha) con sus URI reales.
                val queued = AnalysisCenter.takeQueue()
                val selectedTracks = if (queued.isNotEmpty()) {
                    queued.filter { it.duration >= 3_000L }
                } else {
                    // Respaldo si no hubo cola en memoria: solo las que consulta MediaStore.
                    val byId = withContext(Dispatchers.IO) {
                        runCatching { MusicRepository.getTracks(context) }.getOrDefault(emptyList())
                    }.associateBy { it.id }
                    allowedIds.mapNotNull { byId[it] }.filter { it.duration >= 3_000L }
                }
                // Ya analizadas y sin cambios en el archivo (mismo tamaño): se reutiliza el resultado guardado.
                val pending = withContext(Dispatchers.IO) {
                    selectedTracks.filter {
                        it.id !in AnalysisCenter.failed && !(store.isCurrent(it) && store.sameFile(it.id, fileSize(context, it)))
                    }
                }
                val total = selectedTracks.size
                val alreadyDone = total - pending.size
                val next = java.util.concurrent.atomic.AtomicInteger(0)
                val finished = java.util.concurrent.atomic.AtomicInteger(0)
                // Con música sonando, un solo análisis: la reproducción tiene prioridad.
                val music = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val workers = if (Runtime.getRuntime().availableProcessors() >= 6) 2 else 1
                coroutineScope {
                    repeat(workers) { worker ->
                        launch(analysisDispatcher) {
                            while (isActive) {
                                if (worker > 0 && music.isMusicActive) { delay(2_000); if (next.get() >= pending.size) break; continue }
                                if (isPowerSaveOn()) {
                                    AnalysisCenter.stopReason = tr("Análisis pausado por el ahorro de batería.")
                                    break
                                }
                                val track = pending.getOrNull(next.getAndIncrement()) ?: break
                                updateNotification(alreadyDone + finished.get(), total, track.title)
                                // Mantiene la CPU despierta con la pantalla apagada; caduca sola si algo falla.
                                wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS)
                                // Un archivo problemático no debe cancelar el análisis de los demás.
                                val result = try {
                                    analyzeOne(context, track)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Throwable) {
                                    Log.w(TAG, "Falló el análisis de ${track.title}", error)
                                    null
                                }
                                if (result != null) store.put(result, fileSize(context, track)) else AnalysisCenter.failed.add(track.id)
                                if (finished.incrementAndGet() % 3 == 0) AnalysisCenter.revision += 1
                            }
                        }
                    }
                }
            } finally {
                runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
                AnalysisCenter.running = false
                AnalysisCenter.revision += 1
                runCatching { ServiceCompat.stopForeground(this@AnalysisService, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }
        }
    }

    private fun analyzeOne(context: Context, track: MusicTrack): TrackAnalysis? {
        val decoded = AudioDecoder.decodeSegment(context, track.uri, track.duration) { job?.isActive == true }
            ?: return null
        return AudioFeatures.analyze(track.id, track.duration, decoded.samples, decoded.sampleRate)
    }

    private fun fileSize(context: Context, track: MusicTrack): Long = runCatching {
        context.contentResolver.openAssetFileDescriptor(track.uri, "r")?.use { it.length } ?: -1L
    }.getOrDefault(-1L)

    /** Hilos propios con prioridad de fondo: nunca compiten de igual a igual con el audio ni con la interfaz. */
    private val analysisDispatcher = java.util.concurrent.Executors.newFixedThreadPool(2) { task ->
        Thread {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }.apply { name = "pulsar-analysis" }
    }.asCoroutineDispatcher()

    private fun isPowerSaveOn(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

    private fun stopWork() {
        val current = job
        if (current != null && current.isActive) {
            current.cancel()
        } else {
            AnalysisCenter.running = false
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopWork()
    }

    override fun onDestroy() {
        AnalysisCenter.running = false
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        scope.cancel()
        analysisDispatcher.close()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, tr("Análisis musical"), NotificationManager.IMPORTANCE_LOW).apply {
                    description = tr("Progreso del análisis local de tu música.")
                    setShowBadge(false)
                }
            )
        }
    }

    private fun updateNotification(done: Int, total: Int, title: String?) {
        runCatching {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(done, total, title))
        }
    }

    private fun buildNotification(done: Int, total: Int, title: String?): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, AnalysisService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(tr("Analizando tu música"))
            .setContentText(
                if (total > 0) done.toString() + tr(" de ") + total + tr(" canciones") + (title?.let { " · " + it } ?: "")
                else tr("Preparando…")
            )
            .setProgress(total, done.coerceAtMost(total), total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp)
            .addAction(0, tr("Pausar"), stop)
            .build()
    }

    companion object {
        private const val TAG = "PulsarAnalysis"
        private const val WAKE_LOCK_TIMEOUT_MS = 3 * 60 * 1000L
        private const val CHANNEL_ID = "pulsar_analysis"
        private const val NOTIFICATION_ID = 4107
        private const val ACTION_STOP = "com.pulsarrm.nativeplayer.action.STOP_ANALYSIS"
        private const val EXTRA_TRACK_IDS = "analysis_track_ids"

        /** Solo iniciar desde una pantalla visible, como exige Android para los servicios en primer plano. */
        fun start(context: Context, trackIds: LongArray): Boolean {
            if (trackIds.isEmpty()) return false
            return try {
                val intent = Intent(context, AnalysisService::class.java)
                    .putExtra(EXTRA_TRACK_IDS, trackIds)
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AnalysisService::class.java))
        }
    }
}
