package me.owdding.skyblockpv.screens.windowed.tabs

import com.mojang.authlib.GameProfile
import me.owdding.lib.displays.DisplayWidget
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.api.skills.TrophyFishType
import me.owdding.skyblockpv.data.api.skills.TrophyFrog
import me.owdding.skyblockpv.data.api.skills.TrophyFrogType
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.neu.NeuSideButton
import me.owdding.skyblockpv.utils.Utils.plus
import net.minecraft.client.gui.components.Renderable
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.api.datatype.defaults.trophy.TrophyTier
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

/**
 * NotEnoughUpdates' trophy fish page (`TrophyFishPage`): totals and the Thunder/Jawbus kills on the left, the four
 * hunter-helmet rewards below them and every trophy fish in NEU's diamond of slots, tinted by its best tier.
 * The Fishing tab's second side button, after Fishing Stats & Gear and before Trophy Frogging.
 */
class TrophyFishScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseWindowedPvScreen("TROPHY_FISH", gameProfile, profile) {

    override val tab: PvTab = PvTab.FISHING
    override val neuPage: Boolean get() = true

    /** The Fishing tab's pages, in side-button order; Fishing Stats & Gear is the one the tab opens on. */
    enum class FishingPage { STATS, TROPHY_FISH, TROPHY_FROGS }

    override fun neuSideButtons(): List<NeuSideButton?> = fishingSideButtons(gameProfile, profile, FishingPage.TROPHY_FISH)

    private class Fish(val type: TrophyFishType, val total: Int, val tiers: Map<String, Int>) {
        val best: String? = TIERS.lastOrNull { (tiers[it] ?: 0) > 0 }
    }

