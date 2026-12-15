package me.owdding.skyblockpv.screens.windowed.tabs.cf

import com.mojang.authlib.GameProfile
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.displays.Displays
import me.owdding.lib.displays.toRow
import me.owdding.lib.displays.withPadding
import me.owdding.lib.displays.withTooltip
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.data.api.CfFaction
import me.owdding.skyblockpv.data.repo.CfCodecs
import me.owdding.skyblockpv.utils.LayoutUtils.scrollWithinFrame
import me.owdding.skyblockpv.utils.components.PvLayouts
import me.owdding.skyblockpv.utils.components.PvWidgets
import me.owdding.skyblockpv.utils.displays.ExtraDisplays
import me.owdding.skyblockpv.utils.theme.PvColors
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextBuilder.append
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color


class FactionCfScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseCfScreen(gameProfile, profile) {
    override fun getLayout(bg: DisplayWidget): Layout = PvLayouts.frame {
        (val rabbits, val faction, val factionLevel) = profile.chocolateFactoryData ?: return@frame

        val factions = CfFaction.entries.map { factionEntry ->
            PvWidgets.compactLabel(
                Text.of {
                    append(factionEntry.name.toTitleCase())
                    if (faction == factionEntry) {
                        append(" (")
                        append(factionLevel)
                        append(")")
                    }
                    if (faction == factionEntry) {
                        this.color = PvColors.DARK_GREEN
                    }
                },
                PvLayouts.vertical(alignment = 0.5f) {
                    val factionData = CfCodecs.data.factions.select(factionEntry)

                    factionData.entries.reversed().forEach { [rarity, strings] ->
                        display(
                            ExtraDisplays.inventoryBackground(
                                strings.size, 1,
                                strings.map {
                                    val amount = rabbits[it]
                                    val item = if (amount != null) SkyBlockItemsRepo.getItemStackOrDefault("FACTION_RABBIT_${it}")
                                    else Items.DYE.gray().defaultInstance
                                    Displays.item(item).withPadding(1).withTooltip {
                                        add(it.toTitleCase(), PvColors.GRAY)
                                        add("Found: ") {
                                            color = PvColors.GRAY
                                            if (amount != null) {
                                                append("Yes", PvColors.GREEN)
                                            } else {
                                                append("No", PvColors.RED)
                                            }
                                        }
                                        if (amount != null) {
                                            add("Total Found: ") {
                                                color = PvColors.GRAY
                                                append(amount.toFormattedString(), PvColors.YELLOW)
                                            }
                                        }
                                    }
                                }.toRow().withPadding(1),
                                color = rarity.skyBlockColor,
                            ),
                        )
                    }
                },
            )
        }
        // All four pyramids side by side in one row (tightly boxed, with 1px item padding so the four fit in 431px)
        val row = PvLayouts.horizontal(2) {
            for (layout in factions) {
                widget(layout) { alignVerticallyTop() }
            }
        }
        widget(row.scrollWithinFrame())
    }
}
