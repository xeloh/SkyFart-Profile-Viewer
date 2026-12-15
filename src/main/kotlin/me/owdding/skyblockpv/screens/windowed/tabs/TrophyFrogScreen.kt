package me.owdding.skyblockpv.screens.windowed.tabs

import com.mojang.authlib.GameProfile
import me.owdding.lib.displays.DisplayWidget
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.api.skills.TrophyFrog
import me.owdding.skyblockpv.data.api.skills.TrophyFrogType
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.neu.NeuSideButton
import me.owdding.skyblockpv.screens.windowed.tabs.TrophyFishScreen.FishingPage
import me.owdding.skyblockpv.utils.Utils.plus
import net.minecraft.client.gui.components.Renderable
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.api.datatype.defaults.trophy.TrophyTier
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

/**
 * The trophy frog counterpart of NEU's trophy fish page ([TrophyFishScreen]): the same window, slots tinted by the
 * best tier, tier rows on the left and per-tier tooltips. The API only records which tiers of each frog were
 * completed, not how many were caught, so tiers show ✔/✖ rather than counts.
 */
class TrophyFrogScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseWindowedPvScreen("TROPHY_FROGS", gameProfile, profile) {

    override val tab: PvTab = PvTab.FISHING
    override val neuPage: Boolean get() = true

    override fun neuSideButtons(): List<NeuSideButton?> = TrophyFishScreen.fishingSideButtons(gameProfile, profile, FishingPage.TROPHY_FROGS)

    private class Frog(val type: TrophyFrogType, val completed: List<TrophyTier>) {
        val best: TrophyTier? = completed.lastOrNull()
        val item: ItemStack = best?.let { TrophyFrog(type, it).item } ?: TrophyFishScreen.GRAY_DYE
    }

    override fun create(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        val data = profile.miscFishData.trophyFrogs

        val frogs = TrophyFrogType.entries.map { type ->
            Frog(type, FROG_TIERS.filter { data.hasCompleted(TrophyFrog(type, it)) })
        }
        // Discovered frogs by their best tier, then the undiscovered ones, as the fish page orders by catches
        val ordered = frogs.filter { it.best != null }.sortedByDescending { it.best!!.ordinal } + frogs.filter { it.best == null }
        // Frogs completed at each tier or better, as the fish page counts towards the hunter helmets
        val perTier = FROG_TIERS.map { tier -> frogs.count { frog -> frog.completed.any { it.ordinal >= tier.ordinal } } }
        val completedTiers = frogs.sumOf { it.completed.size }
        val totalTiers = frogs.size * FROG_TIERS.size

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                NeuRender.texture(graphics, NeuRender.PV_TROPHY_FISH, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)

                graphics.item(ICON, left + 20, top + 21)
                NeuRender.text(graphics, Text.of("Total Caught: ", TextColor.GREEN) + Text.of("${data.totalCatches}", TextColor.WHITE), left + 38, top + 25)

                FROG_TIERS.forEachIndexed { index, tier ->
                    val x = left + 15
                    val y = top + 50 + 10 * index
                    graphics.item(TrophyFrog(TrophyFrogType.COMMON_FROG, tier).item, x, y)
                    NeuRender.text(graphics, Text.of(TIER_NAMES[index], TIER_COLORS[index]), x + 20, y + 4)
                    if (perTier[index] >= frogs.size) {
                        NeuRender.text(graphics, Text.of("✔", TextColor.GREEN), x + 100, y + 2)
                    } else {
                        NeuRender.text(graphics, Text.of("${perTier[index]}/${frogs.size}", TextColor.RED), x + 100, y + 4)
                    }
                }

                NeuRender.text(
                    graphics,
                    Text.of("Completed Tiers: ", TextColor.GREEN) + Text.of("$completedTiers/$totalTiers", TextColor.WHITE),
                    left + 16, top + 112,
                )

                var tooltip: List<Component>? = null
                ordered.take(SLOTS.size).forEachIndexed { index, frog ->
                    val (sx, sy) = SLOTS[index]
                    val x = left + sx
                    val y = top + sy
                    val best = frog.best
                    if (best != null) {
                        NeuRender.tintedTexture(graphics, NeuRender.PV_ELEMENTS, x - 2, y - 2, 20, 20, 0, 20, 0, 20, 256, 256, TINTS.getValue(best))
                    } else {
                        NeuRender.texture(graphics, NeuRender.PV_ELEMENTS, x - 2, y - 2, 20, 20, 0, 20, 0, 20, 256, 256)
                    }
                    graphics.item(frog.item, x, y)
                    if (mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY <= y + 24) tooltip = tooltip(frog)
                }

                tooltip?.let { graphics.setComponentTooltipForNextFrame(McFont.self, it, mouseX, mouseY) }
            },
        )
    }

    private fun tooltip(frog: Frog): List<Component> = buildList {
        add(frog.type.displayName)
        add(frog.type.obtaining)
        add(Component.literal(" "))
        if (frog.best == null) {
            add(Text.of("✖ Not Discovered", TextColor.RED))
            add(Component.literal(" "))
        }
        FROG_TIERS.indices.reversed().forEach { index ->
            val done = FROG_TIERS[index] in frog.completed
            add(Text.of("${TIER_NAMES[index]}: ", TIER_COLORS[index]) + if (done) Text.of("✔", TextColor.GREEN) else Text.of("✖", TextColor.RED))
        }
    }

    private companion object {
        val FROG_TIERS = listOf(TrophyTier.BRONZE, TrophyTier.SILVER, TrophyTier.GOLD, TrophyTier.DIAMOND)
        val TIER_NAMES = listOf("Bronze", "Silver", "Gold", "Diamond")
        val TIER_COLORS = TrophyFishScreen.TIERS.map { TrophyFishScreen.TIER_TEXT.getValue(it) }
        val TINTS = FROG_TIERS.zip(TrophyFishScreen.TIERS).associate { (tier, name) -> tier to TrophyFishScreen.TIER_TINTS.getValue(name) }

        /** The top 12 of NEU's 18 trophy slots (a symmetric diamond), moved down 18 to centre it in the panel. */
        val SLOTS = TrophyFishScreen.SLOTS.take(TrophyFrogType.entries.size.coerceAtMost(12)).map { (x, y) -> x to y + 18 }

        val ICON: ItemStack = Items.LILY_PAD.defaultInstance
    }
}
