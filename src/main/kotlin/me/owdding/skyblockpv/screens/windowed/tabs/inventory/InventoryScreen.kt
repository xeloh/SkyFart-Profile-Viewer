package me.owdding.skyblockpv.screens.windowed.tabs.inventory

import com.mojang.authlib.GameProfile
import earth.terrarium.olympus.client.components.Widgets
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import earth.terrarium.olympus.client.utils.ListenableState
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.extensions.shorten
import me.owdding.skyblockpv.api.data.InventoryData
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.screens.windowed.elements.ExtraConstants
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.utils.components.PvLayouts
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.layouts.Layout
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypes
import tech.thatgravyboat.skyblockapi.api.datatype.getData
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.pricing.LowestBinAPI
import tech.thatgravyboat.skyblockapi.api.repo.apis.SkyBlockItemsRepo
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.extentions.getRawLore
import tech.thatgravyboat.skyblockapi.utils.extentions.getSkyBlockId
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

/**
 * NotEnoughUpdates' inventories page (`InventoriesPage`): the inventory picker, armour, equipment, best weapons and
 * rods, quiver and candy counts, and the selected inventory drawn in a vanilla chest, with page arrows and search.
 * NEU's fishing bag slot shows the quiver, since SkyBlockPV doesn't load the fishing bag.
 */
class InventoryScreen(gameProfile: GameProfile, profile: SkyBlockProfile? = null) : BaseInventoryScreen(gameProfile, profile) {
    override val showArmorHexWarning: Boolean = true
    override val neuPage: Boolean get() = true

    private var selected = 0
    private var page = 0
    private var search = ""

    override fun getLayout(bg: DisplayWidget): Layout = PvLayouts.empty()

