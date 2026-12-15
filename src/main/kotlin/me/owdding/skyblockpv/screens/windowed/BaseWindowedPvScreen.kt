package me.owdding.skyblockpv.screens.windowed

import com.mojang.authlib.GameProfile
import com.mojang.blaze3d.platform.InputConstants
import earth.terrarium.olympus.client.components.Widgets
import earth.terrarium.olympus.client.components.base.renderer.WidgetRenderer
import earth.terrarium.olympus.client.components.buttons.Button
import earth.terrarium.olympus.client.components.dropdown.DropdownState
import earth.terrarium.olympus.client.components.renderers.WidgetRenderers
import earth.terrarium.olympus.client.constants.MinecraftColors
import earth.terrarium.olympus.client.ui.OverlayAlignment
import earth.terrarium.olympus.client.ui.UIIcons
import earth.terrarium.olympus.client.utils.State
import kotlinx.coroutines.runBlocking
import me.owdding.lib.builder.LayoutBuilder
import me.owdding.lib.builder.LayoutFactory
import me.owdding.lib.displays.Alignment
import me.owdding.lib.displays.DisplayWidget
import me.owdding.lib.displays.Displays
import me.owdding.lib.displays.asWidget
import me.owdding.lib.extensions.getStackTraceString
import me.owdding.lib.layouts.setPos
import me.owdding.skyblockpv.SkyBlockPv
import me.owdding.skyblockpv.api.CachedApis
import me.owdding.skyblockpv.api.GardenAPI
import me.owdding.skyblockpv.api.GuildAPI
import me.owdding.skyblockpv.api.MuseumAPI
import me.owdding.skyblockpv.api.PlayerAPI
import me.owdding.skyblockpv.api.ProfileAPI
import me.owdding.skyblockpv.api.PvAPI
import me.owdding.skyblockpv.api.PvApiException
import me.owdding.skyblockpv.api.StatusAPI
import me.owdding.skyblockpv.api.data.profile.EmptySkyBlockProfile
import me.owdding.skyblockpv.api.data.profile.EmptySkyBlockProfile.Reason
import me.owdding.skyblockpv.api.data.profile.SkyBlockProfile
import me.owdding.skyblockpv.command.SkyBlockPlayerSuggestionProvider
import me.owdding.skyblockpv.config.NeuConfigScreen
import me.owdding.skyblockpv.screens.BasePvScreen
import me.owdding.skyblockpv.screens.PvTab
import me.owdding.skyblockpv.screens.windowed.elements.ExtraConstants
import me.owdding.skyblockpv.screens.windowed.neu.NeuRender
import me.owdding.skyblockpv.screens.windowed.neu.NeuSideButton
import me.owdding.skyblockpv.screens.windowed.tabs.general.NetworthDisplay
import me.owdding.skyblockpv.utils.ChatUtils
import me.owdding.skyblockpv.utils.ChatUtils.sendWithPrefix
import me.owdding.skyblockpv.utils.ExtraWidgetRenderers
import me.owdding.skyblockpv.utils.PvPageState
import me.owdding.skyblockpv.utils.Utils
import me.owdding.skyblockpv.utils.Utils.asTranslated
import me.owdding.skyblockpv.utils.Utils.multiLineDisplay
import me.owdding.skyblockpv.utils.Utils.unaryPlus
import me.owdding.skyblockpv.utils.components.PvLayouts
import me.owdding.skyblockpv.utils.components.PvToast
import me.owdding.skyblockpv.utils.components.PvWidgets
import me.owdding.skyblockpv.utils.theme.PvColors
import me.owdding.skyblockpv.utils.theme.ThemeSupport
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.layouts.FrameLayout
import net.minecraft.client.gui.layouts.LayoutElement
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.input.MouseButtonInfo
import net.minecraft.network.chat.CommonComponents
import net.minecraft.util.TriState
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileType
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.impl.HypixelPackLoader
import tech.thatgravyboat.skyblockapi.platform.applyBackgroundBlur
import tech.thatgravyboat.skyblockapi.utils.json.Json.toPrettyString
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextProperties.stripped
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.underlined
import tech.thatgravyboat.skyblockapi.utils.text.TextUtils.splitLines
import java.nio.file.Files
import java.util.concurrent.CompletableFuture

