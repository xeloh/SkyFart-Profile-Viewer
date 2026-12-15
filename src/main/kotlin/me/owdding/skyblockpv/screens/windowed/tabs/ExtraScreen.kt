package me.owdding.skyblockpv.screens.windowed.tabs

import com.mojang.authlib.GameProfile
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.extensions.shorten
import me.owdding.lib.extensions.toReadableTime
import me.owdding.skyblockpv.api.GuildAPI
import me.owdding.skyblockpv.api.PvApiException
import me.owdding.skyblockpv.api.SkillAPI
import me.owdding.skyblockpv.api.SkillAPI.getSkillLevel
import me.owdding.skyblockpv.api.data.PlayerGuild
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.repo.SlayerCodecs
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.time.Duration.Companion.milliseconds

/**
 * NotEnoughUpdates' "Extra" page (`ExtraPage`): four columns of aligned stats over `pv_extra`.
 * As in NEU, the guild is only looked up when its row is clicked, so opening the page costs no extra request.
 */
class ExtraScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseWindowedPvScreen("EXTRA", gameProfile, profile) {

    override val tab: PvTab = PvTab.EXTRA
    override val neuPage: Boolean get() = true

    private sealed interface GuildState {
        data object NotLoaded : GuildState
        data object Loading : GuildState
        data class Loaded(val guild: PlayerGuild) : GuildState
        data class Failed(val reason: String) : GuildState
    }

    private var guild: GuildState = GuildAPI.getCached(gameProfile.id)?.let(GuildState::Loaded) ?: GuildState.NotLoaded

