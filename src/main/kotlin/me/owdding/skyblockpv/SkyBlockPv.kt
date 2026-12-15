package me.owdding.skyblockpv

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.serialization.Codec
import com.teamresourceful.resourcefulconfig.api.loader.Configurator
import kotlinx.coroutines.runBlocking
import me.owdding.dfu.item.MeowddingItemDfu
import me.owdding.ktmodules.Module
import me.owdding.lib.compat.meowdding.MeowddingConfigTranslationChecker
import me.owdding.lib.events.FinishRepoLoadingEvent
import me.owdding.lib.utils.isMeowddingMaintainer
import me.owdding.lib.utils.mod.MeowddingMod
import me.owdding.lib.utils.unsafeCast
import me.owdding.repo.RemoteRepo
import me.owdding.skyblockpv.command.SkyBlockPlayerSuggestionProvider
import me.owdding.skyblockpv.config.Config
import me.owdding.skyblockpv.config.NeuConfigScreen
import me.owdding.skyblockpv.config.DevConfig
import me.owdding.skyblockpv.feature.PartyFinderJoin.getDungeonData
import me.owdding.skyblockpv.generated.SkyBlockPvCodecs
import me.owdding.skyblockpv.generated.SkyBlockPvExtraData
import me.owdding.skyblockpv.generated.SkyBlockPvModules
import me.owdding.skyblockpv.screens.DisplayTest
import me.owdding.skyblockpv.utils.ChatUtils
import me.owdding.skyblockpv.utils.ChatUtils.sendWithPrefix
import me.owdding.skyblockpv.utils.Utils
import me.owdding.skyblockpv.utils.Utils.fetchGameProfile
import me.owdding.skyblockpv.utils.components.PvToast
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.event.Event
import net.minecraft.core.HolderLookup
import net.minecraft.data.registries.VanillaRegistries
import net.minecraft.resources.Identifier
import tech.thatgravyboat.repolib.api.RepoAPI
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnRepoStatus
import tech.thatgravyboat.skyblockapi.api.events.misc.LiteralCommandBuilder
import tech.thatgravyboat.skyblockapi.api.events.misc.RegisterCommandsEvent
import tech.thatgravyboat.skyblockapi.api.events.repo.RepoEvent
import tech.thatgravyboat.skyblockapi.api.events.screen.ScreenInitializedEvent
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McPlayer
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.Text.send
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import java.nio.file.Path
import java.util.*
import java.util.concurrent.CompletableFuture
import kotlin.reflect.KType

@Module
object SkyBlockPv : MeowddingMod("sfpv") {

    //~ if >= 26.3 'createLookup' -> 'createWorldLookup'
    val registryLookup: HolderLookup.Provider by lazy { VanillaRegistries.createWorldLookup() }
    private var meowddingRepo: Boolean = false
    private var apiRepo: Boolean = false

    var dataFailed: Boolean = false
    var hasNotifiedAboutFailure: Boolean = false

    override val RESOURCE_PATH: String = "skyblock-pv"

    val configDir: Path = McClient.config.resolve(MOD_ID)
    val userAgent: String = "SF-PV/$VERSION"

    private val configurator = Configurator(MOD_ID)
    val config by lazy { Config.register(configurator) }

    val isDevMode get() = McClient.isDev || DevConfig.devMode
    val isSuperUser by lazy { McPlayer.uuid.isMeowddingMaintainer() }

    val backgroundTexture = id("buttons/normal")

    fun ifDevMode(action: () -> Unit) {
        if (isDevMode) action()
    }

    override fun onInitializeClient() {
        config // used to instantiate the lazy :3

        if (isSuperUser) {
            MeowddingItemDfu.logErrors = true
        }

        registerEvents(SkyBlockPvModules.collected)
        MeowddingConfigTranslationChecker.addModToWarn(MOD_ID)


        // Prioritise over skyblocker pv
        val commandId = id("skyblock_pv_command")
        ClientCommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, commandId)
        ClientCommandRegistrationCallback.EVENT.register(commandId) { dispatcher, context ->
            dispatcher.root.children.removeIf { it.name == "pv" }
            onRegisterCommands(RegisterCommandsEvent(dispatcher, context))
        }