//? < 26.3
//import net.minecraft.util.Util

private const val ASPECT_RATIO = 16.0 / 9.0
private const val SETTINGS_BUTTON_WIDTH = 96

abstract class BaseWindowedPvScreen(name: String, gameProfile: GameProfile, profile: SkyBlockProfile?) : BasePvScreen(name, gameProfile, profile) {

    /**
     * When true, this tab is shown inside the fixed 431x202 NotEnoughUpdates profile viewer window
     * (`pv_bg`, NEU top tabs, side buttons, profile selector, SkyCrypt button and player search), using NEU's
     * coordinates. Every page uses it, so the window never changes size between tabs.
     */
    open val neuLayout: Boolean get() = true

    /**
     * True for pages ported 1:1 from NotEnoughUpdates, which draw their own page texture. Other pages keep
     * SkyBlockPV's layout, laid out for the NEU window and drawn straight on `pv_bg`, whose semi-transparent fill
     * is the same one the NEU pages (such as Extra) sit on.
     */
    open val neuPage: Boolean get() = false

    override val uiWidth get() = if (neuLayout) NeuRender.SIZE_X else (uiHeight * ASPECT_RATIO).toInt()
    override val uiHeight get() = if (neuLayout) NeuRender.SIZE_Y else (this.height * 0.65).toInt()
    var uiX: Int = 0
        private set
    var uiY: Int = 0
        private set
    abstract val tab: PvTab

    override fun init() {
        val bg = if (neuLayout) {
            Displays.empty(uiWidth, uiHeight).asWidget()
        } else {
            Displays.background(ThemeSupport.texture(SkyBlockPv.backgroundTexture), uiWidth, uiHeight).asWidget()
        }

        // Same as NEU's guiLeft = (width - sizeX) / 2, guiTop = (height - sizeY) / 2
        FrameLayout.centerInRectangle(bg, 0, 0, this.width, this.height)
        bg.applyLayout()

        uiX = bg.x
        uiY = bg.y

        if (neuLayout) {
            neuTabs = if (isProfileInitialized()) visibleTabs() else emptyList()
            neuSide = if (isProfileInitialized()) neuSideButtons() else emptyList()
            addNeuChrome(bg)
        }

        when (val profile = profile) {
            is EmptySkyBlockProfile if profile.reason == Reason.LOADING -> addLoader()
            is EmptySkyBlockProfile if profile.reason == Reason.NO_PROFILES -> addNoProfiles()
            is EmptySkyBlockProfile if profile.reason == Reason.API_ERROR -> addApiError(profile.throwable)
            is EmptySkyBlockProfile if profile.reason == Reason.ERROR -> addParsingError(profile.throwable!!)
        }
        createTopRow(bg).applyLayout(5, 5)

        if (!isProfileInitialized()) return
        initedWithProfile = true

        try {
            create(bg)
        } catch (e: Exception) {
            SkyBlockPv.error("Failed to display profile ${this::class.simpleName} from player ${gameProfile.name} (${gameProfile.id}) and profile ${profile.id.name}")

            val errorWidget = PvLayouts.vertical {
                val text = "widgets.error.stacktrace".asTranslated(
                    name,
                    gameProfile.name,
                    gameProfile.id,
                    profile.id.name,
                    e.javaClass.name,
                    e.message,
                    e.getStackTraceString(7),
                )

                SkyBlockPv.error("Failed to build screen ${this.javaClass.simpleName}! ($name - $gameProfile)", e)

                text.splitLines().forEach {
                    widget(PvWidgets.text(it).withCenterAlignment().withSize(uiWidth, 10))
                }
            }
            FrameLayout.centerInRectangle(errorWidget, 0, 0, this.width, this.height)
            errorWidget.applyLayout()
        }

        if (neuLayout) {
            addNeuTabButtons(bg)
            createSearch(bg).applyLayout()
            addNeuSkyCryptButton(bg)
            addNeuSettingsButton(bg)
            addNeuProfileSelector(bg)
            return
        }

        createTabs().applyLayout(bg.x + 20, bg.y - 22)
        createSearch(bg).applyLayout()
        createProfileDropdown(bg).applyLayout()

        // Only add the Title if theres enough width
        val maxLeft = 100
        val maxRight = 120
        val maxInwardsThing = maxOf(maxLeft, maxRight)

        val titleWidth = McFont.width(this.tabTitle)

        if (this.uiWidth > (maxInwardsThing * 2) + titleWidth + 20) {
            addRenderableOnly(
                PvWidgets.text(this.tabTitle).withCenterAlignment().withSize(this.uiWidth, 20).withPosition(bg.x, bg.bottom + 2),
            )
        }
    }

