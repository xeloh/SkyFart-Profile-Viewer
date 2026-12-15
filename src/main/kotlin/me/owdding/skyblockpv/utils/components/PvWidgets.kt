package me.owdding.skyblockpv.utils.components

import earth.terrarium.olympus.client.components.Widgets
import earth.terrarium.olympus.client.components.string.TextWidget
import earth.terrarium.olympus.client.utils.Orientation
import me.owdding.lib.displays.*
import me.owdding.lib.extensions.rightPad
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.api.predicates.ItemPredicateHelper
import me.owdding.skyblockpv.api.predicates.ItemPredicates
import me.owdding.skyblockpv.utils.LayoutUtils.centerHorizontally
import me.owdding.skyblockpv.utils.displays.ExtraDisplays
import me.owdding.skyblockpv.utils.displays.ExtraDisplays.asTable
import me.owdding.skyblockpv.utils.theme.PvColors
import me.owdding.skyblockpv.utils.theme.ThemeSupport
import net.minecraft.client.gui.layouts.LayoutElement
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.helpers.McFont
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.ItemLike
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypes
import tech.thatgravyboat.skyblockapi.api.datatype.getData
import tech.thatgravyboat.skyblockapi.utils.text.Text

object PvWidgets {


    fun iconNumberElement(icon: ItemStack, text: Component) = listOf(
        Displays.item(icon, 12, 12),
        Displays.padding(0, 0, 2, 0, ExtraDisplays.text(text, shadow = false)),
    ).toRow(1).let { Displays.background(ThemeSupport.texture(SkyBlockPv.id("box/rounded_box_thin")), Displays.padding(2, it)) }

    fun iconNumberElement(icon: ItemLike, text: Component) = iconNumberElement(icon.asItem().defaultInstance, text)
    fun label(title: String, element: LayoutElement, padding: Int = 0, width: Int = element.width + padding + 20, icon: Identifier? = null) =
        label(Text.of(title), element, padding, width, icon)

    fun label(title: Component, element: LayoutElement, padding: Int = 0, width: Int = element.width + padding + 20, icon: Identifier? = null) =
        PvLayouts.vertical {
            widget(getTitleWidget(title, width, icon))
            widget(getMainContentWidget(element, width))
        }

    /**
     * A label boxed closely around [element], for three or four boxes side by side in the NEU window.
     *
     * Unlike [label], whose box is drawn 10px narrower than the space it takes (leaving 5px of blank space outside
     * each side), this box fills its whole width: 5px between the content and each side, and none outside, so boxes
     * in a row are only as far apart as the row's spacing.
     */
    fun compactLabel(title: String, element: LayoutElement, icon: Identifier? = null, padding: Int = 5) =
        compactLabel(Text.of(title), element, icon, padding)

    /** [padding] is the space between the content and each side of the box. */
    fun compactLabel(title: Component, element: LayoutElement, icon: Identifier? = null, padding: Int = 5): LayoutElement {
        // Room for the title text, plus the icon (12px, 8px from the right edge) mirrored on both sides to keep the title centred
        val titleWidth = McFont.width(title) + if (icon != null) 48 else 2 * padding
        val width = maxOf(element.width + 2 * padding, titleWidth)
        val titleBar = Widgets.frame { frame ->
            frame.withContents { contents ->
                contents.addChild(Displays.background(ThemeSupport.texture(SkyBlockPv.id("box/title")), width, 20).asWidget())
                if (icon != null) contents.addChild(Displays.padding(0, width - 20, 0, 0, Displays.sprite(ThemeSupport.texture(icon), 12, 12)).asWidget())
                contents.addChild(text(title).centerHorizontally(width))
            }
            frame.withStretchToContentSize()
        }
        val content = PvLayouts.vertical {
            spacer(height = 7)
            widget(element)
            spacer(height = 7)
        }
        val box = Widgets.frame { frame ->
            frame.withContents { contents ->
                contents.addChild(Displays.background(ThemeSupport.texture(SkyBlockPv.id("box/box")), width, content.height).asWidget())
                contents.addChild(content.centerHorizontally(width))
            }
            frame.withStretchToContentSize()
        }
        return PvLayouts.vertical {
            widget(titleBar)
            widget(box)
        }
    }

