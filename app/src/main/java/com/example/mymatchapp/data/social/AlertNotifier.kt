package com.example.mymatchapp.data.social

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
import com.example.mymatchapp.MainActivity
import com.example.mymatchapp.R

/**
 * Alertes système Matcho (messages, invitations, matchs, appels). Une notification par contact,
 * remplacée à chaque nouveau message et retirée dès que la conversation est lue.
 * Le contenu reste minimal : pseudo et aperçu, jamais de jeton ni d'identifiant interne visible.
 */
class AlertNotifier(private val context: Context) {

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannels(
                listOf(
                    NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH)
                        .apply { description = "Nouveaux messages de tes amis" },
                    NotificationChannel(CHANNEL_CALLS, "Appels vidéo", NotificationManager.IMPORTANCE_HIGH)
                        .apply { description = "Appels entrants de tes amis" },
                    NotificationChannel(CHANNEL_SOCIAL, "Amis et matchs", NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = "Invitations et matchs" },
                ),
            )
        }
    }

    fun show(alert: Alert) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val (channel, title, text) = when (alert) {
            is Alert.Message -> Triple(CHANNEL_MESSAGES, alert.name, alert.preview)
            is Alert.Call -> Triple(CHANNEL_CALLS, alert.name, "t'appelle en vidéo")
            is Alert.FriendRequest -> Triple(CHANNEL_SOCIAL, "Nouvelle invitation", "${alert.name} veut devenir ton ami")
            is Alert.Match -> Triple(CHANNEL_SOCIAL, "C'est un match ! 💘", "Toi et ${alert.name} vous êtes likés")
        }
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (alert is Alert.Message || alert is Alert.Match) putExtra(EXTRA_OPEN_CHAT, alert.peer)
        }
        val id = notificationId(alert)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_matcho)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(
                when (alert) {
                    is Alert.Message -> NotificationCompat.CATEGORY_MESSAGE
                    is Alert.Call -> NotificationCompat.CATEGORY_CALL
                    else -> NotificationCompat.CATEGORY_SOCIAL
                },
            )
            .setPriority(if (channel == CHANNEL_SOCIAL) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .apply { if (alert is Alert.Call) setTimeoutAfter(45_000) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    /** Retire l'alerte d'un contact (conversation lue). Un identifiant négatif vise l'appel de ce contact. */
    fun cancel(peer: Long) {
        val id = if (peer < 0) (-peer).toInt() * 4 + 3 else peer.toInt() * 4
        NotificationManagerCompat.from(context).cancel(id)
    }

    fun cancelAll() = NotificationManagerCompat.from(context).cancelAll()

    private fun notificationId(alert: Alert): Int = alert.peer.toInt() * 4 + when (alert) {
        is Alert.Message -> 0
        is Alert.FriendRequest -> 1
        is Alert.Match -> 2
        is Alert.Call -> 3
    }

    companion object {
        const val EXTRA_OPEN_CHAT = "matcho.open_chat"
        private const val CHANNEL_MESSAGES = "messages"
        private const val CHANNEL_CALLS = "calls"
        private const val CHANNEL_SOCIAL = "social"
    }
}