    override fun createNeu(bg: DisplayWidget) {
        val left = bg.x
        val top = bg.y
        val data = profile.inventory
        val inventories = NeuInventory.entries.map { it to data?.let(it.pages) }
        val bestWeapons = data?.let { findBest(it, 6, WEAPON_TYPES) { stack -> LowestBinAPI.getLowestPrice(stack.getSkyBlockId() ?: "") ?: 0L } }.orEmpty()
        val bestRods = data?.let { findBest(it, 3, ROD_TYPES, ::fishingSpeed) }.orEmpty()
        val arrows = data?.quiver.orEmpty().filter { it.getSkyBlockId()?.contains("ARROW") == true }.sumOf { it.count }
        val greenCandy = data?.candy.orEmpty().filter { it.getSkyBlockId() == "GREEN_CANDY" }.sumOf { it.count }
        val purpleCandy = data?.candy.orEmpty().filter { it.getSkyBlockId() == "PURPLE_CANDY" }.sumOf { it.count }

        addRenderableOnly(
            Renderable { graphics, mouseX, mouseY, _ ->
                var hovered: ItemStack? = null
                var tooltip: List<Component>? = null
                fun item(stack: ItemStack, x: Int, y: Int) {
                    if (stack.isEmpty) return
                    graphics.item(stack, x, y)
                    graphics.itemDecorations(McFont.self, stack, x, y)
                    if (mouseX >= x - 1 && mouseX <= x + 17 && mouseY >= y - 1 && mouseY <= y + 17) hovered = stack
                }

                NeuRender.texture(graphics, NeuRender.PV_INVS, left, top, NeuRender.SIZE_X, NeuRender.SIZE_Y)

                if (data == null) {
                    NeuRender.centered(graphics, Text.of("Inventory API not enabled!", TextColor.RED), left + 317, top + 101)
                    return@Renderable
                }

                // Picker, 3 per row
                inventories.forEachIndexed { index, (inventory, _) ->
                    var x = left + 19 + 34 * (index % 3)
                    var y = top + 26 + 34 * (index / 3)
                    NeuRender.slot(graphics, x - 2, y - 2, index == selected)
                    if (index == selected) {
                        x++
                        y++
                    }
                    NeuRender.itemWithText(graphics, inventory.icon, x, y, "${index + 1}")
                    if (mouseX >= x && mouseX <= x + 16 && mouseY >= y && mouseY <= y + 16) {
                        tooltip = listOf(Text.of(inventory.title, TextColor.GRAY)) +
                            if (inventory == NeuInventory.ACCESSORY_BAG) accessoryBagLines() else emptyList()
                    }
                }

                // Armour, boots at the bottom, and equipment
                data.armorItems.orEmpty().take(4).forEachIndexed { i, stack -> item(stack, left + 173, top + 67 - 18 * i) }
                data.equipmentItems.orEmpty().take(4).forEachIndexed { i, stack -> item(stack, left + 192, top + 13 + 18 * i) }
                bestWeapons.forEachIndexed { i, stack -> item(stack, left + 143, top + 13 + 18 * i) }
                bestRods.forEachIndexed { i, stack -> item(stack, left + 143, top + 137 + 18 * i) }

                // Quiver and candy
                NeuRender.itemWithText(graphics, ARROW, left + 173, top + 101, if (arrows > 999) arrows.toLong().shorten() else "$arrows")
                NeuRender.itemWithText(graphics, GREEN_CANDY, left + 173, top + 119, "$greenCandy")
                NeuRender.itemWithText(graphics, PURPLE_CANDY, left + 173, top + 137, "$purpleCandy")
                if (mouseX > left + 173 && mouseX < left + 189 && mouseY > top + 101 && mouseY < top + 153) {
                    tooltip = when {
                        mouseY < top + 118 -> listOf(Text.of("Arrows ", TextColor.WHITE).append(Text.of("x$arrows", TextColor.GRAY)))
                        mouseY < top + 136 -> listOf(Text.of("Green Candy ", TextColor.GREEN).append(Text.of("x$greenCandy", TextColor.GRAY)))
                        else -> listOf(Text.of("Purple Candy ", TextColor.DARK_PURPLE).append(Text.of("x$purpleCandy", TextColor.GRAY)))
                    }
                }

                renderChest(graphics, inventories[selected], left, top, mouseX, mouseY)?.let { hovered = it }

                val lines = tooltip
                val stack = hovered
                if (lines != null) {
                    graphics.setComponentTooltipForNextFrame(McFont.self, lines, mouseX, mouseY)
                } else if (stack != null) {
                    graphics.setTooltipForNextFrame(McFont.self, stack, mouseX, mouseY)
                }
            },
        )

        if (data == null) return

        inventories.forEachIndexed { index, _ ->
            val x = left + 19 + 34 * (index % 3)
            val y = top + 26 + 34 * (index / 3)
            addRenderableWidget(
                invisibleButton(x - 2, y - 2, 20, 20) {
                    if (selected != index) {
                        selected = index
                        page = 0
                    }
                },
            )
        }

        addRenderableWidget(invisibleButton(left + 320 - 12, top + 177, 12, 16) { if (page > 0) page-- })
        addRenderableWidget(
            invisibleButton(left + 320, top + 177, 12, 16) {
                val pages = inventories[selected].second?.size ?: 0
                if (page < pages - 1) page++
            },
        )

        val input = Widgets.textInput(ListenableState.of(search)) { box -> box.withChangeCallback { search = it } }
        input.withPlaceholder("Search")
        input.withSize(88, 20)
        input.withTexture(ExtraConstants.TEXTBOX)
        input.setPosition(left + 19, top + NeuRender.SIZE_Y - 46)
        addRenderableWidget(input)
    }

