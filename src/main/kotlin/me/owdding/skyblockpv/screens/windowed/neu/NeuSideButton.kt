package me.owdding.skyblockpv.screens.windowed.neu

import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/**
 * A button on the left edge of the NEU window (`DungeonPage.drawSideButton`), drawn at
 * (guiLeft - 28, guiTop + 28 * index) where index is its position in the screen's list.
 */
class NeuSideButton(
    val icon: ItemStack,
    val tooltip: Component,
    val selected: () -> Boolean,
    val onClick: () -> Unit,
)
