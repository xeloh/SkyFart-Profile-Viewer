package me.owdding.skyblockpv.screens

import com.mojang.authlib.GameProfile
import me.owdding.lib.extensions.ItemUtils.createSkull
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.config.Config
import me.owdding.skyblockpv.data.repo.SkullTextures
import me.owdding.skyblockpv.screens.windowed.BaseWindowedPvScreen
import me.owdding.skyblockpv.screens.windowed.tabs.cf.ChocolateFactoryScreen
import me.owdding.skyblockpv.screens.windowed.tabs.FishingScreen
import me.owdding.skyblockpv.screens.windowed.tabs.ExtraScreen
import me.owdding.skyblockpv.screens.windowed.tabs.MainScreen
import me.owdding.skyblockpv.screens.windowed.tabs.PetScreen
import me.owdding.skyblockpv.screens.windowed.tabs.base.Category
import me.owdding.skyblockpv.screens.windowed.tabs.cf.BaseCfScreen
import me.owdding.skyblockpv.screens.windowed.tabs.collection.BaseCollectionScreen
import me.owdding.skyblockpv.screens.windowed.tabs.collection.CollectionCategories
import me.owdding.skyblockpv.screens.windowed.tabs.combat.BaseCombatScreen
import me.owdding.skyblockpv.screens.windowed.tabs.combat.BestiaryScreen
import me.owdding.skyblockpv.screens.windowed.tabs.combat.DungeonScreen
import me.owdding.skyblockpv.screens.windowed.tabs.farming.BaseFarmingScreen
import me.owdding.skyblockpv.screens.windowed.tabs.farming.FarmingScreen
import me.owdding.skyblockpv.screens.windowed.tabs.foraging.BaseForagingScreen
import me.owdding.skyblockpv.screens.windowed.tabs.foraging.MainForagingScreen
import me.owdding.skyblockpv.screens.windowed.tabs.inventory.BaseInventoryScreen
import me.owdding.skyblockpv.screens.windowed.tabs.inventory.InventoryCategory
import me.owdding.skyblockpv.screens.windowed.tabs.inventory.InventoryScreen
import me.owdding.skyblockpv.screens.windowed.tabs.mining.BaseMiningScreen
import me.owdding.skyblockpv.screens.windowed.tabs.mining.MainMiningScreen
import me.owdding.skyblockpv.screens.windowed.tabs.mining.MiningCategory
import me.owdding.skyblockpv.screens.windowed.tabs.museum.BaseMuseumScreen
import me.owdding.skyblockpv.screens.windowed.tabs.museum.MiscMuseumCategory
import me.owdding.skyblockpv.screens.windowed.tabs.museum.MuseumCategory
import me.owdding.skyblockpv.screens.windowed.tabs.rift.BaseRiftScreen
import me.owdding.skyblockpv.screens.windowed.tabs.rift.MainRiftScreen
import me.owdding.skyblockpv.screens.windowed.tabs.rift.RiftCategory
import me.owdding.skyblockpv.utils.CatharsisSupport.withCatharsisId
import me.owdding.skyblockpv.utils.PageIssueManager
import me.owdding.skyblockpv.utils.PvPageState
import net.minecraft.util.TriState
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.helpers.McScreen
import kotlin.reflect.KClass

