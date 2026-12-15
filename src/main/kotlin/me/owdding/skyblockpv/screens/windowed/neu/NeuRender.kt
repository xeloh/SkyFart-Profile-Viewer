package me.owdding.skyblockpv.screens.windowed.neu

import me.owdding.lib.extensions.ItemUtils.createSkull
import me.owdding.skyblockpv.SkyBlockPv
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.util.ARGB
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileType
import tech.thatgravyboat.skyblockapi.helpers.McFont
import java.util.Base64
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Port of the drawing primitives NotEnoughUpdates' profile viewer is built from
 * (`GuiProfileViewer` / `Utils`), so the NEU-style layout can use NEU's literal coordinates.
 *
 * All positions are absolute GUI coordinates, exactly like NEU's `guiLeft + n` arithmetic.
 */
object NeuRender {

    /** `GuiProfileViewer.sizeX` / `sizeY`. */
    const val SIZE_X = 431
    const val SIZE_Y = 202

    /** Width/height of one top tab in `pv_elements.png`. */
    const val TAB_SIZE = 28

    /** How far the selected top tab and side button reach into the window. */
    const val TAB_OVERLAP = 4

    private fun neu(name: String): Identifier = SkyBlockPv.id("textures/gui/neu/$name.png")

    val PV_BG = neu("pv_bg")
    val PV_BASIC = neu("pv_basic")
    val PV_ELEMENTS = neu("pv_elements")
    val PV_DROPDOWN = neu("pv_dropdown")
    val PV_DUNG = neu("pv_dung")
    val PV_EXTRA = neu("pv_extra")
    val PV_LEVELS = neu("pv_levels")
    val PV_INVS = neu("pv_invs")
    val PV_COLS = neu("pv_cols")
    val PV_PETS = neu("pv_pets")
    val PV_MINING = neu("pv_mining")
    val PV_TROPHY_FISH = neu("pv_trophy_fish_tab")
    val PV_BESTIARY = neu("pv_bestiary_tab")
    private val PV_IRONMAN = neu("pv_ironman")
    private val PV_BINGO = neu("pv_bingo")
    private val PV_STRANDED = neu("pv_stranded")
    private val PV_UNKNOWN = neu("pv_unknown")

    /** NEU binds 1.8's `icons.png` for skill bars; modern versions ship the same art as these 182x5 sprites. */
    private val XP_BAR_BACKGROUND = Identifier.withDefaultNamespace("hud/experience_bar_background")
    private val XP_BAR_PROGRESS = Identifier.withDefaultNamespace("hud/experience_bar_progress")
    private const val XP_BAR_WIDTH = 182
    private const val XP_BAR_HEIGHT = 5

    /** NEU's `new Color(63, 224, 208)` (profile selector / SkyCrypt button label). */
    const val DROPDOWN_TEXT = 0xFF3FE0D0.toInt()

    /** NEU's `new Color(33, 112, 104)` (entries of the expanded profile dropdown). */
    const val DROPDOWN_ENTRY_TEXT = 0xFF217068.toInt()

    /** `4210752`, the base color of `Utils.renderAlignedString`. */
    private const val ALIGNED_TEXT = 0xFF404040.toInt()

    private const val FONT_HEIGHT = 9

    fun gameModeIcon(type: ProfileType): Identifier? = when (type) {
        ProfileType.NORMAL -> null
        ProfileType.IRONMAN -> PV_IRONMAN
        ProfileType.BINGO -> PV_BINGO
        ProfileType.STRANDED -> PV_STRANDED
        ProfileType.UNKNOWN -> PV_UNKNOWN
    }

