package me.owdding.skyblockpv.api

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.mojang.authlib.GameProfile
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.api.data.HypixelPlayer
import me.owdding.skyblockpv.api.data.PlayerGuild
import me.owdding.skyblockpv.api.data.PlayerStatus
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.api.skills.farming.GardenProfile
import me.owdding.skyblockpv.data.museum.MuseumData
import me.owdding.skyblockpv.utils.Utils.mapInParallel
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedName
import java.util.*

enum class CachedApis(val api: CachedApi<*, *, *>) {
    GARDEN(GardenAPI),
    MUSEUM(MuseumAPI),
    STATUS(StatusAPI),
    PROFILE(ProfileAPI),
    PLAYER(PlayerAPI),
    GUILD(GuildAPI);

    private val formattedName = toFormattedName()
    override fun toString(): String = formattedName

    companion object {
        fun clearCaches() {
            entries.forEach { it.api.clearCache() }
        }
    }
}

object GardenAPI : CachedApi<SkyBlockProfile, GardenProfile, UUID>() {
    override fun path(data: SkyBlockProfile) = "/v2/skyblock/garden?profile=${data.id.id}"
    override fun decode(data: JsonObject, originalData: SkyBlockProfile) = GardenProfile.fromJson(data.getAsJsonObject("garden"))
    override fun getKey(data: SkyBlockProfile) = data.id.id
}

object MuseumAPI : CachedApi<SkyBlockProfile, MuseumData, String>() {
    override fun path(data: SkyBlockProfile) = "/v2/skyblock/museum?profile=${data.id.id}"
    override fun decode(data: JsonObject, originalData: SkyBlockProfile) = MuseumData.fromJson(originalData, data.getAsJsonObject("members"))
    override fun getKey(data: SkyBlockProfile) = data.id.id.toString() + ":" + data.userId

    override fun onDataLoaded(data: SkyBlockProfile, value: MuseumData) {
        data.recalculateNetworth()
    }
}

object StatusAPI : CachedApi<UUID, PlayerStatus, UUID>() {
    override fun path(data: UUID) = "/v2/status?uuid=$data"
    override fun decode(data: JsonObject, originalData: UUID) = PlayerStatus.fromJson(data)
    override fun getKey(data: UUID) = data
}

object GuildAPI : CachedApi<UUID, PlayerGuild, UUID>() {
    override fun path(data: UUID) = "/v2/guild?player=$data"
    override fun decode(data: JsonObject, originalData: UUID) = PlayerGuild.fromJson(data)
    override fun getKey(data: UUID) = data
}

object ProfileAPI : CachedApi<UUID, List<SkyBlockProfile>, UUID>() {

    override fun path(data: UUID) = "/v2/skyblock/profiles?uuid=$data"
    override fun decode(data: JsonObject, originalData: UUID) = (data.get("profiles")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray())
        .mapInParallel { element -> SkyBlockProfile.fromJson(element.asJsonObject, originalData) }
        .filterNotNull()

    override fun getKey(data: UUID) = data

    /**
     * Loads [gameProfile]'s profiles. A failed request goes to [onError] when given (with the reason, see
     * [PvApiException]), else to [handler] as an empty list.
     */
    fun getProfiles(
        gameProfile: GameProfile,
        intent: String,
        onError: ((Throwable) -> Unit)? = null,
        handler: (List<SkyBlockProfile>) -> Unit,
    ) = getDataAsync(gameProfile.id, intent) { result ->
        result
            .onSuccess(handler)
            .onFailure {
                SkyBlockPv.error("Failed to get profiles for: ${gameProfile.name} (${gameProfile.id})", it)
                if (onError != null) onError(it) else handler(listOf())
            }
    }
}

object PlayerAPI : CachedApi<UUID, HypixelPlayer, UUID>(Long.MAX_VALUE) {
    override fun path(data: UUID) = "/v2/player?uuid=$data"
    override fun decode(data: JsonObject, originalData: UUID): HypixelPlayer = HypixelPlayer.fromJson(data)
    override fun getKey(data: UUID) = data

    fun getPlayer(gameProfile: GameProfile, handler: (HypixelPlayer?) -> Unit) = getDataAsync(gameProfile.id, "cache") { result ->
        result
            .onSuccess(handler)
            .onFailure {
                SkyBlockPv.error("Failed to get player for: ${gameProfile.name} (${gameProfile.id})", it)
                handler(null)
            }
    }
}
