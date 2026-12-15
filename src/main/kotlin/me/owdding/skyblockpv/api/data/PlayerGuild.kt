package me.owdding.skyblockpv.api.data

import com.google.gson.JsonObject

/** A player's guild from `/v2/guild`; [name] is null when they aren't in one. */
data class PlayerGuild(val name: String?) {

    companion object {
        fun fromJson(json: JsonObject): PlayerGuild {
            val guild = json.get("guild")?.takeIf { it.isJsonObject }?.asJsonObject
            return PlayerGuild(guild?.get("name")?.asString)
        }
    }
}
