package me.owdding.skyblockpv.screens.windowed.tabs

import com.mojang.authlib.GameProfile
import earth.terrarium.olympus.client.components.base.ListWidget
import earth.terrarium.olympus.client.components.renderers.WidgetRenderers
import earth.terrarium.olympus.client.utils.Orientation
import me.owdding.lib.builder.LayoutBuilder
import me.owdding.lib.displays.Display
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.displays.Displays
import me.owdding.lib.displays.asTable
import me.owdding.lib.displays.asWidget
import me.owdding.lib.displays.centerIn
import me.owdding.lib.displays.toColumn
import me.owdding.lib.displays.toRow
import me.owdding.lib.displays.withTooltip
import me.owdding.lib.extensions.transpose
import me.owdding.lib.layouts.setPos
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.api.predicates.ItemPredicateHelper
import me.owdding.skyblockpv.api.predicates.ItemPredicates
import me.owdding.skyblockpv.data.api.skills.FishingGear
import me.owdding.skyblockpv.data.api.skills.TrophyFish
import me.owdding.skyblockpv.data.api.skills.TrophyFishType
import me.owdding.skyblockpv.data.api.skills.TrophyFrog
import me.owdding.skyblockpv.data.api.skills.TrophyFrogType
import me.owdding.skyblockpv.data.repo.EssenceData.addFishingPerk
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.elements.ExtraConstants
import me.owdding.skyblockpv.utils.LayoutUtils.scrollWithinFrame
import me.owdding.skyblockpv.utils.Utils.text
import me.owdding.skyblockpv.utils.Utils.whiteText
import me.owdding.skyblockpv.utils.components.PvLayouts
import me.owdding.skyblockpv.utils.components.PvWidgets
import me.owdding.skyblockpv.utils.displays.ExtraDisplays
import me.owdding.skyblockpv.utils.theme.PvColors
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.client.gui.layouts.LayoutElement
import net.minecraft.client.gui.layouts.LayoutSettings
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.api.datatype.DataType
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypes
import tech.thatgravyboat.skyblockapi.api.datatype.defaults.trophy.TrophyRank
import tech.thatgravyboat.skyblockapi.api.datatype.defaults.trophy.TrophyTier
import tech.thatgravyboat.skyblockapi.api.datatype.getData
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedName
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.text.CommonText
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color
import java.math.RoundingMode
import java.text.DecimalFormat

class FishingScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) :
    BaseWindowedPvScreen("Fishing", gameProfile, profile) {

    private val numberFormatInstance = DecimalFormat.getCompactNumberInstance().apply {
        this.roundingMode = RoundingMode.FLOOR
    }

    override val tab: PvTab = PvTab.FISHING

    override fun neuSideButtons() = TrophyFishScreen.fishingSideButtons(gameProfile, profile, TrophyFishScreen.FishingPage.STATS)

    /**
     * Information, Gear and Stats side by side across the window, in tightly boxed labels so all three fit in one
     * row. The trophy fish and trophy frogs have their own pages (the other side buttons).
     */
    override fun create(bg: DisplayWidget) {
        val info = getInfoWidget(profile, padding = 1)
        val gear = getGearWidget(profile, padding = 2)
        val stats = getStatWidget(profile, padding = 2)
        val row = PvLayouts.horizontal(1) {
            widget(info) { alignVerticallyTop() }
            widget(gear) { alignVerticallyTop() }
            widget(stats) { alignVerticallyTop() }
        }.also { it.arrangeElements() }

        // Tight boxes (1-2px from text to border, 1px between boxes and between the Gear columns), sized from the
        // active font, so the long "Festival sharks killed: 0/5,000" line always fits its box. Three columns while the
        // row stays 13px inside the frame's 415; with a wider resource-pack font, Gear goes under Information
        // instead, which is far narrower. Drawn at normal size, and only scrolls if even that doesn't fit.
        val placed = if (row.width <= THREE_COLUMN_MAX_WIDTH) {
            row
        } else {
            PvLayouts.horizontal(3) {
                vertical(2) {
                    widget(getInfoWidget(profile, padding = 1))
                    widget(getGearWidget(profile, padding = 2))
                }
                widget(getStatWidget(profile, padding = 2)) { alignVerticallyTop() }
            }.scrollWithinFrame()
        }
        PvLayouts.frame(bg.width, bg.height) {
            widget(placed) {
                alignHorizontallyCenter()
                alignVerticallyMiddle()
            }
        }.setPos(bg.x, bg.y).visitWidgets(this@FishingScreen::addRenderableWidget)
    }

    private fun getInfoWidget(profile: SkyBlockProfile, padding: Int) = PvWidgets.compactLabel(
        "Information",
        PvLayouts.vertical {
            val lastCatch = profile.trophyFish.lastCatch
            if (lastCatch == null) {
                string(Text.of("Never caught a trophy fish!") { this.color = PvColors.RED })
            } else {
                string(
                    Text.join(
                        Text.of("Last Catch: ") { this.color = PvColors.DARK_GRAY },
                        lastCatch.displayName,
                    ),
                )
            }

            val rank = TrophyRank.getById((profile.trophyFish.rewards.filter { it <= TrophyRank.entries.count() }.maxOrNull() ?: 0) - 1)

            string(
                Text.join(
                    Text.of("Trophy Rank: ") { this.color = PvColors.DARK_GRAY },
                    rank?.displayName ?: Text.of("None") { this.color = PvColors.RED },
                ),
            )

            if (!profile.onStranded) {
                addFishingPerk(profile, "drake_piper")
                addFishingPerk(profile, "midas_lure")
                addFishingPerk(profile, "radiant_fisher")
            }

            val seaCreatureKills = profile.petMilestones["sea_creatures_killed"] ?: 0

            display(
                ExtraDisplays.text(
                    Text.join(
                        Text.of("Sea Creatures Killed: ") { this.color = PvColors.WHITE },
                        Text.of(seaCreatureKills.toFormattedString()) { this.color = PvColors.AQUA },
                    ),
                    shadow = false,
                ),
            )
        },
        icon = SkyBlockPv.id("icon/item/clipboard"),
        padding = padding,
    )

    private fun getStatWidget(profile: SkyBlockProfile, padding: Int) = PvWidgets.compactLabel(
        "Stats",
        PvLayouts.vertical {
            val sharksKilled = profile.miscFishData.festivalSharksKilled
            display(
                ExtraDisplays.text(
                    text("Festival sharks killed: ") {

                        append(
                            text(sharksKilled.coerceAtMost(5000).toFormattedString()) {
                                when (sharksKilled) {
                                    in 5000..Int.MAX_VALUE -> PvColors.GREEN
                                    in 2500..<5000 -> PvColors.YELLOW
                                    in 1..<2500 -> PvColors.RED
                                    else -> PvColors.DARK_RED
                                }.let { this.color = it }
                            },
                        )
                        append("/")
                        append(5000.toFormattedString())
                    },
                    shadow = false,
                ).withTooltip(
                    whiteText {
                        append(
                            text("+1 Sbxp ") {
                                this.color = PvColors.AQUA
                            },
                        )
                        append("per 50 sharks killed!")
                    },
                    "",
                    buildList {
                        add(
                            whiteText("Total sharks killed: ") {
                                append(sharksKilled.toFormattedString())
                            },
                        )
                        whiteText {
                            append("Total Progress: ")
                            val progress = (sharksKilled / 5000.toFloat())
                            append(
                                text("${(progress * 100).toFormattedString()}%") {
                                    this.color = PvColors.DARK_AQUA
                                },
                            )
                        }.also { if (sharksKilled < 5000) add(it) }
                    },
                ),
            )

            string(
                text("Sea creatures killed: ") {
                    append((profile.petMilestones["sea_creatures_killed"] ?: 0).toFormattedString())
                },
            )

            fun addStat(statName: String, amount: Int, config: Display.() -> Display = { this }) {
                display(
                    ExtraDisplays.text(
                        text {
                            append("$statName: ")
                            append(amount.toFormattedString())
                        },
                        shadow = false,
                    ).let(config),
                )
            }

            val itemsFished = profile.miscFishData.itemsFished

            addStat("Total Catches", itemsFished.total)
            addStat("Normal Catches", itemsFished.normal)
            addStat("Treasures Found", itemsFished.treasure + itemsFished.largeTreasure)
            addStat("Trophy Fishes Caught", profile.trophyFish.totalCatches) {
                profile.trophyFish.obtainedTypes.asSequence().mapNotNull {
                    val fishTiers = TrophyTier.entries.firstOrNull { tier ->
                        it.key.endsWith(tier.name.lowercase())
                    } ?: return@mapNotNull null
                    return@mapNotNull fishTiers to it.value
                }.groupBy { it.first }.map { it.key to it.value.sumOf { it.second } }.sortedBy { it.first.ordinal }.map {
                    whiteText("Total ") {
                        append(text(it.first.displayName))
                        append(" Caught: ")
                        append("${it.second}")
                    }
                }.toList().takeUnless { it.isEmpty() }?.let { withTooltip(it) } ?: this
            }
            addStat("Trophy Frogs Caught", profile.miscFishData.trophyFrogs.totalCatches) {
                val completed = profile.miscFishData.trophyFrogs.completedTasks.count { task ->
                    TrophyFrogType.entries.any { task.startsWith("TROPHY_${it.internalName}_") }
                }
                withTooltip(
                    whiteText("Completed Trophy Frog Tiers: ") {
                        append("$completed/${TrophyFrogType.entries.size * trophyFrogTiers.size}")
                    },
                )
            }
        },
        padding = padding,
    )

    private fun getGearWidget(profile: SkyBlockProfile, padding: Int) = PvWidgets.compactLabel(
        "Gear",
        PvLayouts.horizontal {
            widget(getTrophyArmor(profile))
            spacer(width = 1)
            widget(
                PvWidgets.armorAndEquipment(
                    profile,
                    ::calculateItemScore,
                    FishingGear.necklaces,
                    FishingGear.cloaks,
                    FishingGear.belts,
                    FishingGear.gloves,
                    FishingGear.armor,
                ),
            )
            spacer(width = 1)

            PvWidgets.tools(
                profile,
                ::calculateItemScore,
                FishingGear.rods,
                "icon/slot/rod",
            ).let { widget(it) }
        },
        padding = padding,
    )

    private fun getTrophyArmor(profile: SkyBlockProfile): LayoutElement {
        val trophyArmor = ItemPredicateHelper.getItemsMatching(
            profile,
            ItemPredicates.AnySkyblockID(FishingGear.trophyArmor),
        ) ?: emptyList()

        return ExtraDisplays.inventoryBackground(
            4,
            Orientation.VERTICAL,
            Displays.padding(2, PvWidgets.armorDisplay(trophyArmor)),
        ).asWidget()
    }

    /**
     * Creates a score for a rod to determine which ones to display
     */
    private fun calculateItemScore(itemStack: ItemStack): Int {
        fun <T> getData(type: DataType<T>): T? = itemStack.getData(type)

        var score = 0

        score += 1.takeIf { getData(DataTypes.RECOMBOBULATOR) ?: false } ?: 0

        // take the actual level of ultimate enchants since those are worth smth
        getData(DataTypes.ENCHANTMENTS)?.let {
            score += it.keys.firstOrNull { key -> key.startsWith("ultimate") }?.let { key -> it[key] } ?: 0
        }

        // only counting t5 and t6 enchants as everything else is kinda useless
        score += getData(DataTypes.ENCHANTMENTS)?.map { it.value - 4 }?.filter { it > 0 }?.sum() ?: 0

        score += getData(DataTypes.MODIFIER)?.let { 1 } ?: 0

        score += ((getData(DataTypes.RARITY)?.ordinal ?: 0) - 2).coerceIn(0, 3)

        score += listOf(getData(DataTypes.HOOK), getData(DataTypes.LINE), getData(DataTypes.SINKER)).count { it != null }


        return score
    }

    companion object {
        // Widest the Information | Gear | Stats row may be: 13px inside the 415px frame, room for wider pack fonts
        private const val THREE_COLUMN_MAX_WIDTH = 402

        private val trophyFrogTiers = TrophyTier.entries.filter { it != TrophyTier.NONE }
    }
}