        apiRepo = RepoAPI.isInitialized()
        meowddingRepo = RemoteRepo.isInitialized()

        onRepoReady()
    }

    @OnRepoStatus(SUCCESS)
    @Subscription(RepoEvent.Reload::class)
    private fun onApiRepoReady() = onRepoReady()

    @Subscription(FinishRepoLoadingEvent::class)
    private fun onMeowddingRepoReady() = onRepoReady()

    private fun onRepoReady() {
        // both sbapi and meowdding repo need to be initialized
        if (!RepoAPI.isInitialized() || !RemoteRepo.isInitialized()) return
        SkyBlockPvExtraData.collected.forEach {
            CompletableFuture.supplyAsync {
                runBlocking { it.load() }
            }.exceptionally { throwable ->
                it.loadFallback()
                dataFailed = true
                warn("Loading fallback for ${it.javaClass.name}")
                McClient.runNextTick {
                    throw throwable
                }
            }
        }
    }

    @Subscription(ScreenInitializedEvent::class)
    private fun onScreenInitialized() {
        if (!dataFailed || hasNotifiedAboutFailure) return
        PvToast.addFailedToLoadDataToast()
        hasNotifiedAboutFailure = true
    }

    /**
     * Whether /pv can open the viewer now: only inside Hypixel SkyBlock (in lobbies, other Hypixel games and other
     * servers the SkyBlock item textures it needs aren't loaded). Says why in chat when it can't.
     */
    private fun canOpenPv(): Boolean {
        if (!LocationAPI.isOnSkyBlock) {
            ChatUtils.chat(Text.of("Profile Viewer can only be used while in SkyBlock!", TextColor.RED))
            return false
        }
        return true
    }

    @Subscription
    private fun onRegisterCommands(event: RegisterCommandsEvent) {
        val pvCommand: (LiteralCommandBuilder.() -> Unit) = {
            // Literals win over the player argument, so "/pv config" opens the settings
            thenCallback("config") {
                McClient.setScreenAsync { NeuConfigScreen(null) }
            }
            callback {
                if (!canOpenPv()) return@callback
                Utils.openPv(McClient.self.gameProfile)
            }
            then("player", StringArgumentType.string(), SkyBlockPlayerSuggestionProvider) {
                callback {
                    if (!canOpenPv()) return@callback
                    Utils.openPv(this.getArgument("player", String::class.java))
                }
            }
        }

        event.register("pv") { pvCommand() }
        val modCommand: (LiteralCommandBuilder.() -> Unit) = {
            then("pv") { pvCommand() }

            thenCallback("dev displaytest") {
                McClient.setScreenAsync { DisplayTest }
            }

            thenCallback("version") {
                Text.of("Version: $VERSION").withColor(TextColor.GRAY).sendWithPrefix()
            }

            thenCallback("dev pfjoin player", StringArgumentType.string(), SkyBlockPlayerSuggestionProvider) {
                fetchGameProfile(this.getArgument("player", String::class.java)) { profile ->
                    Utils.validateGameProfile(profile) {
                        getDungeonData(profile!!)
                    }
                }
            }

            callback {
                McClient.setScreenAsync { NeuConfigScreen(null) }
            }
        }

        event.register("sfpv") { modCommand() }
        // SkyBlockPV's command, kept as an alias
        event.register("sbpv") { modCommand() }
    }

    override fun <T : Any> getCodec(type: KType): Codec<T> = SkyBlockPvCodecs.getCodec(type).unsafeCast()

    //? if < 26.4
    @Deprecated("Use getCodec(KType) instead. This will be removed on 26.4") override fun <T : Any> getCodec(clazz: Class<T>): Codec<T> = SkyBlockPvCodecs.getCodec(clazz).unsafeCast()

    fun olympusId(path: String): Identifier = Identifier.fromNamespaceAndPath("olympus", path)
}
