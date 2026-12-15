package me.owdding.skyblockpv.screens.windowed.tabs

import com.mojang.authlib.GameProfile
import me.owdding.lib.displays.DisplayWidget
import me.owdding.skyblockpv.api.CachedApi
import me.owdding.skyblockpv.api.GardenAPI
import me.owdding.skyblockpv.api.MuseumAPI
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.api.SkyBlockXpBreakdown
import me.owdding.skyblockpv.data.api.XpCategory
import me.owdding.skyblockpv.data.api.XpGroup
import me.owdding.skyblockpv.data.api.XpSource
import me.owdding.skyblockpv.data.api.XpTask
import me.owdding.skyblockpv.data.api.skills.farming.GardenProfile
import me.owdding.skyblockpv.data.museum.MuseumData
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.neu.NeuSideButton
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.text.CommonText
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.bold

/**
 * NotEnoughUpdates' SkyBlock Level page (`LevelPage`), the second page of the MAIN tab: a bar per task category over
 * `pv_levels`, at NEU's coordinates. Consumables, a category newer than NEU, sits in the free half of the middle box.
 *
 * Skill Related Task has too many tasks for a tooltip on most GUI scales; there it lists its four groups, and the tasks of
 * two of them while Shift or Ctrl is held.
 */
class LevelScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseWindowedPvScreen("LEVEL", gameProfile, profile) {

    override val tab: PvTab = PvTab.MAIN
    override val neuPage: Boolean get() = true

    private var loadedFor: SkyBlockProfile? = null
    private var garden: XpSource<GardenProfile> = XpSource.Loading
    private var museum: XpSource<MuseumData> = XpSource.Loading

    override fun neuSideButtons(): List<NeuSideButton?> = sideButtons(this, gameProfile) { profile }

