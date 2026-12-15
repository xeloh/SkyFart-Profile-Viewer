package me.owdding.skyblockpv.config

import com.teamresourceful.resourcefulconfig.api.client.ResourcefulConfigScreen
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.feature.PartyFinderJoin
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.utils.Utils.unaryPlus
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import kotlin.reflect.KMutableProperty0

/**
 * The `/pv config` screen, drawn in NEU's profile viewer window. On the left is NEU's "Page layout" (the top tab
 * order), on the right the profile viewer settings, and below the window NEU's dropdown-style buttons. Settings that
 * don't fit a toggle (autocomplete sources, theme, developer options) stay on SkyBlockPV's full settings screen.
 */
class NeuConfigScreen(private val parent: Screen?) : Screen(Text.of("SF PV Settings")) {

    private class Option(val key: String, val value: () -> Component, val onClick: () -> Unit) {
        val label: Component get() = Component.translatable("skyblockpv.config.$key")
        val description: List<Component>
            get() = Component.translatable("skyblockpv.config.$key.desc").string.split('\n').map { Text.of(it, TextColor.GRAY) }
    }

    private val options: List<Option> = listOf(
        cycle("default_page", { PvTab.ordered() }, { PvTab.defaultPage }, { Config.defaultPage = it.name }) { +"tab.${it.name.lowercase()}" },
        toggle("remember_last_tab", Config::rememberLastTab),
        toggle("profile_chat_click", Config::profileChatClick),
        toggle("profile_chat_click_other", Config::profileChatClickOther),
        toggle("profile_spying", Config::profileSpying),
        cycle("party_finder_message", { PartyFinderJoin.State.entries }, { Config.partyFinderMessage }, { Config.partyFinderMessage = it }) {
            Component.translatable(it.translationKey)
        },
        cycle("currency", { ConfigCurrency.entries }, { Config.currency }, { Config.currency = it }) { Text.of(it.name) },
        toggle("skill_overflow", Config::skillOverflow),
        toggle("replace_statistics_button", Config::replaceStatisticsButton),
    )

    private var left = 0
    private var top = 0

    override fun init() {
        super.init()
        left = (width - NeuRender.SIZE_X) / 2
        top = (height - NeuRender.SIZE_Y) / 2

        addRenderableOnly(Renderable { graphics, mouseX, mouseY, _ -> renderWindow(graphics, mouseX, mouseY) })

        // Page layout: the up and down arrows of each row
        PvTab.entries.indices.forEach { index ->
            val y = rowY(index)
            val (upX, downX) = arrowXs()
            addRenderableWidget(invisibleButton(upX - 1, y - 1, ARROW_HIT, ROW_HEIGHT) { moveTab(index, -1) })
            addRenderableWidget(invisibleButton(downX - 1, y - 1, ARROW_HIT, ROW_HEIGHT) { moveTab(index, 1) })
        }

        // Settings: the whole row toggles or cycles
        options.forEachIndexed { index, option ->
            addRenderableWidget(invisibleButton(left + SETTINGS_X - 2, rowY(index) - 1, SETTINGS_WIDTH + 4, ROW_HEIGHT) { option.onClick(); save() })
        }

        // NEU's dropdown buttons under the window, where the profile selector and SkyCrypt buttons sit on the viewer
        val buttonY = top + NeuRender.SIZE_Y + 3
        addRenderableWidget(dropdownButton(left, buttonY, "Reset Layout") { Config.pageLayout = emptyArray(); save() })
        addRenderableWidget(dropdownButton(left + 106, buttonY, "All Settings") {
            McClient.setScreenAsync { ResourcefulConfigScreen.getFactory(SkyBlockPv.MOD_ID).apply(this) }
        })
        addRenderableWidget(dropdownButton(left + NeuRender.SIZE_X - 100, buttonY, "Done") { onClose() })
    }

