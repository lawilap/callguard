package io.github.lawilap.callguard

import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.util.Log

/** Android hands every incoming call from a non-contact to this service before it rings. */
class Screener : CallScreeningService() {
    override fun onScreenCall(d: Call.Details) {
        if (d.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(d, CallResponse.Builder().build())
            return
        }
        val app = applicationContext
        val db = Db.get(app)
        val cfg = Config()
        val num = normalize(d.handle?.schemeSpecificPart)
        val spam = db.spam(num)
        val stirFailed = d.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED
        val v = decide(num, stirFailed, spam, cfg)

        respondToCall(d, CallResponse.Builder().apply {
            if (v.block) {
                setDisallowCall(true).setRejectCall(true)
            }
        }.build())
        Log.i("CallGuard", "screened ${num.takeLast(4)} block=${v.block} (${v.reason})")
    }
}