    private fun addNoProfiles() {
        val errorWidget = PvLayouts.vertical(alignment = 0.5f) {
            display("widgets.error.no_profiles".asTranslated(gameProfile.name).multiLineDisplay(Alignment.CENTER))
        }

        FrameLayout.centerInRectangle(errorWidget, 0, 0, this.width, this.height)
        errorWidget.applyLayout()
    }

    /** The backend refused or failed the request: says why (e.g. Hypixel's "Invalid API key") instead of "No profiles". */
    private fun addApiError(throwable: Throwable?) {
        val reason = PvApiException.reason(throwable)
        val errorWidget = PvLayouts.vertical(alignment = 0.5f) {
            display("widgets.error.api_error".asTranslated(gameProfile.name, reason).multiLineDisplay(Alignment.CENTER))
        }

        FrameLayout.centerInRectangle(errorWidget, 0, 0, this.width, this.height)
        errorWidget.applyLayout()
    }

    private fun addParsingError(throwable: Throwable) {
        SkyBlockPv.error("Failed to parse profile!", throwable)

        val errorWidget = PvLayouts.vertical {
            val text = "widgets.error.parsing_error".asTranslated(
                name,
                gameProfile.name,
                gameProfile.id,
                McClient.version,
                SkyBlockPv.VERSION,
                throwable.javaClass.name,
                throwable.message,
                throwable.getStackTraceString(7),
            )

            text.splitLines().forEach {
                widget(PvWidgets.text(it).withCenterAlignment().withSize(uiWidth, 10))
            }
        }
        FrameLayout.centerInRectangle(errorWidget, 0, 0, this.width, this.height)
        errorWidget.applyLayout()
    }

    private fun createTopRow(bg: DisplayWidget) = PvLayouts.horizontal(5) {
        createUserRow()
        if (SkyBlockPv.isDevMode) createDevRow(bg)
    }

    private fun LayoutBuilder.createUserRow() = horizontal(5) {
        val settingsButton = Widgets.button {
            it.withTexture(null)
            it.withRenderer(WidgetRenderers.icon<AbstractWidget>(SkyBlockPv.olympusId("icons/edit")).withColor(MinecraftColors.WHITE))
            it.withSize(20, 20)
            it.withTooltip(+"widgets.open_settings")
            it.withCallback { McClient.setScreenAsync { NeuConfigScreen(this@BaseWindowedPvScreen) } }
        }

        val applyPackButton = Widgets.button {
            it.withTexture(null)
            it.withRenderer(WidgetRenderers.icon<AbstractWidget>(UIIcons.DOWNLOAD).withColor(MinecraftColors.WHITE))
            it.withSize(20, 20)
            it.withTooltip(+"widgets.pack_button")
            it.withCallback {
                HypixelPackLoader.downloadAndApplyStablePack()
            }
        }

        widget(settingsButton)
        if (!LocationAPI.isOnSkyBlock) widget(applyPackButton)
    }