    override fun create(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        val data = profile.trophyFish
        val hasData = data.obtainedTypes.isNotEmpty() || data.totalCatches > 0

        val fish = TrophyFishType.entries.map { type ->
            val id = type.internalName.lowercase()
            Fish(type, data.obtainedTypes[id] ?: 0, TIERS.associateWith { data.obtainedTypes["${id}_$it"] ?: 0 })
        }
        // Caught fish by total, most first, then the ones never caught
        val ordered = fish.filter { it.total > 0 }.sortedByDescending { it.total } + fish.filter { it.total <= 0 }
        val perTier = IntArray(4) { tier -> fish.count { f -> TIERS.drop(tier).any { (f.tiers[it] ?: 0) > 0 } } }
        val thunder = profile.mobData.filter { it.mobId == "thunder" }.sumOf { it.kills }
        val jawbus = profile.mobData.filter { it.mobId == "lord_jawbus" }.sumOf { it.kills }

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                if (!hasData) {
                    NeuRender.centered(graphics, Text.of("No data found", TextColor.RED), left + 431 / 2, top + 101)
                    return@Renderable
                }
                NeuRender.texture(graphics, NeuRender.PV_TROPHY_FISH, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)

                graphics.item(THUNDER, left + 16, top + 108)
                NeuRender.text(graphics, Text.of("Thunder Kills: ", TextColor.AQUA) + Text.of("$thunder", TextColor.WHITE), left + 36, top + 112)
                graphics.item(JAWBUS, left + 16, top + 120)
                NeuRender.text(graphics, Text.of("Lord Jawbus Kills: ", TextColor.AQUA) + Text.of("$jawbus", TextColor.WHITE), left + 36, top + 124)
                graphics.item(ROD, left + 20, top + 21)
                NeuRender.text(graphics, Text.of("Total Caught: ", TextColor.AQUA) + Text.of("${data.totalCatches}", TextColor.WHITE), left + 38, top + 25)

                var tooltip: List<Component>? = null
                ordered.take(SLOTS.size).forEachIndexed { index, f ->
                    val (sx, sy) = SLOTS[index]
                    val x = left + sx
                    val y = top + sy
                    if (f.best != null) {
                        NeuRender.tintedTexture(graphics, NeuRender.PV_ELEMENTS, x - 2, y - 2, 20, 20, 0, 20, 0, 20, 256, 256, TIER_TINTS.getValue(f.best))
                        graphics.item(f.type.getItem(tierOf(f.best)), x, y)
                    } else {
                        graphics.item(GRAY_DYE, x, y)
                        NeuRender.texture(graphics, NeuRender.PV_ELEMENTS, x - 2, y - 2, 20, 20, 0, 20, 0, 20, 256, 256)
                    }
                    if (mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY <= y + 24) tooltip = tooltip(f)
                }

                HELMETS.forEachIndexed { index, (id, name) ->
                    val x = left + 15
                    val y = top + 50 + 10 * index
                    graphics.item(SkyBlockItemsRepo.getItemStackOrDefault(id), x, y)
                    NeuRender.text(graphics, name, x + 20, y + 4)
                    val tier = index + 1
                    if (tier in data.rewards) {
                        NeuRender.text(graphics, Text.of("✔", TextColor.GREEN), x + 100, y + 2)
                    } else {
                        val needed = if (tier == 1) 15 else 18
                        NeuRender.text(graphics, Text.of("${perTier[index]}/$needed", TextColor.RED), x + 100, y + 4)
                    }
                }

                tooltip?.let { graphics.setComponentTooltipForNextFrame(McFont.self, it, mouseX, mouseY) }
            },
        )
    }

    private fun tooltip(fish: Fish): List<Component> = buildList {
        add(fish.type.displayName)
        add(fish.type.obtaining)
        add(Component.literal(" "))
        if (fish.best == null) {
            add(Text.of("✖ Not Discovered", TextColor.RED))
            add(Component.literal(" "))
        }
        TIERS.reversed().forEach { tier ->
            val count = fish.tiers[tier] ?: 0
            val color = TIER_TEXT.getValue(tier)
            add(
                Text.of("${tier.replaceFirstChar { it.uppercase() }}: ", color) +
                    if (count > 0) Text.of("$count", TextColor.WHITE) else Text.of("✖", TextColor.RED),
            )
        }
    }

    companion object {
        internal val TIERS = listOf("bronze", "silver", "gold", "diamond")

        internal fun tierOf(name: String) = TrophyTier.valueOf(name.uppercase())

        /** NEU's 18 slot positions, in its fill order. */
        internal val SLOTS = listOf(
            277 to 46, 253 to 58, 301 to 58, 229 to 70, 325 to 70, 277 to 70, 253 to 82, 301 to 82, 229 to 94,
            325 to 94, 253 to 106, 301 to 106, 277 to 118, 229 to 118, 325 to 118, 253 to 130, 301 to 130, 277 to 142,
        )

        internal val TIER_TINTS = mapOf(
            "bronze" to 0xFFFF8200.toInt(),
            "silver" to 0xFFC0C0C0.toInt(),
            "gold" to 0xFFFFD100.toInt(),
            "diamond" to 0xFF1FD8F1.toInt(),
        )
        internal val TIER_TEXT = mapOf(
            "bronze" to TextColor.DARK_GRAY,
            "silver" to TextColor.GRAY,
            "gold" to TextColor.GOLD,
            "diamond" to TextColor.AQUA,
        )

        private val HELMETS = listOf(
            "BRONZE_HUNTER_HELMET" to Text.of("Novice Fisher", TextColor.GREEN),
            "SILVER_HUNTER_HELMET" to Text.of("Adept Fisher", TextColor.BLUE),
            "GOLD_HUNTER_HELMET" to Text.of("Expert Fisher", TextColor.DARK_PURPLE),
            "DIAMOND_HUNTER_HELMET" to Text.of("Master Fisher", TextColor.GOLD),
        )

        private val THUNDER: ItemStack by lazy { SkyBlockItemsRepo.getItemStackOrDefault("THUNDER_SC") }
        private val JAWBUS: ItemStack by lazy { SkyBlockItemsRepo.getItemStackOrDefault("LORD_JAWBUS_SC") }
        private val ROD: ItemStack = Items.FISHING_ROD.defaultInstance
        internal val GRAY_DYE: ItemStack = Items.DYE.gray().defaultInstance

        /** Side buttons shared by the Fishing tab's three pages. */
        fun fishingSideButtons(gameProfile: GameProfile, profile: SkyBlockProfile, selected: FishingPage): List<NeuSideButton> = listOf(
            NeuSideButton(Items.FISHING_ROD.defaultInstance, Text.of("Fishing Stats & Gear", TextColor.AQUA), { selected == FishingPage.STATS }) {
                McClient.setScreenAsync { FishingScreen(gameProfile, profile) }
            },
            NeuSideButton(SkyBlockItemsRepo.getItemStackOrDefault("GOLDEN_FISH_DIAMOND"), Text.of("Lava Trophy Fishing", TextColor.GOLD), { selected == FishingPage.TROPHY_FISH }) {
                McClient.setScreenAsync { TrophyFishScreen(gameProfile, profile) }
            },
            NeuSideButton(TrophyFrog(TrophyFrogType.COMMON_FROG, TrophyTier.DIAMOND).item, Text.of("Trophy Frogging", TextColor.GREEN), { selected == FishingPage.TROPHY_FROGS }) {
                McClient.setScreenAsync { TrophyFrogScreen(gameProfile, profile) }
            },
        )
    }
}