    private fun renderWindow(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        NeuRender.texture(graphics, NeuRender.PV_BG, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)
        var tooltip: List<Component>? = null

        // Page layout
        NeuRender.centered(graphics, Text.of("Page Layout", TextColor.DARK_PURPLE), left + LAYOUT_X + LAYOUT_WIDTH / 2, top + 11, color = TITLE)
        val (upX, downX) = arrowXs()
        PvTab.ordered().forEachIndexed { index, tab ->
            val y = rowY(index)
            val nameColor = if (tab.hasNeuPage) TextColor.YELLOW else TextColor.GOLD
            val name = Component.empty()
                .append(Text.of("${index + 1}. ", TextColor.DARK_GRAY))
                .append((+"tab.${tab.name.lowercase()}").withStyle { it.withColor(nameColor) })
            NeuRender.scaledItem(graphics, tab.getNeuIcon(null), left + LAYOUT_X.toFloat(), y.toFloat(), 0.5f)
            NeuRender.text(graphics, name, left + LAYOUT_X + 11, y, shadow = true)

            val overUp = NeuRender.isWithin(mouseX, mouseY, upX - 1, y - 1, ARROW_HIT, ROW_HEIGHT)
            val overDown = NeuRender.isWithin(mouseX, mouseY, downX - 1, y - 1, ARROW_HIT, ROW_HEIGHT)
            if (index > 0) NeuRender.text(graphics, Text.of("▲", if (overUp) TextColor.WHITE else TextColor.GRAY), upX, y)
            if (index < PvTab.entries.size - 1) NeuRender.text(graphics, Text.of("▼", if (overDown) TextColor.WHITE else TextColor.GRAY), downX, y)

            if (NeuRender.isWithin(mouseX, mouseY, left + LAYOUT_X, y - 1, upX - left - LAYOUT_X - 2, ROW_HEIGHT)) {
                tooltip = buildList {
                    add(+"tab.${tab.name.lowercase()}")
                    if (tab == PvTab.defaultPage) add(Text.of("Opens first with /pv", TextColor.GREEN))
                    if (!tab.hasNeuPage) add(Text.of("SkyBlockPV-only page", TextColor.GRAY))
                }
            }
        }

        // Settings
        NeuRender.centered(graphics, Text.of("Settings", TextColor.DARK_PURPLE), left + SETTINGS_X + SETTINGS_WIDTH / 2, top + 11, color = TITLE)
        options.forEachIndexed { index, option ->
            val y = rowY(index)
            val x = left + SETTINGS_X
            if (NeuRender.isWithin(mouseX, mouseY, x - 2, y - 1, SETTINGS_WIDTH + 4, ROW_HEIGHT)) {
                graphics.fill(x - 2, y - 2, x + SETTINGS_WIDTH + 2, y + ROW_HEIGHT - 2, HOVER)
                tooltip = listOf(option.label.copy().withStyle { it.withColor(TextColor.YELLOW) }) + option.description
            }
            NeuRender.alignedString(graphics, option.label.copy().withStyle { it.withColor(TextColor.YELLOW) }, option.value(), x, y, SETTINGS_WIDTH)
        }

        tooltip?.let { graphics.setComponentTooltipForNextFrame(McFont.self, it, mouseX, mouseY) }
    }

    private fun rowY(index: Int) = top + 24 + ROW_HEIGHT * index

    /** The x of the up and down arrows, right-aligned in the layout column. */
    private fun arrowXs(): Pair<Int, Int> {
        val downX = left + LAYOUT_X + LAYOUT_WIDTH - McFont.width("▼")
        return downX - ARROW_HIT to downX
    }

    private fun moveTab(index: Int, by: Int) {
        val order = PvTab.ordered().toMutableList()
        val target = index + by
        if (target !in order.indices) return
        order.add(target, order.removeAt(index))
        Config.pageLayout = order.map { it.name }.toTypedArray()
        save()
    }

    private fun save() = SkyBlockPv.config.save()

    override fun onClose() {
        McClient.setScreenAsync { parent }
    }

    override fun isPauseScreen() = false

    private fun invisibleButton(x: Int, y: Int, width: Int, height: Int, onClick: () -> Unit) = Button().also {
        it.setSize(width, height)
        it.setPosition(x, y)
        it.withTexture(null)
        it.withRenderer(WidgetRenderer { _, _, _ -> })
        it.withCallback(onClick)
    }

    /** NEU's `pv_dropdown` button, as under the profile viewer window. */
    private fun dropdownButton(x: Int, y: Int, label: String, onClick: () -> Unit) = Button().also {
        it.setSize(100, 20)
        it.setPosition(x, y)
        it.withTexture(null)
        it.withRenderer(
            WidgetRenderer { graphics, _, _ ->
                NeuRender.texture(graphics, NeuRender.PV_DROPDOWN, x, y, 100, 20, 0, 100, 0, 20, 200, 185)
                NeuRender.centeredScaledMaxWidth(graphics, Text.of(label), x + 50f, y + 10f, 90, NeuRender.DROPDOWN_TEXT)
            },
        )
        it.withCallback(onClick)
    }

    private companion object {
        const val ROW_HEIGHT = 11
        const val ARROW_HIT = 10
        const val LAYOUT_X = 12
        const val LAYOUT_WIDTH = 180
        const val SETTINGS_X = 214
        const val SETTINGS_WIDTH = 204
        const val TITLE = 0xFF404040.toInt()
        const val HOVER = 0x30FFFFFF

        fun toggle(key: String, property: KMutableProperty0<Boolean>) = Option(
            key,
            { if (property.get()) Text.of("ON", TextColor.GREEN) else Text.of("OFF", TextColor.RED) },
            { property.set(!property.get()) },
        )

        fun <T> cycle(key: String, values: () -> List<T>, get: () -> T, set: (T) -> Unit, name: (T) -> Component) = Option(
            key,
            { name(get()).copy().withStyle { it.withColor(TextColor.WHITE) } },
            {
                val all = values()
                set(all[(all.indexOf(get()) + 1).mod(all.size)])
            },
        )
    }
}