    fun LayoutElement.withLabel(title: String, padding: Int = 0, width: Int = this.width + padding + 20, icon: Identifier? = null) =
        label(Text.of(title), this, padding, width, icon)

    fun tools(
        profile: SkyBlockProfile,
        score: (ItemStack) -> Int,
        tools: List<String>,
        emptyIcon: String,
        maxAmount: Int = 4,
    ): LayoutElement {
        val toolsToDisplay = (ItemPredicateHelper.getItemsMatching(
            profile,
            ItemPredicates.AnySkyblockID(tools),
        )?.sortedByDescending(score) ?: emptyList()).take(maxAmount).toMutableList()

        while (toolsToDisplay.size < maxAmount) {
            toolsToDisplay.add(Items.AIR.defaultInstance)
        }

        val column = toolsToDisplay.map { tool ->
            Displays.item(tool, showTooltip = true).let { display ->
                // TODO: hover over empty slot
                display.takeUnless { tool.isEmpty } ?: Displays.background(ThemeSupport.texture(SkyBlockPv.id(emptyIcon)), display)
            }.let { Displays.padding(2, it) }
        }.toColumn()

        return ExtraDisplays.inventoryBackground(
            maxAmount, Orientation.VERTICAL,
            Displays.padding(2, column),
        ).asWidget()
    }

    fun armorAndEquipment(
        profile: SkyBlockProfile,
        score: (ItemStack) -> Int,
        necklaces: List<String>,
        cloaks: List<String>,
        belts: List<String>,
        gloves: List<String>,
        armor: List<String>,
    ): LayoutElement {
        val armorAndEquipment = ItemPredicateHelper.getItemsMatching(
            profile,
            ItemPredicates.AnySkyblockID(armor).or(ItemPredicates.AnySkyblockID(listOf(cloaks, necklaces, belts, gloves).flatten())),
        )?.sortedBy(score)?.reversed() ?: emptyList()

        val displayEquipment = buildList {
            fun addEquipment(list: List<String>, name: String) {
                val item = armorAndEquipment.firstOrNull { it.getData(DataTypes.ID)?.let { id -> list.contains(id) } == true } ?: ItemStack.EMPTY
                val display = if (item.isEmpty) {
                    Displays.background(ThemeSupport.texture(SkyBlockPv.id("icon/slot/${name.lowercase()}")), Displays.empty(16, 16))
                } else {
                    Displays.item(item, showTooltip = true)
                }

                add(Displays.padding(2, display))
            }

            addEquipment(necklaces, "necklace")
            addEquipment(cloaks, "cloak")
            addEquipment(belts, "belt")
            addEquipment(gloves, "glove")
        }

        val armorEquipment = listOf(
            armorDisplay(armorAndEquipment),
            displayEquipment.toColumn(),
        ).toRow()
        return ExtraDisplays.inventoryBackground(
            2, 4,
            Displays.padding(2, armorEquipment),
        ).asWidget()
    }

    private val ARMOR_BACKGROUND_IDS = listOf<Identifier>(
        Identifier.withDefaultNamespace("container/slot/helmet"),
        Identifier.withDefaultNamespace("container/slot/chestplate"),
        Identifier.withDefaultNamespace("container/slot/leggings"),
        Identifier.withDefaultNamespace("container/slot/boots"),
    )

    fun orderedArmorDisplay(list: List<ItemStack>): Display {
        val armor = list.take(4).toMutableList().rightPad(4, ItemStack.EMPTY)

        return armor.mapIndexed { index, item ->
            if (item.isEmpty) {
                Displays.background(ThemeSupport.texture(ARMOR_BACKGROUND_IDS[index]), 16, 16)
            } else {
                Displays.item(item, showTooltip = true)
            }
        }.map { Displays.padding(2, it) }.toColumn()
    }

