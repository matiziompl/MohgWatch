package com.mohgwatch.core.api

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * xDrip+ local broadcast and Web Service contract, checked against NightscoutFoundation/xDrip
 * (Intents.java, BroadcastGlucose.java, BgReading.java, WebServiceSgv.java, XdripWebService.java).
 */
object XDrip {
    const val PACKAGE = "com.eveningoutpost.dexdrip"
    const val ACTION_BG_ESTIMATE = "com.eveningoutpost.dexdrip.BgEstimate"
    const val EXTRA_BG_ESTIMATE = "com.eveningoutpost.dexdrip.Extras.BgEstimate"
    const val EXTRA_TIME = "com.eveningoutpost.dexdrip.Extras.Time"
    const val EXTRA_SLOPE_NAME = "com.eveningoutpost.dexdrip.Extras.BgSlopeName"

    // Without "Open Web Service" xDrip+ binds 127.0.0.1 only and needs no api-secret for loopback.
    const val LATEST_URL = "http://127.0.0.1:17580/sgv.json?count=3"
    const val HISTORY_URL = "http://127.0.0.1:17580/sgv.json?count=300&brief_mode=Y"

    /** xDrip+ shows LOW below 40 and HIGH from 400; calibrated paths clamp to 39..400, so HIGH arrives as 400. */
    const val LOW_BELOW = 40f
    const val HIGH_FROM = 400f
    const val FUTURE_TOLERANCE_MS = 2 * 60_000L
    const val MATCH_TOLERANCE_MS = 2_000L
    private const val MAX_VALUE = 600.0
    private const val ERROR_MARKER = 38.0 // BgReading.BG_READING_ERROR_VALUE, sent with hidden slope "9"
    private const val HIDDEN_SLOPE = "9"

    enum class SenderCheck { VERIFIED, FOREIGN, UNKNOWN }

    /** Android shares the sender only if it opted in; xDrip+ does not, so UNKNOWN needs Web Service confirmation. */
    fun checkSender(sentFromPackage: String?): SenderCheck = when (sentFromPackage) {
        null -> SenderCheck.UNKNOWN
        PACKAGE -> SenderCheck.VERIFIED
        else -> SenderCheck.FOREIGN
    }

    sealed interface Parsed {
        data class Valid(val reading: GlucoseReading) : Parsed
        data class Invalid(val reason: String) : Parsed
    }

    /** Validates one value from a broadcast or sgv.json; trend names follow Dexcom (DoubleUp … DoubleDown). */
    fun reading(mgdl: Double?, timestamp: Long?, slopeName: String?, nowMillis: Long): Parsed {
        // xDrip+ omits BgEstimate when its noise block suppresses the value.
        if (mgdl == null) return Parsed.Invalid("missing_value")
        if (timestamp == null || timestamp <= 0L) return Parsed.Invalid("missing_time")
        if (!mgdl.isFinite() || mgdl <= 0.0 || mgdl > MAX_VALUE) return Parsed.Invalid("value_out_of_range")
        if (mgdl == ERROR_MARKER && slopeName == HIDDEN_SLOPE) return Parsed.Invalid("xdrip_error_marker")
        if (timestamp > nowMillis + FUTURE_TOLERANCE_MS) return Parsed.Invalid("future_time")
        val value = mgdl.roundToInt().toFloat()
        return Parsed.Valid(GlucoseReading(value, TrendArrow.fromDexcomName(slopeName), timestamp,
            isHigh = value >= HIGH_FROM, isLow = value < LOW_BELOW))
    }

    /** Raw values near the sensor range are logged so LOW/HIGH handling can be checked on a real sensor. */
    fun isBoundary(mgdl: Double): Boolean = mgdl <= 45.0 || mgdl >= 395.0

    /** Both the broadcast Time and sgv.json date come from BgReading.timestamp; the tolerance is only a guard. */
    fun matches(candidate: GlucoseReading, entry: GlucoseReading): Boolean =
        abs(candidate.timestamp - entry.timestamp) <= MATCH_TOLERANCE_MS

    private val listAdapter = Moshi.Builder().build().adapter(List::class.java)

    /** Parses sgv.json (Nightscout entries emulation); invalid entries are skipped, malformed JSON throws. */
    fun parseSgv(json: String, nowMillis: Long): List<GlucoseReading> {
        val entries = listAdapter.fromJson(json) ?: throw IOException("Empty sgv.json")
        return entries.mapNotNull { entry ->
            val item = entry as? Map<*, *> ?: return@mapNotNull null
            val parsed = reading((item["sgv"] as? Number)?.toDouble(), (item["date"] as? Number)?.toLong(),
                item["direction"] as? String, nowMillis)
            (parsed as? Parsed.Valid)?.reading
        }.distinctBy { it.timestamp }.sortedBy { it.timestamp }
    }
}

/** Reads the local xDrip+ Web Service; failures return null so they never block broadcast handling. */
class XDripWebService(
    private val diagnostic: (String, String) -> Unit = { _, _ -> },
    // Tests inject a fake transport.
    private val get: suspend (String) -> String = ::httpGet
) {
    suspend fun readings(url: String, nowMillis: Long = System.currentTimeMillis()): List<GlucoseReading>? {
        val started = System.nanoTime()
        val endpoint = if (url == XDrip.HISTORY_URL) "history" else "latest"
        return try {
            XDrip.parseSgv(get(url), nowMillis).also {
                diagnostic("XDRIP_WS_RESULT", "endpoint=$endpoint entries=${it.size} durationMs=${(System.nanoTime() - started) / 1_000_000L}")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            diagnostic("XDRIP_WS_ERROR", "endpoint=$endpoint cause=${error.javaClass.simpleName} durationMs=${(System.nanoTime() - started) / 1_000_000L}")
            null
        }
    }

    private companion object {
        val client: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS).build()
        }

        suspend fun httpGet(url: String): String = withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body?.string() ?: throw IOException("Empty body")
            }
        }
    }
}
