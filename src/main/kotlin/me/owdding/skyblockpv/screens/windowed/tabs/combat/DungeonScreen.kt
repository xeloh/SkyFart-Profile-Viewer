package me.owdding.skyblockpv.screens.windowed.tabs.combat

import com.mojang.authlib.GameProfile
import earth.terrarium.olympus.client.components.Widgets
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import earth.terrarium.olympus.client.utils.ListenableState
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.extensions.shorten
import me.owdding.lib.extensions.toReadableTime
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.config.Config
import me.owdding.skyblockpv.data.api.skills.combat.DungeonData
import me.owdding.skyblockpv.data.api.skills.combat.DungeonTypeData
import me.owdding.skyblockpv.data.repo.CatacombsCodecs
import me.owdding.skyblockpv.screens.windowed.elements.ExtraConstants
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.neu.NeuSideButton
import me.owdding.skyblockpv.utils.Utils.plus
import me.owdding.skyblockpv.utils.components.PvLayouts
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.layouts.Layout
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
import kotlin.math.ceil
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * The dungeon page, laid out 1:1 after NotEnoughUpdates' `DungeonPage`: catacombs level and run calculator on the
 * left, boss completions in the middle, class levels on the right. The normal/master mode buttons sit on the left
 * edge below the combat category buttons.
 */
class DungeonScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseCombatScreen(gameProfile, profile) {

    override val neuPage: Boolean get() = true

    private var onMasterMode = false
    private var targetText = ""
    private var floorLevelTo = -1
    private var floorLevelToXp = -1L

    override fun getLayout(bg: DisplayWidget): Layout = PvLayouts.empty()

    override fun neuSideButtons(): List<NeuSideButton?> = super.neuSideButtons() + null + listOf(
        NeuSideButton(CATACOMBS_ICON, Text.of("Normal Mode", TextColor.GRAY), { !onMasterMode }, { onMasterMode = false }),
        NeuSideButton(MASTER_ICON, Text.of("Master Mode", TextColor.GRAY), { onMasterMode }, { onMasterMode = true }),
    )

