package me.owdding.skyblockpv.screens.windowed.tabs.combat

import com.mojang.authlib.GameProfile
import com.mojang.datafixers.util.Either
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.extensions.ItemUtils.createSkull
import me.owdding.lib.extensions.shorten
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.repo.BestiaryCategoryEntry
import me.owdding.skyblockpv.data.repo.BestiaryCodecs
import me.owdding.skyblockpv.data.repo.BestiaryCodecs.tiers
import me.owdding.skyblockpv.data.repo.BestiaryIcon
import me.owdding.skyblockpv.data.repo.BestiaryMobEntry
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.neu.NeuSideButton
import me.owdding.skyblockpv.screens.windowed.tabs.base.Category
import me.owdding.skyblockpv.utils.Utils
import me.owdding.skyblockpv.utils.Utils.fixBase64Padding
import me.owdding.skyblockpv.utils.Utils.plus
import me.owdding.skyblockpv.utils.components.PvLayouts
import me.owdding.skyblockpv.utils.theme.PvColors
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.italic

/**
 * NotEnoughUpdates' bestiary page (`BestiaryPage`): the bestiary areas in a row along the top, the bestiary level,
 * and the selected area's mobs in a 7-wide grid with their level below. Areas that SkyBlockPV's repo splits into
 * sub-areas list those as side buttons. Levels and tiers come from SkyBlockPV's bestiary brackets.
 */
class BestiaryScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseCombatScreen(gameProfile, profile) {

    override val tab: PvTab = PvTab.BESTIARY
    override val neuPage: Boolean get() = true

    private var selectedArea = 0
    private var selectedSub = 0
    private var page = 0

    /** One entry of the top row: a simple area, or a complex area with its sub-areas. */
    private class Area(val name: String, val icon: ItemStack, val subAreas: List<BestiaryCategoryEntry>)

    private val areas: List<Area> by lazy {
        BestiaryCodecs.data.categories.values.map { entry ->
            Either.unwrap(
                entry.mapBoth(
                    { Area(it.name, it.icon.getItem(it.name), listOf(it)) },
                    { Area(it.name, it.icon.getItem(it.name), it.subcategories.values.toList()) },
                ),
            )
        }
    }

    /** A grid tile, built once per mob: rebuilding a skull stack every frame reloads its texture and flickers. */
    private class MobTile(val icon: ItemStack, val kills: Long, val tiers: List<Int>, val level: Int)

    private val tiles = HashMap<BestiaryMobEntry, MobTile>()
    private var tilesProfile: SkyBlockProfile? = null

    private fun tileOf(mob: BestiaryMobEntry): MobTile {
        if (tilesProfile !== profile) {
            tiles.clear()
            tilesProfile = profile
        }
        return tiles.getOrPut(mob) { buildTile(mob) }
    }

    private fun buildTile(mob: BestiaryMobEntry): MobTile {
        val (kills, tiers) = mob.resolveBracket()
        return MobTile(if (kills == 0L) GRAY_DYE else mob.icon.getItem(mob.name), kills, tiers, tiers.indexOfLast { kills >= it } + 1)
    }

    override val neuSideCategories: List<Category> get() = emptyList()

    override fun getLayout(bg: DisplayWidget): Layout = PvLayouts.empty()

    override fun neuSideButtons(): List<NeuSideButton?> {
        val area = areas.getOrNull(selectedArea) ?: return emptyList()
        if (area.subAreas.size <= 1) return emptyList()
        return area.subAreas.mapIndexed { index, sub ->
            NeuSideButton(sub.icon.getItem(sub.name), Text.of(sub.name, TextColor.GRAY), { selectedSub == index }) {
                selectedSub = index
                page = 0
                safelyRebuild()
            }
        }
    }

