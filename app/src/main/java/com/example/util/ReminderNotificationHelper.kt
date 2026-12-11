package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.RecurringTransaction

object ReminderNotificationHelper {
    private const val CHANNEL_ID = "danaflow_recurring_reminders"
    private const val CHANNEL_NAME = "Pengingat Transaksi Berulang"
    private const val CHANNEL_DESC = "Pengingat tagihan, gaji, cicilan, dan transaksi terjadwal DanaFlow"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = CHANNEL_DESC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun notifyDueReminders(context: Context, dueRules: List<RecurringTransaction>) {
        if (dueRules.isEmpty() || !hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val first = dueRules.first()
        val title = if (dueRules.size == 1) {
            "Jadwal Jatuh Tempo: ${first.title}"
        } else {
            "${dueRules.size} Transaksi Terjadwal Jatuh Tempo"
        }
        val body = if (dueRules.size == 1) {
            "${first.transactionType.labelId} ${Formatters.formatRupiah(first.amount)} • ${first.nextDueFormatted}"
        } else {
            "${first.title} (${Formatters.formatRupiah(first.amount)}) & ${dueRules.size - 1} lainnya siap dicatat."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(4102, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun notifyAutoExecuted(context: Context, executedTitles: List<String>) {
        if (executedTitles.isEmpty() || !hasNotificationPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (executedTitles.size == 1) {
            "Transaksi otomatis \"${executedTitles.first()}\" telah dicatat sesuai jadwal."
        } else {
            "${executedTitles.size} transaksi terjadwal otomatis dicatat: ${executedTitles.take(2).joinToString(", ")}"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Transaksi Otomatis DanaFlow")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(4103, notification)
        } catch (_: SecurityException) {
        }
    }
}