enum class PvTab(
    private val screen: KClass<out BaseWindowedPvScreen>,
    private val constructor: (GameProfile, SkyBlockProfile?) -> BaseWindowedPvScreen,
    private val icon: (GameProfile?) -> ItemStack,
    private val hideOnStranded: Boolean = false,
) : PvPageState {
    MAIN(MainScreen::class, ::MainScreen, { it?.let(::createSkull) ?: Items.PLAYER_HEAD.withCatharsisId("tab/main") }),
    // NEU's pages first, in NEU's order: BASIC, DUNGEON, EXTRA, INVENTORIES, COLLECTIONS, PETS, MINING, TROPHY_FISH,
    // BESTIARY (NEU's BINGO page has no SkyBlockPV equivalent). SkyBlockPV-only tabs follow.
    // Stranded profiles have neither dungeons nor the Crimson Isle, and the bestiary has its own tab
    COMBAT(BaseCombatScreen::class, ::DungeonScreen, Items.DIAMOND_SWORD.withCatharsisId("tab/combat/icon"), true),
    EXTRA(ExtraScreen::class, ::ExtraScreen, Items.BOOK.defaultInstance),
    INVENTORY(BaseInventoryScreen::class, ::InventoryScreen, Items.CHEST.withCatharsisId("tab/inventory/icon")),
    COLLECTION(BaseCollectionScreen::class, CollectionCategories::createScreen, Items.ITEM_FRAME.withCatharsisId("tab/collections/icon")),
    PETS(PetScreen::class, Items.BONE.withCatharsisId("tab/pets/icon")),
    // SkyBlockPV's own mining pages (HotM, Glacite and the rest), wrapped in the NEU window
    MINING(BaseMiningScreen::class, ::MainMiningScreen, Items.DIAMOND_PICKAXE.withCatharsisId("tab/mining/icon")),
    FISHING(FishingScreen::class, ::FishingScreen, Items.FISHING_ROD.withCatharsisId("tab/fishing/icon")),
    BESTIARY(BestiaryScreen::class, ::BestiaryScreen, Items.WRITABLE_BOOK.withCatharsisId("tab/combat/bestiary")),
    FORAGING(BaseForagingScreen::class, ::MainForagingScreen, Items.OAK_WOOD.withCatharsisId("tab/foraging/icon")),
    FARMING(BaseFarmingScreen::class, ::FarmingScreen, Items.WHEAT.withCatharsisId("tab/farming/icon")),
    MUSEUM(
        BaseMuseumScreen::class,
        { gameProfile, profile ->
            (MuseumCategory.entries.firstOrNull() ?: MiscMuseumCategory).create(gameProfile, profile)
        },
        Items.GOLD_BLOCK.withCatharsisId("tab/museum/icon"),
        true,
    ),
    CHOCOLATE_FACTORY(BaseCfScreen::class, ::ChocolateFactoryScreen, SkullTextures.CHOCOLATE_FACTORY.skull.withCatharsisId("tab/chocolate_factory/icon")),
    RIFT(BaseRiftScreen::class, ::MainRiftScreen, SkullTextures.RIFT.skull.withCatharsisId("tab/rift/icon"), true),
    ;

    constructor(
        screen: KClass<out BaseWindowedPvScreen>,
        icon: ItemStack,
        hideOnStranded: Boolean = false,
    ) : this(
        screen,
        screen.java.getConstructor(GameProfile::class.java, SkyBlockProfile::class.java)::newInstance,
        { icon },
        hideOnStranded,
    )

    constructor(
        screen: KClass<out BaseWindowedPvScreen>,
        constructor: (GameProfile, SkyBlockProfile?) -> BaseWindowedPvScreen,
        icon: ItemStack,
        hideOnStranded: Boolean = false,
    ) : this(
        screen,
        constructor,
        { icon },
        hideOnStranded,
    )

    /** Selected when the open screen belongs to this tab, so one tab can hold screens of several classes. */
    fun isSelected() = (McScreen.self as? BaseWindowedPvScreen)?.tab == this

    fun getTabState(profile: SkyBlockProfile): TriState = when (this) {
        INVENTORY -> Category.getTabState<InventoryCategory>(profile)
        COLLECTION -> Category.getTabState<CollectionCategories>(profile)
        MINING -> Category.getTabState<MiningCategory>(profile)
        RIFT -> Category.getTabState<RiftCategory>(profile)
        else -> TriState.TRUE
    }

    override fun create(gameProfile: GameProfile, profile: SkyBlockProfile?): BaseWindowedPvScreen {
        PageIssueManager.notifyTab(this)
        return constructor.invoke(gameProfile, profile)
    }

    fun getIcon(gameProfile: GameProfile?): ItemStack {
        return icon(gameProfile)
    }

    /** The item of the matching NEU `ProfileViewerPage`, used by the NEU-style tab bar. */
    private val neuIcon: ItemStack? by lazy {
        when (this) {
            MAIN -> Items.PAPER // BASIC
            COMBAT -> Items.WITHER_SKELETON_SKULL // Dungeons
            EXTRA -> Items.BOOK // EXTRA
            INVENTORY -> Items.ENDER_CHEST // INVENTORIES
            COLLECTION -> Items.PAINTING // COLLECTIONS
            PETS -> Items.BONE // PETS
            MINING -> Items.IRON_PICKAXE // MINING
            FISHING -> Items.FISHING_ROD // TROPHY_FISH
            BESTIARY -> Items.IRON_SWORD // BESTIARY
            FORAGING -> Items.IRON_AXE
            else -> null
        }?.defaultInstance
    }

    /** Whether NEU has a page for this tab; the settings screen marks the others as SkyBlockPV's. */
    val hasNeuPage: Boolean get() = this.ordinal <= BESTIARY.ordinal

    /** NEU's icon for this tab, or the regular icon when NEU has no equivalent page. */
    fun getNeuIcon(gameProfile: GameProfile?): ItemStack = neuIcon ?: getIcon(gameProfile)

    override fun canDisplay(profile: SkyBlockProfile?): Boolean = !this.hideOnStranded || profile?.onStranded != true

    companion object {
        /** The tabs in the configured page layout (NEU's "Page layout"); tabs missing from it follow in enum order. */
        fun ordered(): List<PvTab> {
            val layout = Config.pageLayout.mapNotNull { name -> entries.find { it.name == name } }.distinct()
            return layout + entries.filterNot { it in layout }
        }

        /** The tab /pv opens on when it isn't reopening the last one. */
        val defaultPage: PvTab get() = entries.find { it.name == Config.defaultPage } ?: MAIN
    }
}
