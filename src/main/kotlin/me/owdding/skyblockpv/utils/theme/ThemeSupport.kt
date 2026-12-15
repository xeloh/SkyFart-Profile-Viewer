package me.owdding.skyblockpv.utils.theme

import me.owdding.skyblockpv.SkyBlockPv.id
import me.owdding.skyblockpv.accessor.WidgetSpritesAccessor
import net.minecraft.client.gui.components.WidgetSprites
import net.minecraft.resources.Identifier

object ThemeSupport {

    // The profile viewer always uses the NEU theme: the NEU window's look is the only one
    private val NEU_THEME = id("neu")

    val currentTheme: PvTheme get() = ThemeHelper.themes[NEU_THEME] ?: ThemeHelper.fallbackTheme

    val pvColors get() = currentTheme.colors
    val pvTextures get() = currentTheme.textures

    fun texture(path: String) = texture(id(path))
    fun texture(path: Identifier) = pvTextures.getOrDefault(path, path)

    fun WidgetSprites.withThemeSupport(): WidgetSprites = also { WidgetSpritesAccessor.withThemeSupport(it) }

    fun ThemedWidgetSprites(
        enabled: Identifier,
        disabled: Identifier,
        enabledFocused: Identifier,
        disabledFocused: Identifier = disabled,
    ) = WidgetSprites(enabled, disabled, enabledFocused, disabledFocused).withThemeSupport()

}
