package com.nuvio.app.features.nexosnotify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nuvio.app.core.prefs.NexosPrefs
import com.nuvio.app.core.prefs.NexosPrefsBackend
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.library.LibraryRepository
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object NexosNotifyAndroid {
    private const val CHANNEL_ID = "nexos_updates"

    fun ensurePrefs(context: Context) {
        if (NexosPrefs.backend != null) return
        NexosPrefs.backend = object : NexosPrefsBackend {
            private val sp = context.applicationContext.getSharedPreferences("nexos_prefs", Context.MODE_PRIVATE)
            override fun getString(key: String): String? = sp.getString(key, null)
            override fun putString(key: String, value: String) { sp.edit().putString(key, value).apply() }
        }
    }

    /** Liga o aviso no sistema e agenda a verificação periódica em segundo plano. */
    fun install(context: Context) {
        val app = context.applicationContext
        ensurePrefs(app)
        NexosNotificationCenter.systemNotifier = { n -> show(app, n) }
        val request = PeriodicWorkRequestBuilder<NexosNotifyWorker>(3, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        runCatching {
            WorkManager.getInstance(app)
                .enqueueUniquePeriodicWork("nexos_notify", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    fun show(context: Context, n: NexosNotification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Novidades do NEXOS", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pending = launch?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.nuvio.app.R.drawable.ic_notification_small)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(abs(n.id.hashCode()), notification) }
    }
}

class NexosNotifyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        NexosNotifyAndroid.ensurePrefs(applicationContext)
        NexosNotificationCenter.systemNotifier = { n -> NexosNotifyAndroid.show(applicationContext, n) }
        runCatching {
            AddonRepository.initialize()
            LibraryRepository.ensureLoaded()
        }
        // Espera os addons carregarem seus manifestos (até ~20 s).
        var waited = 0
        while (waited < 20 && AddonRepository.uiState.value.addons.none { it.manifest != null }) {
            delay(1000)
            waited++
        }
        runCatching { NexosNotificationChecks.runAll(minIntervalMs = 0L) }
        return Result.success()
    }
}