    override fun createNeu(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        if (areas.isEmpty()) return
        selectedArea = selectedArea.coerceIn(0, areas.lastIndex)
        val area = areas[selectedArea]
        selectedSub = selectedSub.coerceIn(0, area.subAreas.lastIndex.coerceAtLeast(0))
        val mobs = area.subAreas.getOrNull(selectedSub)?.mobs.orEmpty()
        val pageCount = (mobs.size + PER_PAGE - 1) / PER_PAGE
        page = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))

        val step = (350f / (areas.size - 1 + 0.0000001f)).toInt()
        val unlockedTiers = areas.flatMap { it.subAreas }.flatMap { it.mobs }.sumOf { it.getTiers().first }

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                var tooltip: List<Component>? = null

                areas.forEachIndexed { index, entry ->
                    val x = left + 30 + step * index
                    NeuRender.slot(graphics, x, top + 10, index == selectedArea)
                    graphics.item(entry.icon, x + 2, top + 12)
                    if (mouseX > x && mouseX < x + 20 && mouseY > top + 10 && mouseY < top + 30) tooltip = listOf(Text.of(entry.name, TextColor.WHITE))
                }

                NeuRender.texture(graphics, NeuRender.PV_BESTIARY, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)
                NeuRender.alignedString(
                    graphics, Text.of("Bestiary Level: ", TextColor.RED), Text.of("${unlockedTiers / 10.0}", TextColor.GRAY),
                    left + 220, top + 50, 110,
                )

                if (pageCount > 1) {
                    val overArrows = mouseY > top + 70 && mouseY < top + 86
                    if (page > 0) NeuRender.pageArrow(graphics, left + 275 - 12, top + 70, false, overArrows && mouseX < left + 275)
                    if (page < pageCount - 1) NeuRender.pageArrow(graphics, left + 275, top + 70, true, overArrows && mouseX >= left + 275)
                }

                mobs.drop(page * PER_PAGE).take(PER_PAGE).forEachIndexed { index, mob ->
                    val x = left + (23 + PADDING_X + (PADDING_X + 20) * (index % COLUMNS)).toInt()
                    val y = top + (30 + PADDING_Y + (PADDING_Y + 20) * (index / COLUMNS)).toInt()
                    val tile = tileOf(mob)

                    NeuRender.texture(graphics, NeuRender.PV_ELEMENTS, x, y, 20, 20, 0, 20, 0, 20, 256, 256)
                    graphics.item(tile.icon, x + 2, y + 2)
                    NeuRender.centered(graphics, Text.of("${tile.level}"), x + 10, y + 26, color = GRAY)
                    if (mouseX > x + 2 && mouseX < x + 18 && mouseY > y + 2 && mouseY < y + 18) tooltip = mobTooltip(mob, tile.kills, tile.tiers, tile.level)
                }

                tooltip?.let { graphics.setComponentTooltipForNextFrame(McFont.self, it, mouseX, mouseY) }
            },
        )

        areas.indices.forEach { index ->
            addRenderableWidget(
                invisibleButton(left + 30 + step * index, top + 10, 20, 20) {
                    if (selectedArea != index) {
                        selectedArea = index
                        selectedSub = 0
                        page = 0
                        safelyRebuild()
                    }
                },
            )
        }
        if (pageCount > 1) {
            addRenderableWidget(invisibleButton(left + 263, top + 70, 12, 16) { if (page > 0) page-- })
            addRenderableWidget(invisibleButton(left + 275, top + 70, 12, 16) { if (page < pageCount - 1) page++ })
        }
    }

    /** NEU's tooltip: name and level, kills, deaths and progress to the next level, all in gray. */
    private fun mobTooltip(mob: BestiaryMobEntry, kills: Long, tiers: List<Int>, level: Int): List<Component> = buildList {
        val deaths = profile.bestiaryData.filter { it.mobId in mob.mobs }.sumOf { it.deaths }
        add(Text.of("${mob.name} $level", TextColor.GRAY))
        add(Text.of("Kills: ", TextColor.GRAY) + Text.of(kills.toFormattedString(), TextColor.GREEN))
        add(Text.of("Deaths: ", TextColor.GRAY) + Text.of(deaths.toFormattedString(), TextColor.GREEN))
        if (tiers.isNotEmpty()) {
            val progress = if (level >= tiers.size) {
                Text.of("MAXED!", TextColor.GOLD)
            } else {
                val previous = tiers.getOrElse(level - 1) { 0 }.toLong()
                Text.of("${(kills - previous).shorten()}/${(tiers[level] - previous).shorten()}", TextColor.AQUA)
            }
            add(Text.of("Progress: ", TextColor.GRAY) + progress)
        }
    }

    private fun invisibleButton(x: Int, y: Int, width: Int, height: Int, onClick: () -> Unit) = Button().also {
        it.setSize(width, height)
        it.setPosition(x, y)
        it.withTexture(null)
        it.withRenderer(WidgetRenderer { _, _, _ -> })
        it.withCallback(onClick)
    }

    private fun BestiaryMobEntry.resolveBracket(): Pair<Long, List<Int>> {
        val kills = profile.bestiaryData.filter { mobs.contains(it.mobId) }.sumOf { it.kills }
        return kills to tiers
    }

    private fun BestiaryMobEntry.getTiers(): Pair<Int, Int> {
        val (kills, tiers) = resolveBracket()
        return tiers.count { kills >= it } to tiers.size
    }

    private fun BestiaryIcon.getItem(name: String = ""): ItemStack = Either.unwrap(
        this.mapBoth(
            { Utils.getMinecraftItem(it) },
            // NEU Repo can be weird, sometimes including that weird split or wrong length of base64
            { createSkull(it.second.split("\", \"").first().fixBase64Padding()) },
        ),
    ).apply {
        set(DataComponents.CUSTOM_NAME, Text.join(name) { italic = false; color = PvColors.WHITE })
    }

    companion object {
        private const val COLUMNS = 7
        private const val ROWS = 5
        // NEU spaces rows for 5, but the fifth runs past the window, so pages hold 4
        private const val PER_PAGE = COLUMNS * (ROWS - 1)
        private const val PADDING_X = (190 - COLUMNS * 20) / (COLUMNS + 1f)
        private const val PADDING_Y = (202 - ROWS * 20) / (ROWS + 1f)
        private const val GRAY = 0xFF808080.toInt()
        private val GRAY_DYE: ItemStack = Items.DYE.gray().defaultInstance
    }
}
