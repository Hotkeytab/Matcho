package com.example.mymatchapp.data.social

import com.example.mymatchapp.ui.i18n.AppText
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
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
                    NotificationChannel(CHANNEL_MESSAGES, AppText.get(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH)
                        .apply { description = AppText.get(R.string.channel_messages_desc) },
                    NotificationChannel(CHANNEL_CALLS, AppText.get(R.string.call_channel), NotificationManager.IMPORTANCE_HIGH)
                        .apply { description = AppText.get(R.string.channel_calls_desc) },
                    NotificationChannel(CHANNEL_SOCIAL, AppText.get(R.string.channel_social), NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = AppText.get(R.string.channel_social_desc) },
                ),
            )
        }
    }

    fun show(alert: Alert, account: Long) {
        if (account <= 0) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val (channel, title, text) = when (alert) {
            is Alert.Message -> Triple(CHANNEL_MESSAGES, alert.name, alert.preview)
            is Alert.Call -> Triple(CHANNEL_CALLS, alert.name, AppText.get(if (alert.voice) R.string.call_incoming_voice else R.string.call_incoming_video))
            is Alert.FriendRequest -> Triple(CHANNEL_SOCIAL, AppText.get(R.string.alert_invite_title), AppText.get(R.string.alert_invite_text, alert.name))
            is Alert.Match -> Triple(CHANNEL_SOCIAL, AppText.get(R.string.alert_match_title), AppText.get(R.string.alert_match_text, alert.name))
            is Alert.Capture -> Triple(CHANNEL_MESSAGES, alert.name, AppText.get(R.string.notice_capture))
            is Alert.Reaction -> Triple(CHANNEL_SOCIAL, alert.name, AppText.get(R.string.notice_reacted_with, Reactions.glyph(alert.emoji)))
        }
        val id = notificationId(alert)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (alert is Alert.Message || alert is Alert.Match || alert is Alert.Capture || alert is Alert.Reaction) {
                val nonce = java.util.UUID.randomUUID().toString()
                val message = when (alert) {
                    is Alert.Message -> alert.messageId
                    is Alert.Reaction -> alert.messageId
                    else -> 0L
                }
                val value = "$nonce|$account|${alert.peer}|$message"
                context.getSharedPreferences(TARGETS, Context.MODE_PRIVATE).edit()
                    .putString(id.toString(), value).apply()
                action = OPEN
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_NONCE, nonce)
            }
        }
        val avatar = avatar(alert.name)
        val sender = Person.Builder().setName(alert.name).setIcon(IconCompat.createWithBitmap(avatar)).build()
        val style: NotificationCompat.Style = when (alert) {
            // Style conversation : photo ronde, nom en gras, aperçu du message (comme les messageries).
            is Alert.Message -> NotificationCompat.MessagingStyle(Person.Builder().setName(AppText.get(R.string.alert_you)).build())
                .addMessage(text, System.currentTimeMillis(), sender)
            else -> NotificationCompat.BigTextStyle().bigText(text)
        }
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_matcho)
            .setColor(BRAND)
            .setContentTitle(title)
            .setContentText(text)
            .setLargeIcon(avatar)
            .setStyle(style)
            .setSubText(
                when (alert) {
                    is Alert.Message -> AppText.get(R.string.alert_sub_message)
                    is Alert.Call -> AppText.get(if (alert.voice) R.string.call_voice else R.string.call_video)
                    is Alert.Match -> AppText.get(R.string.alert_sub_match)
                    is Alert.FriendRequest -> AppText.get(R.string.alert_sub_friends)
                    is Alert.Capture -> AppText.get(R.string.alert_sub_capture)
                    is Alert.Reaction -> AppText.get(R.string.alert_sub_reaction)
                },
            )
            .setShowWhen(true)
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
            .apply {
                if (alert is Alert.Call) setTimeoutAfter(45_000)
                if (alert is Alert.Message) alert.timeoutMs?.let { setTimeoutAfter(it) }
            }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    /** Pastille ronde au dégradé Matcho avec l'initiale (aucune photo privée copiée dans le système). */
    private fun avatar(name: String): Bitmap {
        val px = 160
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, px.toFloat(), px.toFloat(), intArrayOf(0xFFC2255C.toInt(), 0xFFD6336C.toInt(), 0xFFC2410C.toInt()), null, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(px / 2f, px / 2f, px / 2f, paint)
        val letter = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M"
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = px * 0.46f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(letter, px / 2f, px / 2f - (text.descent() + text.ascent()) / 2f, text)
        return bitmap
    }

    /** Retire l'alerte d'un contact (conversation lue). Un identifiant négatif vise l'appel de ce contact. */
    fun cancel(peer: Long) {
        val manager = NotificationManagerCompat.from(context)
        if (peer < 0) {
            manager.cancel((-peer).toInt() * SLOTS + 3)
        } else {
            manager.cancel(peer.toInt() * SLOTS)
            manager.cancel(peer.toInt() * SLOTS + 4)
            manager.cancel(peer.toInt() * SLOTS + 5)
        }
    }

    fun cancelAll() {
        context.getSharedPreferences(TARGETS, Context.MODE_PRIVATE).edit().clear().apply()
        NotificationManagerCompat.from(context).cancelAll()
    }

    private fun notificationId(alert: Alert): Int = alert.peer.toInt() * SLOTS + when (alert) {
        is Alert.Message -> 0
        is Alert.FriendRequest -> 1
        is Alert.Match -> 2
        is Alert.Call -> 3
        is Alert.Reaction -> 4
        is Alert.Capture -> 5
    }

    companion object {
        private const val OPEN = "com.example.mymatchapp.OPEN_NOTICE"
        private const val TARGETS = "matcho_alerts"
        private const val EXTRA_ID = "matcho.notice"
        private const val EXTRA_NONCE = "matcho.ticket"

        /** L'activité de lancement est publique. Seul un ticket privé à usage unique ouvre un fil. */
        fun consume(context: Context, intent: Intent?, owner: Long): ChatTarget? {
            if (intent?.action != OPEN || owner <= 0) return null
            return runCatching {
                val id = intent.getIntExtra(EXTRA_ID, -1).toString()
                val nonce = intent.getStringExtra(EXTRA_NONCE) ?: return null
                val prefs = context.getSharedPreferences(TARGETS, Context.MODE_PRIVATE)
                val values = prefs.getString(id, null)?.split('|') ?: return null
                if (values.size != 4 || values[0] != nonce || values[1].toLongOrNull() != owner) return null
                val peer = values[2].toLongOrNull()?.takeIf { it > 0 && it != owner } ?: return null
                val message = values[3].toLongOrNull()?.takeIf { it >= 0 } ?: return null
                prefs.edit().remove(id).apply()
                intent.removeExtra(EXTRA_NONCE)
                ChatTarget(owner, peer, message.takeIf { it > 0 })
            }.getOrNull()
        }

        private const val BRAND = 0xFFC2255C.toInt()
        /** Une alerte par contact et par type (message, invitation, match, appel, réaction). */
        private const val SLOTS = 6
        private const val CHANNEL_MESSAGES = "messages"
        private const val CHANNEL_CALLS = "calls"
        private const val CHANNEL_SOCIAL = "social"
    }
}
