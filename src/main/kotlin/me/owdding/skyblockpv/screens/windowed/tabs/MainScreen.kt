package me.owdding.skyblockpv.screens.windowed.tabs

import com.mojang.authlib.GameProfile
import com.mojang.blaze3d.platform.InputConstants
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import earth.terrarium.olympus.client.components.renderers.WidgetRenderers
import kotlinx.coroutines.runBlocking
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.displays.Displays
import me.owdding.lib.extensions.shorten
import me.owdding.lib.utils.keys
import me.owdding.skyblockpv.api.SkillAPI
import me.owdding.skyblockpv.api.SkillAPI.getSkillLevel
import me.owdding.skyblockpv.api.StatusAPI
import me.owdding.skyblockpv.api.data.PlayerStatus
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.config.Config
import me.owdding.skyblockpv.data.api.skills.combat.getIconFromSlayerName
import me.owdding.skyblockpv.data.repo.SlayerCodecs
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.neu.NeuSideButton
import me.owdding.skyblockpv.utils.FakePlayer
import me.owdding.skyblockpv.utils.Utils.asTranslated
import me.owdding.skyblockpv.utils.Utils.plus
import me.owdding.skyblockpv.utils.Utils.unaryPlus
import me.owdding.skyblockpv.utils.components.PvToast
import me.owdding.skyblockpv.utils.theme.PvColors
import me.owdding.skyblockpv.utils.theme.ThemeSupport
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.util.TriState
import net.minecraft.world.item.ItemStack
import net.minecraft.world.entity.LivingEntity
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.BazaarAPI
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.CommonText
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextBuilder.append
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import kotlin.math.PI
import kotlin.math.roundToLong
import kotlin.math.sin
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI as SbApiProfileAPI

/**
 * The MAIN tab, laid out 1:1 after NotEnoughUpdates' `BasicPage`.
 *
 * Every coordinate below is NEU's `guiLeft + n` / `guiTop + n`. Where NEU shows data SkyBlockPV does not compute
 * (Senither/Lily weight), the slot shows the closest SkyBlockPV data instead: purse and bank in the two weight lines.
 *
 * The middle box is the SkyBlock Level display of NEU 2.1.1 and later. Before SkyBlock Levels existed NEU listed 15
 * player stats there; [me.owdding.skyblockpv.screens.windowed.neu.NeuPlayerStats] still calculates them.
 */
class MainScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseWindowedPvScreen("MAIN", gameProfile, profile) {

    private val rightClick = keys {
        withButton(InputConstants.MOUSE_BUTTON_RIGHT)
    }

    override val tab: PvTab = PvTab.MAIN
    override val neuPage: Boolean get() = true

    override fun neuSideButtons(): List<NeuSideButton?> = LevelScreen.sideButtons(this, gameProfile) { profile }

    /** One cell of the skill/slayer grid (`ProfileViewer.skillToSkillDisplayMap`). */
    private class SkillBar(
        val icon: Identifier,
        val name: Component,
        val level: Int,
        val progress: Float,
        val maxed: Boolean,
        val tooltip: List<Component>,
    )

