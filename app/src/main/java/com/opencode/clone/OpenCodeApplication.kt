package com.opencode.clone

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Inicializa o armazenamento uma vez, quando o processo nasce. */
class OpenCodeApplication : Application() {
    lateinit var store: AppStore

    override fun onCreate() {
        super.onCreate()
        Graph.app = this
        store = AppStore(this)
        Notifier.ensureChannel(this)
    }
}

/** Acesso global às dependências (sem injeção, para manter simples). */
object Graph {
    lateinit var app: OpenCodeApplication
    val store: AppStore get() = app.store
}

/** Avisa quando uma resposta fica pronta com o app em segundo plano. */
object Notifier {
    private const val CHANNEL = "replies"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Respostas prontas", NotificationManager.IMPORTANCE_DEFAULT)
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    @SuppressLint("MissingPermission")
    fun done(ctx: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify((System.currentTimeMillis() % 100_000).toInt(), n)
    }
}