    private fun LayoutBuilder.createDevRow(bg: DisplayWidget) = horizontal(5) {
        // Useful for hotswaps
        val refreshButton = Button().withRenderer(WidgetRenderers.text(Text.of("Refresh Screen"))).withSize(60, 20).withTexture(ExtraConstants.BUTTON_DARK)
            .withCallback { this@BaseWindowedPvScreen.safelyRebuild() }

        val hoverText = Text.multiline(
            "Screen: ${this@BaseWindowedPvScreen.width}x${this@BaseWindowedPvScreen.height}",
            "UI: ${uiWidth}x${uiHeight}",
            "BG: ${bg.width}x${bg.height}",
        )
        val screenSizeText = Button().withRenderer(WidgetRenderers.text(Text.of("Screen Size"))).withSize(60, 20).withTexture(ExtraConstants.BUTTON_DARK)
            .withCallback { McClient.self.keyboardHandler.clipboard = hoverText.stripped }.withTooltip(hoverText)

        val saveButton = Button().withRenderer(WidgetRenderers.text(Text.of("Save Profiles"))).withSize(60, 20).withTexture(ExtraConstants.BUTTON_DARK)
            .withCallback { saveProfiles() }

        val clearCache = Button().withRenderer(WidgetRenderers.text(Text.of("Clear Cache"))).withSize(60, 20).withTexture(ExtraConstants.BUTTON_DARK)
            .withCallback(CachedApis::clearCaches)

        val networthDebug = Button().withRenderer(WidgetRenderers.text(Text.of("Networth"))).withSize(60, 20).withTexture(ExtraConstants.BUTTON_DARK)
            .withCallback { McClient.clipboard = NetworthDisplay.networthDebug(profile).joinToString("\n") }

        val saveRawDropdown = Widgets.dropdown(
            DropdownState.empty(),
            CachedApis.entries,
            { Text.of(it.toString()) },
            { button ->
                button.withSize(60, 20)
                button.withRenderer(WidgetRenderers.text(Text.of("Save Raw")))
            },
            { builder ->
                builder.withCallback { endpoint ->
                    if (endpoint == null) return@withCallback
                    CompletableFuture.runAsync {
                        runBlocking {
                            val path = when (endpoint) {
                                CachedApis.PROFILE -> ProfileAPI.path(gameProfile.id)
                                CachedApis.GARDEN -> GardenAPI.path(profile)
                                CachedApis.MUSEUM -> MuseumAPI.path(profile)
                                CachedApis.STATUS -> StatusAPI.path(gameProfile.id)
                                CachedApis.PLAYER -> PlayerAPI.path(gameProfile.id)
                                CachedApis.GUILD -> GuildAPI.path(gameProfile.id)
                            }

                            val response = runCatching { PvAPI.get(path, "save_raw") }.getOrNull()
                            if (response != null) {
                                val idSuffix = if (endpoint == CachedApis.GARDEN || endpoint == CachedApis.MUSEUM) profile.id.id else gameProfile.id
                                val file = SkyBlockPv.configDir.resolve("raw/${endpoint.name.lowercase()}/$idSuffix.json")
                                Files.createDirectories(file.parent)
                                Files.writeString(file, response.first.toPrettyString())
                                ChatUtils.chat("Raw response saved to ${file.fileName}")
                            } else {
                                ChatUtils.chat("Failed to fetch raw response for ${endpoint.name}.")
                            }
                        }
                    }
                }
                builder.withAlignment(OverlayAlignment.BOTTOM_LEFT)
            },
        ).apply {
            withTexture(ExtraConstants.BUTTON_DARK)
        }

        widget(refreshButton)
        widget(screenSizeText)
        // widget(saveButton) Formatted Saving doesnt work with the "new" load system
        widget(clearCache)
        widget(networthDebug)
        widget(saveRawDropdown)
    }

    private fun visibleTabs() = PvTab.ordered().filter {
        it.getTabState(profile) != TriState.FALSE && it.canDisplay(profile)
    }

    private fun createTabs() = PvLayouts.horizontal(2) {
        // as you can see, maya has no idea what she is doing
        visibleTabs().forEach { tab ->
            val button = Button()
            button.setSize(20, 31)
            button.withTexture(null)
            if (!tab.isSelected()) {
                button.withCallback { Utils.openTab(tab, gameProfile, profile) }
            }
            button.withRenderer(
                WidgetRenderers.layered(
                    WidgetRenderers.sprite(if (tab.isSelected()) ExtraConstants.TAB_TOP_SELECTED else ExtraConstants.TAB_TOP),
                    WidgetRenderers.padded(
                        4 - (1.takeIf { tab.isSelected() } ?: 0), 0, 9, 0,
                        WidgetRenderers.center(16, 16) { gr, ctx, _ -> gr.item(tab.getIcon(gameProfile), ctx.x, ctx.y) },
                    ),
                ),
            )
            button.withTooltip(+"tab.${tab.name.lowercase()}")
            widget(button)
        }
    }


