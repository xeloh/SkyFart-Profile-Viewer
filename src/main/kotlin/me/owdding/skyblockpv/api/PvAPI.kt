package me.owdding.skyblockpv.api

import com.google.gson.JsonObject
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.config.Config
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.extentions.currentInstant
import tech.thatgravyboat.skyblockapi.utils.extentions.toLongValue
import tech.thatgravyboat.skyblockapi.utils.http.Http
import tech.thatgravyboat.skyblockapi.utils.json.Json
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * The profile data backend: a proxy that serves Hypixel's v2 API routes (`/v2/skyblock/profiles`, `/v2/player`,
 * `/v2/status`, `/v2/guild`, `/v2/skyblock/museum`, `/v2/skyblock/garden`) and adds the Hypixel API key itself, so requests need
 * no sign-in and are made straight away. Responses are Hypixel's own JSON.
 */
object PvAPI {

    /** The SF PV Cloudflare Worker; "Custom API URL" in the settings overrides it. */
    const val DEFAULT_API_URL = "https://neu-pv-api.neu-pv.workers.dev"

    /** The backend in use: the "Custom API URL" setting when set, else [DEFAULT_API_URL], without a trailing slash. */
    val baseUrl: String
        get() = Config.customApiUrl.trim().ifEmpty { DEFAULT_API_URL }.trimEnd('/')

    /**
     * GETs [endpoint] (a Hypixel v2 route with its query, e.g. `/v2/skyblock/profiles?uuid=...`) and returns the JSON
     * with the time it stops being fresh. Throws [PvApiException] with the reason when the backend refuses or fails.
     */
    suspend fun get(endpoint: String, intent: String? = null): Pair<JsonObject, Instant> {
        // Http.get always appends "?" + queries to the url, so the query must go in `queries`, never in the url itself
        // (else "?uuid=X" is sent as "?uuid=X?" and Hypixel answers "Malformed UUID")
        val route = endpoint.substringBefore('?')
        val queries = endpoint.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
            .associate { it.substringBefore('=') to it.substringAfter('=', "") }

        val response = Http.get(
            url = baseUrl + route,
            queries = queries,
            headers = mapOf(
                "User-Agent" to "SF-PV/${SkyBlockPv.VERSION}/${McClient.version}",
                "X-Intent" to (intent ?: "unknown"),
            ),
            handler = { this },
        )

        // Hypixel (and the Worker) answer errors as {"success":false,"cause":"..."}, sometimes with HTTP 200
        val json = runCatching { response.asJson<JsonObject>(Json.gson) }.getOrNull()
        val succeeded = json?.get("success")?.takeIf { it.isJsonPrimitive }?.asBoolean != false
        if (!response.isOk || json == null || !succeeded) {
            val cause = json?.get("cause")?.takeIf { it.isJsonPrimitive }?.asString
            val reason = when {
                cause != null -> "$cause (HTTP ${response.statusCode})"
                !response.isOk -> "HTTP ${response.statusCode} from the profile backend"
                else -> "The profile backend didn't return JSON"
            }
            SkyBlockPv.error("Failed to fetch $endpoint from $baseUrl: $reason")
            throw PvApiException(reason)
        }

        // A proxy may say how long its copy stays fresh; otherwise keep it for the usual cache time
        val expireTime = response.headers["X-Backend-Expire-In"]?.first()?.toLongValue() ?: CACHE_TIME
        return json to currentInstant() + expireTime.milliseconds
    }
}

/** A request the profile backend refused or answered with an error; [message] says why, for the player. */
class PvApiException(message: String) : RuntimeException(message) {

    companion object {
        /** Why [throwable] happened, for the player: the backend's reason when it gave one. */
        fun reason(throwable: Throwable?): String =
            generateSequence(throwable) { it.cause }.firstOrNull { it is PvApiException }?.message ?: throwable?.message ?: "Unknown error"
    }
}
