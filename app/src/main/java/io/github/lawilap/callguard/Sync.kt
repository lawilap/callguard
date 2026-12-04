package io.github.lawilap.callguard

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Spam database = the FCC's public "Unwanted Calls" complaints, aggregated per caller number
 * by the FCC's own open-data server (Socrata). One keyless GET, ~110k numbers, ~7 MB.
 */
object Sync {
    private fun url(): String {
        val q = mapOf(
            "\$select" to "caller_id_number,count(*) as n,max(date_created) as last,max(type_of_call_or_messge) as kind",
            "\$where" to "issue='Unwanted Calls' and caller_id_number is not null and date_created > '${LocalDate.now().minusYears(2)}'",
            "\$group" to "caller_id_number",
            "\$limit" to "1000000",
        )
        return "https://opendata.fcc.gov/resource/3xyp-aqkj.csv?" +
            q.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
    }

    /** Downloads and swaps in the whole table. Returns how many numbers it now holds. */
    fun run(ctx: Context): Int {
        val rows = HashMap<Long, SpamInfo>(200_000)
        val c = URL(url()).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        try {
            c.inputStream.bufferedReader().forEachLine { line ->
                val (num, s) = parseFccLine(line) ?: return@forEachLine
                // The same number shows up typed several ways ("800-733-2767", "8007332767").
                rows.merge(num, s) { a, b -> SpamInfo(a.reports + b.reports, maxOf(a.last, b.last), a.kind.ifEmpty { b.kind }) }
            }
        } finally {
            c.disconnect()
        }
        // A short or broken response must not wipe a good table.
        check(rows.size > 1000) { "FCC returned only ${rows.size} rows" }
        Db.get(ctx).replaceSpam(rows)
        prefs(ctx).edit().putLong("lastSync", System.currentTimeMillis()).apply()
        return rows.size
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork() = try {
        Sync.run(applicationContext); Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}
