package me.owdding.skyblockpv.config

import com.google.gson.JsonObject
import com.teamresourceful.resourcefulconfig.api.types.info.ResourcefulConfigLink
import com.teamresourceful.resourcefulconfigkt.api.ConfigKt
import me.owdding.lib.utils.config.AutoTranslated
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.command.SkyBlockPlayerSuggestionProvider.SuggestionTypes
import me.owdding.skyblockpv.feature.PartyFinderJoin
import java.util.function.UnaryOperator

object Config : ConfigKt("skyblockpv/config"), AutoTranslated {

    override val translationBase: String = "skyblockpv.config"
    override val name = Literal("SF PV")
    override val description = Literal("SkyFart Profile Viewer: NotEnoughUpdates' profile viewer, built on SkyBlockPV (v${SkyBlockPv.VERSION})")

    // This mod's repository, then the two projects it is built from
    override val links: Array<ResourcefulConfigLink> = arrayOf(
        ResourcefulConfigLink.create(
            "https://github.com/xeloh/SkyFart-Profile-Viewer",
            "code",
            Literal("GitHub"),
        ),
        ResourcefulConfigLink.create(
            "https://github.com/NotEnoughUpdates/NotEnoughUpdates",
            "code",
            Literal("NotEnoughUpdates"),
        ),
        ResourcefulConfigLink.create(
            "https://github.com/meowdding/skyblock-pv",
            "code",
            Literal("SkyBlockPV"),
        ),
    )

    init {
        category(DevConfig)
    }

    var profileSpying by autoBoolean(true)
    var profileChatClick by autoBoolean(true)
    var profileChatClickOther by autoBoolean(false)
    var currency by autoEnum(ConfigCurrency.USD)
    // Only used by SkyBlockPV's old layout, which the NEU window replaces
    var alignCategoryButtonsLeft by autoBoolean(true) { condition = { false } }
    var partyFinderMessage by autoEnum(PartyFinderJoin.State.OPEN_PV)
    var skillOverflow by autoBoolean(false)
    var displayScaling by autoBoolean(false) { condition = { false } }

    // NEU's "Page layout": the top tab order, as PvTab names. Edited on the NEU settings screen.
    var pageLayout by strings { condition = { false } }

    // The tab /pv opens on when Remember Last Tab is off or nothing was opened yet, as a PvTab name
    var defaultPage by string("MAIN") { condition = { false } }
    var rememberLastTab by autoBoolean(true)
    var autocompleteSources by autoEnums(value = SuggestionTypes.entries.toTypedArray())
    var replaceStatisticsButton by autoBoolean(true)

    // Profile data backend; empty uses the built-in SF PV Worker (PvAPI.DEFAULT_API_URL)
    var customApiUrl by autoString("")

    override val patches: Map<Int, UnaryOperator<JsonObject>> = mapOf(
        0 to UnaryOperator { json ->
            val state = if (json.get("partyFinderMessage")?.asBoolean ?: false) PartyFinderJoin.State.OPEN_PV else PartyFinderJoin.State.OFF
            json.addProperty("partyFinderMessage", state.name)
            json
        },
        1 to UnaryOperator { json ->
            val state = when (json.get("partyFinderMessage")?.asString?.uppercase() ?: "") {
                "OPEN_PV" -> PartyFinderJoin.State.OPEN_PV
                "BREAKDOWN" -> PartyFinderJoin.State.BREAKDOWN
                else -> PartyFinderJoin.State.OFF
            }
            json.addProperty("partyFinderMessage", state.name)
            json
        },
        2 to UnaryOperator { json ->
            if (json.get("currency").asString == "ZWL") {
                json.addProperty("currency", "ZWG")
            }
            json
        },
    )
    override val version get() = patches.size
}