    /** The selected inventory in a chest centred on (320, 101); returns the hovered stack, if any. */
    private fun renderChest(
        graphics: GuiGraphicsExtractor,
        entry: Pair<NeuInventory, List<List<ItemStack>>?>,
        left: Int, top: Int,
        mouseX: Int, mouseY: Int,
    ): ItemStack? {
        val (inventory, pages) = entry
        if (pages.isNullOrEmpty()) {
            val message = when (inventory) {
                NeuInventory.PERSONAL_VAULT -> "Personal Vault API not enabled!"
                NeuInventory.BACKPACKS -> {
                    NeuRender.centered(graphics, Text.of("Or has no backpacks!", TextColor.RED), left + 317, top + 112)
                    "Inventory API not enabled"
                }
                else -> "Inventory API not enabled!"
            }
            NeuRender.centered(graphics, Text.of(message, TextColor.RED), left + 317, top + 101)
            return null
        }

        page = page.coerceIn(0, pages.size - 1)
        val rows = pages[page].chunked(9)
        val sizeY = rows.size * 18 + 17 + 7
        val x = left + 320 - 176 / 2
        val y = top + 101 - sizeY / 2

        NeuRender.texture(graphics, NeuRender.CHEST_TEXTURE, x, y, 176, rows.size * 18 + 17, 0, 176, 0, rows.size * 18 + 17, 256, 256)
        NeuRender.texture(graphics, NeuRender.CHEST_TEXTURE, x, y + rows.size * 18 + 17, 176, 7, 0, 176, 215, 222, 256, 256)

        val arrowY = top + 177
        val overArrows = mouseY > arrowY && mouseY < arrowY + 16 && mouseX > left + 308 && mouseX < left + 332
        if (page > 0) NeuRender.pageArrow(graphics, left + 320 - 12, arrowY, false, overArrows && mouseX < left + 320)
        if (page < pages.size - 1) NeuRender.pageArrow(graphics, left + 320, arrowY, true, overArrows && mouseX >= left + 320)

        NeuRender.text(graphics, Component.literal(inventory.title), x + 8, y + 6, shadow = false, color = 0xFF404040.toInt())

        var hovered: ItemStack? = null
        val query = search.trim().lowercase()
        rows.forEachIndexed { rowIndex, row ->
            row.forEachIndexed { column, stack ->
                val slotX = x + 8 + column * 18
                val slotY = y + 18 + rowIndex * 18
                if (!stack.isEmpty) {
                    graphics.item(stack, slotX, slotY)
                    graphics.itemDecorations(McFont.self, stack, slotX, slotY)
                }
                if (query.isNotEmpty() && (stack.isEmpty || !matches(stack, query))) {
                    graphics.fill(slotX, slotY, slotX + 16, slotY + 16, 0x64000000)
                }
                if (!stack.isEmpty && mouseX >= slotX && mouseX <= slotX + 16 && mouseY >= slotY && mouseY <= slotY + 16) hovered = stack
            }
        }
        return hovered
    }

    /** The Accessory Bag button's extra tooltip lines: the selected power stone and the magical power total. */
    private fun accessoryBagLines(): List<Component> {
        val power = profile.maxwell?.selectedPower?.takeIf { it.isNotBlank() }?.replace('_', ' ')?.toTitleCase() ?: "None"
        val magicalPower = profile.accessoryPower.getNow(null)?.first?.let { "${it.toFormattedString()} MP" } ?: "Loading..."
        return listOf(
            Text.of("Selected Power: ", TextColor.GRAY).append(Text.of(power, TextColor.GREEN)),
            Text.of("Magical Power: ", TextColor.GRAY).append(Text.of(magicalPower, TextColor.GOLD)),
        )
    }

    private fun matches(stack: ItemStack, query: String) =
        stack.hoverName.string.lowercase().contains(query) || stack.getRawLore().any { it.lowercase().contains(query) }

    private fun invisibleButton(x: Int, y: Int, width: Int, height: Int, onClick: () -> Unit) = Button().also {
        it.setSize(width, height)
        it.setPosition(x, y)
        it.withTexture(null)
        it.withRenderer(WidgetRenderer { _, _, _ -> })
        it.withCallback(onClick)
    }

