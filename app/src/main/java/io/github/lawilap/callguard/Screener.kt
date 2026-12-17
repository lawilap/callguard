package io.github.lawilap.callguard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.util.Log
import kotlin.concurrent.thread

/** Android hands every incoming call from a non-contact to this service before it rings. */
class Screener : CallScreeningService() {
    override fun onScreenCall(d: Call.Details) {
        if (d.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(d, CallResponse.Builder().build())
            return
        }
        val app = applicationContext
        val db = Db.get(app)
        val cfg = loadConfig(app)
        val num = normalize(d.handle?.schemeSpecificPart)
        val spam = db.spam(num)
        val stirFailed = d.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED
        val v = decide(num, stirFailed, spam, db.rules(), cfg)

        respondToCall(d, CallResponse.Builder().apply {
            if (v.block) {
                if (cfg.silence) setSilenceCall(true) else setDisallowCall(true).setRejectCall(true)
            }
        }.build())
        Log.i("CallGuard", "screened ${num.takeLast(4)} block=${v.block} (${v.reason})")

        val detail = listOf(location(num), v.reason).filter { it.isNotBlank() }.joinToString(" · ")
        thread {
            db.addLog(num, v.block, v.reason)
            if (v.block) notifyBlocked(app, "Blocked ${pretty(num)}", detail, num.hashCode())
        }
    }
}

/** A quiet notice for a blocked call. Tapping it opens the app. */
fun notifyBlocked(ctx: Context, head: String, body: String, id: Int) {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("blocked", "Blocked calls", NotificationManager.IMPORTANCE_LOW))
    val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    nm.notify(id, Notification.Builder(ctx, "blocked")
        .setSmallIcon(android.R.drawable.sym_call_incoming)
        .setContentTitle(head).setContentText(body)
        .setContentIntent(open).setAutoCancel(true)
        .build())
}
