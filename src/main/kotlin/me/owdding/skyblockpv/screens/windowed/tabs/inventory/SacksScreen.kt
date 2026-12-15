package me.owdding.skyblockpv.screens.windowed.tabs.inventory

import com.mojang.authlib.GameProfile
import me.owdding.lib.displays.Display
import me.owdding.lib.displays.Displays
import me.owdding.lib.displays.asTable
import me.owdding.lib.displays.withTooltip
import me.owdding.lib.extensions.rightPad
import me.owdding.lib.extensions.shorten
import me.owdding.lib.extensions.withTooltip
import me.owdding.lib.repo.SacksRepoData
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.utils.displays.ExtraDisplays
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.Pricing
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo
import tech.thatgravyboat.skyblockapi.utils.extentions.getLore
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextBuilder.append
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextProperties.stripped
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color

class SacksScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BasePagedInventoryScreen<Map<String, Long>>(gameProfile, profile) {

    override fun getRawInventory() = profile.inventory?.sacks

    /** The sacks with anything in them, in the order the page shows them. */
    private val Map<String, Long>.filledSacks
        get() = SacksRepoData.data.filter { sack -> sack.items.any { (this[it] ?: 0L) != 0L } }

    private val Map<String, Long>.sackDisplays: Map<ItemStack, Display>
        get() = filledSacks.associate { sack ->
            val sackItems = sack.items.associateWith { this[it] ?: 0 }

            val display = sackItems.map {
                val item = SkyBlockItemsRepo.getItemStackOrDefault(it.key).copy().apply {
                    withTooltip {
                        add(hoverName)
                        val lore = getLore()
                        val amount = lore.takeWhile { line -> !line.stripped.isBlank() }.apply { forEach(::add) }.size
                        space()
                        add("Amount: ") {
                            color = TextColor.GRAY
                            append(it.value.toFormattedString()) {
                                color = TextColor.GREEN
                            }
                        }
                        lore.drop(amount).forEach(::add)
                    }
                }
                Displays.item(item, customStackText = it.value.shorten(1), showTooltip = true)
            }.toMutableList().rightPad(9, Displays.item(ItemStack.EMPTY)).map { Displays.padding(2, it) }.chunked(9).let {
                ExtraDisplays.inventoryBackground(
                    9, it.size,
                    Displays.padding(2, it.asTable()),
                )
            }

            SkyBlockItemsRepo.getItemStackOrDefault(sack.sack) to display
        }

    override fun Map<String, Long>.getInventories(): List<Display> = sackDisplays.values.toList()

    override fun Map<String, Long>.getIcons(): List<ItemStack> = sackDisplays.keys.toList()

    override val itemStackSize = false

    // Two value lines go under the chest: without the spacer, the most sacks and the fullest sack still fit the NEU frame
    override val extraLineSpacer = false

    /** The open sack's coin value, following the carousel, above the value of everything in the sacks. */
    override fun getExtraLine(): Display? {
        val sacks = getRawInventory() ?: return null
        // Same order as the carousel's pages
        val sackLines = sacks.filledSacks.map { sack ->
            val name = SkyBlockItemsRepo.getItemStackOrDefault(sack.sack).hoverName.stripped
            valueLine("$name Value: ", sack.items.distinct().associateWith { sacks[it] ?: 0L }.coinValue())
        }
        val totalLine = valueLine("Total Sack Value: ", sacks.coinValue())

        // As wide as the longest line, so both stay centered whichever sack is open
        val width = (sackLines + totalLine).maxOf { it.getWidth() }
        val currentLine = Displays.supplied { sackLines.getOrNull(carousel?.index ?: 0) ?: Displays.empty() }
        return Displays.column(
            Displays.center(width, totalLine.getHeight(), currentLine),
            Displays.center(width, totalLine.getHeight(), totalLine),
            spacing = 1,
        )
    }

    /** Priced like the networth's sacks category. */
    private fun Map<String, Long>.coinValue(): Long = entries.sumOf { (id, amount) -> Pricing.getPrice(id).coerceAtLeast(0L) * amount }

    private fun valueLine(label: String, value: Long): Display = Displays.text(
        Text.of(label, TextColor.GRAY).append(Text.of("${value.shorten(1)} coins", TextColor.GOLD)),
        shadow = false,
    ).withTooltip(Text.of("${value.toFormattedString()} coins", TextColor.GOLD))
}