    /** NEU's picker entries, in its order. Each yields pages of 9-wide rows, or null/empty when there is no data. */
    private enum class NeuInventory(val title: String, iconSupplier: () -> ItemStack, val pages: (InventoryData) -> List<List<ItemStack>>?) {
        INVENTORY("Inventory", { Items.CHEST.defaultInstance }, { data ->
            data.inventoryItems?.let { items ->
                val rows = items.padded(36).chunked(9)
                listOf((rows.drop(1) + rows.take(1)).flatten())
            }
        }),
        ENDER_CHEST("Ender Chest", { Items.ENDER_CHEST.defaultInstance }, { it.enderChestPages }),
        BACKPACKS("Backpacks", { SkyBlockItemsRepo.getItemStackOrDefault("JUMBO_BACKPACK") }, { data ->
            data.backpacks?.map { it.items }?.filter { it.isNotEmpty() }
        }),
        PERSONAL_VAULT("Personal Vault", { SkyBlockItemsRepo.getItemStackOrDefault("IRON_CHEST") }, { data -> data.personalVault?.let(::listOf) }),
        // Highest rarity first, then by name, as Hypixel's accessory bag sorts; 45 to a page like the bag
        ACCESSORY_BAG("Accessory Bag", { Items.GOLDEN_APPLE.defaultInstance }, { data ->
            data.talismans?.flatten()?.filterNot { it.isEmpty }
                ?.sortedWith(compareByDescending<ItemStack> { it.getData(DataTypes.RARITY)?.ordinal ?: -1 }.thenBy { it.hoverName.string })
                ?.chunked(45)
        }),
        WARDROBE("Wardrobe", { Items.LEATHER_CHESTPLATE.defaultInstance }, { data ->
            val sets = data.loadouts?.armorSets
            if (sets.isNullOrEmpty()) {
                null
            } else {
                val pageCount = ((sets.keys.maxOrNull() ?: 1) - 1) / 9 + 1
                List(pageCount) { page ->
                    (0..3).flatMap { row ->
                        (1..9).map { column ->
                            val set = sets[page * 9 + column]
                            when (row) {
                                0 -> set?.helmet
                                1 -> set?.chestplate
                                2 -> set?.leggings
                                else -> set?.boots
                            } ?: ItemStack.EMPTY
                        }
                    }
                }
            }
        }),
        // Next to the wardrobe and laid out like it: nine sets per page, one column each, necklace to gloves top to
        // bottom. The equipped set's items are the ones worn, as the API leaves its saved slots empty.
        EQUIPMENT_LOADOUTS("Equipment Loadouts", { Items.HARNESS.brown().defaultInstance }, { data ->
            val loadouts = data.loadouts
            val sets = loadouts?.equipmentSets
            if (sets.isNullOrEmpty()) {
                null
            } else {
                val pageCount = ((sets.keys.maxOrNull() ?: 1) - 1) / 9 + 1
                List(pageCount) { page ->
                    val columns = (1..9).map { column ->
                        val id = page * 9 + column
                        val stacks = if (id == loadouts.equippedEquipmentSet) data.equipmentItems else sets[id]?.getStacks()
                        stacks.orEmpty()
                    }
                    (0..3).flatMap { row -> columns.map { it.getOrNull(row) ?: ItemStack.EMPTY } }
                }
            }
        }),
        QUIVER("Quiver",{ Items.ARROW.defaultInstance }, { data -> data.quiver?.let(::listOf) }),
        POTION_BAG("Potion Bag", { Items.POTION.defaultInstance }, { data -> data.potionBag?.let(::listOf) }),
        CANDY_BAG("Candy Bag", { SkyBlockItemsRepo.getItemStackOrDefault("GREEN_CANDY") }, { data -> data.candy?.let(::listOf) }),
        CARNIVAL_MASK_BAG("Carnival Mask Bag", { SkyBlockItemsRepo.getItemStackOrDefault("CARNIVAL_MASK_BAG") }, { data -> data.carnivalMaskBag?.let(::listOf) }),
        ;

        val icon: ItemStack by lazy(iconSupplier)
    }

    private companion object {
        val WEAPON_TYPES = listOf("SWORD", "BOW")
        val ROD_TYPES = listOf("FISHING ROD", "FISHING WEAPON")
        val FISHING_SPEED = Regex("Fishing Speed: \\+(\\d+)")

        val ARROW: ItemStack = Items.ARROW.defaultInstance
        val GREEN_CANDY: ItemStack by lazy { SkyBlockItemsRepo.getItemStackOrDefault("GREEN_CANDY") }
        val PURPLE_CANDY: ItemStack by lazy { SkyBlockItemsRepo.getItemStackOrDefault("PURPLE_CANDY") }

        fun List<ItemStack>.padded(size: Int) = this + List((size - this.size).coerceAtLeast(0)) { ItemStack.EMPTY }

        fun fishingSpeed(stack: ItemStack): Long =
            stack.getRawLore().firstNotNullOfOrNull { FISHING_SPEED.find(it)?.groupValues?.get(1)?.toLongOrNull() } ?: 0L

        /** NEU's `findBestItems`: items in the inventory and ender chest whose rarity line names one of [types], best first. */
        fun findBest(data: InventoryData, count: Int, types: List<String>, importance: (ItemStack) -> Long): List<ItemStack> {
            val items = data.inventoryItems.orEmpty() + data.enderChestPages.orEmpty().flatten()
            return items
                .filter { stack ->
                    val rarityLine = stack.getRawLore().lastOrNull { it.isNotBlank() } ?: return@filter false
                    types.any { rarityLine.contains(it) }
                }
                .sortedByDescending(importance)
                .take(count)
        }
    }
}