    override fun create(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y

        val playerName = playerName(profile)
        val armor = profile.inventory?.armorItems ?: List(4) { ItemStack.EMPTY }
        val player = FakePlayer(gameProfile, armor, playerName, showName = false)
        val nakedPlayer = FakePlayer(gameProfile, List(4) { ItemStack.EMPTY }, playerName, showName = false)
        val activePet = profile.pets.firstOrNull { it.active }?.itemStack
        val skills = skillGrid(profile)

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                val tooltip = mutableListOf<Component>()

                // Panorama area behind the player frame, then the pv_basic overlay on top of pv_bg
                graphics.fillGradient(left + 23, top + 44, left + 23 + 81, top + 44 + 108, 0xFF5B7DB1.toInt(), 0xFFA9C3DE.toInt())
                NeuRender.texture(graphics, NeuRender.PV_BASIC, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)

                renderNameTag(graphics, playerName, left + 63, top + 54)
                renderLeftColumn(graphics, left, top, mouseX, mouseY, tooltip)
                renderActivePet(graphics, activePet, left, top)
                renderPlayer(graphics, player, nakedPlayer, left, top, mouseX, mouseY)
                renderSkyBlockLevel(graphics, left, top)
                renderSkillGrid(graphics, skills, left, top, mouseX, mouseY, tooltip)

                if (tooltip.isNotEmpty()) graphics.setComponentTooltipForNextFrame(McFont.self, tooltip, mouseX, mouseY)
            },
        )

        // NEU: status line centred at (guiLeft + 63, guiTop + 160)
        val status = getStatusButton()
        status.setSize(120, 10)
        status.setPosition(left + 63 - 60, top + 155)
        addRenderableWidget(status)
    }

    // region drawing

    /** The name label: a 25% black box behind the text, centred on [x]. */
    private fun renderNameTag(graphics: GuiGraphicsExtractor, name: Component, x: Int, y: Int) {
        val half = NeuRender.width(name) / 2
        graphics.fill(x - half - 1, y - 1, x + half + 1, y + 8, 0x40000000)
        NeuRender.text(graphics, name, x - half, y)
    }

    /** NEU's Senither weight (y 18), Lily weight (y 28) and net worth (y 38) lines. */
    private fun renderLeftColumn(graphics: GuiGraphicsExtractor, left: Int, top: Int, mouseX: Int, mouseY: Int, tooltip: MutableList<Component>) {
        val centerX = left + 63

        fun line(label: String, value: String, y: Int, lineTooltip: () -> List<Component>) {
            val text = Text.of(label, TextColor.GREEN) + Text.of(value, TextColor.GOLD)
            NeuRender.centered(graphics, text, centerX, top + y)
            val half = NeuRender.width(text) / 2
            if (mouseX > centerX - half && mouseX < centerX + half && mouseY > top + y - 6 && mouseY < top + y + 3) {
                tooltip.addAll(lineTooltip())
            }
        }

        val purse = profile.currency?.purse
        line("Purse: ", purse?.toFormattedString() ?: "Unknown", 18) { emptyList() }

        val bank = profile.bank
        line("Bank: ", bank?.let { (it.profileBank + it.soloBank).toFormattedString() } ?: "Unknown", 28) {
            if (bank == null) {
                emptyList()
            } else {
                listOf(
                    "screens.main.info.bank.solo".asTranslated(bank.soloBank.toFormattedString()),
                    "screens.main.info.bank.coop".asTranslated(bank.profileBank.toFormattedString()),
                )
            }
        }

        val networthFuture = profile.netWorth
        if (!networthFuture.isDone || networthFuture.isCompletedExceptionally) return
        val networth = networthFuture.join()
        if (networth.first <= 0) return

        line("Net Worth: ", networth.first.toFormattedString(), 38) { networthTooltip(networth.first, networth.second.mapValues { it.value.values.sum() }) }
    }

    private fun networthTooltip(networth: Long, categories: Map<*, Long>): List<Component> = buildList {
        val cookiePrice = BazaarAPI.getProduct("BOOSTER_COOKIE")?.buyPrice ?: 0.0
        if (cookiePrice > 0) {
            val irlMoney = ((networth / cookiePrice) * 325 / 675 * 4.99).roundToLong()
            add(Text.of("Net worth in IRL money: ", TextColor.GREEN) + Text.of("$", TextColor.DARK_GREEN) + Text.of(irlMoney.toString(), TextColor.GOLD))
            add(CommonText.EMPTY)
            if (McClient.self.hasShiftDown()) {
                add(Text.of("This is calculated using the current", TextColor.RED))
                add(Text.of("price of booster cookies on bazaar and the price", TextColor.RED))
                add(Text.of("for cookies using gems, then the price of gems", TextColor.RED))
                add(Text.of("is where we get the amount of IRL money you", TextColor.RED))
                add(Text.of("theoretically have on skyblock in net worth.", TextColor.RED))
            } else {
                add(Text.of("[SHIFT for Info]", TextColor.GRAY))
            }
            add(CommonText.EMPTY)
        }
        categories.forEach { (category, total) ->
            add(Text.of("$category: ", TextColor.YELLOW) + Text.of(total.toFormattedString(), TextColor.GREEN))
        }
        add(CommonText.EMPTY)
        add(Text.of("THIS IS IN NO WAY ENDORSING IRL TRADING!", TextColor.RED))
    }

    /** The active pet bobbing next to the player at (guiLeft + 20, guiTop + 82 ± 15), drawn at 1.5x. */
    private fun renderActivePet(graphics: GuiGraphicsExtractor, pet: ItemStack?, left: Int, top: Int) {
        if (pet == null || pet.isEmpty) return
        val time = (System.currentTimeMillis() - starttime) / 800.0
        val y = top + 82 + 15 * sin(time % (2 * PI)).toFloat()
        graphics.pose().pushMatrix()
        graphics.pose().translate((left + 20).toFloat(), y)
        graphics.pose().scale(1.5f, 1.5f)
        graphics.item(pet, 0, 0)
        graphics.pose().popMatrix()
    }

    /** NEU's `drawEntityOnScreen(guiLeft + 63, guiTop + 135, 36, ...)` inside the 81x108 frame at (23, 44). */
    private fun renderPlayer(
        graphics: GuiGraphicsExtractor,
        player: LivingEntity,
        nakedPlayer: LivingEntity,
        left: Int, top: Int,
        mouseX: Int, mouseY: Int,
    ) {
        val frameX = left + 23
        val frameY = top + 44
        val hovered = NeuRender.isWithin(mouseX, mouseY, frameX, frameY, 81, 108)
        // NEU strips the armour while the right mouse button is held over the frame
        val entity = if (hovered && rightClick.isDown()) nakedPlayer else player
        // The entity is centred in its box: shifting the box 5px down puts the feet on NEU's y = 135
        val boxY = frameY + 5
        Displays.entity(entity, 81, 108, 36, (mouseX - frameX).toFloat(), (mouseY - boxY).toFloat()).extract(graphics, frameX, boxY)
    }

    /**
     * NEU's SkyBlock Level display, around (guiLeft + 162, guiTop + 74): the level in its colour over the level icon,
     * then the XP towards the next level and its bar.
     */
    private fun renderSkyBlockLevel(graphics: GuiGraphicsExtractor, left: Int, top: Int) {
        val x = left + 162
        val y = top + 74
        val level = profile.leveling?.getLevel ?: 0
        val progress = profile.leveling?.getProgress ?: 0

        NeuRender.scaledItem(graphics, LevelScreen.LEVEL_ICON, x.toFloat(), y.toFloat(), 1.5f)
        NeuRender.centeredScaled(graphics, Text.of("$level", SbApiProfileAPI.getLevelColor(level)), x + 9, y - 12, 1.5f)
        NeuRender.scaledText(graphics, Text.of("$progress/100", TextColor.YELLOW), x - 30f, y + 20f, 0.9f)
        NeuRender.bar(graphics, x - 30, y + 30, 80, progress / 100f)
    }

    /**
     * Two columns of [GRID_ROWS] at (guiLeft + 237 + 86 * col, guiTop + 21 + 19 * row). NEU had 8 rows 21px apart from
     * guiTop + 24; Hunting and Vampire Slayer make it 9, so the rows sit 19px apart to keep the last bar inside the
     * window.
     */
    private fun renderSkillGrid(
        graphics: GuiGraphicsExtractor,
        skills: List<SkillBar?>,
        left: Int, top: Int,
        mouseX: Int, mouseY: Int,
        tooltip: MutableList<Component>,
    ) {
        if (profile.skill.isEmpty()) {
            NeuRender.centered(graphics, Text.of("Skills API not enabled!", TextColor.RED), left + 322, top + 101)
            return
        }

        skills.forEachIndexed { position, skill ->
            if (skill == null) return@forEachIndexed
            val x = left + 237 + 86 * (position / GRID_ROWS)
            val y = top + 21 + 19 * (position % GRID_ROWS)

            NeuRender.alignedString(graphics, skill.name, Text.of("${skill.level}", TextColor.WHITE), x + 14, y - 4, 60)
            if (skill.maxed) {
                NeuRender.goldBar(graphics, x, y + 6, 80)
            } else {
                NeuRender.bar(graphics, x, y + 6, 80, skill.progress)
            }

            // NEU draws the 16px item at 0.7x
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, ThemeSupport.texture(skill.icon), x, y - 6, 11, 11)

            if (mouseX > x && mouseX < x + 80 && mouseY > y - 4 && mouseY < y + 13) {
                tooltip.addAll(skill.tooltip)
            }
        }
    }

    // endregion

    // region data

    private fun playerName(profile: SkyBlockProfile): Component {
        val skyblockLevel = profile.leveling?.getLevel ?: 0
        return Text.of {
            append("[", TextColor.DARK_GRAY)
            append("$skyblockLevel", SbApiProfileAPI.getLevelColor(skyblockLevel))
            append("]", TextColor.DARK_GRAY)
            append(CommonText.SPACE)
            append(gameProfile.name, TextColor.WHITE)
            profile.leveling?.emblem?.let {
                append(CommonText.SPACE)
                append(it.icon)
            }
        }
    }

    private fun progressTooltip(name: Component, maxed: Boolean, current: Long, required: Long?, totalXp: Long): List<Component> = listOf(
        name,
        Text.of("Progress: ", TextColor.GRAY) + if (maxed || required == null) {
            Text.of("MAXED!", TextColor.GOLD)
        } else {
            Text.of("${current.shorten()}/${required.shorten()}", TextColor.DARK_PURPLE)
        },
        Text.of("Total XP: ", TextColor.GRAY) + Text.of(totalXp.toFormattedString(), TextColor.DARK_PURPLE),
    )

    /** The tooltip lines for a maxed skill's levels past its cap of [cap]. */
    private fun overflowTooltip(cap: Int, overflow: SkillAPI.Overflow?): List<Component> {
        if (overflow == null) return emptyList()
        val percent = (overflow.currentXp * 100 / overflow.xpForNext).toInt()
        return listOf(
            CommonText.EMPTY,
            Text.of("Overflow Level: ", TextColor.GRAY) + Text.of("${overflow.level}", TextColor.GOLD) + Text.of(" (max $cap)", TextColor.DARK_GRAY),
            Text.of("Overflow Progress: ", TextColor.GRAY) +
                Text.of("${overflow.currentXp.shorten()}/${overflow.xpForNext.shorten()}", TextColor.DARK_PURPLE) +
                Text.of(" ($percent% to ${overflow.level + 1})", TextColor.DARK_GRAY),
            Text.of("Overflow XP: ", TextColor.GRAY) + Text.of(overflow.overflowXp.toFormattedString(), TextColor.DARK_PURPLE),
        )
    }

    /**
     * Grid cells in NEU's order plus Hunting (after Foraging) and Vampire Slayer (after Blaze): 12 skills, then
     * 6 slayers. A null cell is left blank, like NEU.
     */
    private fun skillGrid(profile: SkyBlockProfile): List<SkillBar?> {
        val skills = NEU_SKILLS.map { (id, color) ->
            val skill = SkillAPI.getSkill(id)
            val exp = profile.skill["SKILL_$id"] ?: 0L
            val level = getSkillLevel(skill, exp, profile)
            val hasData = skill.data.skillLevels.isNotEmpty()
            val maxed = hasData && level >= skill.maxLevel(profile)
            val levelXp = SkillAPI.getExpRequired(skill, level) ?: 0L
            val nextXp = SkillAPI.getExpRequired(skill, level + 1)
            val name = Text.of(id.toTitleCase(), color)
            val overflow = if (Config.skillOverflow) SkillAPI.getOverflow(skill, exp, profile) else null

            SkillBar(
                icon = skill.icon,
                name = name,
                level = overflow?.level ?: level,
                progress = if (maxed) 1f else SkillAPI.getProgressToNextLevel(skill, exp, profile).coerceIn(0f, 1f),
                maxed = maxed,
                tooltip = progressTooltip(name, maxed, exp - levelXp, nextXp?.minus(levelXp), exp) + overflowTooltip(level, overflow),
            )
        }

        val slayers = NEU_SLAYERS.map { (id, label) ->
            val (repoName, repo) = SlayerCodecs.data.entries.find { it.value.id == id } ?: return@map null
            val exp = profile.slayer[id]?.exp ?: 0L
            val level = repo.getLevel(exp).coerceAtMost(repo.maxLevel)
            val maxed = level >= repo.maxLevel
            val levelXp = if (level > 0) repo.leveling[level - 1] else 0L
            val nextXp = repo.leveling.getOrNull(level)
            val progress = if (maxed || nextXp == null) 1f else ((exp - levelXp).toFloat() / (nextXp - levelXp)).coerceIn(0f, 1f)
            val name = Text.of(label, TextColor.GOLD)

            SkillBar(
                icon = getIconFromSlayerName(repoName),
                name = name,
                level = level,
                progress = progress,
                maxed = maxed,
                tooltip = progressTooltip(name, maxed, exp - levelXp, nextXp?.minus(levelXp), exp),
            )
        }

        return skills + slayers
    }

    // endregion

    fun getStatusButton(): Button {
        val status = StatusAPI.getCached(gameProfile.id)

        fun getStatusDisplay(status: PlayerStatus): WidgetRenderer<Button> {
            val statusText = +"screens.main.status.${status.status.name.lowercase()}"
            val location = SkyBlockIsland.entries.find { it.id == status.location }?.toString() ?: status.location
            val locationText = location?.let { Text.of(it, PvColors.GREEN) } ?: +"screens.main.status.unknown"
            return WidgetRenderers.text(statusText + locationText)
        }

        return Button().also { button ->
            button.withTexture(null)
            button.withRenderer(WidgetRenderers.text(+"screens.main.status.load"))
            button.withCallback {
                button.withRenderer(WidgetRenderers.text(+"screens.main.status.loading"))
                runBlocking {
                    val status = StatusAPI.getData(gameProfile.id).getOrNull()
                    if (status == null) {
                        button.withRenderer(WidgetRenderers.text(+"screens.main.status.error"))
                    } else {
                        button.withRenderer(getStatusDisplay(status))
                        button.asDisabled()
                    }
                }
            }

            if (status != null) {
                button.withRenderer(getStatusDisplay(status))
                button.asDisabled()
            }
        }
    }

    override fun onProfileSwitch(profile: SkyBlockProfile) {
        profile.dataFuture.whenComplete { _, _ ->
            val disabledTabs = PvTab.entries
                .filter { it.getTabState(profile) != TriState.TRUE }
                .filter { it.canDisplay(profile) }
            if (disabledTabs.isNotEmpty()) {
                McClient.runNextTick { PvToast.addFailedToLoadForUsers(profile, disabledTabs) }
            }
        }
    }

    private companion object {
        /** Rows per column of the skill/slayer grid: 12 skills and 6 slayers make two columns of 9. */
        const val GRID_ROWS = 9

        /** `ProfileViewer.skillToSkillDisplayMap` skills, in order, with NEU's name colours. */
        val NEU_SKILLS = listOf(
            "TAMING" to TextColor.LIGHT_PURPLE,
            "MINING" to TextColor.GRAY,
            "FORAGING" to TextColor.DARK_GREEN,
            "HUNTING" to TextColor.DARK_AQUA,
            "ENCHANTING" to TextColor.GREEN,
            "CARPENTRY" to TextColor.DARK_RED,
            "FARMING" to TextColor.YELLOW,
            "COMBAT" to TextColor.RED,
            "FISHING" to TextColor.AQUA,
            "ALCHEMY" to TextColor.BLUE,
            "RUNECRAFTING" to TextColor.DARK_PURPLE,
            "SOCIAL" to TextColor.DARK_GREEN,
        )

        /** NEU's slayer cells: Hypixel slayer id to NEU's label. */
        val NEU_SLAYERS = listOf(
            "zombie" to "Rev Slayer",
            "spider" to "Tara Slayer",
            "wolf" to "Sven Slayer",
            "enderman" to "Ender Slayer",
            "blaze" to "Blaze Slayer",
            "vampire" to "Vampire Slayer",
        )
    }
}
