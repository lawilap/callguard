package io.github.lawilap.callguard

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.geocoding.PhoneNumberOfflineGeocoder
import java.util.Locale

private fun parsed(num: String) = runCatching {
    PhoneNumberUtil.getInstance().parse(if (num.length == 10) "+1$num" else "+$num", "US")
}.getOrNull()

/** "San Jose, CA" for a US number, the country for others, "" if unknown. All offline. */
fun location(num: String): String = parsed(num)?.let {
    runCatching { PhoneNumberOfflineGeocoder.getInstance().getDescriptionForNumber(it, Locale.US) }.getOrNull()
}.orEmpty()

/** "(408) 555-1234", or "+44 20 7123 4567" for foreign numbers. */
fun pretty(num: String): String {
    if (num.isEmpty()) return "Private number"
    val p = parsed(num) ?: return num
    val u = PhoneNumberUtil.getInstance()
    return u.format(p, if (num.length == 10) PhoneNumberUtil.PhoneNumberFormat.NATIONAL else PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL)
}

/**
 * Opens the TruePeopleSearch result page for a US number in the browser. Deliberately a page the
 * user looks at, not a background fetch: the site puts a CAPTCHA in front of automated clients.
 */
fun openPeopleSearch(ctx: Context, num: String) {
    val q = "(${num.take(3)})${num.substring(3, 6)}-${num.drop(6)}"
    ctx.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.truepeoplesearch.com/resultphone?phoneno=" + Uri.encode(q)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
