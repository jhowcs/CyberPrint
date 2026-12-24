package com.cyberlap.btprint.print

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.cyberlap.btprint.MainActivity
import com.cyberlap.btprint.Prefs
import com.cyberlap.btprint.R
import java.io.IOException

/** A failure whose message is a translated string resource. */
class PrintException(val messageRes: Int) : IOException("print failure")

/** Turns a print error into translated text for the screen and a notification. */
object PrintFailure {
    private const val CHANNEL = "print_errors"

    /** System exception texts are English-only, so they go to the event log, not to the user. */
    fun message(ctx: Context, e: Throwable): String =
        ctx.getString((e as? PrintException)?.messageRes ?: R.string.err_printer)

    fun report(ctx: Context, jobLabel: CharSequence, e: Throwable): String {
        val msg = message(ctx, e)
        Prefs(ctx).lastError = msg
        notify(ctx, jobLabel, msg)
        return msg
    }

    fun notify(ctx: Context, jobLabel: CharSequence, msg: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel_errors), NotificationManager.IMPORTANCE_HIGH)
            )
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val text = "$jobLabel: $msg"
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(ctx.getString(R.string.notif_fail_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            nm.notify(msg.hashCode(), n)
        } catch (e: Exception) {
            Log.w("PrintFailure", "cannot post notification", e)
        }
    }
}