    private var coopDropdownVisible = false
    private fun createSearch(bg: DisplayWidget): LayoutElement {
        var width = 100

        return LayoutFactory.horizontal {
            val coopDropdown = Button().apply {
                withSize(12, 20)
                withTexture(null)
                withRenderer(
                    WidgetRenderers.padded(
                        4, 0, 4, 0,
                        WidgetRenderers.icon<AbstractWidget>(UIIcons.CHEVRON_UP).withColor(MinecraftColors.WHITE),
                    ),
                )
                withTooltip(+"widgets.coop_search_tooltip")
                withCallback {
                    coopDropdownVisible = !coopDropdownVisible
                    safelyRebuild()
                }
            }

            val usernameState = State.of(gameProfile.name)
            val username = Widgets.autocomplete<String>(usernameState) { box ->
                box.withEnterCallback {
                    Utils.fetchGameProfile(box.value) { profile ->
                        profile?.let { Utils.openPv(it) }
                    }
                }
                box.withTexture(ExtraConstants.TEXTBOX)
            }
            username.withAlwaysShow(true)
            username.withSuggestions { SkyBlockPlayerSuggestionProvider.getSuggestions(it) }
            username.withPlaceholder((+"widgets.username_input").stripped)
            username.withSize(width, 20)


            val coopMemberDropdownState = DropdownState(null, State.of(profile.userId), true)
            val coopMemberDropdown = Widgets.dropdown(
                coopMemberDropdownState,
                profile.coopMembers.keys.toList(),
                { _ -> CommonComponents.EMPTY },
                { button ->
                    button.withSize(width, 20)
                    button.withRenderer(
                        WidgetRenderers.text<Button>(
                            Text.of {
                                color = PvColors.WHITE
                                append("◆ ")
                                append(gameProfile.name)
                            },
                        ).withPadding(4, 6),
                    )
                },
                { builder ->
                    builder.withCallback { coopProfile ->
                        val profile = profile.coopMembers[coopProfile]

                        if (profile == null) {
                            Text.of("Unknown member!") { color = TextColor.RED }.sendWithPrefix()
                            return@withCallback
                        }

                        val gameProfile = profile.getNow(null)
                        if (gameProfile != null) {
                            Utils.preferredProfileId = this@BaseWindowedPvScreen.profile.id.id
                            Utils.openPv(gameProfile)
                        } else if (profile.isCompletedExceptionally) {
                            Text.of("Failed to fetch username!").sendWithPrefix()
                        } else {
                            Text.of("Still fetching!").sendWithPrefix()
                        }

                    }

                    val loadingRenderer = WidgetRenderers.text<Button>(Text.of("Loading...") { this.color = TextColor.RED })
                        .withLeftAlignment()
                        .withPadding(0, 4)
                    val failedToLoad = WidgetRenderers.text<Button>(Text.of("Error!") { this.color = TextColor.RED })
                        .withLeftAlignment()
                        .withPadding(0, 4)
                    builder.withEntryRenderer { id ->
                        val future = profile.coopMembers[id] ?: return@withEntryRenderer WidgetRenderers.text<Button>(
                            Text.of("Unknown!") {
                                this.color = TextColor.DARK_RED
                            },
                        ).withLeftAlignment().withPadding(0, 4)
                        val widgetRenderer = future.thenApply { profile ->
                            if (profile == null) return@thenApply null

                            WidgetRenderers.text<Button>(
                                Text.of {
                                    color = PvColors.WHITE
                                    if (id == profile) {
                                        underlined = true
                                        append("◆ ")
                                    } else {
                                        append("◇ ")
                                    }
                                    append(profile.name.toString())
                                },
                            ).withLeftAlignment().withPadding(0, 4)
                        }

                        ExtraWidgetRenderers.supplied {
                            widgetRenderer.getNow(loadingRenderer) ?: failedToLoad
                        }
                    }
                    builder.withAlignment(OverlayAlignment.TOP_LEFT)
                },
            ).apply {
                withTexture(ExtraConstants.BUTTON_DARK)
                setPosition(bg.x, bg.y + bg.height)
            }

            if (profile.coopMembers.isNotEmpty()) {
                widget(coopDropdown)
                spacer(5)
                width += coopDropdown.width + 5
            }
            if (coopDropdownVisible) {
                widget(coopMemberDropdown)
                McClient.runNextTick {
                    coopMemberDropdown.mouseClicked(MouseButtonEvent(coopMemberDropdown.x + 1.0, coopMemberDropdown.y + 1.0, MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false)
                }
                coopDropdownVisible = false
            } else widget(username)

        }.setPos(bg.x + bg.width - width, bg.y + bg.height + if (neuLayout) 5 else 0) // NEU: guiTop + sizeY + 5
    }

    private fun createProfileDropdown(bg: DisplayWidget): LayoutElement {
        val width = 100

        val dropdownState = DropdownState.of(profile)
        val dropdown = Widgets.dropdown(
            dropdownState,
            profiles,
            { profile ->
                Text.of {
                    color = PvColors.WHITE
                    if (profile.selected) {
                        underlined = true
                        append("◆ ")
                    } else {
                        append("◇ ")
                    }
                    append(profile.id.name)
                    append(
                        when (profile.profileType) {
                            ProfileType.NORMAL -> ""
                            ProfileType.BINGO -> " §9Ⓑ"
                            ProfileType.IRONMAN -> " ♻"
                            ProfileType.STRANDED -> " §a☀"
                            ProfileType.UNKNOWN -> " §c§ka"
                        },
                    )
                }
            },
            { button -> button.withSize(width, 20) },
            { builder ->
                builder.withCallback { profile ->
                    this.profile = profile ?: return@withCallback
                    this.onProfileSwitch(profile)
                    this.safelyRebuild()
                }
                builder.withAlignment(OverlayAlignment.TOP_LEFT)
            },
        ).apply {
            withTexture(ExtraConstants.BUTTON_DARK)
            setPosition(bg.x, bg.y + bg.height)
        }

        return dropdown
    }

    // region NEU window (GuiProfileViewer.drawScreen / renderTab / mouseClicked)

    private var neuTabs: List<PvTab> = emptyList()
    private var neuSide: List<NeuSideButton?> = emptyList()
    private var neuDropdownOpen = false

    /** Buttons on the left edge of the NEU window, top to bottom; a null leaves that slot empty. */
    protected open fun neuSideButtons(): List<NeuSideButton?> = emptyList()

    /** Unpressed tabs, then `pv_bg`, then the pressed tabs opening into it. */
    private fun addNeuChrome(bg: DisplayWidget) {
        addRenderableOnly(
            Renderable { graphics, _, _, _ ->
                val selected = neuTabs.indexOfFirst { it.isSelected() }
                neuTabs.forEachIndexed { index, tab ->
                    if (index != selected) renderNeuTab(graphics, bg, tab, index, false)
                }
                neuSide.forEachIndexed { index, button ->
                    if (button != null && !button.selected()) NeuRender.sideButton(graphics, bg.x, bg.y, index, button.icon, false)
                }
                val selectedSide = neuSide.indexOfFirst { it?.selected() == true }
                // With both in the corner, the tab draws the part they share
                val sharedCorner = selected == 0 && selectedSide == 0
                NeuRender.background(graphics, bg.x, bg.y, selected, selectedSide)
                if (selected >= 0) renderNeuTab(graphics, bg, neuTabs[selected], selected, true, sharedCorner)
                neuSide.getOrNull(selectedSide)?.let { button ->
                    val overlap = if (sharedCorner) 0 else NeuRender.TAB_OVERLAP
                    NeuRender.sideButton(graphics, bg.x, bg.y, selectedSide, button.icon, true, overlap)
                }
            },
        )
    }

    private fun renderNeuTab(
        graphics: GuiGraphicsExtractor, bg: DisplayWidget, tab: PvTab, index: Int, pressed: Boolean, openLeft: Boolean = false,
    ) {
        val x = bg.x + index * NeuRender.TAB_SIZE
        val y = bg.y - NeuRender.TAB_SIZE
        if (pressed) {
            // The first tab continues the window's left border, unless a side button opens it there
            val uMin = if (index != 0 || openLeft) NeuRender.TAB_SIZE else 0
            NeuRender.texture(graphics, NeuRender.PV_ELEMENTS, x, y, 28, 32, uMin, uMin + 28, 52, 84, 256, 256)
        } else {
            NeuRender.texture(graphics, NeuRender.PV_ELEMENTS, x, y, 28, 31, 0, 28, 20, 51, 256, 256)
        }
        graphics.item(tab.getNeuIcon(gameProfile), x + 6, y + 9)
    }

    /** Invisible 28x32 hit boxes over the tabs drawn by [addNeuChrome]; they carry the click and tooltip. */
    private fun addNeuTabButtons(bg: DisplayWidget) {
        neuTabs.forEachIndexed { index, tab ->
            val button = Button()
            button.setSize(NeuRender.TAB_SIZE, 32)
            button.setPosition(bg.x + index * NeuRender.TAB_SIZE, bg.y - NeuRender.TAB_SIZE)
            button.withTexture(null)
            button.withRenderer(WidgetRenderer { _, _, _ -> })
            button.withTooltip(+"tab.${tab.name.lowercase()}")
            if (!tab.isSelected()) {
                button.withCallback { Utils.openTab(tab, gameProfile, profile) }
            }
            addRenderableWidget(button)
        }

        neuSide.forEachIndexed { index, side ->
            if (side == null) return@forEachIndexed
            val button = Button()
            button.setSize(28, 28)
            button.setPosition(bg.x - 28, bg.y + index * 28)
            button.withTexture(null)
            button.withRenderer(WidgetRenderer { _, _, _ -> })
            button.withTooltip(side.tooltip)
            button.withCallback { if (!side.selected()) side.onClick() }
            addRenderableWidget(button)
        }
    }

    /** NEU's 100x20 `pv_dropdown` button; a narrower one keeps the texture's right edge. */
    private fun neuButtonBackground(graphics: GuiGraphicsExtractor, x: Int, y: Int, width: Int = 100) {
        if (width >= 100) {
            NeuRender.texture(graphics, NeuRender.PV_DROPDOWN, x, y, 100, 20, 0, 100, 0, 20, 200, 185)
            return
        }
        val edge = 3
        NeuRender.texture(graphics, NeuRender.PV_DROPDOWN, x, y, width - edge, 20, 0, width - edge, 0, 20, 200, 185)
        NeuRender.texture(graphics, NeuRender.PV_DROPDOWN, x + width - edge, y, edge, 20, 100 - edge, 100, 0, 20, 200, 185)
    }

    /** NEU's "Open in Skycrypt" button at (guiLeft + 106, guiTop + sizeY + 3). */
    private fun addNeuSkyCryptButton(bg: DisplayWidget) {
        val x = bg.x + 100 + 6
        val y = bg.y + NeuRender.SIZE_Y + 3
        val button = Button()
        button.setSize(100, 20)
        button.setPosition(x, y)
        button.withTexture(null)
        button.withRenderer(
            WidgetRenderer { graphics, _, _ ->
                neuButtonBackground(graphics, x, y)
                NeuRender.centeredScaledMaxWidth(graphics, Text.of("Open in SkyCrypt"), x + 50f, y + 10f, 90, NeuRender.DROPDOWN_TEXT)
            },
        )
        button.withCallback {
            McClient.openUri("https://sky.shiiyu.moe/stats/${gameProfile.name}/${profile.id.name}?utm_source=SkyBlockPv")
        }
        addRenderableWidget(button)
    }

    /**
     * A "Settings" button in NEU's style next to "Open in SkyCrypt", at (guiLeft + 212, guiTop + sizeY + 3), opening
     * `/pv config`. It is 96 wide so it ends before the player search (100 wide, 117 with the co-op button) at the right.
     */
    private fun addNeuSettingsButton(bg: DisplayWidget) {
        val width = SETTINGS_BUTTON_WIDTH
        val x = bg.x + 212
        val y = bg.y + NeuRender.SIZE_Y + 3
        val button = Button()
        button.setSize(width, 20)
        button.setPosition(x, y)
        button.withTexture(null)
        button.withRenderer(
            WidgetRenderer { graphics, _, _ ->
                neuButtonBackground(graphics, x, y, width)
                NeuRender.centeredScaledMaxWidth(graphics, Text.of("Settings"), x + width / 2f, y + 10f, width - 10, NeuRender.DROPDOWN_TEXT)
            },
        )
        button.withCallback { McClient.setScreenAsync { NeuConfigScreen(this) } }
        addRenderableWidget(button)
    }

    /**
     * NEU's profile selector at (guiLeft, guiTop + sizeY + 3). Below GUI scale 4 it toggles a dropdown
     * (10px rows at scale 3, 20px otherwise); at scale 4+ it cycles to the next profile instead.
     */
    private fun addNeuProfileSelector(bg: DisplayWidget) {
        val x = bg.x
        val y = bg.y + NeuRender.SIZE_Y + 3
        val guiScale = McClient.window.guiScale
        val iconX = x - 16 - 5

        val selector = Button()
        selector.setSize(100, 20)
        selector.setPosition(x, y)
        selector.withTexture(null)
        selector.withRenderer(
            WidgetRenderer { graphics, _, _ ->
                neuButtonBackground(graphics, x, y)
                NeuRender.centeredScaledMaxWidth(graphics, Text.of(profile.id.name), x + 50f, y + 10f, 90, NeuRender.DROPDOWN_TEXT)
                NeuRender.gameModeIcon(profile.profileType)?.let { NeuRender.texture(graphics, it, iconX, y + 2, 16, 16) }
            },
        )
        selector.withCallback {
            if (profiles.isEmpty()) return@withCallback
            if (guiScale >= 4) {
                val next = profiles[(profiles.indexOf(profile) + 1).mod(profiles.size)]
                selectNeuProfile(next)
            } else {
                neuDropdownOpen = !neuDropdownOpen
                safelyRebuild()
            }
        }
        addRenderableWidget(selector)

        if (!neuDropdownOpen || guiScale >= 4 || profiles.isEmpty()) return

        val optionSize = if (guiScale == 3) 10 else 20
        val listTop = y + 20
        val listHeight = profiles.size * optionSize
        addRenderableOnly(
            Renderable { graphics, _, _, _ ->
                val tex = NeuRender.PV_DROPDOWN
                NeuRender.texture(graphics, tex, x, listTop - 3, 100, 3, 100, 200, 0, 3, 200, 185)
                NeuRender.texture(graphics, tex, x, listTop + listHeight - 4, 100, 4, 100, 200, 181, 185, 200, 185)
                NeuRender.texture(graphics, tex, x, listTop, 100, listHeight - 4, 100, 200, (181 - listHeight).coerceAtLeast(0), 181, 200, 185)
            },
        )

        profiles.forEachIndexed { index, entry ->
            val entryY = listTop + optionSize * index
            val button = Button()
            button.setSize(100, optionSize)
            button.setPosition(x, entryY)
            button.withTexture(null)
            button.withRenderer(
                WidgetRenderer { graphics, _, _ ->
                    NeuRender.centeredScaledMaxWidth(
                        graphics, Text.of(entry.id.name),
                        x + 50f, entryY + optionSize / 2f,
                        90, NeuRender.DROPDOWN_ENTRY_TEXT,
                    )
                    NeuRender.gameModeIcon(entry.profileType)?.let { NeuRender.texture(graphics, it, iconX, entryY + 2, 16, 16) }
                },
            )
            button.withCallback { selectNeuProfile(entry) }
            addRenderableWidget(button)
        }
    }

    private fun selectNeuProfile(selected: SkyBlockProfile) {
        neuDropdownOpen = false
        this.profile = selected
        this.onProfileSwitch(selected)
        this.safelyRebuild()
    }

    /** NEU closes the profile dropdown on any click that nothing else handled. */
    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val handled = super.mouseClicked(event, doubleClick)
        if (!handled && neuDropdownOpen) {
            neuDropdownOpen = false
            safelyRebuild()
        }
        return handled
    }

    // endregion

    override fun extractBackground(guiGraphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        if (ThemeSupport.currentTheme.backgroundBlur) {
            guiGraphics.applyBackgroundBlur()
            this.extractTransparentBackground(guiGraphics)
        } else {
            this.extractTransparentBackground(guiGraphics)
        }
    }

    open fun toTabState(): PvPageState = this.tab
}
