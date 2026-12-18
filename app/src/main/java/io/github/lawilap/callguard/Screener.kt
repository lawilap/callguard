package io.github.lawilap.callguard

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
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
        if (!v.block) Popup.show(app, num, pretty(num), detail, warn = spam != null)
        thread {
            db.addLog(num, v.block, v.reason)
            if (v.block) Popup.notify(app, "blocked", "Blocked ${pretty(num)}", detail, num.hashCode())
        }
    }
}

/** The caller card drawn over the ringing screen, with a notification as the fallback. */
object Popup {
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var app: Context? = null
    private var listener: Listener? = null

    private class Listener : TelephonyCallback(), TelephonyCallback.CallStateListener {
        var rang = false
        // Registration reports the current state at once, usually IDLE because the call has not
        // started ringing yet. So only a change *after* ringing takes the card down.
        override fun onCallStateChanged(state: Int) {
            if (state == TelephonyManager.CALL_STATE_RINGING) rang = true else if (rang) hide()
        }
    }

    fun show(ctx: Context, num: String, name: String, detail: String, warn: Boolean) {
        if (!Settings.canDrawOverlays(ctx)) {
            notify(ctx, "caller", name, detail, 1)
            return
        }
        hide()
        app = ctx
        val dp = ctx.resources.displayMetrics.density
        fun text(s: String, sp: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
            text = s; textSize = sp; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = (18 * dp).toInt()
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = 22 * dp
                setColor(if (warn) 0xFF8C1D18.toInt() else 0xFF1B1F2A.toInt())
            }
            addView(text(name, 22f, 0xFFFFFFFF.toInt(), bold = true))
            addView(text(detail, 15f, 0xE6FFFFFF.toInt()))
            if (num.length == 10) addView(text("Who is this?  Look up name ›", 16f, 0xFF9ECBFF.toInt(), bold = true).apply {
                setPadding(0, (14 * dp).toInt(), 0, (10 * dp).toInt()) // tall enough to hit while the phone rings
                setOnClickListener { hide(); runCatching { openPeopleSearch(ctx, num) } }
            })
            addView(text("CallGuard · tap to dismiss", 11f, 0x99FFFFFF.toInt()).apply { setPadding(0, (8 * dp).toInt(), 0, 0) })
        }
        val root = FrameLayout(ctx).apply {
            val m = (16 * dp).toInt()
            setPadding(m, 0, m, 0)
            addView(card)
            setOnClickListener { hide() }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.CENTER }
        ctx.getSystemService(WindowManager::class.java).addView(root, lp)
        view = root

        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            listener = Listener().also {
                ctx.getSystemService(TelephonyManager::class.java).registerTelephonyCallback(ctx.mainExecutor, it)
            }
        }
        main.postDelayed(::hide, 45_000) // backstop when we cannot see call state
    }

    fun hide() {
        main.removeCallbacksAndMessages(null)
        val ctx = app ?: return
        listener?.let { ctx.getSystemService(TelephonyManager::class.java).unregisterTelephonyCallback(it) }
        view?.let { runCatching { ctx.getSystemService(WindowManager::class.java).removeView(it) } }
        listener = null; view = null; app = null
    }

    fun notify(ctx: Context, channel: String, head: String, body: String, id: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            if (channel == "caller") NotificationChannel("caller", "Incoming caller info", NotificationManager.IMPORTANCE_HIGH)
            else NotificationChannel("blocked", "Blocked calls", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(id, Notification.Builder(ctx, channel)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(head).setContentText(body)
            .setContentIntent(open).setAutoCancel(true)
            .apply { if (channel == "caller") setTimeoutAfter(45_000) }
            .build())
    }
}