    override fun createNeu(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        val dungeonData = profile.dungeonData

        if (dungeonData == null) {
            addRenderableOnly(
                Renderable { graphics, _, _, _ ->
                    NeuRender.texture(graphics, NeuRender.PV_DUNG, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)
                    NeuRender.centered(graphics, Text.of("No Dungeon Data", TextColor.RED), left + 215, top + 101)
                },
            )
            return
        }

        val cataXp = dungeonData.dungeonTypes["catacombs"]?.experience ?: 0L
        if (floorLevelTo == -1) {
            val (level, _) = CatacombsCodecs.getLevelAndProgress(cataXp, Config.skillOverflow)
            targetText = "${level + 1}"
            calculateFloorLevelXp(cataXp)
        }

        val x = left + 23
        val y = top + 25

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                val tooltip = mutableListOf<Component>()
                NeuRender.texture(graphics, NeuRender.PV_DUNG, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)

                NeuRender.shadowedString(
                    graphics,
                    Text.of(if (onMasterMode) "Master Mode" else "Catacombs", TextColor.RED),
                    left + NeuRender.SIZE_X / 2f, top + 5f, SECTION_WIDTH,
                )

                renderCatacombs(graphics, dungeonData, cataXp, x, y, mouseX, mouseY, tooltip)
                renderBossCollections(graphics, dungeonData, left + 161, top + 27)
                renderClassLevels(graphics, dungeonData, left + 298, top + 27, mouseX, mouseY, tooltip)

                if (tooltip.isNotEmpty()) graphics.setComponentTooltipForNextFrame(McFont.self, tooltip, mouseX, mouseY)
            },
        )

        // Target level text field at (x + 22, y + 29) and the "Calculate" button next to it
        val input = Widgets.textInput(ListenableState.of(targetText)) { box ->
            box.withChangeCallback { targetText = it }
        }
        input.withSize(20, 10)
        input.withTexture(ExtraConstants.TEXTBOX)
        input.setPosition(x + 22, y + 29)
        addRenderableWidget(input)

        val calculateWidth = McFont.width("Calculate")
        addRenderableWidget(
            invisibleButton(x + SECTION_WIDTH - 17 - calculateWidth, y + 30, calculateWidth, 10) { calculateFloorLevelXp(cataXp) },
        )

        // Floor selector, 1-7
        val floorY = y + 117
        for (floor in 1..7) {
            val buttonX = x + SECTION_WIDTH * floor / 8 - McFont.width("$floor") / 2
            addRenderableWidget(invisibleButton(buttonX - 2, floorY - 2, 9, 11) { floorTime = floor })
        }
    }

    // region catacombs column

    private fun renderCatacombs(
        graphics: GuiGraphicsExtractor,
        data: DungeonData,
        cataXp: Long,
        x: Int, y: Int,
        mouseX: Int, mouseY: Int,
        tooltip: MutableList<Component>,
    ) {
        val (level, progress) = CatacombsCodecs.getLevelAndProgress(cataXp, Config.skillOverflow)
        val name = Text.of("Catacombs", TextColor.RED)
        NeuRender.xpBar(graphics, name, DEADBUSH, x, y, SECTION_WIDTH, level, progress, maxed = level >= 50)
        if (isOverBar(x, y, mouseX, mouseY)) {
            tooltip.add(levelProgressText(cataXp, level, maxed = level >= MAX_CLASS_LEVEL && !Config.skillOverflow))
            tooltip.add(Text.of("Total XP: ", TextColor.GRAY) + Text.of(cataXp.toFormattedString(), TextColor.DARK_PURPLE))
        }

        NeuRender.alignedString(
            graphics,
            Text.of("Until Cata $floorLevelTo: ", TextColor.YELLOW),
            Text.of(floorLevelToXp.shorten(), TextColor.WHITE),
            x, y + 16, SECTION_WIDTH,
        )
        if (mouseX > x && mouseX < x + SECTION_WIDTH && mouseY > y + 16 && mouseY < y + 24) {
            tooltip.addAll(runsTooltip(data))
        }

        val calculate = Text.of("Calculate", TextColor.WHITE)
        NeuRender.shadowedString(graphics, calculate, x + SECTION_WIDTH - 17 - NeuRender.width(calculate) / 2f, y + 30f, 100)

        val normal = data.dungeonTypes["catacombs"]
        val master = data.dungeonTypes["master_catacombs"]
        val current = if (onMasterMode) master else normal
        val letter = if (onMasterMode) "M" else "F"
        val totalRuns = normal.runs(1..7) + master.runs(1..7)

        val miscTop = y + 55
        fun row(index: Int, label: String, value: String) = NeuRender.alignedString(
            graphics, Text.of(label, TextColor.YELLOW), Text.of(value, TextColor.WHITE), x, miscTop + 10 * index, SECTION_WIDTH,
        )
        row(0, "Total Runs $letter", "${current.runs(1..7)}")
        row(1, "Total Runs (${letter}5-7)  ", "${current.runs(5..7)}")
        row(2, "Secrets (Total)  ", data.secrets.shorten())
        row(3, "Secrets (/Run)  ", "${(data.secrets.toDouble() / totalRuns.coerceAtLeast(1) * 100).roundToLong() / 100.0}")
        row(4, "Mob Kills (Total)  ", ((normal?.mobsKilled ?: 0) + (master?.mobsKilled ?: 0)).shorten())

        val floorY = y + 117
        for (floor in 1..7) {
            val width = McFont.width("$floor")
            val buttonX = x + SECTION_WIDTH * floor / 8 - width / 2
            if (floor == floorTime) {
                NeuRender.flippedTexture(graphics, NeuRender.PV_ELEMENTS, buttonX - 2, floorY - 2, 9, 11, 20, 29, 0, 11, 256, 256)
            } else {
                NeuRender.texture(graphics, NeuRender.PV_ELEMENTS, buttonX - 2, floorY - 2, 9, 11, 20, 29, 0, 11, 256, 256)
            }
            NeuRender.shadowedString(graphics, Text.of("$floor", TextColor.WHITE), buttonX + width / 2f, floorY.toFloat(), 10)
        }

        val floor = current?.floors?.get("$floorTime")
        fun time(duration: Duration?) = if (duration == null || !duration.isPositive()) "N/A" else duration.toReadableTime()
        NeuRender.alignedString(graphics, Text.of("Floor $floorTime ", TextColor.YELLOW), Text.of(time(floor?.fastestTime), TextColor.WHITE), x, floorY + 10, SECTION_WIDTH)
        NeuRender.alignedString(graphics, Text.of("Floor $floorTime S", TextColor.YELLOW), Text.of(time(floor?.fastestTimeS), TextColor.WHITE), x, floorY + 20, SECTION_WIDTH)
        NeuRender.alignedString(graphics, Text.of("Floor $floorTime S+", TextColor.YELLOW), Text.of(time(floor?.fastestTimeSplus), TextColor.WHITE), x, floorY + 30, SECTION_WIDTH)
    }

    /** NEU's "runs until level" estimate: remaining XP over the average S+ XP per run, assuming the Expert Ring. */
    private fun runsTooltip(data: DungeonData): List<Component> = buildList {
        val shift = McClient.self.hasShiftDown()
        val type = data.dungeonTypes[if (onMasterMode) "master_catacombs" else "catacombs"]
        val floors = if (onMasterMode) MASTER_RUN_XP else NORMAL_RUN_XP
        val letter = if (onMasterMode) "M" else "F"

        val runs = floors.map { (floor, baseXp, cap) ->
            val completions = (type?.floors?.get("$floor")?.completions ?: 0).coerceAtMost(cap.toLong())
            var xp = baseXp * (completions / 100f + 1)
            if (!shift) xp *= 1.1f
            val runCount = ceil(floorLevelToXp / xp).toLong()
            add(Text.of("# $letter$floor Runs (${xp.shorten()} xp) : $runCount"))
            Triple(floor, runCount, type?.floors?.get("$floor")?.fastestTimeSplus ?: Duration.ZERO)
        }
        add(CommonText.EMPTY)

        var hasTime = false
        runs.forEach { (floor, runCount, fastest) ->
            if (fastest.inWholeMilliseconds > 1000) {
                val expected = (runCount * (fastest.inWholeMilliseconds * 1.2).toLong()).milliseconds
                add(Text.of("Expected Time ($letter$floor) : ${expected.toReadableTime()}"))
                hasTime = true
            }
        }
        if (hasTime) add(CommonText.EMPTY)

        if (!shift) add(Text.of("[Hold ", TextColor.GRAY) + Text.of("SHIFT", TextColor.YELLOW) + Text.of(" to show without Expert Ring]", TextColor.GRAY))
        if (McClient.self.hasControlDown()) {
            if (!shift) add(CommonText.EMPTY)
            add(Text.of("Number of runs is calculated as [Remaining XP]/[XP per Run].", TextColor.GRAY))
            add(Text.of("The [XP per Run] is the average xp gained from an S+ run", TextColor.GRAY))
            add(
                Text.of("The ", TextColor.GRAY) + Text.of("Catacombs Expert Ring", TextColor.DARK_PURPLE) +
                    Text.of(" is assumed to be used, unless ", TextColor.GRAY) + Text.of("SHIFT", TextColor.YELLOW) + Text.of(" is held.", TextColor.GRAY),
            )
            add(Text.of("[Time per run] is calculated using Fastest S+ x 120%", TextColor.GRAY))
        } else {
            add(Text.of("[Hold ", TextColor.GRAY) + Text.of("CTRL", TextColor.YELLOW) + Text.of(" to see details]", TextColor.GRAY))
        }
    }

    private fun calculateFloorLevelXp(cataXp: Long) {
        val target = targetText.trim().toIntOrNull() ?: return
        floorLevelTo = target
        floorLevelToXp = (totalXpForLevel(target) - cataXp).coerceAtLeast(0)
    }

    // endregion

    private fun renderBossCollections(graphics: GuiGraphicsExtractor, data: DungeonData, x: Int, y: Int) {
        NeuRender.shadowedString(graphics, Text.of("Boss Collections", TextColor.RED), x + SECTION_WIDTH / 2f, y.toFloat(), SECTION_WIDTH)
        val type = data.dungeonTypes[if (onMasterMode) "master_catacombs" else "catacombs"]
        val letter = if (onMasterMode) "M" else "F"
        for (floor in 1..7) {
            val completions = type?.floors?.get("$floor")?.completions ?: 0
            NeuRender.scaledItem(graphics, BOSS_HEADS[floor - 1], x - 4f, y + 10f + 20 * (floor - 1), 1.3f)
            NeuRender.alignedString(
                graphics,
                Text.of("${BOSS_NAMES[floor - 1]} ($letter$floor) ", TextColor.YELLOW),
                Text.of("$completions", TextColor.WHITE),
                x + 16, y + 18 + 20 * (floor - 1), SECTION_WIDTH - 15,
            )
        }
    }

    private fun renderClassLevels(
        graphics: GuiGraphicsExtractor,
        data: DungeonData,
        x: Int, y: Int,
        mouseX: Int, mouseY: Int,
        tooltip: MutableList<Component>,
    ) {
        NeuRender.shadowedString(graphics, Text.of("Class Levels", TextColor.DARK_PURPLE), x + SECTION_WIDTH / 2f, y.toFloat(), SECTION_WIDTH)
        CLASSES.forEachIndexed { index, (name, icon) ->
            val id = name.lowercase()
            val xp = data.classExperience[id] ?: 0L
            val (level, progress) = CatacombsCodecs.getLevelAndProgress(xp, false)
            val cappedLevel = level.coerceAtMost(MAX_CLASS_LEVEL)
            val maxed = level >= MAX_CLASS_LEVEL
            val barY = y + 20 + 29 * index
            val color = if (data.selectedClass == id) TextColor.GREEN else TextColor.WHITE
            NeuRender.xpBar(graphics, Text.of(name, color), icon, x, barY, SECTION_WIDTH, cappedLevel, progress, maxed)
            if (isOverBar(x, barY, mouseX, mouseY)) tooltip.add(levelProgressText(xp, cappedLevel, maxed))
        }
    }

    private fun isOverBar(x: Int, y: Int, mouseX: Int, mouseY: Int) = mouseX > x && mouseX < x + 120 && mouseY > y - 4 && mouseY < y + 13

    /** "MAXED!" or "<xp into level>/<xp for level>", the first line of NEU's XP bar tooltip. */
    private fun levelProgressText(xp: Long, level: Int, maxed: Boolean): Component {
        if (maxed) return Text.of("MAXED!", TextColor.GOLD)
        val levelStart = totalXpForLevel(level)
        val levelSize = totalXpForLevel(level + 1) - levelStart
        return Text.of("${(xp - levelStart).shorten()}/${levelSize.shorten()}", TextColor.DARK_PURPLE)
    }

    private fun invisibleButton(x: Int, y: Int, width: Int, height: Int, onClick: () -> Unit) = Button().also {
        it.setSize(width, height)
        it.setPosition(x, y)
        it.withTexture(null)
        it.withRenderer(WidgetRenderer { _, _, _ -> })
        it.withCallback(onClick)
    }

    private fun DungeonTypeData?.runs(floors: IntRange): Long = floors.sumOf { this?.floors?.get("$it")?.completions ?: 0L }

    private companion object {
        const val SECTION_WIDTH = 110
        const val MAX_CLASS_LEVEL = 50

        /** NEU keeps the selected floor across page switches. */
        var floorTime = 7

        val DEADBUSH: ItemStack = Items.DEAD_BUSH.defaultInstance
        val CATACOMBS_ICON: ItemStack by lazy { SkyBlockItemsRepo.getItemStackOrDefault("DUNGEON_STONE") }
        val MASTER_ICON: ItemStack by lazy { SkyBlockItemsRepo.getItemStackOrDefault("MASTER_SKULL_TIER_7") }

        val CLASSES = listOf(
            "Healer" to Items.POTION.defaultInstance,
            "Mage" to Items.BLAZE_ROD.defaultInstance,
            "Berserk" to Items.IRON_SWORD.defaultInstance,
            "Archer" to Items.BOW.defaultInstance,
            "Tank" to Items.LEATHER_CHESTPLATE.defaultInstance,
        )

        val BOSS_NAMES = listOf("Bonzo", "Scarf", "Professor", "Thorn", "Livid", "Sadan", "Necron")
        val BOSS_HEADS: List<ItemStack> by lazy {
            listOf(
                "12716ecbf5b8da00b05f316ec6af61e8bd02805b21eb8e440151468dc656549c",
                "7de7bbbdf22bfe17980d4e20687e386f11d59ee1db6f8b4762391b79a5ac532d",
                "9971cee8b833a62fc2a612f3503437fdf93cad692d216b8cf90bbb0538c47dd8",
                "8b6a72138d69fbbd2fea3fa251cabd87152e4f1c97e5f986bf685571db3cc0",
                "c1007c5b7114abec734206d4fc613da4f3a0e99f71ff949cedadc99079135a0b",
                "fa06cb0c471c1c9bc169af270cd466ea701946776056e472ecdaeb49f0f4a4dc",
                "a435164c05cea299a3f016bbbed05706ebb720dac912ce4351c2296626aecd9a",
            ).map(NeuRender::skullFromHash)
        }

        /** (floor, average S+ XP, completion cap for the bonus) from NEU's run calculator. */
        val NORMAL_RUN_XP = listOf(Triple(5, 2400f, 150), Triple(6, 4880f, 100), Triple(7, 28000f, 50))
        val MASTER_RUN_XP = listOf(
            Triple(3, 35000f, 50), Triple(4, 55000f, 50), Triple(5, 70000f, 50), Triple(6, 100000f, 50), Triple(7, 300000f, 50),
        )

        /** Total catacombs XP needed to reach [level]; past the table, each level costs the overflow amount. */
        fun totalXpForLevel(level: Int): Long {
            val experience = CatacombsCodecs.data.experience
            if (level <= 0 || experience.isEmpty()) return 0
            if (level <= experience.size) return experience[level - 1]
            return experience.last() + (level - experience.size) * CatacombsCodecs.data.experiencePerOverflow
        }
    }
}
