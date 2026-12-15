package me.owdding.skyblockpv.screens.windowed.tabs

import com.mojang.authlib.GameProfile
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.extensions.shorten
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.SortedEntry
import me.owdding.skyblockpv.data.api.skills.Pet
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypes
import tech.thatgravyboat.skyblockapi.api.datatype.getData
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/**
 * NotEnoughUpdates' pets page (`PetsPage`): every pet in a paged 5x4 grid, highest rarity first, and the selected
 * pet bobbing in the frame with its level bars, held item and XP. NEU only has the held item's stats in the pet's
 * tooltip; here it is named there and has a row in the free middle of the right panel. NEU's panorama behind the frame is a sky gradient here.
 */
class PetScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseWindowedPvScreen("PETS", gameProfile, profile) {

    override val tab: PvTab = PvTab.PETS
    override val neuPage: Boolean get() = true

    private var selected = -1
    private var page = 0

    override fun create(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        val pets = profile.pets.sortedWith(
            compareBy<Pet> { SortedEntry.RARITY.list.indexOf(it.tier).let { index -> if (index == -1) Int.MAX_VALUE else index } }
                .thenByDescending { it.exp },
        )
        if (selected == -1) selected = pets.indexOfFirst { it.active }
        val pageCount = ceil(pets.size / 20f).toInt()
        val startTime = System.currentTimeMillis()

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                graphics.fillGradient(left + 212, top + 44, left + 212 + 81, top + 44 + 108, SKY_TOP, SKY_BOTTOM)
                NeuRender.texture(graphics, NeuRender.PV_PETS, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)
                NeuRender.centered(graphics, Text.of("Pets", TextColor.DARK_PURPLE), left + 100, top + 14)

                val overArrows = mouseY > top + 6 && mouseY < top + 22
                if (page > 0) NeuRender.pageArrow(graphics, left + 100 - 15 - 12, top + 6, false, overArrows && mouseX > left + 68 && mouseX < left + 80)
                if (page < pageCount - 1) NeuRender.pageArrow(graphics, left + 100 + 15, top + 6, true, overArrows && mouseX > left + 120 && mouseX < left + 132)

                var tooltipPet: Pet? = null
                pets.drop(page * 20).take(20).forEachIndexed { index, pet ->
                    val x = left + (5 + PADDING_X + (PADDING_X + 20) * (index % 5)).toInt()
                    val y = top + (7 + PADDING_Y + (PADDING_Y + 20) * (index / 5)).toInt()
                    if (page * 20 + index == selected) {
                        NeuRender.tintedTexture(graphics, NeuRender.PV_ELEMENTS, x, y, 20, 20, 0, 20, 0, 20, 256, 256, SELECTED_TINT)
                    } else {
                        NeuRender.texture(graphics, NeuRender.PV_ELEMENTS, x, y, 20, 20, 0, 20, 0, 20, 256, 256)
                    }
                    graphics.item(pet.itemStack, x + 2, y + 2)
                    if (mouseX > x && mouseX < x + 20 && mouseY > y && mouseY < y + 20) tooltipPet = pet
                }

                pets.getOrNull(selected)?.let { pet ->
                    renderSelected(graphics, pet, left, top, startTime)
                    renderHeldItem(graphics, pet, left + 319, top + 90, mouseX, mouseY)
                }

                tooltipPet?.let { graphics.setComponentTooltipForNextFrame(McFont.self, petTooltip(it), mouseX, mouseY) }
            },
        )

        for (index in 0 until 20) {
            val x = left + (5 + PADDING_X + (PADDING_X + 20) * (index % 5)).toInt()
            val y = top + (7 + PADDING_Y + (PADDING_Y + 20) * (index / 5)).toInt()
            addRenderableWidget(invisibleButton(x, y, 20, 20) { if (page * 20 + index < pets.size) selected = page * 20 + index })
        }
        addRenderableWidget(invisibleButton(left + 68, top + 6, 12, 16) { if (page > 0) page-- })
        addRenderableWidget(invisibleButton(left + 115, top + 6, 12, 16) { if (page < pageCount - 1) page++ })
    }

    private fun renderSelected(graphics: GuiGraphicsExtractor, pet: Pet, left: Int, top: Int, startTime: Long) {
        val stack = pet.itemStack
        val display = petLabel(pet, withLevel = true)
        val x = left + 280
        val y = top + 67 + 15 * sin(((System.currentTimeMillis() - startTime) / 800.0) % (2 * PI)).toFloat()
        val half = McFont.width(display) / 2

        graphics.pose().pushMatrix()
        graphics.pose().translate(x.toFloat(), y)
        graphics.fill(-half - 1 - 28, -1, half + 1 - 28, 8, 0x64000000)
        graphics.text(McFont.self, display, -half - 28, 0, -1, true)
        graphics.pose().translate(-55f, 0f)
        graphics.pose().scale(3.5f, 3.5f)
        graphics.item(stack, 0, 0)
        graphics.pose().popMatrix()

        val levels = pet.cumulativeLevels
        val levelCap = pet.data.levelCap
        val levelStart = levels.getOrElse(pet.level - 1) { 0 }.toLong()
        val levelEnd = levels.getOrNull(pet.level)?.toLong()
        val requirement = if (levelEnd == null || pet.level >= levelCap) 0L else levelEnd - levelStart
        val progress = if (requirement == 0L) 0f else pet.progressToNextLevel.coerceIn(0f, 1f)

        // NEU drops the "[Lvl N] " prefix from the name for this row
        val name = petLabel(pet, withLevel = false)
        NeuRender.alignedString(graphics, name, Text.of("Level ${pet.level}", TextColor.WHITE), left + 319, top + 28, 98)
        NeuRender.bar(graphics, left + 319, top + 38, 98, pet.level / levelCap.toFloat())
        NeuRender.alignedString(graphics, Text.of("To Next LVL", TextColor.YELLOW), Text.of("${(progress * 100).toInt()}%", TextColor.WHITE), left + 319, top + 46, 98)
        NeuRender.bar(graphics, left + 319, top + 56, 98, progress)
        NeuRender.alignedString(
            graphics, Text.of("To Max LVL", TextColor.YELLOW), Text.of("${(pet.progressToMax * 100).toInt().coerceAtMost(100)}%", TextColor.WHITE),
            left + 319, top + 64, 98,
        )
        NeuRender.bar(graphics, left + 319, top + 74, 98, pet.progressToMax)

        NeuRender.alignedString(graphics, Text.of("Total XP", TextColor.YELLOW), Text.of(pet.exp.shorten(), TextColor.WHITE), left + 319, top + 125, 98)
        NeuRender.alignedString(
            graphics, Text.of("Current LVL XP", TextColor.YELLOW), Text.of((progress * requirement).toLong().shorten(), TextColor.WHITE),
            left + 319, top + 143, 98,
        )
        NeuRender.alignedString(graphics, Text.of("Required LVL XP", TextColor.YELLOW), Text.of(requirement.shorten(), TextColor.WHITE), left + 319, top + 161, 98)
    }

    /** The selected pet's held item between the level bars and the XP rows: its icon, name and, on hover, its tooltip. */
    private fun renderHeldItem(graphics: GuiGraphicsExtractor, pet: Pet, x: Int, y: Int, mouseX: Int, mouseY: Int) {
        val stack = pet.heldItemStack
        val textX = if (stack == null) x else x + 20
        val length = x + 98 - textX
        if (stack != null) graphics.item(stack, x, y + 1)
        NeuRender.alignedString(graphics, Text.of("Held Item", TextColor.YELLOW), Component.empty(), textX, y, length)
        NeuRender.alignedString(graphics, heldItemName(pet), Component.empty(), textX, y + 10, length)

        if (stack != null && NeuRender.isWithin(mouseX, mouseY, x, y, 98, 19)) {
            graphics.setTooltipForNextFrame(McFont.self, stack, mouseX, mouseY)
        }
    }

    /** The pet's own tooltip, which only counts the held item into its stats, with the item's name below it. */
    private fun petTooltip(pet: Pet): List<Component> = Screen.getTooltipFromItem(McClient.self, pet.itemStack) +
        Component.empty() +
        Text.of("Held Item: ", TextColor.GRAY).append(heldItemName(pet))

    /** Built like [petLabel], in the item's rarity colour; an item the repo doesn't know is named after its id. */
    private fun heldItemName(pet: Pet): Component {
        val id = pet.heldItem ?: return Component.literal("None").withStyle(PLAIN.withColor(TextColor.GRAY))
        val stack = pet.heldItemStack
        val name = stack?.let { LEGACY_CODE.replace(it.hoverName.string, "") } ?: id.removePrefix("PET_ITEM_").replace('_', ' ').toTitleCase()
        return Component.literal(name).withStyle(PLAIN.withColor(stack?.getData(DataTypes.RARITY)?.color ?: TextColor.WHITE))
    }

    /**
     * The pet's name built fresh as plain text in its rarity colour, with bold, italic and the rest explicitly off.
     * The repo item's name can carry styles and legacy formatting codes that make NEU's halo look smeared, so only
     * its stripped text is reused. NEU drops the "[Lvl N] " prefix for the detail row.
     */
    private fun petLabel(pet: Pet, withLevel: Boolean): Component {
        val plain = LEGACY_CODE.replace(pet.itemStack.hoverName.string, "")
        val petName = plain.substringAfter("] ").ifBlank { pet.type.replace('_', ' ').toTitleCase() }
        val label = Component.empty().withStyle(PLAIN)
        if (withLevel) label.append(Component.literal("[Lvl ${pet.level}] ").withStyle(PLAIN.withColor(TextColor.GRAY)))
        return label.append(Component.literal(petName).withStyle(PLAIN.withColor(pet.rarity.color)))
    }

    private fun invisibleButton(x: Int, y: Int, width: Int, height: Int, onClick: () -> Unit) = Button().also {
        it.setSize(width, height)
        it.setPosition(x, y)
        it.withTexture(null)
        it.withRenderer(WidgetRenderer { _, _, _ -> })
        it.withCallback(onClick)
    }

    private companion object {
        const val PADDING_X = (190 - 5 * 20) / 6f
        const val PADDING_Y = (202 - 4 * 20) / 5f
        const val SKY_TOP = 0xFF5B7DB1.toInt()
        const val SKY_BOTTOM = 0xFFA9C3DE.toInt()

        // Every decoration explicitly off, so nothing inherited from a parent component can turn bold back on
        val PLAIN: Style = Style.EMPTY.withBold(false).withItalic(false).withUnderlined(false).withStrikethrough(false).withObfuscated(false)
        val LEGACY_CODE = Regex("\u00A7.")

        /** NEU's `color(1, 185/255, 0)` on the selected pet's slot. */
        const val SELECTED_TINT = 0xFFFFB900.toInt()
    }
}