    override fun create(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y

        val stats = Stats(profile)

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                NeuRender.texture(graphics, NeuRender.PV_EXTRA, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)
                val tooltip = stats.render(graphics, left, top, mouseX, mouseY) + renderGuild(graphics, left, top, mouseX, mouseY)
                if (tooltip.isNotEmpty()) graphics.setComponentTooltipForNextFrame(McFont.self, tooltip, mouseX, mouseY)
            },
        )

        // The guild row's Load button; renderGuild draws its text
        val button = Button()
        button.setSize(WIDTH, Y_OFFSET)
        button.setPosition(left + X_START, top + GUILD_Y - 1)
        button.withTexture(null)
        button.withRenderer(WidgetRenderer { _, _, _ -> })
        button.withCallback { loadGuild(button) }
        button.visible = guild !is GuildState.Loaded
        addRenderableWidget(button)
    }

    private fun loadGuild(button: Button) {
        if (guild is GuildState.Loading || guild is GuildState.Loaded) return
        guild = GuildState.Loading
        GuildAPI.getDataAsync(gameProfile.id, "guild") { result ->
            guild = result.fold(
                onSuccess = { GuildState.Loaded(it) },
                onFailure = { GuildState.Failed(PvApiException.reason(it)) },
            )
            button.visible = guild !is GuildState.Loaded
        }
    }

    /** The guild row under "Joined": a Load button, then the guild's name. Returns its tooltip when hovered. */
    private fun renderGuild(graphics: GuiGraphicsExtractor, left: Int, top: Int, mouseX: Int, mouseY: Int): List<Component> {
        val x = left + X_START
        val y = top + GUILD_Y
        val hovered = NeuRender.isWithin(mouseX, mouseY, x - 1, y - 2, WIDTH + 2, Y_OFFSET + 1)
        val loadColor = if (hovered) TextColor.YELLOW else TextColor.WHITE

        val (value, tooltip) = when (val guild = guild) {
            GuildState.NotLoaded -> Text.of("Load", loadColor) to listOf(Text.of("Click to load the guild", TextColor.GRAY))
            GuildState.Loading -> Text.of("Loading...", TextColor.WHITE) to emptyList()
            is GuildState.Failed -> Text.of("ERROR", TextColor.DARK_RED) to listOf(
                Text.of(guild.reason, TextColor.RED),
                Text.of("Click to try again", TextColor.GRAY),
            )
            // Long names are shrunk to fit the row, so the tooltip has them at full size
            is GuildState.Loaded -> {
                val name = Text.of(guild.guild.name ?: "No Guild", TextColor.WHITE)
                name to if (guild.guild.name == null) emptyList() else listOf(Text.of("Guild: ", TextColor.AQUA).append(name.copy()))
            }
        }
        // Until a guild is loaded the value is a button, so it gets an outline to not read as a guild's name
        val label = Text.of("Guild", TextColor.AQUA)
        if (guild is GuildState.Loaded) {
            NeuRender.alignedString(graphics, label, value, x, y, WIDTH)
        } else {
            NeuRender.alignedString(graphics, label, Component.empty(), x, y, WIDTH)
            val buttonX = x + WIDTH - GUILD_BUTTON_WIDTH
            NeuRender.bubble(graphics, buttonX, y - 2, GUILD_BUTTON_WIDTH, Y_OFFSET + 1, hovered && guild !is GuildState.Loading)
            NeuRender.centeredScaledMaxWidth(graphics, value, buttonX + GUILD_BUTTON_WIDTH / 2f, y + 4f, GUILD_BUTTON_WIDTH - 6, -1)
        }
        return if (hovered) tooltip else emptyList()
    }

    /** Everything ExtraPage shows, computed once per page build. */
    private class Stats(profile: SkyBlockProfile) {
        val rows = mutableListOf<Row>()

        class Row(val column: Int, val y: Int, val label: Component, val value: String, val tooltip: List<Component>)

        private fun add(column: Int, top: Boolean, index: Int, label: String, color: Int, value: String, tooltip: List<Component> = emptyList()) {
            rows += Row(column, (if (top) Y_TOP else Y_BOTTOM) + Y_OFFSET * index, Text.of(label, color), value, tooltip)
        }

        init {
            // Column 0: money, join date; fairy souls and averages
            val bank = profile.bank
            add(0, true, 0, "Bank Balance", TextColor.GOLD, bank?.let { (it.profileBank + it.soloBank).shorten() } ?: "Unknown")
            add(0, true, 1, "Purse", TextColor.GOLD, profile.currency?.purse?.shorten() ?: "Unknown")
            if (profile.firstJoin > 0) {
                val since = (System.currentTimeMillis() - profile.firstJoin).milliseconds
                val joined = JOIN_DATE.format(Instant.ofEpochMilli(profile.firstJoin).atZone(ZoneId.systemDefault()))
                add(
                    0, true, 2, "Joined", TextColor.AQUA, "${since.toReadableTime(maxUnits = 1)} ago",
                    listOf(Text.of("Joined: ", TextColor.AQUA).append(Text.of(joined, TextColor.WHITE))),
                )
            }

            add(0, false, 0, "Fairy Souls", TextColor.LIGHT_PURPLE, "${profile.fairySouls}")

            if (profile.skill.isNotEmpty()) {
                val levels = AVERAGE_SKILLS.map { id ->
                    val skill = SkillAPI.getSkill(id)
                    val exp = profile.skill["SKILL_$id"] ?: 0L
                    val level = getSkillLevel(skill, exp, profile)
                    val maxed = skill.data.skillLevels.isNotEmpty() && level >= skill.maxLevel(profile)
                    level to if (maxed) 0f else SkillAPI.getProgressToNextLevel(skill, exp, profile).coerceIn(0f, 1f)
                }
                val average = levels.sumOf { (level, progress) -> (level + progress).toDouble() } / levels.size
                val trueAverage = levels.sumOf { (level, _) -> level.toDouble() } / levels.size
                add(0, false, 1, "AVG Skill Level", TextColor.RED, "${floor(average * 10) / 10}")
                add(0, false, 2, "True AVG Skill Level", TextColor.RED, "${floor(trueAverage * 10) / 10}")
            }

            val slayers = SLAYERS.mapNotNull { id ->
                val repo = SlayerCodecs.data.values.find { it.id == id } ?: return@mapNotNull null
                val exp = profile.slayer[id]?.exp ?: 0L
                repo.getLevel(exp).coerceAtMost(repo.maxLevel) to exp
            }
            val averageSlayer = if (slayers.isEmpty()) 0.0 else slayers.sumOf { it.first.toDouble() } / slayers.size
            add(0, false, 3, "AVG Slayer Level", TextColor.RED, "${floor(averageSlayer * 10) / 10}")
            add(0, false, 4, "Total Slayer XP", TextColor.RED, slayers.sumOf { it.second }.shorten())

            // Column 1: auctions; slayer kills
            val auctions = profile.auctionStats
            add(1, true, 0, "Auction Bids", TextColor.DARK_PURPLE, "${auctions["bids"] ?: 0}")
            add(1, true, 1, "Highest Bid", TextColor.DARK_PURPLE, (auctions["highest_bid"] ?: 0).shorten())
            add(1, true, 2, "Auctions Won", TextColor.DARK_PURPLE, "${auctions["won"] ?: 0}")
            add(1, true, 3, "Auctions Created", TextColor.DARK_PURPLE, "${auctions["created"] ?: 0}")
            add(1, true, 4, "Gold Spent", TextColor.DARK_PURPLE, (auctions["gold_spent"] ?: 0).shorten())
            add(1, true, 5, "Gold Earned", TextColor.DARK_PURPLE, (auctions["gold_earned"] ?: 0).shorten())

            // boss_kills_tier_N is tier N + 1
            fun kills(slayer: String, tier: Int) = "${profile.slayer[slayer]?.bossKillsTier?.get(tier - 1) ?: 0}"
            add(1, false, 0, "Revenant T3", TextColor.DARK_AQUA, kills("zombie", 3))
            add(1, false, 1, "Revenant T4", TextColor.DARK_AQUA, kills("zombie", 4))
            add(1, false, 2, "Revenant T5", TextColor.DARK_AQUA, kills("zombie", 5))
            add(1, false, 3, "Tarantula T3", TextColor.DARK_AQUA, kills("spider", 3))
            add(1, false, 4, "Tarantula T4", TextColor.DARK_AQUA, kills("spider", 4))

            // Column 2: milestones and fishing; more slayer kills
            add(2, true, 0, "Ores Mined", TextColor.GREEN, "${profile.petMilestones["ores_mined"] ?: 0}")
            add(2, true, 1, "Sea Creatures Killed", TextColor.GREEN, "${profile.petMilestones["sea_creatures_killed"] ?: 0}")
            val fished = profile.miscFishData.itemsFished
            add(2, true, 3, "Items Fished", TextColor.GREEN, "${fished.total}")
            add(2, true, 4, "Treasures Fished", TextColor.GREEN, "${fished.treasure}")
            add(2, true, 5, "Large Treasures", TextColor.GREEN, "${fished.largeTreasure}")

            add(2, false, 0, "Sven T3", TextColor.DARK_AQUA, kills("wolf", 3))
            add(2, false, 1, "Sven T4", TextColor.DARK_AQUA, kills("wolf", 4))
            add(2, false, 2, "Voidgloom T3", TextColor.DARK_AQUA, kills("enderman", 3))
            add(2, false, 3, "Voidgloom T4", TextColor.DARK_AQUA, kills("enderman", 4))
            add(2, false, 4, "Inferno T3", TextColor.DARK_AQUA, kills("blaze", 3))
            add(2, false, 5, "Inferno T4", TextColor.DARK_AQUA, kills("blaze", 4))

            // Column 3: top six kills and deaths
            fun mobName(id: String) = id.replace('_', ' ').toTitleCase()
            profile.mobData.filter { it.kills > 0 }.sortedByDescending { it.kills }.take(6).forEachIndexed { index, mob ->
                add(3, true, index, "${mobName(mob.mobId)} Kills", TextColor.YELLOW, mob.kills.toFormattedString())
            }
            profile.mobData.filter { it.deaths > 0 }.sortedByDescending { it.deaths }.take(6).forEachIndexed { index, mob ->
                add(3, false, index, "Deaths: ${mobName(mob.mobId)}", TextColor.YELLOW, mob.deaths.toFormattedString())
            }
        }

        /** Draws the rows and returns the hovered one's tooltip. */
        fun render(graphics: GuiGraphicsExtractor, left: Int, top: Int, mouseX: Int, mouseY: Int): List<Component> {
            rows.forEach { row ->
                NeuRender.alignedString(
                    graphics, row.label, Text.of(row.value, TextColor.WHITE),
                    left + X_START + X_OFFSET * row.column, top + row.y, WIDTH,
                )
            }
            return rows.firstOrNull { row ->
                NeuRender.isWithin(mouseX, mouseY, left + X_START + X_OFFSET * row.column - 1, top + row.y - 2, WIDTH + 2, Y_OFFSET + 1)
            }?.tooltip.orEmpty()
        }
    }

    private companion object {
        const val X_START = 22
        const val X_OFFSET = 103
        const val Y_TOP = 27
        const val Y_BOTTOM = 105
        const val Y_OFFSET = 10
        const val WIDTH = 76

        /** The row under "Joined". */
        const val GUILD_Y = Y_TOP + Y_OFFSET * 3
        const val GUILD_BUTTON_WIDTH = 42

        /** The join date in the viewer's own time zone, e.g. "June 25, 2025 at 5:16:27 PM EDT". */
        val JOIN_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy 'at' h:mm:ss a z", Locale.ENGLISH)

        /** The skills NEU averages; runecrafting, social and the newer skills are left out. */
        val AVERAGE_SKILLS = listOf("TAMING", "MINING", "FORAGING", "ENCHANTING", "FARMING", "COMBAT", "FISHING", "ALCHEMY", "CARPENTRY")
        val SLAYERS = listOf("zombie", "spider", "wolf", "enderman", "blaze")
    }
}