    private val EQUIPMENT_BACKGROUND_IDS = listOf(
        SkyBlockPv.id("icon/slot/necklace"),
        SkyBlockPv.id("icon/slot/cloak"),
        SkyBlockPv.id("icon/slot/belt"),
        SkyBlockPv.id("icon/slot/glove"),
    )

    fun orderedEquipmentDisplay(list: List<ItemStack>): Display {
        val armor = list.take(4).toMutableList().rightPad(4, ItemStack.EMPTY)

        return armor.mapIndexed { index, item ->
            if (item.isEmpty) {
                Displays.background(ThemeSupport.texture(EQUIPMENT_BACKGROUND_IDS[index]), 16, 16)
            } else {
                Displays.item(item, showTooltip = true)
            }
        }.map { Displays.padding(2, it) }.toColumn()
    }

    fun armorDisplay(list: List<ItemStack>) = Displays.column(
        *buildList {
            fun addArmor(type: String) {
                val itemStack = list.firstOrNull { it.getData(DataTypes.ID)?.contains(type) != false } ?: ItemStack.EMPTY
                Displays.padding(
                    2,
                    Displays.item(itemStack, showTooltip = true).let {
                        it.takeUnless { itemStack.isEmpty } ?: Displays.background(
                            ThemeSupport.texture(Identifier.parse("container/slot/${type.lowercase()}")),
                            it,
                        )
                    },
                ).let { add(it) }
            }

            addArmor("HELMET")
            addArmor("CHESTPLATE")
            addArmor("LEGGINGS")
            addArmor("BOOTS")
        }.toTypedArray(),
    )

    fun text(text: Component): TextWidget = Widgets.text(text).withColor(PvColors.DARK_GRAY_COLOR)
    fun text(text: String): TextWidget = Widgets.text(text).withColor(PvColors.DARK_GRAY_COLOR)

    fun getTitleWidget(title: String, width: Int, icon: Identifier? = null) = getTitleWidget(Text.of(title), width, icon)
    fun getTitleWidget(title: Component, width: Int, icon: Identifier? = null): LayoutElement = Widgets.frame { compoundWidget ->
        compoundWidget.withContents { contents ->
            contents.addChild(Displays.background(ThemeSupport.texture(SkyBlockPv.id("box/title")), width - 10, 20).asWidget())
            if (icon != null) contents.addChild(Displays.padding(0, width - 30, 0, 0, Displays.sprite(ThemeSupport.texture(icon), 12, 12)).asWidget())
            contents.addChild(text(title).centerHorizontally(width))
        }
        compoundWidget.withStretchToContentSize()
    }

    fun getMainContentWidget(content: LayoutElement, width: Int, padHeight: Int = 7): LayoutElement = Widgets.frame { compoundWidget ->
        val contentWithSpacer = PvLayouts.vertical {
            spacer(height = padHeight)
            widget(content)
            spacer(height = padHeight)
        }
        compoundWidget.withContents { contents ->
            contents.addChild(Displays.background(ThemeSupport.texture(SkyBlockPv.id("box/box")), width - 10, contentWithSpacer.height).asWidget())
            contents.addChild(contentWithSpacer.centerHorizontally(width))
        }
        compoundWidget.withStretchToContentSize()
    }

    fun createInventory(items: List<ItemStack>): Display {
        val itemDisplays = items.chunked(9).map { chunk ->
            val updatedChunk = chunk + List(9 - chunk.size) { ItemStack.EMPTY }
            updatedChunk.map { item ->
                Displays.padding(2, Displays.item(item, showTooltip = true, showStackSize = true))
            }
        }
        return ExtraDisplays.inventoryBackground(
            9, itemDisplays.size,
            Displays.padding(2, itemDisplays.asTable()),
        )
    }
}
