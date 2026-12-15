package me.owdding.skyblockpv.screens.windowed.tabs.collection

import com.mojang.authlib.GameProfile
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.extensions.shorten
import me.owdding.skyblockpv.api.CollectionAPI
import me.owdding.skyblockpv.api.CollectionAPI.getProgressToMax
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.repo.MinionCodecs
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.tabs.base.Category
import me.owdding.skyblockpv.utils.components.PvLayouts
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

/**
 * NotEnoughUpdates' collections page (`CollectionsPage`): a category column on the left, the category's collections
 * in a 5x4 grid and its minions in a second 5x4 grid. Each tile fills with gold as it nears its max tier.
 * SkyBlockPV only has coop totals, so the "Collected" line shows the same total as NEU's "Total Collected".
 */
class NeuCollectionScreen(
    gameProfile: GameProfile,
    profile: SkyBlockProfile? = null,
    private var selected: CollectionCategories = CollectionCategories.FARMING,
) : BaseCollectionScreen(gameProfile, profile) {

    override val neuPage: Boolean get() = true
    override val neuSideCategories: List<Category> get() = emptyList()

    private var page = 0

    override fun getLayout(bg: DisplayWidget): Layout = PvLayouts.empty()

    private class Tile(val stack: ItemStack, val tier: Int, val tierText: String, val completed: Float, val below: String?, val tooltip: List<Component>)

    override fun createNeu(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        val categories = CollectionCategories.entries.filter { it != CollectionCategories.MINION }
        if (selected !in categories) selected = categories.first()
        val collectionsLoaded = profile.collections != null

        val collections = collectionTiles(selected)
        val minions = minionTiles(selected)
        val maxPage = maxOf(collections.size, minions.size) / 20
        page = page.coerceIn(0, maxPage.coerceAtMost(1))
        val categoryStep = (162f / (categories.size - 1 + 0.0000001f)).toInt()

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                NeuRender.texture(graphics, NeuRender.PV_COLS, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)
                if (!collectionsLoaded) {
                    NeuRender.centered(graphics, Text.of("Collection API not enabled!", TextColor.RED), left + 134, top + 101)
                    return@Renderable
                }

                categories.forEachIndexed { index, category ->
                    val y = top + 10 + categoryStep * index
                    val isSelected = category == selected
                    NeuRender.slot(graphics, left + 7, y, isSelected)
                    val offset = if (isSelected) 3 else 2
                    NeuRender.itemWithText(graphics, category.icon, left + 7 + offset, y + offset, "${index + 1}")
                }

                if (maxPage != 0) {
                    val overArrows = mouseY > top + 6 && mouseY < top + 22
                    if (page > 0) {
                        NeuRender.pageArrow(graphics, left + 100 - 15 - 12, top + 6, false, overArrows && mouseX > left + 68 && mouseX < left + 80)
                    }
                    if (page < 1) {
                        NeuRender.pageArrow(graphics, left + 100 + 15 + 250, top + 6, true, overArrows && mouseX > left + 370 && mouseX < left + 382)
                    }
                }

                val title = selected.hover
                NeuRender.centered(graphics, Text.of("$title Collections"), left + 134, top + 14, color = TITLE)
                NeuRender.centered(graphics, Text.of("$title Minions"), left + 326, top + 14, color = TITLE)

                var tooltip: List<Component>? = null
                fun grid(tiles: List<Tile>, startX: Int) {
                    tiles.drop(page * 20).take(20).forEachIndexed { index, tile ->
                        val x = left + (startX + X_PADDING + (X_PADDING + 20) * (index % 5)).toInt()
                        val y = top + (7 + Y_PADDING + (Y_PADDING + 20) * (index / 5)).toInt()
                        NeuRender.progressSlot(graphics, x, y, tile.completed)
                        graphics.item(tile.stack, x + 2, y + 2)
                        if (mouseX > x + 2 && mouseX < x + 18 && mouseY > y + 2 && mouseY < y + 18) tooltip = tile.tooltip

                        val tierColor = if (tile.completed >= 1) GOLD else GRAY
                        if (tile.tier >= 0) NeuRender.centered(graphics, Text.of(tile.tierText), x + 10, y - 4, color = tierColor)
                        tile.below?.let { NeuRender.centered(graphics, Text.of(it), x + 10, y + 26, color = GRAY) }
                    }
                }
                grid(collections, 39)
                grid(minions, 231)

                tooltip?.let { graphics.setComponentTooltipForNextFrame(McFont.self, it, mouseX, mouseY) }
            },
        )

        if (!collectionsLoaded) return

        categories.forEachIndexed { index, category ->
            addRenderableWidget(
                invisibleButton(left + 7, top + 10 + categoryStep * index, 20, 20) {
                    if (selected != category) {
                        selected = category
                        page = 0
                        safelyRebuild()
                    }
                },
            )
        }
        if (maxPage != 0) {
            addRenderableWidget(invisibleButton(left + 68, top + 6, 12, 16) { if (page > 0) page-- })
            addRenderableWidget(invisibleButton(left + 365, top + 6, 12, 16) { if (page < 1) page++ })
        }
    }

    private fun collectionTiles(category: CollectionCategories): List<Tile> {
        val entries = CollectionAPI.collectionData[category.name]?.items ?: return emptyList()
        val amounts = profile.collections.orEmpty().associate { it.itemId to it.amount }
        return entries.map { (id, entry) ->
            val amount = amounts[id] ?: 0L
            val stack = SkyBlockItemsRepo.getItemStackOrDefault(id)
            val unlockedTier = entry.tiers.values.count { amount >= it }
            val completed = if (entry.tiers.isEmpty()) 0f else entry.getProgressToMax(amount).coerceIn(0f, 1f)
            val tierText = roman(unlockedTier)
            val name = Component.literal(entry.name.ifEmpty { stack.hoverName.string })
            Tile(
                stack, unlockedTier, tierText, completed, amount.shorten(),
                listOf(
                    name.copy().append(Text.of(" $tierText", if (completed >= 1) TextColor.GOLD else TextColor.GRAY)),
                    Text.of("Collected: ${amount.toFormattedString()}"),
                    Text.of("Total Collected: ${amount.toFormattedString()}"),
                ),
            )
        }
    }

    private fun minionTiles(category: CollectionCategories): List<Tile> {
        val types = minionTypes(category)
        val unlocked = profile.minions.orEmpty()
        return types.map { type ->
            val tier = unlocked
                .filter { it.substringBeforeLast('_') == type }
                .maxOfOrNull { it.substringAfterLast('_').toIntOrNull() ?: 0 } ?: 0
            val maxTier = EXTRA_MINION_MAX[type] ?: MinionCodecs.miscData.getMax(type)
            val stack = SkyBlockItemsRepo.getItemStackOrDefault("${type}_GENERATOR_${tier.coerceAtLeast(1)}")
            val completed = if (maxTier > 0) (tier.toFloat() / maxTier).coerceAtMost(1f) else 0f
            val tierText = if (tier - 1 in ROMANS.indices) ROMANS[tier - 1] else "$tier"
            Tile(
                stack, tier, tierText, completed, null,
                listOf(
                    Component.literal("${type.replace('_', ' ').toTitleCase()} Minion")
                        .append(Text.of(" $tierText", if (completed >= 1) TextColor.GOLD else TextColor.GRAY)),
                ),
            )
        }
    }

    private fun invisibleButton(x: Int, y: Int, width: Int, height: Int, onClick: () -> Unit) = Button().also {
        it.setSize(width, height)
        it.setPosition(x, y)
        it.withTexture(null)
        it.withRenderer(WidgetRenderer { _, _, _ -> })
        it.withCallback(onClick)
    }

    private companion object {
        const val X_PADDING = (190 - 5 * 20) / 6f
        const val Y_PADDING = (202 - 4 * 20) / 5f
        const val TITLE = 0xFF404040.toInt()
        const val GRAY = 0xFF808080.toInt()
        const val GOLD = 0xFFFFD700.toInt()

        val ROMANS = listOf(
            "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X",
            "XI", "XII", "XIII", "XIV", "XV", "XVI", "XVII", "XVIII", "XIX", "XX",
        )

        /**
         * The fishing minions, in the in-game minion menu's order. The repo files six of them under "Misc Minions" and
         * leaves out Squid and Sponge; their ids never match a collection item id either (COD is
         * RAW_FISH, LILY_PAD is WATER_LILY), so they are listed here.
         */
        val FISHING_MINIONS = listOf("CLAY", "SQUID", "LILY_PAD", "PUFFERFISH", "COD", "SALMON", "SPONGE", "TROPICAL_FISH")

        /** The repo files the Vampire minion, Rift's only one, under "Combat Minions". */
        val RIFT_MINIONS = listOf("VAMPIRE")

        /** Max tiers of the minions the repo doesn't list, for which its `default_max` (XII) would be wrong. */
        val EXTRA_MINION_MAX = mapOf("SQUID" to 11, "SPONGE" to 11)

        /**
         * The minions beside a collection category. Repo titles read "Farming Minions", "Mining Minions" and so on;
         * Fishing and Rift use the lists above. Minions of no collection (Flower) are not shown, as in NEU.
         */
        fun minionTypes(category: CollectionCategories): List<String> = when (category) {
            CollectionCategories.FISHING -> FISHING_MINIONS
            CollectionCategories.RIFT -> RIFT_MINIONS
            else -> MinionCodecs.categories
                .filter { it.title.string.trim().substringBefore(' ').equals(category.name, ignoreCase = true) }
                .sortedBy { it.index }
                .flatMap { it.minions }
                .filterNot { it in FISHING_MINIONS || it in RIFT_MINIONS }
        }

        /** NEU's `romans` array is 0-indexed with "0" first; tier 0 shows as "0". */
        fun roman(tier: Int) = when {
            tier == 0 -> "0"
            tier - 1 in ROMANS.indices -> ROMANS[tier - 1]
            else -> "$tier"
        }
    }
}