    /** A full, unscaled texture (`Utils.drawTexturedRect(x, y, w, h, filter)`). */
    fun texture(graphics: GuiGraphicsExtractor, texture: Identifier, x: Int, y: Int, width: Int, height: Int) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, width, height, width, height, width, height)
    }

    /**
     * `Utils.drawTexturedRect(x, y, w, h, uMin, uMax, vMin, vMax)` where the UVs are given in texture pixels
     * instead of NEU's normalised floats (`u / textureWidth`).
     */
    fun texture(
        graphics: GuiGraphicsExtractor,
        texture: Identifier,
        x: Int, y: Int, width: Int, height: Int,
        uMin: Int, uMax: Int, vMin: Int, vMax: Int,
        textureWidth: Int, textureHeight: Int,
    ) {
        graphics.blit(
            RenderPipelines.GUI_TEXTURED, texture,
            x, y, uMin.toFloat(), vMin.toFloat(),
            width, height, uMax - uMin, vMax - vMin,
            textureWidth, textureHeight,
        )
    }

    fun width(text: Component) = McFont.self.width(text)

    /** `fr.drawString(text, x, y, color, shadow)`. */
    fun text(graphics: GuiGraphicsExtractor, text: Component, x: Int, y: Int, shadow: Boolean = true, color: Int = -1) {
        graphics.text(McFont.self, text, x, y, color, shadow)
    }

    /** `Utils.drawStringCentered`: centred on both axes around (x, y). */
    fun centered(graphics: GuiGraphicsExtractor, text: Component, x: Int, y: Int, shadow: Boolean = true, color: Int = -1) {
        val x2 = x - width(text) / 2f
        val y2 = y - FONT_HEIGHT / 2f
        graphics.pose().pushMatrix()
        graphics.pose().translate(x2, y2)
        graphics.text(McFont.self, text, 0, 0, color, shadow)
        graphics.pose().popMatrix()
    }

    /** `Utils.drawStringScaled`: text at [scale] with its top-left at (x, y). */
    fun scaledText(graphics: GuiGraphicsExtractor, text: Component, x: Float, y: Float, scale: Float) {
        graphics.pose().pushMatrix()
        graphics.pose().translate(x, y)
        graphics.pose().scale(scale, scale)
        graphics.text(McFont.self, text, 0, 0, -1, true)
        graphics.pose().popMatrix()
    }

    /** `Utils.drawStringCenteredScaled`. Like NEU it centres the unscaled size, so larger text leans right and down. */
    fun centeredScaled(graphics: GuiGraphicsExtractor, text: Component, x: Int, y: Int, scale: Float) =
        scaledText(graphics, text, x - width(text) / 2f, y - FONT_HEIGHT / 2f, scale)

    /** `Utils.drawStringCenteredScaledMaxWidth`: shrinks the text to fit [maxWidth], centred around (x, y). */
    fun centeredScaledMaxWidth(
        graphics: GuiGraphicsExtractor,
        text: Component,
        x: Float, y: Float,
        maxWidth: Int,
        color: Int,
        shadow: Boolean = true,
    ) {
        val textWidth = width(text).coerceAtLeast(1)
        val factor = min(1f, maxWidth / textWidth.toFloat())
        val newWidth = min(textWidth, maxWidth)
        val fontHeight = 8 * factor

        graphics.pose().pushMatrix()
        graphics.pose().translate(x - newWidth / 2, y - fontHeight / 2)
        graphics.pose().scale(factor, factor)
        graphics.text(McFont.self, text, 0, 0, color, shadow)
        graphics.pose().popMatrix()
    }

    /** NEU's soft black halo: 12 copies of the uncoloured text at half-pixel offsets. */
    private fun halo(graphics: GuiGraphicsExtractor, plain: String, x: Float, y: Float, scale: Float = 1f) {
        for (xOff in -2..2) {
            for (yOff in -2..2) {
                if (abs(xOff) == abs(yOff)) continue
                val alpha = 200 / max(abs(xOff), abs(yOff))
                graphics.pose().pushMatrix()
                graphics.pose().translate(x + xOff / 2f * scale, y + yOff / 2f * scale)
                graphics.pose().scale(scale, scale)
                graphics.text(McFont.self, plain, 0, 0, ARGB.color(alpha, 0, 0, 0), false)
                graphics.pose().popMatrix()
            }
        }
    }

    /** `Utils.renderShadowedString`: halo'd text centred on [x] and shrunk to [maxLength]. */
    fun shadowedString(graphics: GuiGraphicsExtractor, text: Component, x: Float, y: Float, maxLength: Int) {
        val textWidth = width(text).coerceAtLeast(1)
        val factor = min(1f, maxLength / textWidth.toFloat())
        val newWidth = min(textWidth, maxLength)
        val drawX = x - newWidth / 2
        val drawY = y + 4 - 8 * factor / 2
        halo(graphics, text.string, drawX, drawY, factor)
        graphics.pose().pushMatrix()
        graphics.pose().translate(drawX, drawY)
        graphics.pose().scale(factor, factor)
        graphics.text(McFont.self, text, 0, 0, ALIGNED_TEXT, false)
        graphics.pose().popMatrix()
    }

    /** `Utils.renderAlignedString`: [first] left-aligned at [x], [second] right-aligned at `x + length`. */
    fun alignedString(graphics: GuiGraphicsExtractor, first: Component, second: Component, x: Int, y: Int, length: Int) {
        val combined = Component.empty().append(first).append(" ").append(second)
        if (width(combined) >= length) {
            shadowedString(graphics, combined, x + length / 2f, y.toFloat(), length)
            return
        }

        halo(graphics, first.string, x.toFloat(), y.toFloat())
        graphics.text(McFont.self, first, x, y, ALIGNED_TEXT, false)

        val secondX = x + length - width(second)
        halo(graphics, second.string, secondX.toFloat(), y.toFloat())
        graphics.text(McFont.self, second, secondX, y, ALIGNED_TEXT, false)
    }

    private fun barSegment(graphics: GuiGraphicsExtractor, sprite: Identifier, x: Float, y: Int, width: Float, u: Float) {
        val w = width.roundToInt()
        if (w <= 0) return
        graphics.blitSprite(
            RenderPipelines.GUI_TEXTURED, sprite,
            XP_BAR_WIDTH, XP_BAR_HEIGHT,
            u.roundToInt(), 0,
            x.roundToInt(), y,
            w, XP_BAR_HEIGHT,
        )
    }

    /**
     * `GuiProfileViewer.renderBar`: an XP bar shortened to [xSize] by taking the left half and right half of
     * the vanilla bar so both end caps survive. [completed] is snapped to 5% steps like NEU.
     */
    fun bar(graphics: GuiGraphicsExtractor, x: Int, y: Int, xSize: Int, completed: Float) {
        val done = (completed.coerceIn(0f, 1f) / 0.05f).roundToInt() * 0.05f
        val notDone = 1 - done
        val half = xSize / 2f

        if (done < 0.5f) {
            barSegment(graphics, XP_BAR_BACKGROUND, x + xSize * done, y, (0.5f - done) * xSize, xSize * done)
        }
        if (done < 1f) {
            val offset = max(xSize * (done - 0.5f), 0f)
            barSegment(graphics, XP_BAR_BACKGROUND, x + half + offset, y, min(xSize * notDone, half), XP_BAR_WIDTH - half + offset)
        }
        if (done > 0f) {
            barSegment(graphics, XP_BAR_PROGRESS, x.toFloat(), y, min(xSize * done, half), 0f)
        }
        if (done > 0.5f) {
            barSegment(graphics, XP_BAR_PROGRESS, x + half, y, min(xSize * (done - 0.5f), half), XP_BAR_WIDTH - half)
        }
    }

    /**
     * `GuiProfileViewer.renderGoldBar`. NEU recolours the bar with its `make_gold` shader; without that shader we
     * draw the bar frame and fill its inside with NEU's gold.
     */
    fun goldBar(graphics: GuiGraphicsExtractor, x: Int, y: Int, xSize: Int) {
        bar(graphics, x, y, xSize, 0f)
        graphics.fill(x + 1, y + 1, x + xSize - 1, y + XP_BAR_HEIGHT - 1, 0xFFE8A317.toInt())
        graphics.fill(x + 1, y + 1, x + xSize - 1, y + 2, 0xFFFFE066.toInt())
    }

    fun isWithin(mouseX: Int, mouseY: Int, x: Int, y: Int, width: Int, height: Int) =
        mouseX > x && mouseX < x + width && mouseY > y && mouseY < y + height

    /** Vanilla's chest container texture, `generic_54.png`, used by NEU's inventory page. */
    val CHEST_TEXTURE: Identifier = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png")

    // NEU uses 1.8's resource_packs.png arrows; these recipe book arrows are the modern equivalent.
    private val PAGE_FORWARD = Identifier.withDefaultNamespace("recipe_book/page_forward")
    private val PAGE_FORWARD_HIGHLIGHTED = Identifier.withDefaultNamespace("recipe_book/page_forward_highlighted")
    private val PAGE_BACKWARD = Identifier.withDefaultNamespace("recipe_book/page_backward")
    private val PAGE_BACKWARD_HIGHLIGHTED = Identifier.withDefaultNamespace("recipe_book/page_backward_highlighted")

    /** The same as [texture], but rotated 180°: NEU draws "pressed" elements by swapping uMin/uMax and vMin/vMax. */
    fun flippedTexture(
        graphics: GuiGraphicsExtractor,
        texture: Identifier,
        x: Int, y: Int, width: Int, height: Int,
        uMin: Int, uMax: Int, vMin: Int, vMax: Int,
        textureWidth: Int, textureHeight: Int,
    ) {
        graphics.pose().pushMatrix()
        graphics.pose().translate((x + width).toFloat(), (y + height).toFloat())
        graphics.pose().scale(-1f, -1f)
        texture(graphics, texture, 0, 0, width, height, uMin, uMax, vMin, vMax, textureWidth, textureHeight)
        graphics.pose().popMatrix()
    }

    /** [texture] multiplied by [color] (NEU's `GlStateManager.color` before a draw). */
    fun tintedTexture(
        graphics: GuiGraphicsExtractor,
        texture: Identifier,
        x: Int, y: Int, width: Int, height: Int,
        uMin: Int, uMax: Int, vMin: Int, vMax: Int,
        textureWidth: Int, textureHeight: Int,
        color: Int,
    ) {
        if (width <= 0 || height <= 0) return
        graphics.blit(
            RenderPipelines.GUI_TEXTURED, texture,
            x, y, uMin.toFloat(), vMin.toFloat(),
            width, height, uMax - uMin, vMax - vMin,
            textureWidth, textureHeight, color,
        )
    }

    /** `Utils.drawItemStackWithText`: the item with [text] in place of its stack count. */
    fun itemWithText(graphics: GuiGraphicsExtractor, stack: ItemStack, x: Int, y: Int, text: String) {
        graphics.item(stack, x, y)
        graphics.itemDecorations(McFont.self, stack, x, y, text)
    }

    /** An item drawn at [scale] with its top-left at (x, y). */
    fun scaledItem(graphics: GuiGraphicsExtractor, stack: ItemStack, x: Float, y: Float, scale: Float) {
        graphics.pose().pushMatrix()
        graphics.pose().translate(x, y)
        graphics.pose().scale(scale, scale)
        graphics.item(stack, 0, 0)
        graphics.pose().popMatrix()
    }

    /** A 12x16 page arrow, as NEU draws them for its paged inventories and collections. */
    fun pageArrow(graphics: GuiGraphicsExtractor, x: Int, y: Int, forward: Boolean, highlighted: Boolean) {
        val sprite = when {
            forward && highlighted -> PAGE_FORWARD_HIGHLIGHTED
            forward -> PAGE_FORWARD
            highlighted -> PAGE_BACKWARD_HIGHLIGHTED
            else -> PAGE_BACKWARD
        }
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 12, 16)
    }

    /**
     * `GuiProfileViewer.renderXpBar`: label and level over a bar of [xSize], with the icon at 0.7x to the left.
     * The caller handles the tooltip (hover box: x..x+120, y-4..y+13).
     */
    fun xpBar(
        graphics: GuiGraphicsExtractor,
        name: Component,
        icon: ItemStack,
        x: Int, y: Int, xSize: Int,
        level: Int, progress: Float, maxed: Boolean,
    ) {
        alignedString(graphics, name, Component.literal("$level").withColor(0xFFFFFF), x + 14, y - 4, xSize - 20)
        if (maxed) goldBar(graphics, x, y + 6, xSize) else bar(graphics, x, y + 6, xSize, progress)
        scaledItem(graphics, icon, x.toFloat(), y - 6f, 0.7f)
    }

    /** A translucent button with a thin border and rounded corners, a little brighter while [hovered]. Its label is up to the caller. */
    fun bubble(graphics: GuiGraphicsExtractor, x: Int, y: Int, width: Int, height: Int, hovered: Boolean) {
        val right = x + width
        val bottom = y + height
        val border = if (hovered) 0x70FFFFFF else 0x38FFFFFF
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, if (hovered) 0x28FFFFFF else 0x14FFFFFF)
        graphics.fill(x + 1, y, right - 1, y + 1, border)
        graphics.fill(x + 1, bottom - 1, right - 1, bottom, border)
        graphics.fill(x, y + 1, x + 1, bottom - 1, border)
        graphics.fill(right - 1, y + 1, right, bottom - 1, border)
    }

    /**
     * `pv_bg` without the part of its border that the selected top tab and side button cover (-1 for none). Both are
     * translucent where they open into the window, so the border would show through them; NEU hides it with depth testing.
     */
    fun background(graphics: GuiGraphicsExtractor, guiLeft: Int, guiTop: Int, selectedTab: Int, selectedSide: Int) {
        fun part(x0: Int, y0: Int, x1: Int, y1: Int) {
            if (x0 >= x1 || y0 >= y1) return
            texture(graphics, PV_BG, guiLeft + x0, guiTop + y0, x1 - x0, y1 - y0, x0, x1, y0, y1, SIZE_X, SIZE_Y)
        }

        val topStart = if (selectedSide == 0) TAB_OVERLAP else 0
        if (selectedTab >= 0) {
            part(topStart, 0, selectedTab * TAB_SIZE, TAB_OVERLAP)
            part((selectedTab + 1) * TAB_SIZE, 0, SIZE_X, TAB_OVERLAP)
        } else {
            part(topStart, 0, SIZE_X, TAB_OVERLAP)
        }
        if (selectedSide >= 0) {
            part(0, TAB_OVERLAP, TAB_OVERLAP, selectedSide * TAB_SIZE)
            part(0, (selectedSide + 1) * TAB_SIZE, TAB_OVERLAP, SIZE_Y)
        } else {
            part(0, TAB_OVERLAP, TAB_OVERLAP, SIZE_Y)
        }
        part(TAB_OVERLAP, TAB_OVERLAP, SIZE_X, SIZE_Y)
    }

    /**
     * A left-side page button (DungeonPage.drawSideButton) at (guiLeft - 28, guiTop + 28 * index). A [pressed] one reaches
     * [overlap] pixels into the window.
     */
    fun sideButton(
        graphics: GuiGraphicsExtractor, guiLeft: Int, guiTop: Int, index: Int, icon: ItemStack, pressed: Boolean, overlap: Int = TAB_OVERLAP,
    ) {
        val x = guiLeft - 28
        val y = guiTop + index * 28
        if (pressed) {
            val vMin = if (index != 0) 228 else 200
            texture(graphics, PV_ELEMENTS, x, y, 28 + overlap, 28, 224, 252 + overlap, vMin, vMin + 28, 256, 256)
        } else {
            texture(graphics, PV_ELEMENTS, x, y, 28, 28, 193, 223, 200, 228, 256, 256)
        }
        graphics.item(icon, x + 8, y + 7)
    }

    /** The 20x20 slot from `pv_elements`; [selected] draws it rotated, which reads as pressed. */
    fun slot(graphics: GuiGraphicsExtractor, x: Int, y: Int, selected: Boolean) {
        if (selected) {
            flippedTexture(graphics, PV_ELEMENTS, x, y, 20, 20, 0, 20, 0, 20, 256, 256)
        } else {
            texture(graphics, PV_ELEMENTS, x, y, 20, 20, 0, 20, 0, 20, 256, 256)
        }
    }

    /**
     * The collection/minion tile: the slot texture with its bottom [completed] fraction tinted
     * NEU's gold (`color(1, 185/255, 0)`).
     */
    fun progressSlot(graphics: GuiGraphicsExtractor, x: Int, y: Int, completed: Float) {
        val done = completed.coerceIn(0f, 1f)
        val emptyHeight = (20 * (1 - done)).roundToInt()
        texture(graphics, PV_ELEMENTS, x, y, 20, emptyHeight, 0, 20, 0, emptyHeight, 256, 256)
        tintedTexture(graphics, PV_ELEMENTS, x, y + emptyHeight, 20, 20 - emptyHeight, 0, 20, emptyHeight, 20, 256, 256, 0xFFFFB900.toInt())
    }

    /** A player head with the texture at `textures.minecraft.net/texture/<hash>`. */
    fun skullFromHash(hash: String): ItemStack {
        val json = """{"textures":{"SKIN":{"url":"http://textures.minecraft.net/texture/$hash"}}}"""
        return createSkull(Base64.getEncoder().encodeToString(json.toByteArray()))
    }
}