    override fun create(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        loadSources()

        var breakdown = SkyBlockXpBreakdown.calculate(profile, garden, museum)
        var calculatedFrom = garden to museum

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                // Garden and Museum arrive while the page is open
                if (calculatedFrom != garden to museum) {
                    calculatedFrom = garden to museum
                    breakdown = SkyBlockXpBreakdown.calculate(profile, garden, museum)
                }

                NeuRender.texture(graphics, NeuRender.PV_LEVELS, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)
                val tooltip = renderLevel(graphics, breakdown, left + 163, top + 30, mouseX, mouseY) +
                    BARS.flatMap { bar -> renderCategory(graphics, bar, breakdown[bar.type], left + bar.x, top + bar.y, mouseX, mouseY) }
                if (tooltip.isNotEmpty()) graphics.setComponentTooltipForNextFrame(McFont.self, tooltip, mouseX, mouseY)
            },
        )
    }

    private fun loadSources() {
        if (loadedFor === profile) return
        loadedFor = profile
        garden = XpSource.Loading
        museum = XpSource.Loading
        load(GardenAPI) { garden = it }
        // Hypixel answers without the player when their museum is hidden, which isn't the same as an empty museum
        load(MuseumAPI) { museum = if (it is XpSource.Loaded && it.value.items.isEmpty()) XpSource.Failed else it }
    }

    private fun <T : Any> load(api: CachedApi<SkyBlockProfile, T, *>, setter: (XpSource<T>) -> Unit) {
        val requested = profile
        api.getDataAsync(requested, "level") { result ->
            if (loadedFor === requested) setter(result.fold({ XpSource.Loaded(it) }, { XpSource.Failed }))
        }
    }

    /** NEU's `drawMainBar`, whose tooltip also compares the tracked XP with the player's real SkyBlock XP. */
    private fun renderLevel(graphics: GuiGraphicsExtractor, breakdown: SkyBlockXpBreakdown, x: Int, y: Int, mouseX: Int, mouseY: Int): List<Component> {
        val experience = profile.leveling?.experience ?: 0
        val levelProgress = experience % 100
        NeuRender.xpBar(graphics, Text.of("Level", TextColor.RED), LEVEL_ICON, x, y, BAR_WIDTH, experience / 100, levelProgress / 100f, false)
        if (!isHovered(x, y, mouseX, mouseY)) return emptyList()

        val untracked = experience - breakdown.tracked
        return buildList {
            add(line("SkyBlock XP", Text.of(experience.toFormattedString(), TextColor.YELLOW)))
            add(progressLine("Tracked XP", breakdown.tracked, breakdown.max))
            if (garden == XpSource.Loading || museum == XpSource.Loading) {
                add(Text.of("Loading Garden and Museum...", TextColor.GRAY))
            } else if (untracked > 0) {
                add(line("Untracked / Unparsed XP", Text.of(untracked.toFormattedString(), TextColor.RED)))
            } else if (untracked < 0) {
                add(line("Tracked above real XP", Text.of((-untracked).toFormattedString(), TextColor.RED)))
            }
            add(CommonText.EMPTY)
            add(progress(levelProgress, 100))
        }
    }

    /** NEU's `renderLevelBar` with a percentage, for one category. */
    private fun renderCategory(
        graphics: GuiGraphicsExtractor, bar: Bar, category: XpCategory, x: Int, y: Int, mouseX: Int, mouseY: Int,
    ): List<Component> {
        val percentage = Text.of("${percent(category.xp, category.max)}%", TextColor.WHITE)
        NeuRender.alignedString(graphics, Text.of(bar.name, TextColor.RED), percentage, x + 14, y - 4, BAR_WIDTH - 20)
        if (category.xp >= category.max) {
            NeuRender.goldBar(graphics, x, y + 6, BAR_WIDTH)
        } else {
            NeuRender.bar(graphics, x, y + 6, BAR_WIDTH, category.xp / category.max.toFloat())
        }
        NeuRender.scaledItem(graphics, bar.icon, x.toFloat(), y - 6f, 0.7f)

        if (!isHovered(x, y, mouseX, mouseY)) return emptyList()
        return taskLines(category) + CommonText.EMPTY + progress(category.xp, category.max)
    }

    private fun taskLines(category: XpCategory): List<Component> {
        val groups = category.groups
        groups.singleOrNull()?.let { return it.tasks.map(::taskLine) }

        val all = groups.flatMap(::groupLines)
        // The blank line, the progress and the tooltip's own border
        if ((all.size + 3) * LINE_HEIGHT <= this.height) return all

        val (first, second) = groups.chunked((groups.size + 1) / 2)
        if (McClient.self.hasShiftDown()) return first.flatMap(::groupLines)
        if (McClient.self.hasControlDown()) return second.flatMap(::groupLines)
        return groups.map { progressLine(it.name, it.xp, it.max) } +
            CommonText.EMPTY +
            Text.of("Hold SHIFT for ${first.joinToString(" and ") { it.name }}", TextColor.DARK_GRAY) +
            Text.of("Hold CTRL for ${second.joinToString(" and ") { it.name }}", TextColor.DARK_GRAY)
    }

    private fun groupLines(group: XpGroup): List<Component> =
        listOf(Component.empty().append(boldText(group.name, TextColor.AQUA)).append(Text.of(" ${amounts(group.xp, group.max)}", TextColor.DARK_GRAY))) +
            group.tasks.map(::taskLine)

    // region NEU's buildLore

    private fun taskLine(task: XpTask): Component {
        val xp = task.xp ?: return line(task.name, boldText(task.missing, TextColor.RED))
            .append(Text.of(" (max ${task.max.toFormattedString()} XP)", TextColor.DARK_GRAY))
        return progressLine(task.name, xp, task.max)
    }

    private fun line(name: String, value: Component) = Text.of("$name: ", TextColor.GOLD).append(value)

    private fun progressLine(name: String, xp: Int, max: Int) =
        line(name, Text.of("${percent(xp, max)}%", if (xp >= max) TextColor.GREEN else TextColor.YELLOW))
            .append(Text.of(" ${amounts(xp, max)}", TextColor.DARK_GRAY))

    private fun progress(xp: Int, max: Int): Component = Text.of("Progress: ", TextColor.GRAY)
        .append(Text.of("${percent(xp, max)}%", TextColor.DARK_PURPLE))
        .append(Text.of(" ${amounts(xp, max)}", TextColor.DARK_GRAY))

    private fun amounts(xp: Int, max: Int) = "(${xp.toFormattedString()}/${max.toFormattedString()} XP)"

    // endregion

    private fun boldText(text: String, color: Int): Component = Text.of(text, color).apply { bold = true }

    private fun percent(xp: Int, max: Int) = (xp * 100L / max).toInt()

    /** NEU's hover box of a bar. */
    private fun isHovered(x: Int, y: Int, mouseX: Int, mouseY: Int) = NeuRender.isWithin(mouseX, mouseY, x, y - 4, 120, 17)

    private class Bar(val type: XpCategory.Type, val name: String, val x: Int, val y: Int, icon: () -> ItemStack) {
        val icon: ItemStack by lazy(icon)
    }

    companion object {
        private const val BAR_WIDTH = 110
        private const val LINE_HEIGHT = 10

        /** The SkyBlock Level skull of NEU's main page. */
        val LEVEL_ICON: ItemStack by lazy { NeuRender.skullFromHash("87d885b32b0dd2d6b7f1b582a34186f8a5373c46589a273423132b448b803462") }

        /** NEU's task classes, with their positions and items. */
        private val BARS = listOf(
            Bar(XpCategory.Type.CORE, "Core Task", 23, 25) { Items.NETHER_STAR.defaultInstance },
            Bar(XpCategory.Type.DUNGEON, "Dungeon Task", 23, 55) { SkyBlockItemsRepo.getItemStackOrDefault("WITHER_RELIC") },
            Bar(XpCategory.Type.SLAYING, "Slaying Task", 23, 85) { Items.GOLDEN_SWORD.defaultInstance },
            Bar(XpCategory.Type.SKILL, "Skill Related Task", 23, 115) { Items.DIAMOND_SWORD.defaultInstance },
            Bar(XpCategory.Type.CONSUMABLES, "Consumables", 163, 55) { Items.GOLDEN_APPLE.defaultInstance },
            Bar(XpCategory.Type.ESSENCE, "Essence Shop Task", 299, 25) { SkyBlockItemsRepo.getItemStackOrDefault("ESSENCE_WITHER") },
            Bar(XpCategory.Type.MISC, "Misc. Task", 299, 55) { Items.MAP.defaultInstance },
            Bar(XpCategory.Type.STORY, "Story Task", 299, 85) { Items.FILLED_MAP.defaultInstance },
            Bar(XpCategory.Type.EVENT, "Event Task", 299, 115) { Items.CLOCK.defaultInstance },
        )

        /** The MAIN tab's two pages. */
        fun sideButtons(screen: BaseWindowedPvScreen, gameProfile: GameProfile, profile: () -> SkyBlockProfile) = listOf(
            NeuSideButton(Items.PAPER.defaultInstance, Text.of("Profile", TextColor.GRAY), { screen is MainScreen }) {
                McClient.setScreenAsync { MainScreen(gameProfile, profile()) }
            },
            NeuSideButton(LEVEL_ICON, Text.of("SkyBlock Level", TextColor.GRAY), { screen is LevelScreen }) {
                McClient.setScreenAsync { LevelScreen(gameProfile, profile()) }
            },
        )
    }
}
