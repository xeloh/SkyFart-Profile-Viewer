package me.owdding.skyblockpv.api.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import me.owdding.skyblockpv.utils.json.getPathAs
import tech.thatgravyboat.skyblockapi.utils.extentions.asMap

data class HypixelPlayer(
    val socials: Map<Social, String>,
) {
    companion object {
        fun fromJson(json: JsonObject): HypixelPlayer {
            val social = json.getPathAs<JsonElement>("player.socialMedia.links")?.asMap { k, v -> Social.byName(k) to v.asString } ?: emptyMap()
            return HypixelPlayer(social)
        }
    }
}

enum class Social(val shouldCopy: Boolean = false) {
    YOUTUBE,
    DISCORD(true),
    TWITTER,
    HYPIXEL,
    TWITCH,
    TIKTOK,
    INSTAGRAM,
    UNKNOWN;

    companion object {
        fun byName(key: String): Social = entries.find { it.name.equals(key, true) } ?: UNKNOWN
    }
}
